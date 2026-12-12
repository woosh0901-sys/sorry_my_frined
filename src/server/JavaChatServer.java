package server;

import game.Direction;
import game.GameWorld;
import game.StageFingerprint;
import game.Stages;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.StringJoiner;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import protocol.JoinError;
import protocol.Message;
import protocol.Protocol;
import protocol.RoomError;

/**
 * 방 하나를 운영하는 서버. 접속을 받고, 참가자와 게임을 관리하며, 결과를 모두에게 보낸다.
 * 수신 스레드(참가자마다 1개)와 게임 틱이 같은 상태를 다루므로, 참가자 목록과 게임은 users 잠금 안에서만 읽고 쓴다.
 */
public final class JavaChatServer implements AutoCloseable {
    private static final int TICK_MILLIS = 33;

    private final ServerSocket serverSocket;
    private final Consumer<String> log;
    private final ScheduledExecutorService gameClock = Executors.newSingleThreadScheduledExecutor();
    private final List<UserService> users = new ArrayList<>();
    private int nextPlayerId = 1;
    /** 진행 중인 게임. 대기실에 있으면 null. */
    private GameSession game;
    private long lastTick;

    public JavaChatServer(int port, Consumer<String> log) throws IOException {
        this.log = log;
        serverSocket = new ServerSocket(port);
        gameClock.scheduleWithFixedDelay(this::tick, 0, TICK_MILLIS, TimeUnit.MILLISECONDS);
        gameClock.scheduleWithFixedDelay(this::ping, Protocol.PING_INTERVAL_MILLIS,
            Protocol.PING_INTERVAL_MILLIS, TimeUnit.MILLISECONDS);
        new Thread(this::acceptClients, "smf-room-accept").start();
        log.accept("서버 시작: " + serverSocket.getLocalPort());
    }

    /** 친구에게 알려 줄 이 컴퓨터의 IPv4 주소. 여러 개면 쉼표로 잇는다. */
    public static String localAddresses() {
        StringJoiner addresses = new StringJoiner(", ");
        try {
            for (NetworkInterface network : NetworkInterface.networkInterfaces().toList()) {
                if (!network.isUp() || network.isLoopback()) continue;
                network.inetAddresses().filter(Inet4Address.class::isInstance)
                    .forEach(address -> addresses.add(address.getHostAddress()));
            }
        } catch (SocketException ex) {
            // 주소 확인이 실패해도 같은 컴퓨터에서는 접속할 수 있다.
        }
        return addresses.length() == 0 ? "127.0.0.1" : addresses.toString();
    }

    // ---- 접속과 퇴장 ----

    // 접속 수락과 메시지 처리를 다른 스레드로 나눠 여러 참가자의 접속을 계속 받는다.
    private void acceptClients() {
        while (!serverSocket.isClosed()) {
            try {
                Socket client = serverSocket.accept();
                synchronized (users) {
                    if (serverSocket.isClosed()) {
                        client.close();
                        return;
                    }
                    UserService user = new UserService(this, client);
                    users.add(user);
                    user.start();
                }
            } catch (IOException ex) {
                if (!serverSocket.isClosed()) log.accept("접속 수락 실패: " + ex.getMessage());
            }
        }
    }

    /** 접속 후 첫 메시지로 참가를 처리한다. 승인하면 null, 거절하면 사유를 돌려준다. */
    JoinError join(UserService user, String request) {
        Message message = Message.parse(request);
        if (!message.command().equals(Protocol.JOIN)) return JoinError.INVALID_REQUEST;
        if (message.valueCount() < 2 || !message.text(0).equals(StageFingerprint.compute())) {
            return JoinError.STAGE_MISMATCH;
        }
        String name = message.rest(1).strip();
        if (!Protocol.isValidName(name)) return JoinError.INVALID_NAME;

        synchronized (users) {
            if (game != null) return JoinError.GAME_IN_PROGRESS;
            List<UserService> players = players();
            if (players.size() >= Protocol.MAX_PLAYERS) return JoinError.ROOM_FULL;
            if (players.stream().anyMatch(player -> player.userName().equals(name))) return JoinError.DUPLICATE_NAME;
            user.admit(nextPlayerId++, name);
            // 승인 메시지가 대기실 정보나 게임 메시지보다 먼저 도착해야 한다.
            user.send(List.of(Message.format(Protocol.JOIN_OK, user.playerId()), name + "님 환영합니다.\n"));
            broadcastRoom();
        }
        log.accept(name + " 입장");
        return null;
    }

    /** 연결이 끝난 참가자를 정리한다. 게임 중이었다면 담당 키가 비므로 모두 대기실로 돌아간다. */
    void leave(UserService user, boolean timedOut) {
        synchronized (users) {
            users.remove(user);
            if (!user.joined()) return;
            if (!serverSocket.isClosed()) {
                String notice = "참가자 " + user.userName() + "님의 연결이 끊겼습니다.";
                if (game != null) endGame(timedOut ? notice : "참가자가 나가 게임을 종료했습니다.");
                else if (timedOut) broadcast(List.of(notice));
                broadcastRoom();
            }
        }
        log.accept(user.userName() + (timedOut ? " 응답 시간 초과" : " 퇴장"));
    }

    // ---- 메시지 처리 ----

    // 입력이 없는 대기실이나 클리어 화면에서도 양쪽이 연결을 확인한다.
    private void ping() {
        synchronized (users) {
            if (!serverSocket.isClosed()) broadcast(List.of(Protocol.PING));
        }
    }

    /** 참가자가 보낸 메시지를 처리한다. 규약에 맞지 않는 명령은 무시한다. */
    void receive(UserService user, String text) {
        synchronized (users) {
            if (serverSocket.isClosed() || user.isClosed()) return;
            if (Protocol.isCommand(text)) receiveCommand(user, Message.parse(text));
            else receiveChat(text);
        }
    }

    private void receiveCommand(UserService user, Message message) {
        switch (message.command()) {
            case Protocol.START -> {
                if (message.valueCount() == 0) startGame(user);
            }
            case Protocol.KEY -> {
                // 방향 유지 조작이라 키를 뗀 신호(UP)는 쓰지 않는다.
                if (game == null || message.valueCount() != 2 || !message.text(1).equals(Protocol.KEY_DOWN)) return;
                Direction key = Direction.fromKey(message.text(0));
                if (key != null) broadcast(game.pressKey(user.playerId(), key));
            }
            case Protocol.NEXT -> {
                if (message.valueCount() == 0 && game != null && game.advance()) announceStage();
            }
            default -> { }
        }
    }

    private void receiveChat(String text) {
        if (text.isBlank() || text.length() > Protocol.MAX_MESSAGE_LENGTH) return;
        log.accept(text);
        broadcast(List.of(text + "\n"));
    }

    // ---- 게임 진행 ----

    private void startGame(UserService requester) {
        List<UserService> players = players();
        if (players.get(0) != requester) reject(requester, RoomError.HOST_ONLY);
        else if (game != null) reject(requester, RoomError.GAME_IN_PROGRESS);
        else if (players.size() < Protocol.MIN_PLAYERS) reject(requester, RoomError.NOT_ENOUGH_PLAYERS);
        else {
            game = new GameSession(Stages.STAGE_1, players.stream()
                .map(user -> new GameSession.Player(user.playerId(), user.userName())).toList());
            announceStage();
        }
    }

    private void announceStage() {
        lastTick = System.nanoTime();
        broadcast(game.startMessages());
    }

    private void endGame(String reason) {
        game = null;
        broadcast(List.of(Protocol.LOBBY, reason + "\n"));
    }

    private void tick() {
        synchronized (users) {
            if (game == null || serverSocket.isClosed()) return;
            long now = System.nanoTime();
            double seconds = Math.min(GameWorld.MAX_STEP_SECONDS, (now - lastTick) / 1e9);
            lastTick = now;
            try {
                broadcast(game.step(seconds));
            } catch (RuntimeException ex) {
                // 예외가 밖으로 나가면 예약된 틱이 조용히 멈춰 모두의 화면이 굳는다. 대신 게임만 끝낸다.
                log.accept("게임 진행 오류: " + ex);
                endGame("게임을 진행할 수 없어 대기실로 돌아왔습니다.");
            }
        }
    }

    // ---- 전송 (users 잠금 안에서 부른다) ----

    /** 참가를 마친 사람을 입장 순서대로 준다. 첫 번째가 방장이다. */
    private List<UserService> players() {
        return users.stream().filter(UserService::joined)
            .sorted(Comparator.comparingInt(UserService::playerId)).toList();
    }

    private void broadcast(List<String> messages) {
        if (messages.isEmpty()) return;
        for (UserService player : players()) player.send(messages);
    }

    private void broadcastRoom() {
        List<UserService> players = players();
        if (players.isEmpty()) return;
        List<String> messages = new ArrayList<>();
        messages.add(Message.format(Protocol.ROOM, players.get(0).playerId(), players.size()));
        messages.add(Protocol.MEMBERS_BEGIN);
        for (int i = 0; i < players.size(); i++) {
            UserService player = players.get(i);
            messages.add(Message.format(Protocol.MEMBER, i + 1, player.playerId(), player.userName()));
        }
        messages.add(Protocol.MEMBERS_END);
        broadcast(messages);
    }

    private static void reject(UserService user, RoomError error) {
        user.send(List.of(Message.format(Protocol.ERROR, error.name())));
    }

    // ---- 종료 ----

    /** 서버 소켓을 닫아 accept()를 끝내고, 참가자 소켓을 닫아 각 수신 스레드도 끝낸다. */
    @Override
    public void close() {
        gameClock.shutdownNow();
        try {
            serverSocket.close();
        } catch (IOException ex) {
            log.accept("서버 소켓 닫기 실패: " + ex.getMessage());
        }
        synchronized (users) {
            users.forEach(UserService::close);
        }
    }

    /** 서버만 따로 실행한다. 게임에서 방을 만들 때는 main.Room이 서버를 직접 연다. */
    public static void main(String[] args) {
        ServerWindow.open();
    }
}

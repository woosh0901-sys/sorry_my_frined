package client;

import game.Direction;
import game.StageFingerprint;
import java.awt.EventQueue;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import protocol.JoinError;
import protocol.Message;
import protocol.Protocol;

/**
 * 서버와의 연결. 화면은 소켓을 직접 다루지 않고 이 클래스로 보내고 받는다.
 * 수신과 전송은 각각 전용 스레드에서 처리해 네트워크가 느려도 화면이 멈추지 않는다.
 */
public final class RoomConnection implements AutoCloseable {
    /** 서버에서 온 소식을 받는 쪽. 모든 메서드는 Swing 스레드에서 불린다. */
    public interface Listener {
        void commandReceived(Message message);
        void chatReceived(String text);
        /** 내가 나간 것이 아니라 연결이 끊겼을 때 한 번만 불린다. */
        void connectionLost(boolean timedOut);
    }

    private static final int TIMEOUT_MILLIS = 4000;

    private final String userName;
    private final Socket socket = new Socket();
    private final ExecutorService sender = Executors.newSingleThreadExecutor();
    private final AtomicBoolean closed = new AtomicBoolean();
    private DataInputStream input;
    private DataOutputStream output;
    private int playerId;
    private volatile Listener listener;

    public RoomConnection(String userName) {
        this.userName = userName;
    }

    /** 서버에 접속해 참가 승인까지 받는다. 응답을 기다리므로 Swing 스레드 밖에서 부른다. */
    public void connect(String address, int port) throws IOException {
        socket.connect(new InetSocketAddress(address, port), TIMEOUT_MILLIS);
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(TIMEOUT_MILLIS);
        input = new DataInputStream(socket.getInputStream());
        output = new DataOutputStream(socket.getOutputStream());
        write(Message.format(Protocol.JOIN, StageFingerprint.compute(), userName));
        playerId = readJoinReply(Message.parse(input.readUTF()));
        socket.setSoTimeout(Protocol.READ_TIMEOUT_MILLIS);
    }

    private static int readJoinReply(Message reply) throws IOException {
        try {
            if (reply.command().equals(Protocol.JOIN_ERROR)) throw new IOException(JoinError.describe(reply.text(0)));
            if (reply.command().equals(Protocol.JOIN_OK)) return reply.integer(0);
        } catch (IllegalArgumentException ex) {
            throw new IOException("서버의 참가 응답을 읽을 수 없어요.", ex);
        }
        throw new IOException("서버에서 올바른 참가 승인 메시지를 받지 못했어요.");
    }

    /** 수신을 시작한다. 받을 화면이 준비된 뒤에 부른다. */
    public void listen(Listener listener) {
        this.listener = listener;
        new Thread(this::receiveMessages, "smf-client-reader").start();
    }

    private void receiveMessages() {
        try {
            while (!closed.get()) {
                String text = input.readUTF();
                // 화면을 그리는 중에도 서버의 연결 확인에는 바로 응답한다.
                if (Protocol.PING.equals(text)) {
                    send(Protocol.PONG);
                    continue;
                }
                // 수신은 이 스레드에서 기다리고, 화면 갱신은 Swing 스레드에 맡긴다.
                if (Protocol.isCommand(text)) {
                    Message message = Message.parse(text.strip());
                    EventQueue.invokeLater(() -> listener.commandReceived(message));
                } else {
                    EventQueue.invokeLater(() -> listener.chatReceived(text.strip()));
                }
            }
        } catch (IOException ex) {
            connectionLost(ex);
        }
    }

    public void sendChat(String text) {
        send("[" + userName + "] " + text);
    }

    public void requestStart() {
        send(Protocol.START);
    }

    public void requestNextStage() {
        send(Protocol.NEXT);
    }

    public void sendKey(Direction direction, boolean pressed) {
        send(Message.format(Protocol.KEY, direction.key(), pressed ? Protocol.KEY_DOWN : Protocol.KEY_UP));
    }

    // 전송 스레드가 하나라서 채팅과 키 입력이 부른 순서대로 한 메시지씩 나간다.
    private void send(String message) {
        try {
            sender.execute(() -> {
                try {
                    write(message);
                } catch (IOException ex) {
                    connectionLost(ex);
                }
            });
        } catch (RejectedExecutionException ex) {
            // 방이 닫힌 뒤에 들어온 입력은 보내지 않는다.
        }
    }

    private void write(String message) throws IOException {
        output.writeUTF(message);
        output.flush();
    }

    private void connectionLost(IOException cause) {
        if (closeOnce()) EventQueue.invokeLater(() -> listener.connectionLost(cause instanceof SocketTimeoutException));
    }

    @Override
    public void close() {
        closeOnce();
    }

    // 사용자가 나가는 것과 연결 끊김이 겹쳐도 먼저 닫은 쪽만 true를 받는다.
    private boolean closeOnce() {
        if (!closed.compareAndSet(false, true)) return false;
        sender.shutdownNow();
        try {
            socket.close();
        } catch (IOException ex) {
            // 이미 끊긴 연결을 닫다가 난 오류라 더 할 일이 없다.
        }
        return true;
    }

    public String userName() { return userName; }
    public int playerId() { return playerId; }
}

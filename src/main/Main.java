package main;

import client.JavaChatClientView;
import client.OnlineGame;
import client.RoomConnection;
import game.Stage;
import game.Stages;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.EOFException;
import java.net.BindException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.concurrent.ExecutionException;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import protocol.Message;
import protocol.Protocol;

/** 게임 창. 메뉴 → 입력 → 대기실 → 게임 순서로 화면을 바꾸고, 참가 중인 방의 연결을 관리한다. */
@SuppressWarnings("serial")
public final class Main extends JFrame implements MainMenuPanel.Actions {
    private final MainMenuPanel menu = new MainMenuPanel(this);
    private boolean connecting;
    // 방에 참가하지 않았으면 셋 다 null이고, 대기실에 있으면 game만 null이다.
    private Room room;
    private JavaChatClientView lobby;
    private OnlineGame game;

    public static void main(String[] args) {
        EventQueue.invokeLater(() -> new Main().setVisible(true));
    }

    private Main() {
        super("친구야 미안해");
        setContentPane(menu);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) { closeRoom(); }
        });
        pack();
        setMinimumSize(new Dimension(800, 480));
        setLocationRelativeTo(null);
    }

    private void showPanel(JPanel panel) {
        setContentPane(panel);
        revalidate();
        repaint();
    }

    // ---- 방 접속 ----

    @Override public void createRoom() { showRoomForm(true); }
    @Override public void joinRoom() { showRoomForm(false); }

    private void showRoomForm(boolean host) {
        if (connecting) return;
        showPanel(new RoomFormPanel(host, new RoomFormPanel.Actions() {
            @Override public void submit(RoomRequest request, RoomFormPanel form) { connect(request, form); }
            @Override public void cancel() { showPanel(menu); }
        }));
    }

    private void connect(RoomRequest request, RoomFormPanel form) {
        connecting = true;
        form.setBusy(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<Room, Void>() {
            @Override protected Room doInBackground() throws Exception {
                return Room.open(request);
            }

            @Override protected void done() {
                connecting = false;
                setCursor(Cursor.getDefaultCursor());
                try {
                    enterRoom(get());
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    // 입력 화면에 실패 이유를 띄우고 다시 입력할 수 있게 한다.
                    form.setBusy(false);
                    form.showError("연결할 수 없어요: " + describeFailure(ex.getCause()));
                }
            }
        }.execute();
    }

    // 운영체제가 준 영어 메시지 대신, 무엇을 확인하면 되는지 알려 준다.
    private static String describeFailure(Throwable cause) {
        if (cause instanceof BindException) return "이미 사용 중인 포트예요.";
        if (cause instanceof UnknownHostException) return "방 주소를 찾을 수 없어요.";
        if (cause instanceof ConnectException || cause instanceof NoRouteToHostException) {
            return "방 주소와 포트를 확인하세요.";
        }
        if (cause instanceof SocketTimeoutException) return "응답이 없어요. 주소를 확인하세요.";
        // 위의 BindException과 ConnectException도 SocketException이므로 이 검사는 뒤에 둔다.
        if (cause instanceof EOFException || cause instanceof SocketException) return "서버가 연결을 끊었어요.";
        return cause.getMessage() != null ? cause.getMessage() : "알 수 없는 오류가 발생했어요.";
    }

    private void enterRoom(Room joined) {
        // 접속하는 동안 창을 닫았으면 방에 들어가지 않고 정리한다.
        if (!isDisplayable()) {
            joined.close();
            return;
        }
        room = joined;
        lobby = new JavaChatClientView(joined.connection(), joined.info(), this::leaveRoom);
        showPanel(lobby);
        joined.connection().listen(new RoomListener(joined));
        lobby.focusChatInput();
    }

    // ---- 서버 메시지 ----

    /** 방에서 온 소식을 화면에 전한다. 나간 뒤 뒤늦게 도착한 소식은 버린다. */
    private final class RoomListener implements RoomConnection.Listener {
        private final Room source;

        RoomListener(Room source) {
            this.source = source;
        }

        @Override public void commandReceived(Message message) {
            if (room != source) return;
            try {
                handleCommand(message);
            } catch (IllegalArgumentException ex) {
                // 잘못된 메시지 하나 때문에 게임이 멈추지 않도록 기록만 남기고 넘어간다.
                System.err.println("메시지를 무시합니다: " + ex.getMessage());
            }
        }

        @Override public void chatReceived(String text) {
            if (room == source) lobby.showChat(text);
        }

        @Override public void connectionLost(boolean timedOut) {
            if (room != source) return;
            returnToMenu();
            if (isDisplayable()) showError(timedOut ? "서버 응답이 없어요. 네트워크를 확인하고 다시 참여해 주세요."
                : "방과의 연결이 종료되었어요.");
        }
    }

    // 화면을 바꾸는 명령만 여기서 처리하고, 나머지는 지금 화면에 맡긴다.
    private void handleCommand(Message message) {
        switch (message.command()) {
            case Protocol.START -> startGame(message.integer(0));
            case Protocol.LOBBY -> returnToLobby();
            case Protocol.ROOM, Protocol.MEMBERS_BEGIN, Protocol.MEMBER, Protocol.MEMBERS_END, Protocol.ERROR ->
                lobby.handle(message);
            default -> {
                if (game != null) game.handle(message);
            }
        }
    }

    // 다음 스테이지로 넘어갈 때는 이미 떠 있는 게임 화면을 그대로 쓴다.
    private void startGame(int stageNumber) {
        Stage stage = Stages.of(stageNumber);
        if (stage == null) throw new IllegalArgumentException("없는 스테이지 번호입니다: " + stageNumber);
        if (game == null) {
            game = new OnlineGame(room.connection(), this::leaveRoom);
            showPanel(game.panel());
        }
        game.start(stage);
    }

    private void returnToLobby() {
        game = null;
        showPanel(lobby);
    }

    // ---- 방 나가기 ----

    private void leaveRoom() {
        if (room != null && room.hosted()
            && !confirm("방을 닫으면 참가자의 연결도 종료됩니다. 나갈까요?", "방 나가기")) return;
        returnToMenu();
    }

    private void returnToMenu() {
        closeRoom();
        showPanel(menu);
    }

    private void closeRoom() {
        if (room != null) room.close();
        room = null;
        lobby = null;
        game = null;
    }

    // ---- 메뉴와 대화상자 ----

    @Override public void howToPlay() {
        JOptionPane.showMessageDialog(this,
            "한 명이 방을 만들고 친구에게 방 주소와 포트를 알려 주세요.\n"
            + "친구는 참여하기에서 주소와 포트를 입력하면 같은 대기실에 들어와요.\n\n"
            + "게임이 시작되면 각자 맡은 키(W·A·S·D)로 상상부기 하나를 함께 움직여요.\n"
            + "키를 한 번 누르면 다른 방향 키를 누를 때까지 그 방향으로 계속 가요.\n"
            + "날아오는 레미콘과 철근을 피해 한성대까지 가면 성공!",
            "게임 방법", JOptionPane.INFORMATION_MESSAGE);
    }

    @Override public void settings() {
        String[] choices = {"1280 × 720", "960 × 540"};
        String selected = (String) JOptionPane.showInputDialog(this, "화면 크기를 선택하세요.",
            "설정", JOptionPane.PLAIN_MESSAGE, null, choices, choices[0]);
        if (selected == null) return;
        int width = selected.equals(choices[0]) ? 1280 : 960;
        Insets insets = getInsets();
        setSize(width + insets.left + insets.right, width * 9 / 16 + insets.top + insets.bottom);
        setLocationRelativeTo(null);
    }

    @Override public void exit() {
        if (confirm("게임을 종료할까요?", "게임 종료")) dispose();
    }

    private boolean confirm(String question, String title) {
        return JOptionPane.showConfirmDialog(this, question, title, JOptionPane.YES_NO_OPTION)
            == JOptionPane.YES_OPTION;
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "접속 오류", JOptionPane.ERROR_MESSAGE);
    }
}

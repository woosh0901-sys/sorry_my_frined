package server;

import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import protocol.JoinError;
import protocol.Message;
import protocol.Protocol;

/**
 * 참가자 한 명과의 연결. 이 스레드는 수신만 하고, 전송은 별도 스레드가 대기열에서 꺼내 처리한다.
 * 받은 메시지의 판단은 모두 JavaChatServer에 맡긴다.
 */
final class UserService extends Thread {
    /** 접속만 하고 참가 요청을 보내지 않는 연결을 끊는 시간. */
    private static final int JOIN_TIMEOUT_MILLIS = 4000;
    private static final int MAX_PENDING_SENDS = 64;

    private final JavaChatServer server;
    private final Socket socket;
    private final BlockingQueue<List<String>> outgoing = new ArrayBlockingQueue<>(MAX_PENDING_SENDS);
    private final Thread writer = new Thread(this::writeMessages, "smf-room-writer");
    private DataOutputStream output;
    // 아래 값은 서버의 users 잠금 안에서만 바꾼다.
    private String userName;
    private int playerId;
    private boolean joined;

    UserService(JavaChatServer server, Socket socket) {
        super("smf-room-reader");
        this.server = server;
        this.socket = socket;
    }

    @Override
    public void run() {
        boolean timedOut = false;
        try (socket) {
            socket.setSoTimeout(JOIN_TIMEOUT_MILLIS);
            socket.setTcpNoDelay(true);
            DataInputStream input = new DataInputStream(socket.getInputStream());
            output = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));

            JoinError rejection = server.join(this, input.readUTF());
            if (rejection != null) {
                output.writeUTF(Message.format(Protocol.JOIN_ERROR, rejection.name()));
                output.flush();
                return;
            }
            socket.setSoTimeout(Protocol.READ_TIMEOUT_MILLIS);
            writer.start();
            while (!isClosed()) {
                String text = input.readUTF().trim();
                // 응답을 읽는 것만으로 수신 대기가 갱신된다. 게임 입력으로는 넘기지 않는다.
                if (!Protocol.PONG.equals(text)) server.receive(this, text);
            }
        } catch (SocketTimeoutException ex) {
            timedOut = true;
        } catch (IOException ex) {
            // 참가자가 나가거나 연결이 끊기면 여기로 온다. 목록 정리는 아래에서 한다.
        } finally {
            close();
            server.leave(this, timedOut);
        }
    }

    /** 참가를 승인하고 참가자 정보를 정한다. */
    void admit(int id, String name) {
        playerId = id;
        userName = name;
        joined = true;
    }

    /** 메시지를 전송 대기열에 넣는다. 느린 연결 때문에 서버 틱이나 다른 참가자가 멈추지 않도록, 대기열이 차면 끊는다. */
    void send(List<String> messages) {
        if (!isClosed() && !outgoing.offer(messages)) close();
    }

    private void writeMessages() {
        try {
            while (!isClosed()) {
                for (String message : outgoing.take()) output.writeUTF(message);
                output.flush();
            }
        } catch (InterruptedException ex) {
            // close()가 대기 중인 전송 스레드를 깨운 것이므로 그대로 끝낸다.
            Thread.currentThread().interrupt();
        } catch (IOException ex) {
            close();
        }
    }

    /** 소켓을 닫아 수신 스레드의 readUTF()를 깨우고, 전송 스레드도 끝낸다. */
    void close() {
        try {
            socket.close();
        } catch (IOException ex) {
            // 이미 끊긴 연결을 닫다가 난 오류라 더 할 일이 없다.
        }
        writer.interrupt();
    }

    boolean isClosed() { return socket.isClosed(); }
    boolean joined() { return joined; }
    String userName() { return userName; }
    int playerId() { return playerId; }
}

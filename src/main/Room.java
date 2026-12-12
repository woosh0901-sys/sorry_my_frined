package main;

import client.RoomConnection;
import java.io.IOException;
import server.JavaChatServer;

/**
 * 참가 중인 방. 서버와의 연결을 갖고, 내가 만든 방이면 이 컴퓨터에서 연 서버도 함께 가진다.
 * 둘을 한 번에 닫아 소켓과 스레드가 남지 않게 한다.
 */
record Room(RoomConnection connection, JavaChatServer server, String info) implements AutoCloseable {
    private static final String LOCALHOST = "127.0.0.1";

    /** 방을 열거나 찾아가 참가 승인까지 받는다. 네트워크를 기다리므로 Swing 스레드 밖에서 부른다. */
    static Room open(RoomRequest request) throws IOException {
        JavaChatServer server = request.host() ? new JavaChatServer(request.port(), System.out::println) : null;
        RoomConnection connection = new RoomConnection(request.userName());
        String address = server != null ? JavaChatServer.localAddresses() : request.address();
        Room room = new Room(connection, server, "방 주소 " + address + "  ·  포트 " + request.port());
        try {
            connection.connect(server != null ? LOCALHOST : request.address(), request.port());
            return room;
        } catch (IOException | RuntimeException ex) {
            room.close();
            throw ex;
        }
    }

    /** 내가 만든 방인지 여부. 나가면 다른 참가자의 연결도 끊긴다. */
    boolean hosted() {
        return server != null;
    }

    @Override
    public void close() {
        connection.close();
        if (server != null) server.close();
    }
}

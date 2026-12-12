package protocol;

/**
 * 서버와 클라이언트가 함께 지키는 통신 규약.
 * 명령은 "/명령 값1 값2 …" 형식의 한 문자열이고, 슬래시로 시작하지 않는 문자열은 채팅이나 알림이다.
 */
public final class Protocol {
    // ---- 클라이언트 → 서버 ----

    /** 접속 후 첫 메시지. {@code /JOIN 스테이지해시 닉네임} */
    public static final String JOIN = "/JOIN";
    /** 키 입력. {@code /KEY W DOWN}, {@code /KEY W UP} */
    public static final String KEY = "/KEY";
    /** 클리어 후 다음 스테이지 요청. */
    public static final String NEXT = "/NEXT";
    /** 서버의 연결 확인에 대한 응답. */
    public static final String PONG = "/PONG";

    // ---- 양방향 ----

    /** 방장의 시작 요청은 {@code /START}, 서버의 시작 신호는 {@code /START 스테이지번호} */
    public static final String START = "/START";

    // ---- 서버 → 클라이언트: 참가와 대기실 ----

    /** {@code /JOIN_OK 참가자ID} */
    public static final String JOIN_OK = "/JOIN_OK";
    /** {@code /JOIN_ERROR 사유}. 사유는 {@link JoinError}의 이름이다. */
    public static final String JOIN_ERROR = "/JOIN_ERROR";
    /** {@code /ROOM 방장ID 인원} */
    public static final String ROOM = "/ROOM";
    /** 참가자 목록의 시작. 이어서 {@link #MEMBER}가 인원만큼 온다. */
    public static final String MEMBERS_BEGIN = "/MEMBERS_BEGIN";
    /** {@code /MEMBER 좌석 참가자ID 닉네임}. 닉네임에는 공백이 들어갈 수 있다. */
    public static final String MEMBER = "/MEMBER";
    /** 참가자 목록의 끝. */
    public static final String MEMBERS_END = "/MEMBERS_END";
    /** 게임을 끝내고 대기실로 돌아가라는 신호. */
    public static final String LOBBY = "/LOBBY";
    /** {@code /ERROR 사유}. 사유는 {@link RoomError}의 이름이다. */
    public static final String ERROR = "/ERROR";
    /** 대기실과 게임에서 주기적으로 보내는 연결 확인. */
    public static final String PING = "/PING";

    // ---- 서버 → 클라이언트: 게임 진행 ----

    /** 담당 키 배정. {@code /SLOT 키 좌석 참가자ID 닉네임} */
    public static final String SLOT = "/SLOT";
    /** 캐릭터 발밑 좌표. {@code /POS x y} */
    public static final String POSITION = "/POS";
    /** 장애물 중심 좌표. {@code /OBS 순번 x y} */
    public static final String OBSTACLE = "/OBS";
    /** 현재 이동 방향 표시. {@code /HELD 키 1(켜기)|0(끄기)} */
    public static final String HELD = "/HELD";
    /** 코인 획득. {@code /COIN 순번} */
    public static final String COIN = "/COIN";
    /** 장애물 충돌. {@code /HIT 누적횟수} */
    public static final String HIT = "/HIT";
    /** 스테이지 클리어. {@code /CLEAR 걸린시간ms 넘어진횟수} */
    public static final String CLEAR = "/CLEAR";
    /** 마지막 /CLEAR 직후 한 번. {@code /RESULT 총시간ms 총넘어짐 획득코인 전체코인} */
    public static final String RESULT = "/RESULT";

    // ---- 명령에 쓰는 값 ----

    public static final String KEY_DOWN = "DOWN";
    public static final String KEY_UP = "UP";
    public static final String ON = "1";
    public static final String OFF = "0";

    // ---- 양쪽이 같이 검사하는 제한 ----

    public static final int DEFAULT_PORT = 30000;
    public static final int PING_INTERVAL_MILLIS = 3_000;
    public static final int READ_TIMEOUT_MILLIS = 15_000;
    public static final int MIN_PLAYERS = 2;
    public static final int MAX_PLAYERS = 4;
    public static final int MAX_CHAT_LENGTH = 500;
    /** 채팅 앞에 붙는 "[닉네임] "까지 넉넉히 포함한 한 메시지의 최대 길이. */
    public static final int MAX_MESSAGE_LENGTH = 1024;
    private static final int MAX_NAME_LENGTH = 20;
    private static final int MAX_PORT = 65535;

    private Protocol() { }

    public static boolean isCommand(String message) {
        return message.startsWith("/");
    }

    public static boolean isValidName(String name) {
        return !name.isBlank() && name.length() <= MAX_NAME_LENGTH
            && name.chars().noneMatch(Character::isISOControl);
    }

    /** 입력한 포트를 숫자로 바꾼다. 잘못된 값이면 화면에 그대로 보여 줄 수 있는 안내를 예외에 담는다. */
    public static int parsePort(String text) {
        try {
            int port = Integer.parseInt(text.strip());
            if (port >= 1 && port <= MAX_PORT) return port;
        } catch (NumberFormatException ex) {
            // 숫자가 아닌 입력도 범위를 벗어난 값과 같은 안내로 처리한다.
        }
        throw new IllegalArgumentException("포트는 1~" + MAX_PORT + " 사이 숫자로 입력하세요.");
    }
}

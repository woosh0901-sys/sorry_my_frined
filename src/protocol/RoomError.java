package protocol;

/** 대기실에서 게임 시작을 거절하는 사유. 서버는 이름(code)을 보내고, 클라이언트는 안내 문구를 보여 준다. */
public enum RoomError {
    HOST_ONLY("방장만 게임을 시작할 수 있어요."),
    NOT_ENOUGH_PLAYERS("두 명 이상 모이면 시작할 수 있어요."),
    GAME_IN_PROGRESS("이미 게임을 진행 중이에요.");

    private final String description;

    RoomError(String description) {
        this.description = description;
    }

    /** 받은 code의 안내 문구. 모르는 code면 일반적인 실패 문구를 돌려준다. */
    public static String describe(String code) {
        for (RoomError error : values()) {
            if (error.name().equals(code)) return error.description;
        }
        return "게임 요청을 처리할 수 없어요.";
    }
}

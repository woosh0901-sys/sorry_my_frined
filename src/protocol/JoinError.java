package protocol;

/** 참가를 거절하는 사유. 서버는 이름(code)을 보내고, 클라이언트는 같은 이름의 안내 문구를 보여 준다. */
public enum JoinError {
    INVALID_REQUEST("서버가 참가 요청을 거절했어요."),
    INVALID_NAME("닉네임은 제어 문자 없이 1~20자로 입력하세요."),
    DUPLICATE_NAME("이미 사용 중인 닉네임이에요."),
    ROOM_FULL("방에 참가할 수 있는 인원이 모두 찼어요."),
    GAME_IN_PROGRESS("이미 게임을 진행 중인 방이에요."),
    STAGE_MISMATCH("서버와 스테이지 정보가 달라요. 두 컴퓨터에서 같은 최신 버전을 받아 다시 실행하세요.");

    private final String description;

    JoinError(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }

    /** 받은 code의 안내 문구. 모르는 code면 일반적인 거절 문구를 돌려준다. */
    public static String describe(String code) {
        for (JoinError error : values()) {
            if (error.name().equals(code)) return error.description;
        }
        return INVALID_REQUEST.description;
    }
}

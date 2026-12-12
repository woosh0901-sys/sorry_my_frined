package game;

/** 이동 방향과 담당 키. 선언 순서(W·A·S·D)가 담당 키 배정과 화면 표시 순서다. */
public enum Direction {
    UP('W', "위로", 0, -1),
    LEFT('A', "왼쪽", -1, 0),
    DOWN('S', "아래로", 0, 1),
    RIGHT('D', "오른쪽", 1, 0);

    private final char key;
    private final String label;
    private final int dx, dy;

    Direction(char key, String label, int dx, int dy) {
        this.key = key;
        this.label = label;
        this.dx = dx;
        this.dy = dy;
    }

    public char key() { return key; }
    public String label() { return label; }
    public int dx() { return dx; }
    public int dy() { return dy; }

    /** 오른쪽을 0으로 하는 화면 기준 각도(라디안). */
    public double angle() {
        return Math.atan2(dy, dx);
    }

    /** 메시지에 적힌 키("W" 등)에 맞는 방향. 없으면 null. */
    public static Direction fromKey(String key) {
        for (Direction direction : values()) {
            if (key.length() == 1 && key.charAt(0) == direction.key) return direction;
        }
        return null;
    }

    /** 좌표 변화량에 가장 가까운 방향. */
    static Direction ofMovement(double dx, double dy) {
        if (Math.abs(dx) > Math.abs(dy)) return dx > 0 ? RIGHT : LEFT;
        return dy > 0 ? DOWN : UP;
    }
}

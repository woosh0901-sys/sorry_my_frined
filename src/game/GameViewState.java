package game;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 게임 화면에 보여 줄 값. 서버나 LocalGame이 알려 준 결과를 담기만 하고, 판정도 그리기도 하지 않는다.
 * 시각은 System.nanoTime() 기준이며 밖에서 넘겨받는다. Swing 스레드에서만 읽고 쓴다.
 */
final class GameViewState {
    private static final long NEVER = Long.MIN_VALUE / 2;
    private static final double WALKING_SECONDS = 0.15;
    /** 한 번에 이보다 멀리(px) 움직였으면 걸은 것이 아니라 출발점으로 되돌아간 것이다. */
    private static final double TELEPORT_DISTANCE = 60;

    /** 장애물 하나의 화면 위치. 서버는 좌표만 보내므로 방향은 좌표 변화로 알아낸다. */
    static final class ObstacleView {
        private final Stage.Obstacle obstacle;
        private double x, y, headingX, headingY;

        private ObstacleView(Stage.Obstacle obstacle) {
            this.obstacle = obstacle;
            x = obstacle.x1();
            y = obstacle.y1();
            headingX = obstacle.x2() - x;
            headingY = obstacle.y2() - y;
        }

        private void moveTo(double nextX, double nextY) {
            double dx = nextX - x, dy = nextY - y;
            if (Math.hypot(dx, dy) > ObstacleMotion.MIN_MOVEMENT) {
                headingX = dx;
                headingY = dy;
            }
            x = nextX;
            y = nextY;
        }

        Stage.Kind kind() { return obstacle.kind(); }
        double x() { return x; }
        double y() { return y; }
        double angle() { return Math.atan2(headingY, headingX); }
        boolean facesLeft() { return headingX < 0; }

        /** 발사를 기다리는 중이면 경고선을 그을 구간, 아니면 null. */
        Stage.Crossing pendingCrossing() {
            Stage.Crossing crossing = obstacle.crossing();
            return crossing != null && crossing.waitingAt(x, y) ? crossing : null;
        }
    }

    private Stage stage;
    private long startedAt;
    private double playerX, playerY;
    private Direction facing = Direction.UP;
    private long movedAt = NEVER;
    private long hitAt = NEVER;
    private int deaths;
    private List<ObstacleView> obstacles = List.of();
    private boolean[] coins = {};
    private List<GamePanel.Slot> slots = List.of();
    // 내가 누르고 있는 키와, 서버가 고른 이동 방향은 따로 관리한다. 키를 떼도 이동은 계속되기 때문이다.
    private final Set<Direction> pressed = EnumSet.noneOf(Direction.class);
    private Direction heading;
    private boolean cleared;
    private long clearMillis;
    private boolean nextStageAvailable;
    private GameResult result;

    void start(Stage next, long now) {
        stage = next;
        startedAt = now;
        playerX = next.start().x();
        playerY = next.start().y();
        facing = Direction.UP;
        movedAt = NEVER;
        hitAt = NEVER;
        deaths = 0;
        obstacles = next.obstacles().stream().map(ObstacleView::new).toList();
        coins = new boolean[next.coins().size()];
        pressed.clear();
        heading = null;
        cleared = false;
        result = null;
    }

    void setSlots(List<GamePanel.Slot> next) {
        slots = List.copyOf(next);
    }

    void movePlayer(double x, double y, long now) {
        double dx = x - playerX, dy = y - playerY;
        double distance = Math.hypot(dx, dy);
        if (distance > ObstacleMotion.MIN_MOVEMENT && distance < TELEPORT_DISTANCE) {
            movedAt = now;
            facing = Direction.ofMovement(dx, dy);
        }
        playerX = x;
        playerY = y;
    }

    void moveObstacle(int index, double x, double y) {
        if (index >= 0 && index < obstacles.size()) obstacles.get(index).moveTo(x, y);
    }

    void collectCoin(int index) {
        if (index >= 0 && index < coins.length) coins[index] = true;
    }

    void hit(int totalDeaths, long now) {
        deaths = totalDeaths;
        hitAt = now;
    }

    void clear(long elapsedMillis, int totalDeaths, boolean hasNextStage) {
        cleared = true;
        clearMillis = elapsedMillis;
        deaths = totalDeaths;
        nextStageAvailable = hasNextStage;
    }

    void showResult(GameResult total) {
        if (cleared && !nextStageAvailable) result = total;
    }

    void setHeading(Direction direction, boolean on) {
        if (on) heading = direction;
        else if (heading == direction) heading = null;
    }

    /** 키 상태가 실제로 바뀌었으면 true. */
    boolean setPressed(Direction direction, boolean down) {
        return down ? pressed.add(direction) : pressed.remove(direction);
    }

    /** 지금 누르고 있는 키. 반복하는 동안 상태를 바꿀 수 있게 복사본을 준다. */
    List<Direction> pressedKeys() {
        return new ArrayList<>(pressed);
    }

    Stage stage() { return stage; }
    double playerX() { return playerX; }
    double playerY() { return playerY; }
    Direction facing() { return facing; }
    int deaths() { return deaths; }
    List<ObstacleView> obstacles() { return obstacles; }
    List<GamePanel.Slot> slots() { return slots; }
    boolean cleared() { return cleared; }
    GameResult result() { return result; }
    boolean nextStageAvailable() { return nextStageAvailable; }

    /** 서버가 고른 이동 방향. 멈춰 있으면 null. */
    Direction heading() { return heading; }

    boolean walking(long now) {
        return seconds(movedAt, now) < WALKING_SECONDS;
    }

    double secondsSinceStart(long now) {
        return seconds(startedAt, now);
    }

    double secondsSinceHit(long now) {
        return seconds(hitAt, now);
    }

    /** 진행 중에는 이 컴퓨터에서 잰 시간을, 도착 후에는 서버가 확정한 기록을 준다. */
    long elapsedMillis(long now) {
        return cleared ? clearMillis : (now - startedAt) / 1_000_000;
    }

    int coinCount() {
        return coins.length;
    }

    boolean coinCollected(int index) {
        return coins[index];
    }

    int collectedCoins() {
        int count = 0;
        for (boolean collected : coins) if (collected) count++;
        return count;
    }

    /** 키캡을 눌린 모양으로 그릴지 여부. 내 키는 누르는 즉시, 친구 키는 이동 방향이 되었을 때 켜진다. */
    boolean isActive(GamePanel.Slot slot) {
        return heading == slot.direction() || slot.mine() && pressed.contains(slot.direction());
    }

    private static double seconds(long from, long to) {
        return (to - from) / 1e9;
    }
}

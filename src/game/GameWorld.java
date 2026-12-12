package game;

import java.util.List;

/**
 * 한 판의 규칙(이동, 벽, 장애물, 코인, 도착)을 계산한다.
 * Swing을 쓰지 않으므로 서버에서도 그대로 만들어 같은 판정에 쓸 수 있다.
 */
public final class GameWorld {
    public static final double INVINCIBLE_SECONDS = 1.2;
    /** 한 번에 진행할 최대 시간(초). 잠깐 멈췄다 이어질 때 벽이나 장애물을 건너뛰지 않게 한다. */
    public static final double MAX_STEP_SECONDS = 0.05;

    private static final double SPEED = 170;
    // 벽은 발밑 상자로, 장애물은 몸통 상자로 판정한다.
    private static final double FOOT_HALF_WIDTH = 13, FOOT_HEIGHT = 14;
    private static final double BODY_HALF_WIDTH = 16, BODY_HEIGHT = 50;
    // 코인은 발밑이 아니라 몸통 높이와의 거리로 판정한다.
    private static final double COIN_RADIUS = 30, COIN_REACH_HEIGHT = 20;

    private final Stage stage;
    private double x, y;
    private final List<ObstacleMotion> obstacles;
    private final boolean[] coins;
    private int deaths;
    private double elapsed, invincible;
    private boolean cleared;

    public GameWorld(Stage stage) {
        this.stage = stage;
        x = stage.start().x();
        y = stage.start().y();
        obstacles = stage.obstacles().stream().map(ObstacleMotion::new).toList();
        coins = new boolean[stage.coins().size()];
    }

    /** dt초만큼 진행한다. direction은 지금 이동하는 방향이고, 멈춰 있으면 null이다. */
    public void step(double dt, Direction direction) {
        if (cleared) return;
        elapsed += dt;
        invincible = Math.max(0, invincible - dt);
        for (ObstacleMotion obstacle : obstacles) obstacle.step(dt);

        if (direction != null) move(direction, SPEED * dt);
        collectCoins();
        if (invincible == 0 && hitsObstacle()) returnToStart();
        cleared = stage.finish().contains(x, y);
    }

    private void move(Direction direction, double distance) {
        double nextX = x + direction.dx() * distance, nextY = y + direction.dy() * distance;
        if (!walkable(nextX, nextY)) return;
        x = nextX;
        y = nextY;
    }

    private void collectCoins() {
        for (int i = 0; i < coins.length; i++) {
            Stage.Point coin = stage.coins().get(i);
            if (Math.hypot(coin.x() - x, coin.y() - (y - COIN_REACH_HEIGHT)) < COIN_RADIUS) coins[i] = true;
        }
    }

    private void returnToStart() {
        deaths++;
        invincible = INVINCIBLE_SECONDS;
        x = stage.start().x();
        y = stage.start().y();
    }

    // 발밑 상자의 모서리와 가운데가 모두 길 위에 있어야 지나갈 수 있다.
    private boolean walkable(double px, double py) {
        for (double cx : new double[] {px - FOOT_HALF_WIDTH, px, px + FOOT_HALF_WIDTH}) {
            for (double cy : new double[] {py - FOOT_HEIGHT, py}) {
                if (stage.paths().stream().noneMatch(area -> area.contains(cx, cy))) return false;
            }
        }
        return true;
    }

    private boolean hitsObstacle() {
        for (int i = 0; i < obstacles.size(); i++) {
            if (overlapsObstacle(obstacles.get(i), stage.obstacles().get(i).kind())) return true;
        }
        return false;
    }

    private boolean overlapsObstacle(ObstacleMotion motion, Stage.Kind kind) {
        double halfBodyHeight = BODY_HEIGHT / 2;
        double dx = x - motion.x(), dy = y - halfBodyHeight - motion.y();
        double halfLength = kind.length() / 2, halfThickness = kind.thickness() / 2;
        double cos = kind.rotates() ? motion.headingX() : 1;
        double sin = kind.rotates() ? motion.headingY() : 0;
        double across = Math.abs(cos), vertical = Math.abs(sin);
        // 분리축 판정: 화면의 가로·세로축과 장애물의 길이·두께축 모두에서 겹쳐야 부딪힌 것이다.
        return Math.abs(dx) < BODY_HALF_WIDTH + halfLength * across + halfThickness * vertical
            && Math.abs(dy) < halfBodyHeight + halfLength * vertical + halfThickness * across
            && Math.abs(dx * cos + dy * sin) < halfLength + BODY_HALF_WIDTH * across + halfBodyHeight * vertical
            && Math.abs(dy * cos - dx * sin) < halfThickness + BODY_HALF_WIDTH * vertical + halfBodyHeight * across;
    }

    public Stage stage() { return stage; }
    public double x() { return x; }
    public double y() { return y; }
    public int deaths() { return deaths; }
    public boolean cleared() { return cleared; }
    public long elapsedMillis() { return Math.round(elapsed * 1000); }
    public boolean coinCollected(int i) { return coins[i]; }
    public double obstacleX(int i) { return obstacles.get(i).x(); }
    public double obstacleY(int i) { return obstacles.get(i).y(); }
}

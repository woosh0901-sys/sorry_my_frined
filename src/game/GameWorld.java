package game;

import java.util.List;
import java.util.Set;

/**
 * 한 판의 규칙(이동, 벽, 장애물, 코인, 도착)을 계산한다.
 * Swing을 쓰지 않으므로 서버에서도 그대로 만들어 같은 판정에 쓸 수 있다.
 */
public final class GameWorld {
    public static final double SPEED = 170;
    public static final double INVINCIBLE_SECONDS = 1.2;
    // 벽은 발밑 상자로, 장애물은 몸통 상자로 판정한다.
    private static final double FOOT_HALF_WIDTH = 13, FOOT_HEIGHT = 14;
    private static final double BODY_HALF_WIDTH = 16, BODY_HEIGHT = 50;
    private static final double COIN_RADIUS = 30;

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

    /** dt초만큼 진행한다. held에는 지금 눌려 있는 키(W/A/S/D)가 모두 들어 있다. */
    public void step(double dt, Set<Character> held) {
        if (cleared) return;
        elapsed += dt;
        invincible = Math.max(0, invincible - dt);
        for (ObstacleMotion obstacle : obstacles) obstacle.step(dt);

        double dx = (held.contains('D') ? 1 : 0) - (held.contains('A') ? 1 : 0);
        double dy = (held.contains('S') ? 1 : 0) - (held.contains('W') ? 1 : 0);
        double length = Math.hypot(dx, dy);
        if (length > 0) {
            double distance = SPEED * dt / length;
            // 축을 나눠 움직이면 벽에 비스듬히 닿아도 벽을 따라 미끄러진다.
            if (walkable(x + dx * distance, y)) x += dx * distance;
            if (walkable(x, y + dy * distance)) y += dy * distance;
        }

        for (int i = 0; i < coins.length; i++) {
            Stage.Point coin = stage.coins().get(i);
            if (!coins[i] && Math.hypot(coin.x() - x, coin.y() - (y - 20)) < COIN_RADIUS) coins[i] = true;
        }
        if (invincible == 0 && hitsObstacle()) {
            deaths++;
            invincible = INVINCIBLE_SECONDS;
            x = stage.start().x();
            y = stage.start().y();
        }
        if (stage.finish().contains(x, y)) cleared = true;
    }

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
        double halfLength = kind.length / 2, halfThickness = kind.thickness / 2;
        // 레미콘은 수평을 유지하고, 철근과 통나무는 이동 방향으로 회전한다.
        double cos = kind == Stage.Kind.REMICON ? 1 : motion.headingX();
        double sin = kind == Stage.Kind.REMICON ? 0 : motion.headingY();
        double across = Math.abs(cos), vertical = Math.abs(sin);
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

    public int coinsCollected() {
        int count = 0;
        for (boolean coin : coins) if (coin) count++;
        return count;
    }

    public double obstacleX(int i) {
        return obstacles.get(i).x();
    }

    public double obstacleY(int i) {
        return obstacles.get(i).y();
    }
}

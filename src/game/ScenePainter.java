package game;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.Locale;
import ui.ImageAssets;
import ui.ScaledPanel;
import ui.Theme;

/** 게임 속 장면(배경, 코인, 캐릭터, 장애물, 충돌 효과)을 그린다. 좌표는 1280×720 기준이다. */
final class ScenePainter {
    static final String IMAGE_FOLDER = "game/";

    private static final double PLAYER_HEIGHT = 84;
    /** 걷는 동작 한 컷의 길이와 무적 상태에서 깜빡이는 간격. */
    private static final long STEP_NANOS = 140_000_000L, BLINK_NANOS = 100_000_000L;
    /** 걷는 네 컷(왼발 → 정지 → 오른발 → 정지)의 기울기(도)와 들린 높이(px). */
    private static final double[] STEP_ANGLES = {-4, 0, 4, 0};
    private static final double[] STEP_LIFTS = {2, 0, 2, 0};
    private static final int STANDING_FRAME = 1;

    private final GameViewState state;

    ScenePainter(GameViewState state) {
        this.state = state;
    }

    void paint(Graphics2D g, long now) {
        g.drawImage(image(state.stage().background()), 0, 0, ScaledPanel.WIDTH, ScaledPanel.HEIGHT, null);
        paintCrossingWarnings(g);
        paintCoins(g, now);
        paintPlayer(g, now);
        paintHeading(g, now);
        for (GameViewState.ObstacleView obstacle : state.obstacles()) paintObstacle(g, obstacle);
        paintHitEffect(g, now);
    }

    static BufferedImage image(String name) {
        return ImageAssets.load(IMAGE_FOLDER + name);
    }

    private void paintCrossingWarnings(Graphics2D g) {
        for (GameViewState.ObstacleView obstacle : state.obstacles()) {
            Stage.Crossing crossing = obstacle.pendingCrossing();
            if (crossing == null) continue;
            var line = new Line2D.Double(crossing.launch().x(), crossing.launch().y(),
                crossing.exit().x(), crossing.exit().y());
            g.setColor(new Color(239, 112, 47, 88));
            g.setStroke(new BasicStroke(33));
            g.draw(line);
            g.setColor(new Color(108, 50, 30, 168));
            g.setStroke(dashed(6));
            g.draw(line);
            g.setColor(new Color(255, 233, 169));
            g.setStroke(dashed(3));
            g.draw(line);
        }
    }

    private static BasicStroke dashed(float width) {
        return new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1, new float[] {16, 12}, 0);
    }

    private void paintCoins(Graphics2D g, long now) {
        BufferedImage coin = image("coin");
        double bob = Math.sin(now / 250e6) * 3;
        for (int i = 0; i < state.coinCount(); i++) {
            if (state.coinCollected(i)) continue;
            Stage.Point p = state.stage().coins().get(i);
            g.drawImage(coin, (int) Math.round(p.x() - 18), (int) Math.round(p.y() - 18 + bob), 36, 44, null);
        }
    }

    private void paintPlayer(Graphics2D g, long now) {
        // 맞은 직후 무적 시간에는 깜빡여서 다시 맞지 않는다는 걸 보여 준다.
        boolean invincible = state.secondsSinceHit(now) < GameWorld.INVINCIBLE_SECONDS;
        if (invincible && (now / BLINK_NANOS) % 2 == 0) return;
        double x = state.playerX(), y = state.playerY();
        g.setColor(Theme.withAlpha(Theme.OUTLINE, 52));
        g.fill(new Ellipse2D.Double(x - 24, y - 6, 48, 11));

        BufferedImage sprite = image("bugi-" + state.facing().name().toLowerCase(Locale.ROOT));
        double scale = PLAYER_HEIGHT / sprite.getHeight();
        int frame = state.walking(now) ? Math.floorMod(now / STEP_NANOS, STEP_ANGLES.length) : STANDING_FRAME;
        // 발 기준으로 기울여 좌우로 뒤뚱거리게 한다.
        AffineTransform t = new AffineTransform();
        t.translate(x, y - STEP_LIFTS[frame]);
        t.rotate(Math.toRadians(STEP_ANGLES[frame]));
        t.translate(-sprite.getWidth() * scale / 2, -PLAYER_HEIGHT);
        t.scale(scale, scale);
        g.drawImage(sprite, t, null);
    }

    // 움직이는 동안 머리 위에 진행 방향을 담당자 색 화살표로 띄운다. 멈추면 숨긴다.
    private void paintHeading(Graphics2D g, long now) {
        Direction heading = state.heading();
        if (heading == null || !state.walking(now) || state.cleared()) return;
        double x = state.playerX(), y = state.playerY() - 104;
        g.setColor(Theme.OUTLINE);
        g.fill(new Ellipse2D.Double(x - 15, y - 12, 30, 30));
        var bubble = new Ellipse2D.Double(x - 15, y - 15, 30, 30);
        g.setColor(Theme.CREAM);
        g.fill(bubble);
        g.setColor(Theme.OUTLINE);
        g.setStroke(new BasicStroke(2.5f));
        g.draw(bubble);
        KeyShapes.arrow(g, x, y, 18, heading, KeyShapes.colorOf(heading, state.slots()));
    }

    private void paintObstacle(Graphics2D g, GameViewState.ObstacleView obstacle) {
        Stage.Kind kind = obstacle.kind();
        if (kind.sprite() == null) {
            paintLog(g, obstacle);
            return;
        }
        BufferedImage sprite = image(kind.sprite());
        // PNG는 Figma에서 2배로 내보냈으므로 절반이 화면 크기다.
        double scale = kind.scale() / 2;
        AffineTransform t = new AffineTransform();
        t.translate(obstacle.x(), obstacle.y());
        // 회전하지 않는 레미콘은 뒤집히지 않게 좌우 반전만 한다.
        if (kind.rotates()) t.rotate(obstacle.angle());
        else if (obstacle.facesLeft()) t.scale(-1, 1);
        t.translate(-sprite.getWidth() * scale / 2 - kind.centerOffset(), -sprite.getHeight() * scale / 2);
        t.scale(scale, scale);
        g.drawImage(sprite, t, null);
    }

    private static void paintLog(Graphics2D g, GameViewState.ObstacleView obstacle) {
        Graphics2D log = (Graphics2D) g.create();
        log.translate(obstacle.x(), obstacle.y());
        log.rotate(obstacle.angle());
        log.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        // 뒤쪽 속도선
        log.setColor(new Color(255, 240, 207, 190));
        log.drawLine(-86, -11, -61, -11);
        log.drawLine(-78, 2, -61, 2);
        log.drawLine(-91, 13, -64, 13);
        // 몸통과 나뭇결, 잎
        var trunk = new RoundRectangle2D.Double(-55, -18, 110, 36, 22, 24);
        log.setColor(new Color(0xA8673F));
        log.fill(trunk);
        log.setColor(new Color(0x4B362D));
        log.draw(trunk);
        log.drawLine(-41, -5, -12, -5);
        log.drawLine(-26, 8, 18, 8);
        log.drawLine(1, -17, 12, -28);
        log.setColor(new Color(0x5C8953));
        log.fillOval(8, -30, 19, 9);
        // 앞쪽 단면
        var end = new Ellipse2D.Double(33, -17, 22, 34);
        log.setColor(new Color(0xF1C286));
        log.fill(end);
        log.setColor(new Color(0x694632));
        log.draw(end);
        log.drawOval(39, -10, 10, 20);
        log.dispose();
    }

    private void paintHitEffect(Graphics2D g, long now) {
        double t = state.secondsSinceHit(now);
        if (t < 0.35) {
            g.setColor(Theme.withAlpha(Theme.CORAL, (int) (90 * (1 - t / 0.35))));
            g.fillRect(0, 0, ScaledPanel.WIDTH, ScaledPanel.HEIGHT);
        }
        if (t < 0.9) {
            Composite old = g.getComposite();
            g.setComposite(AlphaComposite.SrcOver.derive((float) Math.min(1, (0.9 - t) / 0.3)));
            paintOutlinedText(g, "넘어짐!", 26, Theme.CORAL, state.playerX(), state.playerY() - 96 - t * 30);
            g.setComposite(old);
        }
    }

    // 배경 위에서도 읽히게 글자를 여덟 방향으로 밀어 그려 외곽선을 만든다.
    private static void paintOutlinedText(Graphics2D g, String value, float size, Color color, double x, double y) {
        for (int dx = -2; dx <= 2; dx += 2) {
            for (int dy = -2; dy <= 2; dy += 2) {
                if (dx != 0 || dy != 0) Theme.centered(g, value, size, Theme.OUTLINE, x + dx, y + dy);
            }
        }
        Theme.centered(g, value, size, color, x, y);
    }
}

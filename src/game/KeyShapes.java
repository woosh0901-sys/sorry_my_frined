package game;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import ui.Theme;

/** 장면과 HUD가 함께 쓰는 키캡·방향 화살표 모양. */
final class KeyShapes {
    private static final Color PRESSED_CAP = new Color(0xEADCC0);

    private KeyShapes() { }

    /** 이 방향을 맡은 참가자의 색. 맡은 사람을 아직 모르면 외곽선 색을 쓴다. */
    static Color colorOf(Direction direction, List<GamePanel.Slot> slots) {
        for (GamePanel.Slot slot : slots) {
            if (slot.direction() == direction) return Theme.seatColor(slot.seat());
        }
        return Theme.OUTLINE;
    }

    /** (x, y)를 왼쪽 위로 하는 키캡. 오른쪽 위 점은 담당자 색이다. */
    static void keycap(Graphics2D g, double x, double y, double size, GamePanel.Slot slot, boolean pressed) {
        double radius = size * 0.48, drop = size * 0.08;
        double top = pressed ? y + drop : y;
        if (!pressed) {
            g.setColor(Theme.OUTLINE);
            g.fill(new RoundRectangle2D.Double(x, y + drop, size, size, radius, radius));
        }
        Shape cap = new RoundRectangle2D.Double(x, top, size, size, radius, radius);
        g.setColor(pressed ? PRESSED_CAP : Theme.CREAM);
        g.fill(cap);
        g.setColor(Theme.OUTLINE);
        g.setStroke(new BasicStroke((float) (size * 0.06)));
        g.draw(cap);
        Theme.centered(g, String.valueOf(slot.direction().key()), (float) (size * 0.52), Theme.OUTLINE,
            x + size / 2, top + size / 2 + 1);
        Shape dot = new Ellipse2D.Double(x + size * 0.66, top + size * 0.12, size * 0.2, size * 0.2);
        g.setColor(Theme.seatColor(slot.seat()));
        g.fill(dot);
        g.setColor(Theme.OUTLINE);
        g.setStroke(new BasicStroke(1.2f));
        g.draw(dot);
    }

    /** (centerX, centerY)를 가운데로 direction을 가리키는 화살표. */
    static void arrow(Graphics2D g, double centerX, double centerY, double size, Direction direction, Color fill) {
        double h = size / 2;
        Path2D right = new Path2D.Double();
        right.moveTo(h, 0);
        right.lineTo(0, -h);
        right.lineTo(0, -h * 0.42);
        right.lineTo(-h, -h * 0.42);
        right.lineTo(-h, h * 0.42);
        right.lineTo(0, h * 0.42);
        right.lineTo(0, h);
        right.closePath();
        AffineTransform placement = AffineTransform.getTranslateInstance(centerX, centerY);
        placement.rotate(direction.angle());
        Shape arrow = placement.createTransformedShape(right);
        g.setColor(fill);
        g.fill(arrow);
        g.setColor(Theme.OUTLINE);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(arrow);
    }
}

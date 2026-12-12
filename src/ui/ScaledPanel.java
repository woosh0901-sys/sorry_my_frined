package ui;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * 1280×720 기준 좌표로 그리고 배치하는 패널. 창 크기가 바뀌면 그림과 컴포넌트에 같은 배율을 적용해 가운데에 맞춘다.
 * 메뉴, 폼, 대기실, 게임 화면이 모두 이 클래스를 상속한다.
 */
@SuppressWarnings("serial")
public abstract class ScaledPanel extends JPanel {
    public static final int WIDTH = 1280, HEIGHT = 720;

    /** 배율에 따라 글자 크기나 여백을 다시 정하는 컴포넌트. */
    public interface Scalable {
        void setScale(double scale);
    }

    private final Map<Component, Rectangle2D> bounds = new LinkedHashMap<>();

    protected ScaledPanel() {
        super(null);
        setBackground(Theme.OUTLINE);
    }

    @Override public Dimension getPreferredSize() {
        return isPreferredSizeSet() ? super.getPreferredSize() : new Dimension(WIDTH, HEIGHT);
    }

    /** 기준 좌표로 컴포넌트를 놓는다. */
    protected <T extends JComponent> T place(T component, double x, double y, double w, double h) {
        bounds.put(component, new Rectangle2D.Double(x, y, w, h));
        add(component);
        revalidate();
        return component;
    }

    protected double scale() { return Math.min(getWidth() / (double) WIDTH, getHeight() / (double) HEIGHT); }
    private double offsetX(double s) { return (getWidth() - WIDTH * s) / 2; }
    private double offsetY(double s) { return (getHeight() - HEIGHT * s) / 2; }

    @Override public void doLayout() {
        double s = scale(), ox = offsetX(s), oy = offsetY(s);
        bounds.forEach((component, r) -> {
            component.setBounds((int) Math.round(ox + r.getX() * s), (int) Math.round(oy + r.getY() * s),
                (int) Math.round(r.getWidth() * s), (int) Math.round(r.getHeight() * s));
            if (component instanceof Scalable scalable) scalable.setScale(s);
        });
    }

    @Override protected final void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        // 창 비율이 16:9가 아니면 남는 여백을 배경색으로 채운다.
        g.setColor(getBackground());
        g.fillRect(0, 0, getWidth(), getHeight());
        double s = scale();
        g.translate(offsetX(s), offsetY(s));
        g.scale(s, s);
        g.clipRect(0, 0, WIDTH, HEIGHT);
        Theme.antialias(g);
        paintScene(g);
        g.dispose();
    }

    /** 1280×720 기준 좌표로 배경과 카드를 그린다. */
    protected abstract void paintScene(Graphics2D g);
}

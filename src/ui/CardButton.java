package ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;

/** 메뉴 버튼과 같은 모양(크림색 또는 파란색 카드, 진녹색 외곽선, 아래 그림자)의 글자 버튼. */
@SuppressWarnings("serial")
public final class CardButton extends FlatButton implements ScaledPanel.Scalable {
    private static final Color PRIMARY_HOVER = new Color(0x3BB2E0);
    private static final Color DISABLED_FILL = new Color(0xDDD5C4);
    private static final Color DISABLED_TEXT = new Color(0x8A8172);

    private final boolean primary;
    private final float fontSize;
    private double scale = 1;

    public CardButton(String label, boolean primary, float fontSize) {
        super(label);
        this.primary = primary;
        this.fontSize = fontSize;
        setFont(Theme.font(fontSize));
    }

    @Override public void setScale(double scale) {
        this.scale = scale;
        setFont(Theme.font((float) (fontSize * scale)));
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        Theme.antialias(g);
        double stroke = Math.max(1.5, 3 * scale), shadow = Math.round(getHeight() * 0.09);
        // 누르면 그림자 높이만큼 내려가고 그림자는 사라진다.
        double dy = isHeldDown() ? shadow : 0;
        double w = getWidth() - stroke, h = getHeight() - shadow - stroke, x = stroke / 2, y = stroke / 2 + dy;
        double radius = Math.min(h, 32 * scale);
        if (!isHeldDown()) {
            g.setColor(Theme.OUTLINE);
            g.fill(new RoundRectangle2D.Double(x, y + shadow, w, h, radius, radius));
        }
        var shape = new RoundRectangle2D.Double(x, y, w, h, radius, radius);
        g.setColor(fillColor());
        g.fill(shape);
        g.setColor(Theme.OUTLINE);
        g.setStroke(new BasicStroke((float) stroke));
        g.draw(shape);
        if (isFocusOwner()) {
            double inset = 5 * scale;
            g.setColor(FOCUS_RING);
            g.setStroke(new BasicStroke((float) (2 * scale)));
            g.draw(new RoundRectangle2D.Double(x + inset, y + inset, w - inset * 2, h - inset * 2,
                radius - inset, radius - inset));
        }
        Theme.centered(g, getText(), getFont().getSize2D(), textColor(), getWidth() / 2.0, y + h / 2);
        g.dispose();
    }

    private Color fillColor() {
        if (!isEnabled()) return DISABLED_FILL;
        if (getModel().isRollover() && !isHeldDown()) return primary ? PRIMARY_HOVER : Color.WHITE;
        return primary ? Theme.PRIMARY : Theme.CREAM;
    }

    private Color textColor() {
        if (!isEnabled()) return DISABLED_TEXT;
        return primary ? Color.WHITE : Theme.OUTLINE;
    }
}

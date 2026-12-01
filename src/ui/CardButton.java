package ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.geom.RoundRectangle2D;
import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.KeyStroke;

/** 메뉴 버튼과 같은 모양(크림색 또는 파란색 카드, 진녹색 외곽선, 아래 그림자)의 글자 버튼. */
@SuppressWarnings("serial") // 버튼 객체 자체를 직렬화해서 저장하지 않습니다.
public final class CardButton extends JButton implements ScaledPanel.Scalable {
    private final boolean primary;
    private final float fontSize;
    private double scale = 1;

    public CardButton(String label, boolean primary, float fontSize) {
        super(label);
        this.primary = primary;
        this.fontSize = fontSize;
        getAccessibleContext().setAccessibleName(label);
        setFont(Theme.font(fontSize));
        setBorderPainted(false);
        setContentAreaFilled(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke("ENTER"), "activate");
        getActionMap().put("activate", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { doClick(); }
        });
        getModel().addChangeListener(e -> repaint());
    }

    @Override public void setScale(double scale) {
        this.scale = scale;
        setFont(Theme.font((float) (fontSize * scale)));
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        Theme.antialias(g);
        double stroke = Math.max(1.5, 3 * scale), shadow = Math.round(getHeight() * 0.09);
        double w = getWidth() - stroke, h = getHeight() - shadow - stroke, x = stroke / 2, top = stroke / 2;
        boolean pressed = getModel().isArmed() && getModel().isPressed();
        double dy = pressed ? shadow : 0;
        double radius = Math.min(h, 32 * scale);
        boolean enabled = isEnabled();
        Color fill = !enabled ? new Color(0xDDD5C4) : primary ? Theme.PRIMARY : Theme.CREAM;
        if (enabled && getModel().isRollover() && !pressed) fill = primary ? new Color(0x3BB2E0) : Color.WHITE;
        if (!pressed) {
            g.setColor(Theme.OUTLINE);
            g.fill(new RoundRectangle2D.Double(x, top + shadow, w, h, radius, radius));
        }
        var shape = new RoundRectangle2D.Double(x, top + dy, w, h, radius, radius);
        g.setColor(fill);
        g.fill(shape);
        g.setColor(Theme.OUTLINE);
        g.setStroke(new BasicStroke((float) stroke));
        g.draw(shape);
        if (isFocusOwner()) {
            g.setColor(new Color(0xDC9853));
            g.setStroke(new BasicStroke((float) (2 * scale)));
            double inset = 5 * scale;
            g.draw(new RoundRectangle2D.Double(x + inset, top + dy + inset, w - inset * 2, h - inset * 2,
                radius - inset, radius - inset));
        }
        g.setFont(getFont());
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(!enabled ? new Color(0x8A8172) : primary ? Color.WHITE : Theme.OUTLINE);
        float size = getFont().getSize2D();
        g.drawString(Theme.styled(getText(), size).getIterator(), (float) ((getWidth() - Theme.width(g, getText(), size)) / 2.0),
            (float) (top + dy + (h + metrics.getAscent() - metrics.getDescent()) / 2.0));
        g.dispose();
    }
}

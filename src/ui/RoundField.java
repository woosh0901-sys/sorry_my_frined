package ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.RoundRectangle2D;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;

/** 흰 바탕에 둥근 외곽선을 두른 입력칸. 비어 있으면 안내 문구를 흐리게 보여 준다. */
@SuppressWarnings("serial")
public final class RoundField extends JTextField implements ScaledPanel.Scalable {
    private final String placeholder;
    private final float fontSize;
    private double scale = 1;

    public RoundField(String text, String placeholder, float fontSize) {
        super(text);
        this.placeholder = placeholder;
        this.fontSize = fontSize;
        setOpaque(false);
        setForeground(Theme.OUTLINE);
        setCaretColor(Theme.OUTLINE);
        setSelectionColor(new Color(0xBFE6F5));
        setScale(1);
        addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) { repaint(); }
            @Override public void focusLost(FocusEvent event) { repaint(); }
        });
    }

    @Override public void setScale(double scale) {
        this.scale = scale;
        setFont(Theme.font((float) (fontSize * scale)));
        int pad = (int) Math.round(16 * scale);
        setBorder(new EmptyBorder(0, pad, 0, pad));
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        Theme.antialias(g);
        double stroke = Math.max(1.5, 2.5 * scale), radius = 28 * scale;
        var shape = new RoundRectangle2D.Double(stroke / 2, stroke / 2, getWidth() - stroke, getHeight() - stroke,
            radius, radius);
        g.setColor(isEnabled() ? Color.WHITE : new Color(0xF1EBDD));
        g.fill(shape);
        if (getText().isEmpty() && placeholder != null) {
            g.setFont(getFont());
            FontMetrics metrics = g.getFontMetrics();
            g.setColor(Theme.PLACEHOLDER);
            g.drawString(placeholder, getInsets().left,
                (float) ((getHeight() + metrics.getAscent() - metrics.getDescent()) / 2.0));
        }
        g.dispose();
        super.paintComponent(graphics);
        Graphics2D outline = (Graphics2D) graphics.create();
        Theme.antialias(outline);
        outline.setColor(isFocusOwner() ? Theme.PRIMARY : Theme.OUTLINE);
        outline.setStroke(new BasicStroke((float) (isFocusOwner() ? stroke * 1.2 : stroke)));
        outline.draw(shape);
        outline.dispose();
    }
}

package main;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import ui.FlatButton;
import ui.Theme;

/** 메뉴의 그림 버튼. 글자까지 PNG에 들어 있고, 마우스나 포커스가 오면 밝게 표시한다. */
@SuppressWarnings("serial")
final class ImageButton extends FlatButton {
    private final BufferedImage artwork;

    ImageButton(BufferedImage artwork, String label) {
        super(label);
        this.artwork = artwork;
        setToolTipText(label);
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        Theme.antialias(g);
        int dy = isHeldDown() ? Math.max(1, getHeight() * 3 / 63) : 0;
        g.drawImage(artwork, 0, dy, getWidth(), getHeight() - dy, null);
        if (getModel().isRollover() || isFocusOwner()) {
            g.setColor(Theme.withAlpha(Color.WHITE, 40));
            g.fill(new RoundRectangle2D.Double(3, 3 + dy, getWidth() - 6, getHeight() - 9 - dy, 20, 20));
        }
        if (isFocusOwner()) {
            g.setColor(FOCUS_RING);
            g.setStroke(new BasicStroke(2f));
            g.drawRoundRect(5, 5, getWidth() - 11, getHeight() - 12, 16, 16);
        }
        g.dispose();
    }
}

package ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.RoundRectangle2D;
import java.io.IOException;
import java.io.InputStream;
import java.text.AttributedString;
import java.util.HashMap;
import java.util.Map;

/** 메뉴·폼·대기실·게임 HUD가 함께 쓰는 색과 글꼴, 카드 모양. */
public final class Theme {
    public static final Color OUTLINE = new Color(0x2F4A45);
    public static final Color CREAM = new Color(0xFFF7E8);
    public static final Color TEAL = new Color(0x3E7A6A);
    public static final Color PRIMARY = new Color(0x2AA3D3);
    public static final Color PLACEHOLDER = new Color(0xA9A08E);
    public static final Color ERROR = new Color(0xC8483C);
    public static final Color CORAL = new Color(0xF28B82);
    public static final Color YELLOW = new Color(0xF5C842);
    private static final Color[] SEATS = {CORAL, new Color(0x6EC1E4), YELLOW, new Color(0x8CC57A)};

    private static final Font JUA = loadFont();
    private static final Map<Float, Font> FONTS = new HashMap<>();

    private Theme() { }

    /** 입장 순서(1부터)에 따른 참가자 색. 대기실 카드와 게임 키캡이 같은 색을 쓴다. */
    public static Color seatColor(int seat) {
        return SEATS[Math.floorMod(seat - 1, SEATS.length)];
    }

    /** 같은 색에 투명도(0~255)만 바꾼다. */
    public static Color withAlpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }

    public static Font font(float size) {
        synchronized (FONTS) {
            return FONTS.computeIfAbsent(size, JUA::deriveFont);
        }
    }

    public static void antialias(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
    }

    /** 진녹색 외곽선과 아래로 깔린 그림자가 있는 카드. HUD 패널과 같은 모양이다. */
    public static void card(Graphics2D g, double x, double y, double w, double h, double radius,
                            Color fill, double shadow, float stroke) {
        if (shadow > 0) {
            g.setColor(OUTLINE);
            g.fill(new RoundRectangle2D.Double(x, y + shadow, w, h, radius * 2, radius * 2));
        }
        Shape shape = new RoundRectangle2D.Double(x, y, w, h, radius * 2, radius * 2);
        g.setColor(fill);
        g.fill(shape);
        g.setColor(OUTLINE);
        g.setStroke(new BasicStroke(stroke));
        g.draw(shape);
    }

    /** 양 끝이 반원인 납작한 배경. */
    public static void pill(Graphics2D g, double x, double y, double w, double h, Color fill) {
        g.setColor(fill);
        g.fill(new RoundRectangle2D.Double(x, y, w, h, h, h));
    }

    /** centerY에 글자 높이 가운데를 맞춰 그리고, 그린 폭을 돌려준다. */
    public static double text(Graphics2D g, String value, float size, Color color, double x, double centerY) {
        FontMetrics metrics = g.getFontMetrics(font(size));
        g.setColor(color);
        if (!value.isEmpty()) g.drawString(styled(value, size).getIterator(), (float) x,
            (float) (centerY + (metrics.getAscent() - metrics.getDescent()) / 2.0));
        return width(g, value, size);
    }

    /** centerX를 가운데로 글자를 그린다. */
    public static void centered(Graphics2D g, String value, float size, Color color, double centerX, double centerY) {
        text(g, value, size, color, centerX - width(g, value, size) / 2, centerY);
    }

    public static double width(Graphics2D g, String value, float size) {
        if (value.isEmpty()) return 0;
        return new TextLayout(styled(value, size).getIterator(), g.getFontRenderContext()).getAdvance();
    }

    // Jua에 없는 글자(가운뎃점, 화살표, 말줄임표 등)는 기본 글꼴로 그려 네모로 깨지지 않게 한다.
    public static AttributedString styled(String value, float size) {
        AttributedString styled = new AttributedString(value);
        Font font = font(size);
        styled.addAttribute(TextAttribute.FONT, font);
        Font fallback = new Font(Font.SANS_SERIF, Font.BOLD, Math.round(size));
        for (int i = 0; i < value.length(); i++) {
            if (!font.canDisplay(value.charAt(i))) styled.addAttribute(TextAttribute.FONT, fallback, i, i + 1);
        }
        return styled;
    }

    private static Font loadFont() {
        try (InputStream stream = Theme.class.getResourceAsStream("/fonts/Jua-Regular.ttf")) {
            if (stream != null) return Font.createFont(Font.TRUETYPE_FONT, stream);
        } catch (IOException | FontFormatException ignored) {
            // 글꼴을 못 읽어도 기본 글꼴로 화면은 그릴 수 있다.
        }
        return new Font(Font.SANS_SERIF, Font.BOLD, 12);
    }
}

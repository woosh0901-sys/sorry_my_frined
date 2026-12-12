package client;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JPanel;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import ui.ScaledPanel;
import ui.Theme;

/** 채팅을 말풍선으로 그린다. 내 말은 오른쪽, 친구 말은 왼쪽, 알림은 가운데에 둔다. */
@SuppressWarnings("serial")
final class ChatBubblePanel extends JPanel implements Scrollable, ScaledPanel.Scalable {
    /** 한 번에 보낸 말. 보낸 사람이 없으면 알림이다. */
    private record Line(String sender, String text) {
        boolean isNotice() { return sender == null; }
    }

    /** 화면에 놓인 말풍선. y는 이름을 포함한 윗선, bubbleY는 말풍선의 윗선이다. */
    private record Bubble(Line line, List<String> rows, double x, double y, double bubbleY, double w, double h) { }

    private static final float BODY_SIZE = 17, NOTICE_SIZE = 14, NAME_SIZE = 13;
    private static final double DEFAULT_WIDTH = 700, MAX_BUBBLE_RATIO = 0.68;
    private static final double MARGIN_TOP = 16, MARGIN_SIDE = 20;
    private static final double PADDING_X = 16, PADDING_Y = 9, NOTICE_PADDING_X = 12, NOTICE_HEIGHT = 26;
    private static final int SCROLL_STEP = 16;
    private static final Color NOTICE_FILL = new Color(0xEEF3E6);
    private static final Color MY_FILL = new Color(0xFCE3DF), MY_NAME = new Color(0xC86B62);
    private static final Color FRIEND_FILL = new Color(0xE3F3FA), FRIEND_NAME = new Color(0x3E8BB0);

    private final String userName;
    private final List<Line> lines = new ArrayList<>();
    private double scale = 1;

    ChatBubblePanel(String userName) {
        this.userName = userName;
        setOpaque(false);
    }

    /** 서버가 보낸 한 줄을 추가한다. "[닉네임] 내용" 형식이면 채팅, 아니면 알림이다. */
    void add(String message) {
        if (message.isBlank()) return;
        int nameEnd = message.indexOf("] ");
        if (message.startsWith("[") && nameEnd > 1) {
            lines.add(new Line(message.substring(1, nameEnd), message.substring(nameEnd + 2)));
        } else {
            lines.add(new Line(null, message));
        }
        revalidate();
        repaint();
        // 새 높이가 반영된 다음에 맨 아래로 내린다.
        EventQueue.invokeLater(() -> scrollRectToVisible(new Rectangle(0, getHeight() - 1, 1, 1)));
    }

    @Override public void setScale(double scale) {
        this.scale = scale;
        revalidate();
        repaint();
    }

    // ---- 배치 ----

    private Font font(float size) {
        return Theme.font((float) (size * scale));
    }

    private List<Bubble> layoutBubbles() {
        double width = getWidth() > 0 ? getWidth() : DEFAULT_WIDTH * scale;
        double y = MARGIN_TOP * scale;
        List<Bubble> bubbles = new ArrayList<>();
        for (Line line : lines) {
            Bubble bubble = line.isNotice() ? layoutNotice(line, y, width) : layoutChat(line, y, width);
            bubbles.add(bubble);
            y = bottom(bubble);
        }
        return bubbles;
    }

    private Bubble layoutNotice(Line line, double y, double width) {
        double w = getFontMetrics(font(NOTICE_SIZE)).stringWidth(line.text()) + NOTICE_PADDING_X * 2 * scale;
        return new Bubble(line, List.of(line.text()), (width - w) / 2, y, y, w, NOTICE_HEIGHT * scale);
    }

    private Bubble layoutChat(Line line, double y, double width) {
        FontMetrics body = getFontMetrics(font(BODY_SIZE));
        double padding = PADDING_X * scale;
        List<String> rows = wrap(line.text(), body, width * MAX_BUBBLE_RATIO - padding * 2);
        double w = rows.stream().mapToDouble(body::stringWidth).max().orElse(0) + padding * 2;
        double h = rows.size() * body.getHeight() + PADDING_Y * 2 * scale;
        double x = isMine(line) ? width - MARGIN_SIDE * scale - w : MARGIN_SIDE * scale;
        double nameHeight = getFontMetrics(font(NAME_SIZE)).getHeight() + 4 * scale;
        return new Bubble(line, rows, x, y, y + nameHeight, w, h);
    }

    /** 다음 말풍선이 시작할 높이. */
    private double bottom(Bubble bubble) {
        double gap = bubble.line().isNotice() ? 10 : 14;
        return bubble.bubbleY() + bubble.h() + gap * scale;
    }

    // 한글은 띄어쓰기가 없어도 줄을 바꿔야 해서 글자 단위로 자른다. 이모지처럼 두 칸을 쓰는 글자는 쪼개지 않는다.
    private static List<String> wrap(String text, FontMetrics metrics, double maxWidth) {
        List<String> rows = new ArrayList<>();
        StringBuilder row = new StringBuilder();
        for (int codePoint : text.codePoints().toArray()) {
            String letter = Character.toString(codePoint);
            if (row.length() > 0 && metrics.stringWidth(row + letter) > maxWidth) {
                rows.add(row.toString());
                row.setLength(0);
            }
            row.append(letter);
        }
        if (row.length() > 0) rows.add(row.toString());
        return rows;
    }

    private boolean isMine(Line line) {
        return userName.equals(line.sender());
    }

    // ---- 그리기 ----

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        Theme.antialias(g);
        for (Bubble bubble : layoutBubbles()) {
            if (bubble.line().isNotice()) paintNotice(g, bubble);
            else paintChat(g, bubble);
        }
        g.dispose();
    }

    private void paintNotice(Graphics2D g, Bubble bubble) {
        Theme.pill(g, bubble.x(), bubble.bubbleY(), bubble.w(), bubble.h(), NOTICE_FILL);
        Theme.text(g, bubble.line().text(), (float) (NOTICE_SIZE * scale), Theme.TEAL,
            bubble.x() + NOTICE_PADDING_X * scale, bubble.bubbleY() + bubble.h() / 2);
    }

    private void paintChat(Graphics2D g, Bubble bubble) {
        boolean mine = isMine(bubble.line());
        String sender = bubble.line().sender();
        FontMetrics name = getFontMetrics(font(NAME_SIZE));
        double nameX = mine ? bubble.x() + bubble.w() - name.stringWidth(sender) : bubble.x();
        drawText(g, sender, NAME_SIZE, mine ? MY_NAME : FRIEND_NAME, nameX, bubble.y() + name.getAscent());

        g.setColor(mine ? MY_FILL : FRIEND_FILL);
        g.fill(new RoundRectangle2D.Double(bubble.x(), bubble.bubbleY(), bubble.w(), bubble.h(),
            32 * scale, 32 * scale));
        FontMetrics body = getFontMetrics(font(BODY_SIZE));
        double baseline = bubble.bubbleY() + PADDING_Y * scale + body.getAscent();
        for (String row : bubble.rows()) {
            drawText(g, row, BODY_SIZE, Theme.OUTLINE, bubble.x() + PADDING_X * scale, baseline);
            baseline += body.getHeight();
        }
    }

    private void drawText(Graphics2D g, String text, float size, Color color, double x, double baseline) {
        g.setColor(color);
        g.drawString(Theme.styled(text, (float) (size * scale)).getIterator(), (float) x, (float) baseline);
    }

    // ---- 스크롤 ----

    @Override public Dimension getPreferredSize() {
        List<Bubble> bubbles = layoutBubbles();
        double height = bubbles.isEmpty() ? MARGIN_TOP * scale : bottom(bubbles.get(bubbles.size() - 1));
        return new Dimension(getWidth(), (int) Math.ceil(height));
    }

    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
        return SCROLL_STEP;
    }
    @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
        return orientation == SwingConstants.VERTICAL ? visible.height : visible.width;
    }
    @Override public boolean getScrollableTracksViewportWidth() { return true; }
    @Override public boolean getScrollableTracksViewportHeight() { return false; }
}

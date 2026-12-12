package client;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JScrollPane;
import protocol.Message;
import protocol.Protocol;
import protocol.RoomError;
import ui.CardButton;
import ui.ImageAssets;
import ui.RoundField;
import ui.ScaledPanel;
import ui.Theme;

/**
 * 대기실 화면. 참가자 목록과 채팅을 보여 주고, 방장이 게임을 시작하게 한다.
 * 통신은 RoomConnection에 맡긴다. 화면 배치는 Figma "대기실 – 등굣길"을 따른다.
 */
@SuppressWarnings("serial")
public final class JavaChatClientView extends ScaledPanel {
    private record Member(int id, String name) { }

    private static final String EXIT_COMMAND = "/exit";
    private static final double SEAT_X = 840, SEAT_Y = 186, SEAT_STEP = 84, SEAT_WIDTH = 384, SEAT_HEIGHT = 74;
    private static final double MAX_NAME_WIDTH = 185;
    private static final float NAME_SIZE = 21;

    private final RoomConnection connection;
    private final String roomInfo;
    private final Runnable onLeave;
    private final BufferedImage background = ImageAssets.load("menu-bg");
    private final BufferedImage bugi = ImageAssets.load("game/bugi-down");
    private final ChatBubblePanel messages;
    private final RoundField chatInput = new RoundField("", "메시지를 입력하세요", 18);
    private final CardButton start = new CardButton("게임 시작", true, 24);

    private int hostId;
    private int memberCount = 1;
    private List<Member> members = List.of();
    /** /MEMBERS_END가 올 때까지 모으는 중인 목록. 화면에는 다 모인 뒤 한 번에 반영한다. */
    private final List<Member> incomingMembers = new ArrayList<>();

    public JavaChatClientView(RoomConnection connection, String roomInfo, Runnable onLeave) {
        this.connection = connection;
        this.roomInfo = roomInfo;
        this.onLeave = onLeave;
        messages = new ChatBubblePanel(connection.userName());

        CardButton leave = place(new CardButton("방 나가기", false, 18), 1124, 36, 124, 52);
        leave.addActionListener(event -> onLeave.run());
        place(createChatScroll(), 62, 188, 700, 406);
        place(chatInput, 56, 620, 590, 50);
        chatInput.addActionListener(event -> sendChat());
        CardButton send = place(new CardButton("보내기", true, 20), 658, 618, 110, 56);
        send.addActionListener(event -> sendChat());
        place(start, 816, 552, 432, 70);
        start.setVisible(false);
        start.addActionListener(event -> connection.requestStart());
    }

    private JScrollPane createChatScroll() {
        JScrollPane scroll = new JScrollPane(messages, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
            JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    public void focusChatInput() {
        chatInput.requestFocusInWindow();
    }

    // ---- 채팅 ----

    private void sendChat() {
        String text = chatInput.getText().strip();
        if (text.isEmpty()) return;
        if (text.equals(EXIT_COMMAND)) {
            onLeave.run();
            return;
        }
        if (text.length() > Protocol.MAX_CHAT_LENGTH) {
            showChat("채팅은 " + Protocol.MAX_CHAT_LENGTH + "자까지 입력할 수 있어요.");
            return;
        }
        chatInput.setText("");
        connection.sendChat(text);
        focusChatInput();
    }

    /** 친구의 채팅이나 서버 알림을 채팅창에 추가한다. */
    public void showChat(String text) {
        messages.add(text);
    }

    // ---- 서버 메시지 ----

    /** 대기실 메시지를 화면에 반영한다. 값이 잘못된 메시지면 IllegalArgumentException을 던진다. */
    public void handle(Message message) {
        switch (message.command()) {
            case Protocol.ROOM -> updateRoom(message.integer(0), message.integer(1));
            case Protocol.MEMBERS_BEGIN -> incomingMembers.clear();
            case Protocol.MEMBER -> incomingMembers.add(new Member(message.integer(1), message.rest(2)));
            case Protocol.MEMBERS_END -> {
                members = List.copyOf(incomingMembers);
                repaint();
            }
            case Protocol.ERROR -> showChat(RoomError.describe(message.text(0)));
            default -> { }
        }
    }

    private void updateRoom(int hostId, int count) {
        this.hostId = hostId;
        memberCount = count;
        start.setVisible(isHost());
        start.setEnabled(count >= Protocol.MIN_PLAYERS);
        repaint();
    }

    private boolean isHost() {
        return connection.playerId() == hostId;
    }

    // ---- 그리기 ----

    // 채팅 목록은 스크롤 안에 있어 배율을 직접 넘겨 준다.
    @Override public void doLayout() {
        super.doLayout();
        messages.setScale(scale());
    }

    @Override protected void paintScene(Graphics2D g) {
        g.drawImage(background, 0, 0, WIDTH, HEIGHT, null);
        g.setColor(Theme.withAlpha(Theme.CREAM, 72));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        paintHeader(g);
        paintChatCard(g);
        paintSeats(g);
        paintStartNote(g);
    }

    private static void card(Graphics2D g, double x, double y, double w, double h) {
        Theme.card(g, x, y, w, h, 24, Theme.CREAM, 5, 3);
    }

    private static void fillAndOutline(Graphics2D g, Shape shape, Color fill, Color outline, float stroke) {
        g.setColor(fill);
        g.fill(shape);
        g.setColor(outline);
        g.setStroke(new BasicStroke(stroke));
        g.draw(shape);
    }

    private void paintHeader(Graphics2D g) {
        card(g, 32, 24, 640, 84);
        Theme.text(g, "대기실", 34, Theme.OUTLINE, 60, 58);
        Theme.text(g, roomInfo, 16, Theme.TEAL, 62, 88);
        String count = memberCount + " / " + Protocol.MAX_PLAYERS + "명";
        double w = Theme.width(g, count, 18) + 32;
        fillAndOutline(g, new RoundRectangle2D.Double(648 - w, 46, w, 40, 40, 40), Color.WHITE, Theme.OUTLINE, 2.5f);
        Theme.text(g, count, 18, Theme.OUTLINE, 664 - w, 66);
    }

    private void paintChatCard(Graphics2D g) {
        card(g, 32, 128, 760, 564);
        Theme.text(g, "채팅", 20, Theme.OUTLINE, 56, 158);
        fillAndOutline(g, new RoundRectangle2D.Double(56, 182, 712, 418, 32, 32),
            Color.WHITE, new Color(0xE3D7BF), 2);
    }

    private void paintSeats(Graphics2D g) {
        card(g, 816, 128, 432, 404);
        double titleWidth = Theme.text(g, "참가자", 20, Theme.OUTLINE, 840, 158);
        Theme.text(g, "입장 순서에 따라 담당 키가 배정돼요", 14, Theme.TEAL, 850 + titleWidth, 159);
        for (int i = 0; i < Protocol.MAX_PLAYERS; i++) {
            double y = SEAT_Y + i * SEAT_STEP;
            if (i < members.size()) paintMember(g, members.get(i), Theme.seatColor(i + 1), y);
            else paintEmptySeat(g, y);
        }
    }

    private static Shape seatShape(double y) {
        return new RoundRectangle2D.Double(SEAT_X, y, SEAT_WIDTH, SEAT_HEIGHT, 36, 36);
    }

    private static void paintEmptySeat(Graphics2D g, double y) {
        g.setColor(new Color(0xC9BEA5));
        g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1, new float[] {8, 6}, 0));
        g.draw(seatShape(y));
        Theme.centered(g, "친구를 기다리는 중…", 17, Theme.PLACEHOLDER,
            SEAT_X + SEAT_WIDTH / 2, y + SEAT_HEIGHT / 2);
    }

    // 서버가 보낸 ID로 방장과 나를 구분해 이름 옆에 표시한다.
    private void paintMember(Graphics2D g, Member member, Color color, double y) {
        boolean me = member.id() == connection.playerId();
        g.setColor(Theme.withAlpha(color, me ? 56 : 31));
        g.fill(seatShape(y));
        paintAvatar(g, color, SEAT_X + 12, y + 10);

        double textX = SEAT_X + 80;
        String name = ellipsize(g, member.name(), NAME_SIZE, MAX_NAME_WIDTH);
        double tagX = textX + Theme.text(g, name, NAME_SIZE, Theme.OUTLINE, textX, y + 27) + 8;
        if (member.id() == hostId) tagX += paintTag(g, "방장", Theme.YELLOW, tagX, y + 16) + 6;
        if (me) paintTag(g, "나", color, tagX, y + 16);
        Theme.text(g, "참가자 ID " + member.id(), 14, Theme.TEAL, textX, y + 52);
    }

    private void paintAvatar(Graphics2D g, Color color, double x, double y) {
        var circle = new Ellipse2D.Double(x, y, 54, 54);
        g.setColor(Theme.withAlpha(color, 140));
        g.fill(circle);
        g.drawImage(bugi, (int) x + 11, (int) y + 2, 32, 50, null);
        g.setColor(Theme.OUTLINE);
        g.setStroke(new BasicStroke(2.5f));
        g.draw(circle);
    }

    /** 폭을 넘는 이름은 뒤를 자르고 말줄임표를 붙인다. */
    private static String ellipsize(Graphics2D g, String text, float size, double maxWidth) {
        if (Theme.width(g, text, size) <= maxWidth) return text;
        String cut = text;
        while (!cut.isEmpty() && Theme.width(g, cut + "…", size) > maxWidth) {
            cut = cut.substring(0, cut.offsetByCodePoints(cut.length(), -1));
        }
        return cut + "…";
    }

    /** 이름 옆의 작은 표시를 그리고 폭을 돌려준다. */
    private static double paintTag(Graphics2D g, String label, Color fill, double x, double y) {
        double w = Theme.width(g, label, 13) + 18;
        fillAndOutline(g, new RoundRectangle2D.Double(x, y, w, 22, 22, 22), fill, Theme.OUTLINE, 1.5f);
        Theme.text(g, label, 13, Theme.OUTLINE, x + 9, y + 11);
        return w;
    }

    // 방장에게는 시작 버튼 아래에, 다른 참가자에게는 버튼 자리에 안내를 보여 준다.
    private void paintStartNote(Graphics2D g) {
        String note;
        if (!isHost()) note = "방장이 게임을 시작할 때까지 기다려 주세요";
        else if (memberCount >= Protocol.MIN_PLAYERS) note = "모두 모였으면 시작해요!";
        else note = "두 명 이상 모이면 시작할 수 있어요";
        float size = isHost() ? 15 : 18;
        double centerX = 1032, centerY = isHost() ? 652 : 588;
        double w = Theme.width(g, note, size) + 32;
        Theme.pill(g, centerX - w / 2, centerY - 16, w, 32, Theme.withAlpha(Theme.CREAM, 225));
        Theme.centered(g, note, size, Theme.OUTLINE, centerX, centerY);
    }
}

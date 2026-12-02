package client;

import game.Stage;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import main.ImageAssets;
import ui.CardButton;
import ui.RoundField;
import ui.ScaledPanel;
import ui.Theme;

/** 대기실 화면과 서버 연결. 화면 배치는 Figma "대기실 – 등굣길"을 따른다. */
@SuppressWarnings("serial")
public final class JavaChatClientView extends ScaledPanel implements AutoCloseable {
    public record Member(int seat, int id, String name) { }

    private static final int MAX_PLAYERS = 4;
    private final String userName;
    private final Runnable onLeave;
    private final Socket socket = new Socket();
    private DataInputStream input;
    private DataOutputStream output;
    private int playerId;
    private volatile Consumer<String> gameHandler = message -> { };
    private volatile Runnable disconnectHandler = () -> { };
    private final ExecutorService gameSender = Executors.newSingleThreadExecutor();
    private final AtomicBoolean closed = new AtomicBoolean();

    private final BufferedImage background = ImageAssets.load("menu-bg");
    private final BufferedImage bugi = ImageAssets.load("game/bugi-down");
    private final ChatView messages = new ChatView();
    private final RoundField txtInput = new RoundField("", "메시지를 입력하세요", 18);
    private final CardButton send = new CardButton("보내기", true, 20);
    private final CardButton start = new CardButton("게임 시작", true, 24);
    private String roomInfo = "";
    private int hostId;
    private int memberCount = 1;
    private List<Member> members = List.of();

    public JavaChatClientView(String userName, Runnable onLeave) {
        this.userName = userName;
        this.onLeave = onLeave;

        CardButton leave = place(new CardButton("방 나가기", false, 18), 1124, 36, 124, 52);
        leave.addActionListener(event -> onLeave.run());
        JScrollPane scroll = new JScrollPane(messages, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
            JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        place(scroll, 62, 188, 700, 406);
        place(txtInput, 56, 620, 590, 50);
        place(send, 658, 618, 110, 56);
        place(start, 816, 552, 432, 70);
        start.setVisible(false);
        start.addActionListener(event -> sendGameCommand("/START"));
        txtInput.addActionListener(event -> sendChat());
        send.addActionListener(event -> sendChat());
    }

    public void connect(String address, int port) throws IOException {
        socket.connect(new InetSocketAddress(address, port), 4000);
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(4000);
        input = new DataInputStream(socket.getInputStream());
        output = new DataOutputStream(socket.getOutputStream());
        // 첫 응답으로 참가자 ID를 받거나, 거절 사유를 메인 화면에 전달한다.
        sendMessage("/JOIN " + Stage.fingerprint() + " " + userName);
        String[] reply = input.readUTF().split(" ", 2);
        if (reply.length == 2 && reply[0].equals("/JOIN_ERROR")) {
            throw new IOException(switch (reply[1]) {
                case "INVALID_NAME" -> "닉네임은 제어 문자 없이 1~20자로 입력하세요.";
                case "DUPLICATE_NAME" -> "이미 사용 중인 닉네임이에요.";
                case "ROOM_FULL" -> "방에 참가할 수 있는 인원이 모두 찼어요.";
                case "GAME_IN_PROGRESS" -> "이미 게임을 진행 중인 방이에요.";
                case "STAGE_MISMATCH" -> "서버와 스테이지 정보가 달라요. 두 컴퓨터에서 같은 최신 버전을 받아 다시 실행하세요.";
                default -> "서버가 참가 요청을 거절했어요.";
            });
        }
        if (reply.length != 2 || !reply[0].equals("/JOIN_OK")) {
            throw new IOException("서버에서 올바른 참가 승인 메시지를 받지 못했어요.");
        }
        try {
            playerId = Integer.parseInt(reply[1]);
            if (playerId < 1) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            throw new IOException("서버에서 올바른 참가자 ID를 받지 못했어요.", ex);
        }
        socket.setSoTimeout(0);
    }

    public void listen(String info) {
        // 승인 응답은 connect()에서 읽었으므로 이후에는 환영 문구와 채팅을 받는다.
        roomInfo = info;
        repaint();
        new ListenNetwork().start();
        txtInput.requestFocusInWindow();
    }

    private final class ListenNetwork extends Thread {
        @Override
        public void run() {
            try {
                while (!socket.isClosed()) {
                    String message = input.readUTF();
                    // 수신은 별도 스레드에서 기다리고, 채팅창 갱신은 Swing에 맡긴다.
                    // 슬래시로 시작하는 메시지는 게임 진행용이라 채팅창 대신 게임 쪽으로 넘긴다.
                    if (message.startsWith("/")) EventQueue.invokeLater(() -> gameHandler.accept(message.strip()));
                    else EventQueue.invokeLater(() -> appendText(message));
                }
            } catch (IOException ex) {
                connectionLost();
            } finally {
                close();
            }
        }
    }

    private void sendChat() {
        String text = txtInput.getText().strip();
        if (text.equals("/exit")) {
            onLeave.run();
            return;
        }
        if (text.isEmpty() || socket.isClosed() || !send.isEnabled()) return;
        if (text.length() > 500) {
            appendText("채팅은 500자까지 입력할 수 있어요.\n");
            return;
        }
        txtInput.setText("");
        send.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                try {
                    sendMessage("[" + userName + "] " + text + "\n");
                } catch (IOException ex) {
                    connectionLost();
                }
                return null;
            }

            @Override
            protected void done() {
                send.setEnabled(!socket.isClosed());
                txtInput.setEnabled(!socket.isClosed());
            }
        }.execute();
        txtInput.requestFocusInWindow();
    }

    /** 게임 진행 메시지(/START 등)를 받을 곳. Swing 스레드에서 불린다. */
    public void setGameHandler(Consumer<String> handler) {
        gameHandler = handler;
    }

    public void setDisconnectHandler(Runnable handler) {
        disconnectHandler = handler;
    }

    public void updateRoom(int hostId, int count) {
        this.hostId = hostId;
        memberCount = Math.max(1, Math.min(MAX_PLAYERS, count));
        boolean host = playerId == hostId;
        start.setVisible(host);
        start.setEnabled(host && count >= 2);
        repaint();
    }

    public void showMembers(List<Member> members) {
        this.members = List.copyOf(members);
        repaint();
    }

    public void showRoomError(String code) {
        appendText(switch (code) {
            case "HOST_ONLY" -> "방장만 게임을 시작할 수 있어요.\n";
            case "NOT_ENOUGH_PLAYERS" -> "두 명 이상 모이면 시작할 수 있어요.\n";
            case "GAME_IN_PROGRESS" -> "이미 게임을 진행 중이에요.\n";
            default -> "게임 요청을 처리할 수 없어요.\n";
        });
    }

    public int playerId() {
        return playerId;
    }

    public void requestNextStage() {
        sendGameCommand("/NEXT");
    }

    /** 게임 화면의 키 입력을 서버로 보낸다. 예: /KEY W DOWN, /KEY W UP */
    public void sendKey(char key, boolean pressed) {
        sendGameCommand("/KEY " + key + (pressed ? " DOWN" : " UP"));
    }

    private void sendGameCommand(String message) {
        if (closed.get()) return;
        try {
            gameSender.execute(() -> {
                try {
                    sendMessage(message);
                } catch (IOException ex) {
                    connectionLost();
                }
            });
        } catch (RejectedExecutionException ignored) {
            // 방이 닫히는 순간에 입력한 키는 전송하지 않는다.
        }
    }

    // 채팅과 키 입력이 다른 스레드에서 보내지므로 한 메시지씩 기록한다.
    private synchronized void sendMessage(String message) throws IOException {
        output.writeUTF(message);
        output.flush();
    }

    private void appendText(String message) {
        messages.add(message);
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) closeTransport();
    }

    private void connectionLost() {
        if (!closed.compareAndSet(false, true)) return;
        closeTransport();
        EventQueue.invokeLater(disconnectHandler);
    }

    private void closeTransport() {
        gameSender.shutdownNow();
        try {
            socket.close();
        } catch (IOException ignored) { }
    }

    // ---- 그리기 ----

    // 채팅 목록은 스크롤 안에 있어 배율을 직접 넘겨 준다.
    @Override public void doLayout() {
        super.doLayout();
        messages.setScale(scale());
    }

    @Override protected void paintScene(Graphics2D g) {
        g.drawImage(background, 0, 0, WIDTH, HEIGHT, null);
        g.setColor(new Color(255, 247, 232, 72));
        g.fillRect(0, 0, WIDTH, HEIGHT);

        Theme.card(g, 32, 24, 640, 84, 24, Theme.CREAM, 5, 3);
        Theme.text(g, "대기실", 34, Theme.OUTLINE, 60, 58);
        Theme.text(g, roomInfo, 16, Theme.TEAL, 62, 88);
        String count = memberCount + " / " + MAX_PLAYERS + "명";
        double countWidth = Theme.width(g, count, 18) + 32;
        g.setColor(Color.WHITE);
        var countPill = new RoundRectangle2D.Double(648 - countWidth, 46, countWidth, 40, 40, 40);
        g.fill(countPill);
        g.setColor(Theme.OUTLINE);
        g.setStroke(new BasicStroke(2.5f));
        g.draw(countPill);
        Theme.text(g, count, 18, Theme.OUTLINE, 664 - countWidth, 66);

        Theme.card(g, 32, 128, 760, 564, 24, Theme.CREAM, 5, 3);
        Theme.text(g, "채팅", 20, Theme.OUTLINE, 56, 158);
        g.setColor(Color.WHITE);
        var area = new RoundRectangle2D.Double(56, 182, 712, 418, 32, 32);
        g.fill(area);
        g.setColor(new Color(0xE3D7BF));
        g.setStroke(new BasicStroke(2));
        g.draw(area);

        paintSeats(g);
        paintStartNote(g);
    }

    // 서버가 보낸 좌석과 ID로 순서, 방장, 내 이름을 표시한다.
    private void paintSeats(Graphics2D g) {
        Theme.card(g, 816, 128, 432, 404, 24, Theme.CREAM, 5, 3);
        double titleWidth = Theme.text(g, "참가자", 20, Theme.OUTLINE, 840, 158);
        Theme.text(g, "입장 순서에 따라 담당 키가 배정돼요", 14, Theme.TEAL, 850 + titleWidth, 159);
        for (int i = 0; i < MAX_PLAYERS; i++) {
            double x = 840, y = 186 + i * 84, w = 384, h = 74;
            var seat = new RoundRectangle2D.Double(x, y, w, h, 36, 36);
            if (i >= members.size()) {
                g.setColor(new Color(0xC9BEA5));
                g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1, new float[] {8, 6}, 0));
                g.draw(seat);
                Theme.centered(g, "친구를 기다리는 중…", 17, Theme.PLACEHOLDER, x + w / 2, y + h / 2);
                continue;
            }
            Color color = Theme.PLAYER[i];
            Member member = members.get(i);
            boolean me = member.id() == playerId;
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), me ? 56 : 31));
            g.fill(seat);
            var avatar = new Ellipse2D.Double(x + 12, y + 10, 54, 54);
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 140));
            g.fill(avatar);
            g.drawImage(bugi, (int) x + 23, (int) y + 12, 32, 50, null);
            g.setColor(Theme.OUTLINE);
            g.setStroke(new BasicStroke(2.5f));
            g.draw(avatar);
            String name = member.name();
            if (Theme.width(g, name, 21) > 185) {
                while (Theme.width(g, name + "…", 21) > 185) {
                    name = name.substring(0, name.offsetByCodePoints(name.length(), -1));
                }
                name += "…";
            }
            double tagX = x + 80 + Theme.text(g, name, 21, Theme.OUTLINE, x + 80, y + 27) + 8;
            boolean host = member.id() == hostId;
            if (host) tagX += tag(g, "방장", Theme.PLAYER[2], tagX, y + 16) + 6;
            if (me) tag(g, "나", color, tagX, y + 16);
            Theme.text(g, "참가자 ID " + member.id(), 14, Theme.TEAL, x + 80, y + 52);
        }
    }

    private double tag(Graphics2D g, String label, Color fill, double x, double y) {
        double w = Theme.width(g, label, 13) + 18;
        var shape = new RoundRectangle2D.Double(x, y, w, 22, 22, 22);
        g.setColor(fill);
        g.fill(shape);
        g.setColor(Theme.OUTLINE);
        g.setStroke(new BasicStroke(1.5f));
        g.draw(shape);
        Theme.text(g, label, 13, Theme.OUTLINE, x + 9, y + 11);
        return w;
    }

    private void paintStartNote(Graphics2D g) {
        boolean host = playerId != 0 && playerId == hostId;
        String note = !host ? "방장이 게임을 시작할 때까지 기다려 주세요"
            : memberCount >= 2 ? "모두 모였으면 시작해요!" : "두 명 이상 모이면 시작할 수 있어요";
        double y = host ? 652 : 588;
        double w = Theme.width(g, note, host ? 15 : 18) + 32;
        g.setColor(new Color(255, 247, 232, 225));
        g.fill(new RoundRectangle2D.Double(1032 - w / 2, y - 16, w, 32, 32, 32));
        Theme.centered(g, note, host ? 15 : 18, Theme.OUTLINE, 1032, y);
    }

    /** 채팅을 말풍선으로 그린다. 내 말은 오른쪽, 친구 말은 왼쪽, 알림은 가운데에 둔다. */
    private final class ChatView extends JPanel implements Scrollable, ScaledPanel.Scalable {
        private record Line(String name, String text) {
            boolean system() { return name == null; }
        }

        private final List<Line> lines = new ArrayList<>();
        private double scale = 1;

        ChatView() {
            setOpaque(false);
        }

        void add(String raw) {
            String text = raw.strip();
            if (text.isEmpty() || text.equals("Welcome to Java chat server")) return;
            int close = text.indexOf("] ");
            if (text.startsWith("[") && close > 1) lines.add(new Line(text.substring(1, close), text.substring(close + 2)));
            else lines.add(new Line(null, text));
            revalidate();
            repaint();
            EventQueue.invokeLater(() -> scrollRectToVisible(new Rectangle(0, getHeight() - 1, 1, 1)));
        }

        @Override public void setScale(double scale) {
            this.scale = scale;
            revalidate();
            repaint();
        }

        private float size(float base) { return (float) (base * scale); }

        // 폭에 맞춰 글자 단위로 줄을 나눈다. 한글은 띄어쓰기 없이도 줄바꿈해야 해서 글자 단위로 자른다.
        private List<String> wrap(String text, FontMetrics metrics, double maxWidth) {
            List<String> rows = new ArrayList<>();
            StringBuilder row = new StringBuilder();
            for (char c : text.toCharArray()) {
                if (row.length() > 0 && metrics.stringWidth(row.toString() + c) > maxWidth) {
                    rows.add(row.toString());
                    row.setLength(0);
                }
                row.append(c);
            }
            if (row.length() > 0) rows.add(row.toString());
            return rows;
        }

        private double layout(Graphics2D g, boolean draw) {
            double width = getWidth() > 0 ? getWidth() : 700 * scale;
            double y = 16 * scale;
            FontMetrics body = getFontMetrics(Theme.font(size(17)));
            FontMetrics small = getFontMetrics(Theme.font(size(14)));
            FontMetrics label = getFontMetrics(Theme.font(size(13)));
            for (Line line : lines) {
                if (line.system()) {
                    double w = small.stringWidth(line.text()) + 24 * scale, h = 26 * scale;
                    if (draw) {
                        g.setColor(new Color(0xEEF3E6));
                        g.fill(new RoundRectangle2D.Double((width - w) / 2, y, w, h, h, h));
                        g.setFont(Theme.font(size(14)));
                        g.setColor(Theme.TEAL);
                        g.drawString(Theme.styled(line.text(), size(14)).getIterator(), (float) ((width - w) / 2 + 12 * scale),
                            (float) (y + (h + small.getAscent() - small.getDescent()) / 2));
                    }
                    y += h + 10 * scale;
                    continue;
                }
                boolean mine = line.name().equals(userName);
                double pad = 16 * scale, rowHeight = body.getHeight();
                List<String> rows = wrap(line.text(), body, width * 0.68 - pad * 2);
                double textWidth = rows.stream().mapToDouble(body::stringWidth).max().orElse(0);
                double w = textWidth + pad * 2, h = rows.size() * rowHeight + 18 * scale;
                double x = mine ? width - 20 * scale - w : 20 * scale;
                if (draw) {
                    g.setFont(Theme.font(size(13)));
                    g.setColor(mine ? new Color(0xC86B62) : new Color(0x3E8BB0));
                    float nameX = (float) (mine ? x + w - label.stringWidth(line.name()) : x);
                    g.drawString(Theme.styled(line.name(), size(13)).getIterator(), nameX, (float) (y + label.getAscent()));
                }
                y += label.getHeight() + 4 * scale;
                if (draw) {
                    g.setColor(mine ? new Color(0xFCE3DF) : new Color(0xE3F3FA));
                    g.fill(new RoundRectangle2D.Double(x, y, w, h, 32 * scale, 32 * scale));
                    g.setFont(Theme.font(size(17)));
                    g.setColor(Theme.OUTLINE);
                    for (int i = 0; i < rows.size(); i++) {
                        g.drawString(Theme.styled(rows.get(i), size(17)).getIterator(), (float) (x + pad), (float) (y + 9 * scale + i * rowHeight + body.getAscent()));
                    }
                }
                y += h + 14 * scale;
            }
            return y;
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            Theme.antialias(g);
            layout(g, true);
            g.dispose();
        }

        @Override public Dimension getPreferredSize() {
            return new Dimension(getWidth(), (int) Math.ceil(layout(null, false)));
        }

        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 16; }
        @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return orientation == SwingConstants.VERTICAL ? visible.height : visible.width;
        }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }
}

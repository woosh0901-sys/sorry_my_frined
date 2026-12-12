package game;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import ui.ScaledPanel;
import ui.Theme;

/** 장면 위에 얹는 정보(넘어진 횟수, 시간, 코인, 담당 키, 시작 배너, 도착 결과)를 그린다. */
final class HudPainter {
    private static final int WIDTH = ScaledPanel.WIDTH, HEIGHT = ScaledPanel.HEIGHT;
    private static final double CENTER_X = WIDTH / 2.0;
    private static final float CARD_STROKE = 3;
    private static final double KEYCAP_SIZE = 34;
    private static final double BANNER_SECONDS = 1.8, BANNER_FADE_SECONDS = 0.4;
    private static final Color DARK_PILL = Theme.withAlpha(Theme.OUTLINE, 150);
    private static final Color CONNECTED = new Color(0x5DBB63);
    private static final Color MUTED_TEXT = new Color(0x8A8172), MUTED_ARROW = new Color(0xB9AE98);

    private final GameViewState state;
    private final boolean online;

    HudPainter(GameViewState state, boolean online) {
        this.state = state;
        this.online = online;
    }

    void paint(Graphics2D g, long now) {
        paintDeaths(g);
        paintConnection(g);
        paintTimer(g, now);
        paintStageName(g);
        paintCoins(g);
        paintSlots(g);
        paintMyKeys(g, now);
        paintExitHint(g);
        paintBanner(g, now);
        if (state.cleared()) paintResult(g, now);
    }

    private static void card(Graphics2D g, double x, double y, double w, double h, double radius) {
        Theme.card(g, x, y, w, h, radius, Theme.CREAM, 4, CARD_STROKE);
    }

    // ---- 위쪽 ----

    private void paintDeaths(Graphics2D g) {
        String deaths = String.valueOf(state.deaths());
        double w = 14 + 30 + 10 + Theme.width(g, "넘어짐", 17) + 10 + Theme.width(g, deaths, 28) + 18;
        card(g, 20, 16, w, 52, 26);
        g.drawImage(ScenePainter.image("icon-bandage"), 34, 27, 30, 30, null);
        double x = 74 + Theme.text(g, "넘어짐", 17, Theme.TEAL, 74, 42) + 10;
        Theme.text(g, deaths, 28, Theme.OUTLINE, x, 42);
    }

    private void paintConnection(Graphics2D g) {
        String status = online ? "서버 연결" : "로컬 테스트";
        Theme.pill(g, 26, 76, Theme.width(g, status, 14) + 30, 22, DARK_PILL);
        g.setColor(online ? CONNECTED : Theme.YELLOW);
        g.fill(new Ellipse2D.Double(34, 83, 9, 9));
        Theme.text(g, status, 14, Theme.CREAM, 49, 87);
    }

    private void paintTimer(Graphics2D g, long now) {
        // 숫자마다 폭이 달라 카드가 흔들리지 않도록 폭은 고정된 글자로 잰다.
        double w = 12 + 32 + 10 + Theme.width(g, "00:00:00", 30) + 22;
        double x = (WIDTH - w) / 2;
        card(g, x, 14, w, 54, 27);
        g.drawImage(ScenePainter.image("icon-stopwatch"), (int) x + 12, 24, 32, 34, null);
        Theme.text(g, formatTime(state.elapsedMillis(now)), 30, Theme.OUTLINE, x + 54, 41);
    }

    private void paintStageName(Graphics2D g) {
        String name = "STAGE " + state.stage().number() + " · " + state.stage().title();
        double w = Theme.width(g, name, 15) + 28;
        Theme.pill(g, (WIDTH - w) / 2, 78, w, 26, new Color(255, 255, 255, 210));
        Theme.centered(g, name, 15, Theme.TEAL, CENTER_X, 91);
    }

    private void paintCoins(Graphics2D g) {
        String coins = coinText();
        double w = 10 + 32 + 12 + Theme.width(g, coins, 28) + 22;
        double x = 1260 - w;
        card(g, x, 16, w, 52, 26);
        g.drawImage(ScenePainter.image("icon-coin"), (int) (x + 10), 26, 32, 32, null);
        Theme.text(g, coins, 28, Theme.OUTLINE, x + 54, 42);
    }

    // ---- 담당 키 ----

    private void paintSlots(Graphics2D g) {
        double x = 1070, y = 86, w = 190, rowHeight = 48;
        List<GamePanel.Slot> slots = state.slots();
        Theme.card(g, x, y, w, 12 + slots.size() * rowHeight, 18, Theme.withAlpha(Theme.CREAM, 235), 4, CARD_STROKE);
        for (int i = 0; i < slots.size(); i++) {
            paintSlot(g, slots.get(i), x, y + 6 + i * rowHeight, w, rowHeight);
        }
    }

    private void paintSlot(Graphics2D g, GamePanel.Slot slot, double x, double y, double w, double h) {
        Color color = Theme.seatColor(slot.seat());
        boolean active = state.isActive(slot);
        if (slot.mine()) {
            g.setColor(Theme.withAlpha(color, 56));
            g.fill(new RoundRectangle2D.Double(x + 6, y + 2, w - 12, h - 4, 24, 24));
        }
        KeyShapes.keycap(g, x + 14, y + 6, KEYCAP_SIZE, slot, active);
        double nameX = x + 60;
        double nameWidth = Theme.text(g, slot.name(), 18, Theme.OUTLINE, nameX, y + 19);
        if (slot.mine()) paintMineTag(g, nameX + nameWidth + 6, y + 8, color);
        // 지금 이 키의 방향으로 가고 있으면 막대가 채워진다.
        Theme.pill(g, nameX, y + 31, 104, 7, active ? color : new Color(0xE6DCC8));
    }

    private static void paintMineTag(Graphics2D g, double x, double y, Color color) {
        Theme.pill(g, x, y, 26, 21, color);
        g.setColor(Theme.OUTLINE);
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new RoundRectangle2D.Double(x, y, 26, 21, 21, 21));
        Theme.centered(g, "나", 15, Theme.OUTLINE, x + 13, y + 10.5);
    }

    // 키를 떼도 계속 움직이므로, 내 담당 키 옆에 지금 가는 방향(또는 멈춤)을 같이 보여 준다.
    private void paintMyKeys(Graphics2D g, long now) {
        List<GamePanel.Slot> mine = state.slots().stream().filter(GamePanel.Slot::mine).toList();
        if (mine.isEmpty()) return;
        String duty = dutyText(mine);
        Direction heading = state.heading();
        boolean moving = heading != null && state.walking(now);
        String status = heading == null ? "멈춤" : moving ? heading.label() : "벽에 막힘";

        double keycapStep = KEYCAP_SIZE + 6;
        double keycapsWidth = mine.size() * keycapStep - 6;
        double statusWidth = Theme.width(g, "지금", 15) + 8 + (heading != null ? 22 : 0) + Theme.width(g, status, 18);
        double w = 16 + Theme.width(g, "내 키", 18) + 10 + keycapsWidth + 10 + Theme.width(g, duty, 18)
            + 34 + statusWidth + 18;
        double y = 664, centerY = y + 23;
        double x = (WIDTH - w) / 2;
        card(g, x, y, w, 46, 23);

        // 왼쪽부터 차례로 그리며 그린 폭만큼 x를 옮긴다.
        x += 16;
        x += Theme.text(g, "내 키", 18, Theme.TEAL, x, centerY) + 10;
        for (GamePanel.Slot slot : mine) {
            KeyShapes.keycap(g, x, y + 5, KEYCAP_SIZE, slot, state.isActive(slot));
            x += keycapStep;
        }
        x += 4;
        x += Theme.text(g, duty, 18, Theme.OUTLINE, x, centerY) + 16;
        g.setColor(new Color(0xD9CBB0));
        g.fillRect((int) x, (int) y + 11, 2, 24);
        x += 16;
        x += Theme.text(g, "지금", 15, Theme.TEAL, x, centerY) + 8;
        if (heading != null) {
            Color arrowColor = moving ? KeyShapes.colorOf(heading, state.slots()) : MUTED_ARROW;
            KeyShapes.arrow(g, x + 9, centerY, 18, heading, arrowColor);
            x += 22;
        }
        Theme.text(g, status, 18, moving ? Theme.OUTLINE : MUTED_TEXT, x, centerY);
    }

    private static String dutyText(List<GamePanel.Slot> mine) {
        if (mine.size() == Direction.values().length) return "모든 방향 담당";
        if (mine.size() == 1) return mine.get(0).direction().label() + " 이동 담당";
        return String.join("·", mine.stream().map(slot -> slot.direction().label()).toList()) + " 담당";
    }

    private static void paintExitHint(Graphics2D g) {
        String hint = "Esc 나가기";
        double w = Theme.width(g, hint, 14) + 20;
        Theme.pill(g, 1264 - w, 692, w, 22, DARK_PILL);
        Theme.text(g, hint, 14, Theme.CREAM, 1274 - w, 703);
    }

    // ---- 가운데 알림 ----

    private void paintBanner(Graphics2D g, long now) {
        double remaining = BANNER_SECONDS - state.secondsSinceStart(now);
        if (remaining < 0) return;
        Stage stage = state.stage();
        Composite old = g.getComposite();
        g.setComposite(AlphaComposite.SrcOver.derive((float) Math.min(1, remaining / BANNER_FADE_SECONDS)));
        double w = Math.max(420, Theme.width(g, stage.title(), 44) + 80);
        Theme.card(g, (WIDTH - w) / 2, 250, w, 170, 28, Theme.CREAM, 6, CARD_STROKE);
        Theme.centered(g, "STAGE " + stage.number(), 22, Theme.TEAL, CENTER_X, 290);
        Theme.centered(g, stage.title(), 44, Theme.OUTLINE, CENTER_X, 340);
        Theme.centered(g, "출발!", 24, Theme.CORAL, CENTER_X, 390);
        g.setComposite(old);
    }

    private void paintResult(Graphics2D g, long now) {
        g.setColor(Theme.withAlpha(Theme.OUTLINE, 120));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        double w = 520, h = 330, x = (WIDTH - w) / 2, y = (HEIGHT - h) / 2;
        Theme.card(g, x, y, w, h, 30, Theme.CREAM, 6, CARD_STROKE);
        boolean hasNext = state.nextStageAvailable();
        GameResult total = state.result();
        Theme.centered(g, total == null ? "도착!" : "한성대 등교 성공!", 48, Theme.OUTLINE, CENTER_X, y + 66);
        String subtitle = total == null ? "STAGE " + state.stage().number() + " 클리어"
            : (online ? "우리 팀 최종 기록" : "최종 기록");
        Theme.centered(g, subtitle, 22, Theme.TEAL, CENTER_X, y + 112);
        long time = total == null ? state.elapsedMillis(now) : total.millis();
        int deaths = total == null ? state.deaths() : total.deaths();
        String coins = total == null ? coinText() : total.coins() + " / " + total.availableCoins();
        paintResultRow(g, "icon-stopwatch", "기록", formatTime(time), x, y + 146);
        paintResultRow(g, "icon-bandage", "넘어짐", deaths + "번", x, y + 188);
        paintResultRow(g, "icon-coin", "코인", coins, x, y + 230);
        Theme.centered(g, hasNext ? "Enter 다음 스테이지 · Esc 나가기" : "Esc 나가기", 17, Theme.TEAL,
            CENTER_X, y + h - 26);
    }

    private static void paintResultRow(Graphics2D g, String icon, String label, String value, double x, double y) {
        g.drawImage(ScenePainter.image(icon), (int) x + 140, (int) y, 30, 30, null);
        Theme.text(g, label, 20, Theme.TEAL, x + 182, y + 15);
        Theme.text(g, value, 24, Theme.OUTLINE, x + 280, y + 15);
    }

    private String coinText() {
        return state.collectedCoins() + " / " + state.coinCount();
    }

    /** 분:초:1/100초 */
    private static String formatTime(long millis) {
        return String.format("%02d:%02d:%02d", millis / 60000, millis / 1000 % 60, millis / 10 % 100);
    }
}

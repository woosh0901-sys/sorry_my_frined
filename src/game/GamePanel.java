package game;

import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import ui.ImageAssets;
import ui.KeyBindings;
import ui.ScaledPanel;

/**
 * 게임 한 판을 보여 주는 화면. 키 입력을 Listener에 전달하고, 밖(서버나 LocalGame)에서 받은 결과를 그린다.
 * 값은 GameViewState에, 그리기는 ScenePainter와 HudPainter에 나눠 맡긴다. 모든 메서드는 Swing 스레드에서 부른다.
 */
@SuppressWarnings("serial")
public final class GamePanel extends ScaledPanel {
    /** 화면에서 생긴 입력을 서버 연결 코드나 로컬 테스트로 넘긴다. */
    public interface Listener {
        void keyChanged(Direction direction, boolean pressed);
        void exitRequested();
        void nextRequested();
    }

    /** 담당 키 한 개. seat는 입장 순서(1~4)이고 키캡 점 색을 정한다. */
    public record Slot(Direction direction, String name, int seat, boolean mine) { }

    private static final int FRAME_MILLIS = 16;

    private final Listener listener;
    private final GameViewState state = new GameViewState();
    private final ScenePainter scene = new ScenePainter(state);
    private final HudPainter hud;
    private final Timer frames = new Timer(FRAME_MILLIS, event -> repaint());
    private final WindowAdapter focusWatcher = new WindowAdapter() {
        @Override public void windowLostFocus(WindowEvent event) { releaseAll(); }
    };
    private Window window;

    public GamePanel(Listener listener, boolean online) {
        this.listener = listener;
        hud = new HudPainter(state, online);
        setFocusable(true);
        // 한글 입력 상태여도 W/A/S/D가 조합 문자로 바뀌지 않게 입력기를 끈다.
        enableInputMethods(false);
        bindKeys();
    }

    /** 스테이지를 처음부터 시작한다. 서버의 시작 신호(/START)를 받았을 때 부른다. */
    public void startStage(Stage stage) {
        state.start(stage, System.nanoTime());
        // 첫 프레임이 늦어지지 않게 가장 큰 그림을 미리 읽어 둔다.
        ImageAssets.load(ScenePainter.IMAGE_FOLDER + stage.background());
    }

    /** 담당 키 목록. mine이 true인 키가 화면 아래 "내 키"에 표시된다. */
    public void setPlayers(List<Slot> slots) {
        state.setSlots(slots);
    }

    /** 서버가 계산한 캐릭터 발밑 좌표. 움직인 방향으로 상상부기가 돌아선다. */
    public void setPlayerPosition(double x, double y) {
        state.movePlayer(x, y, System.nanoTime());
    }

    /** index번째 장애물(Stage.obstacles 순서)의 가운데 좌표. */
    public void setObstaclePosition(int index, double x, double y) {
        state.moveObstacle(index, x, y);
    }

    public void setCoinCollected(int index) {
        state.collectCoin(index);
    }

    /** 장애물에 맞아 출발점으로 돌아갔을 때. totalDeaths는 지금까지 넘어진 횟수다. */
    public void playerHit(int totalDeaths) {
        state.hit(totalDeaths, System.nanoTime());
    }

    /** 이동 방향(/HELD)을 표시한다. 키를 떼도 다른 방향을 고를 때까지 켜져 있다. */
    public void setKeyHeld(Direction direction, boolean held) {
        state.setHeading(direction, held);
    }

    /** 도착 결과를 띄운다. hasNextStage가 true면 Enter로 다음 스테이지를 요청할 수 있다. */
    public void showClear(long elapsedMillis, int totalDeaths, boolean hasNextStage) {
        releaseAll();
        state.clear(elapsedMillis, totalDeaths, hasNextStage);
    }

    public void showResult(GameResult result) {
        state.showResult(result);
    }

    // ---- 입력 ----

    private void bindKeys() {
        for (Direction direction : Direction.values()) {
            // W·A·S·D의 키 코드(VK_W 등)는 대문자 문자 값과 같다.
            int keyCode = direction.key();
            bind(KeyStroke.getKeyStroke(keyCode, 0, false), "press " + direction, () -> press(direction, true));
            bind(KeyStroke.getKeyStroke(keyCode, 0, true), "release " + direction, () -> press(direction, false));
        }
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "exit", listener::exitRequested);
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "next", () -> {
            if (state.cleared() && state.nextStageAvailable()) listener.nextRequested();
        });
    }

    private void bind(KeyStroke stroke, String name, Runnable action) {
        KeyBindings.bind(this, WHEN_IN_FOCUSED_WINDOW, stroke, name, action);
    }

    // 키를 누르고 있으면 운영체제가 같은 입력을 반복해 보내므로, 상태가 바뀔 때만 전달한다.
    private void press(Direction direction, boolean down) {
        if (down && state.cleared()) return;
        if (state.setPressed(direction, down)) listener.keyChanged(direction, down);
    }

    // 창을 벗어나면 뗀 신호를 받지 못하므로, 누르고 있던 키를 모두 뗀 것으로 보낸다.
    private void releaseAll() {
        for (Direction direction : state.pressedKeys()) press(direction, false);
    }

    // 화면에 보이는 동안에만 프레임 타이머와 창 포커스 감시를 켠다.
    @Override public void addNotify() {
        super.addNotify();
        frames.start();
        window = SwingUtilities.getWindowAncestor(this);
        if (window != null) window.addWindowFocusListener(focusWatcher);
        EventQueue.invokeLater(this::requestFocusInWindow);
    }

    @Override public void removeNotify() {
        frames.stop();
        releaseAll();
        if (window != null) window.removeWindowFocusListener(focusWatcher);
        window = null;
        super.removeNotify();
    }

    // ---- 그리기 ----

    @Override protected void paintScene(Graphics2D g) {
        if (state.stage() == null) return;
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        // 한 프레임 안의 모든 그림이 같은 시각을 쓰게 한 번만 읽는다.
        long now = System.nanoTime();
        scene.paint(g, now);
        hud.paint(g, now);
    }
}

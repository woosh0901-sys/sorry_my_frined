package game;

import java.awt.EventQueue;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Arrays;
import javax.swing.JFrame;
import javax.swing.Timer;

/**
 * 서버 없이 혼자 화면과 조작을 확인하는 모드. GameWorld를 이 컴퓨터에서 돌려 결과를 GamePanel에 넣는다.
 * 멀티플레이와 같이, 키를 떼도 새 방향 입력이나 충돌이 있을 때까지 이동한다.
 */
public final class LocalGame implements GamePanel.Listener {
    private static final int TICK_MILLIS = 16;

    private final GamePanel panel = new GamePanel(this, false);
    private final Timer ticker = new Timer(TICK_MILLIS, event -> tick());
    private final Runnable onExit;
    private GameWorld world;
    private GameResult total = GameResult.EMPTY;
    // 마지막으로 누른 방향. 멈춰 있으면 null.
    private Direction direction;
    private long lastTick;
    private int shownDeaths;
    private boolean shownClear;

    public LocalGame(Stage stage, Runnable onExit) {
        this.onExit = onExit;
        panel.setPlayers(Arrays.stream(Direction.values())
            .map(key -> new GamePanel.Slot(key, "나", key.ordinal() + 1, true)).toList());
        start(stage);
        ticker.start();
    }

    public GamePanel panel() { return panel; }

    public void stop() { ticker.stop(); }

    private void start(Stage stage) {
        world = new GameWorld(stage);
        direction = null;
        shownDeaths = 0;
        shownClear = false;
        lastTick = System.nanoTime();
        panel.startStage(stage);
        showWorld();
    }

    private void tick() {
        long now = System.nanoTime();
        world.step(Math.min(GameWorld.MAX_STEP_SECONDS, (now - lastTick) / 1e9), direction);
        lastTick = now;
        showWorld();
    }

    // 멀티플레이에서 서버 메시지로 받는 것과 같은 내용을 GamePanel에 넣는다.
    private void showWorld() {
        panel.setPlayerPosition(world.x(), world.y());
        for (int i = 0; i < world.stage().obstacles().size(); i++) {
            panel.setObstaclePosition(i, world.obstacleX(i), world.obstacleY(i));
        }
        for (int i = 0; i < world.stage().coins().size(); i++) {
            if (world.coinCollected(i)) panel.setCoinCollected(i);
        }
        if (world.deaths() != shownDeaths) {
            shownDeaths = world.deaths();
            panel.playerHit(shownDeaths);
            // 넘어져 출발점으로 돌아가면 멈춘다. 그대로 두면 출발하자마자 같은 방향으로 다시 달려간다.
            changeDirection(null);
        }
        if (world.cleared() && !shownClear) {
            shownClear = true;
            changeDirection(null);
            boolean hasNext = Stages.hasNext(world.stage());
            panel.showClear(world.elapsedMillis(), world.deaths(), hasNext);
            total = total.addStage(world);
            if (!hasNext) panel.showResult(total);
        }
    }

    // 지금 움직이는 방향의 키를 화면에 켜 둔다.
    private void changeDirection(Direction next) {
        if (direction != null) panel.setKeyHeld(direction, false);
        direction = next;
        if (next != null) panel.setKeyHeld(next, true);
    }

    // 키를 뗀 것은 무시하고, 새로 누른 키만 방향을 바꾼다.
    @Override public void keyChanged(Direction key, boolean pressed) {
        if (pressed) changeDirection(key);
    }

    @Override public void exitRequested() {
        stop();
        onExit.run();
    }

    @Override public void nextRequested() {
        Stage next = Stages.next(world.stage());
        if (next != null) start(next);
    }

    /** 인자로 스테이지 번호(1 또는 2)를 줄 수 있다. 없거나 잘못된 번호면 1스테이지를 연다. */
    public static void main(String[] args) {
        Stage stage = args.length > 0 ? parseStage(args[0]) : Stages.STAGE_1;
        EventQueue.invokeLater(() -> {
            JFrame frame = new JFrame("친구야 미안해 · 로컬 테스트");
            LocalGame game = new LocalGame(stage, frame::dispose);
            frame.setContentPane(game.panel());
            frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            frame.addWindowListener(new WindowAdapter() {
                @Override public void windowClosed(WindowEvent event) { game.stop(); }
            });
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }

    private static Stage parseStage(String number) {
        try {
            Stage stage = Stages.of(Integer.parseInt(number));
            if (stage != null) return stage;
        } catch (NumberFormatException ex) {
            // 숫자가 아닌 인자도 없는 번호와 같이 처리한다.
        }
        System.err.println("없는 스테이지 번호라 1스테이지를 엽니다: " + number);
        return Stages.STAGE_1;
    }
}

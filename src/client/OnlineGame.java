package client;

import game.Direction;
import game.GameResult;
import game.GamePanel;
import game.Stage;
import game.Stages;
import java.util.ArrayList;
import java.util.List;
import protocol.Message;
import protocol.Protocol;

/**
 * 멀티플레이 게임 화면. 판정은 서버가 하고, 여기서는 받은 메시지를 GamePanel에 반영하고 내 입력을 서버로 보낸다.
 * 혼자 하는 LocalGame과 같은 GamePanel을 쓴다.
 */
public final class OnlineGame implements GamePanel.Listener {
    private final RoomConnection connection;
    private final Runnable onExit;
    private final GamePanel panel = new GamePanel(this, true);
    private final List<GamePanel.Slot> slots = new ArrayList<>();
    private Stage stage;

    public OnlineGame(RoomConnection connection, Runnable onExit) {
        this.connection = connection;
        this.onExit = onExit;
    }

    public GamePanel panel() { return panel; }

    /** 서버의 시작 신호를 받았을 때 스테이지를 처음부터 보여 준다. 담당 키는 이어서 오는 /SLOT으로 채운다. */
    public void start(Stage next) {
        stage = next;
        slots.clear();
        panel.setPlayers(slots);
        panel.startStage(next);
        panel.requestFocusInWindow();
    }

    /** 게임 진행 메시지를 화면에 반영한다. 값이 잘못된 메시지면 IllegalArgumentException을 던진다. */
    public void handle(Message message) {
        switch (message.command()) {
            case Protocol.SLOT -> assignSlot(message);
            case Protocol.POSITION -> panel.setPlayerPosition(message.decimal(0), message.decimal(1));
            case Protocol.OBSTACLE ->
                panel.setObstaclePosition(message.integer(0), message.decimal(1), message.decimal(2));
            case Protocol.HELD -> panel.setKeyHeld(readDirection(message), message.text(1).equals(Protocol.ON));
            case Protocol.COIN -> panel.setCoinCollected(message.integer(0));
            case Protocol.HIT -> panel.playerHit(message.integer(0));
            case Protocol.CLEAR ->
                panel.showClear(message.longInteger(0), message.integer(1), Stages.hasNext(stage));
            case Protocol.RESULT -> panel.showResult(new GameResult(message.longInteger(0),
                message.integer(1), message.integer(2), message.integer(3)));
            default -> { }
        }
    }

    private void assignSlot(Message message) {
        Direction direction = readDirection(message);
        boolean mine = message.integer(2) == connection.playerId();
        slots.add(new GamePanel.Slot(direction, message.rest(3), message.integer(1), mine));
        panel.setPlayers(slots);
    }

    private static Direction readDirection(Message message) {
        Direction direction = Direction.fromKey(message.text(0));
        if (direction == null) throw new IllegalArgumentException("모르는 방향 키입니다: " + message.text(0));
        return direction;
    }

    // 담당이 아닌 키는 서버도 무시하지만, 불필요한 전송을 줄이려고 먼저 거른다.
    @Override public void keyChanged(Direction direction, boolean pressed) {
        if (slots.stream().anyMatch(slot -> slot.mine() && slot.direction() == direction)) {
            connection.sendKey(direction, pressed);
        }
    }

    @Override public void exitRequested() {
        onExit.run();
    }

    @Override public void nextRequested() {
        connection.requestNextStage();
    }
}

package server;

import game.Direction;
import game.GameResult;
import game.GameWorld;
import game.Stage;
import game.Stages;
import java.util.ArrayList;
import java.util.List;
import protocol.Message;
import protocol.Protocol;

/** 한 게임의 참가자와 누적 기록을 유지하고, 스테이지마다 판정 상태만 교체한다. */
final class GameSession {
    record Player(int id, String name) { }

    private GameWorld world;
    private GameResult total = GameResult.EMPTY;
    private final List<Player> players;
    /** W·A·S·D 순서로 담당자의 좌석 번호(0부터). */
    private final int[] owners;
    private boolean[] reportedCoins;
    // 마지막으로 누른 방향. 키를 떼도 다른 키가 눌릴 때까지 이 방향으로 계속 움직인다. 멈춰 있으면 null.
    private Direction direction;

    GameSession(Stage stage, List<Player> players) {
        this.players = List.copyOf(players);
        owners = switch (players.size()) {
            case 2 -> new int[] {0, 1, 0, 1};
            case 3 -> new int[] {0, 1, 2, 2};
            case 4 -> new int[] {0, 1, 2, 3};
            default -> throw new IllegalArgumentException("게임에는 2~4명이 필요합니다.");
        };
        startStage(stage);
    }

    private void startStage(Stage stage) {
        direction = null;
        world = new GameWorld(stage);
        reportedCoins = new boolean[stage.coins().size()];
    }

    /** 게임 시작 신호와 담당 키 배정. */
    List<String> startMessages() {
        List<String> messages = new ArrayList<>();
        messages.add(Message.format(Protocol.START, world.stage().number()));
        for (Direction key : Direction.values()) {
            int seat = owners[key.ordinal()];
            Player player = players.get(seat);
            messages.add(Message.format(Protocol.SLOT, key.key(), seat + 1, player.id(), player.name()));
        }
        return messages;
    }

    /** 담당자가 누른 키로 방향을 바꾼다. 담당이 아니거나 이미 그 방향이면 아무 일도 하지 않는다. */
    List<String> pressKey(int playerId, Direction key) {
        boolean owner = players.get(owners[key.ordinal()]).id() == playerId;
        if (world.cleared() || !owner || key == direction) return List.of();
        List<String> messages = new ArrayList<>();
        stop(messages);
        direction = key;
        messages.add(Message.format(Protocol.HELD, key.key(), Protocol.ON));
        return messages;
    }

    boolean advance() {
        Stage next = Stages.next(world.stage());
        if (!world.cleared() || next == null) return false;
        startStage(next);
        return true;
    }

    /** seconds초만큼 진행하고 바뀐 상태를 돌려준다. */
    List<String> step(double seconds) {
        if (world.cleared()) return List.of();
        int previousDeaths = world.deaths();
        world.step(seconds, direction);

        List<String> messages = new ArrayList<>();
        addPositions(messages);
        addNewCoins(messages);
        if (world.deaths() != previousDeaths) {
            messages.add(Message.format(Protocol.HIT, world.deaths()));
            // 넘어져 출발점으로 돌아가면 멈춘다. 그대로 두면 같은 방향으로 다시 달려가 연달아 부딪힌다.
            stop(messages);
        }
        if (world.cleared()) {
            stop(messages);
            messages.add(Message.format(Protocol.CLEAR, world.elapsedMillis(), world.deaths()));
            // 다음 틱부터는 위에서 바로 반환하므로 한 스테이지를 한 번만 더한다.
            total = total.addStage(world);
            if (!Stages.hasNext(world.stage())) {
                messages.add(Message.format(Protocol.RESULT, total.millis(), total.deaths(),
                    total.coins(), total.availableCoins()));
            }
        }
        return messages;
    }

    private void addPositions(List<String> messages) {
        messages.add(Message.format(Protocol.POSITION, world.x(), world.y()));
        for (int i = 0; i < world.stage().obstacles().size(); i++) {
            messages.add(Message.format(Protocol.OBSTACLE, i, world.obstacleX(i), world.obstacleY(i)));
        }
    }

    private void addNewCoins(List<String> messages) {
        for (int i = 0; i < reportedCoins.length; i++) {
            if (reportedCoins[i] || !world.coinCollected(i)) continue;
            reportedCoins[i] = true;
            messages.add(Message.format(Protocol.COIN, i));
        }
    }

    // 지금 방향을 멈추고, 화면의 키 표시도 끄도록 알린다.
    private void stop(List<String> messages) {
        if (direction == null) return;
        messages.add(Message.format(Protocol.HELD, direction.key(), Protocol.OFF));
        direction = null;
    }
}

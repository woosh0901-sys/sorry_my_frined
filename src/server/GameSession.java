package server;

import game.GameWorld;
import game.Stage;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 서버가 한 스테이지의 입력과 판정을 관리한다. */
final class GameSession {
    record Player(int id, String name) { }

    private static final String KEYS = "WASD";
    private final GameWorld world;
    private final List<Player> players;
    private final int[] owners;
    // 마지막으로 누른 방향. 키를 떼도 다른 키가 눌릴 때까지 이 방향으로 계속 움직인다. 0이면 멈춤.
    private char direction;
    private final boolean[] reportedCoins;

    GameSession(Stage stage, List<Player> players) {
        this.players = List.copyOf(players);
        owners = switch (players.size()) {
            case 2 -> new int[] {0, 1, 0, 1};
            case 3 -> new int[] {0, 1, 2, 2};
            case 4 -> new int[] {0, 1, 2, 3};
            default -> throw new IllegalArgumentException("게임에는 2~4명이 필요합니다.");
        };
        world = new GameWorld(stage);
        reportedCoins = new boolean[stage.coins().size()];
    }

    List<String> startMessages() {
        List<String> messages = new ArrayList<>();
        messages.add("/START " + world.stage().number());
        for (int i = 0; i < KEYS.length(); i++) {
            int seat = owners[i];
            Player player = players.get(seat);
            messages.add("/SLOT " + KEYS.charAt(i) + " " + (seat + 1) + " " + player.id() + " " + player.name());
        }
        return messages;
    }

    /** 담당자가 누른 키로 방향을 바꾸고, 모두에게 보낼 /HELD 메시지를 돌려준다. 키를 뗀 것은 무시한다. */
    List<String> changeKey(int playerId, char key, boolean pressed) {
        int index = KEYS.indexOf(key);
        if (!pressed || world.cleared() || index < 0 || players.get(owners[index]).id() != playerId) return List.of();
        if (key == direction) return List.of();
        List<String> messages = new ArrayList<>();
        stop(messages);
        direction = key;
        messages.add(heldMessage(key, true));
        return messages;
    }

    Stage nextStage() {
        return world.cleared() ? Stage.of(world.stage().number() + 1) : null;
    }

    List<String> step(double seconds) {
        if (world.cleared()) return List.of();
        int previousDeaths = world.deaths();
        world.step(seconds, direction == 0 ? Set.of() : Set.of(direction));
        List<String> messages = new ArrayList<>();
        messages.add("/POS " + world.x() + " " + world.y());
        for (int i = 0; i < world.stage().obstacles().size(); i++) {
            messages.add("/OBS " + i + " " + world.obstacleX(i) + " " + world.obstacleY(i));
        }
        for (int i = 0; i < reportedCoins.length; i++) {
            if (!reportedCoins[i] && world.coinCollected(i)) {
                reportedCoins[i] = true;
                messages.add("/COIN " + i);
            }
        }
        if (world.deaths() != previousDeaths) {
            messages.add("/HIT " + world.deaths());
            // 넘어져 출발점으로 돌아가면 멈춘다. 그대로 두면 같은 방향으로 다시 달려가 연달아 부딪힌다.
            stop(messages);
        }
        if (world.cleared()) {
            stop(messages);
            messages.add("/CLEAR " + world.elapsedMillis() + " " + world.deaths());
        }
        return messages;
    }

    // 지금 방향을 멈추고, 화면의 키 표시도 끄도록 알린다.
    private void stop(List<String> messages) {
        if (direction == 0) return;
        messages.add(heldMessage(direction, false));
        direction = 0;
    }

    private static String heldMessage(char key, boolean pressed) {
        return "/HELD " + key + (pressed ? " 1" : " 0");
    }
}

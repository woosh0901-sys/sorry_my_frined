package game;

/** 완료한 스테이지의 기록만 합산한다. 다음 스테이지를 기다리는 시간은 포함하지 않는다. */
public record GameResult(long millis, int deaths, int coins, int availableCoins) {
    public static final GameResult EMPTY = new GameResult(0, 0, 0, 0);

    public GameResult addStage(GameWorld world) {
        int count = world.stage().coins().size();
        int collected = 0;
        for (int i = 0; i < count; i++) {
            if (world.coinCollected(i)) collected++;
        }
        return new GameResult(millis + world.elapsedMillis(), deaths + world.deaths(),
            coins + collected, availableCoins + count);
    }
}

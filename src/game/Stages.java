package game;

import game.Stage.Area;
import game.Stage.Crossing;
import game.Stage.Kind;
import game.Stage.Leg;
import game.Stage.Obstacle;
import game.Stage.Point;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;

/** 게임에 들어 있는 스테이지 목록과 배치. 새 스테이지는 상수를 만들어 ALL에 추가하면 된다. */
public final class Stages {
    static final int TILE = 40;

    public static final Stage STAGE_1 = new Stage(1, "나무 가이드라인 길", "stage1",
        List.of(tiles(2, 4, 3, 14), tiles(2, 4, 25, 3), tiles(8, 1, 3, 3), tiles(24, 4, 3, 8),
            tiles(9, 9, 18, 3), tiles(9, 9, 3, 8), tiles(9, 14, 15, 3)),
        new Area(896, 560, 64, 120), new Point(140, 620),
        List.of(new Point(380, 95), new Point(410, 622)),
        List.of(
            spiralRebar(140, 350),
            weavingTruck(),
            new Obstacle(Kind.REBAR, 1000, 236, 790, 236, 190),
            new Obstacle(Kind.REBAR, new Point(1033, 286), List.of(
                new Leg(1033, 448, 165, 0.45), new Leg(948, 448, 245, 0.15),
                new Leg(1033, 448, 135, 0), new Leg(1033, 286, 155, 0.55))),
            new Obstacle(Kind.REMICON, 1010, 420, 770, 420, 150),
            new Obstacle(Kind.REBAR, 460, 410, 700, 410, 170),
            new Obstacle(Kind.REBAR, 420, 400, 420, 560, 140),
            figureEightTruck(690, 610),
            crossing(Kind.LOG, new Point(-160, 518),
                new Leg(-105, 518, 110, 0.85), new Leg(1390, 518, 610, 0),
                new Leg(1390, -115, 950, 0), new Leg(-160, -115, 1200, 0), new Leg(-160, 518, 950, 2.3)),
            // 코인 골목: 코인 앞을 오르내리며 막고, 위아래 끝에서 잠깐 멈춘다.
            new Obstacle(Kind.REBAR, new Point(380, 58), List.of(
                new Leg(380, 150, 150, 0.55), new Leg(380, 58, 150, 0.55)))));

    public static final Stage STAGE_2 = new Stage(2, "한성대 가는 길", "stage2",
        List.of(tiles(6, 14, 4, 3), tiles(7, 3, 3, 14), tiles(7, 3, 9, 3), tiles(13, 3, 3, 14),
            tiles(13, 12, 8, 3), tiles(18, 3, 3, 12), tiles(18, 3, 8, 3), tiles(23, 3, 3, 14),
            tiles(23, 14, 5, 3), tiles(10, 1, 3, 2)),
        new Area(1036, 560, 84, 120), new Point(330, 655),
        List.of(new Point(460, 74), new Point(580, 630)),
        List.of(
            new Obstacle(Kind.REBAR, 340, 170, 340, 500, 150),
            new Obstacle(Kind.REMICON, 330, 182, 600, 182, 150),
            new Obstacle(Kind.REBAR, 580, 520, 580, 170, 170),
            new Obstacle(Kind.REMICON, 560, 545, 820, 545, 160),
            new Obstacle(Kind.REBAR, new Point(756, 245), List.of(
                new Leg(804, 305, 105, 0.30), new Leg(756, 375, 240, 0),
                new Leg(804, 445, 115, 0.25), new Leg(756, 525, 240, 0.45),
                new Leg(756, 245, 150, 0.20))),
            new Obstacle(Kind.REMICON, 1000, 182, 760, 182, 160),
            new Obstacle(Kind.REBAR, 980, 540, 980, 170, 190),
            crossing(Kind.REBAR, new Point(410, -170),
                new Leg(410, -110, 70, 0.72), new Leg(870, 835, 555, 0),
                new Leg(1390, 835, 1000, 0), new Leg(1390, -170, 1100, 0), new Leg(410, -170, 1150, 3.1)),
            crossing(Kind.REBAR, new Point(1050, 1035),
                new Leg(1050, 832, 75, 0.62), new Leg(604, -112, 680, 0),
                new Leg(1390, -112, 1150, 0), new Leg(1390, 1035, 1100, 0), new Leg(1050, 1035, 950, 3.8)),
            // 코인 골목: 코인과 윗길 사이를 오르내린다. 아래로 내려간 틈에 코인을 먹어야 한다.
            new Obstacle(Kind.REBAR, new Point(460, 52), List.of(
                new Leg(460, 200, 170, 0.6), new Leg(460, 52, 170, 0.4))),
            // 도착 직전: 통로를 위아래로 쓸고 끝에서 멈춘다. 반대쪽 끝으로 붙어서 지나가야 한다.
            new Obstacle(Kind.REBAR, new Point(1000, 578), List.of(
                new Leg(1000, 668, 120, 0.5), new Leg(1000, 578, 120, 0.5)))));

    private static final List<Stage> ALL = List.of(STAGE_1, STAGE_2);

    private Stages() { }

    static List<Stage> all() {
        return ALL;
    }

    /** 번호(1부터)에 맞는 스테이지. 없으면 null. */
    public static Stage of(int number) {
        return number >= 1 && number <= ALL.size() ? ALL.get(number - 1) : null;
    }

    /** 다음 스테이지. 마지막 스테이지면 null. */
    public static Stage next(Stage stage) {
        return of(stage.number() + 1);
    }

    public static boolean hasNext(Stage stage) {
        return next(stage) != null;
    }

    // ---- 배치 도구 ----

    private static Area tiles(int x, int y, int w, int h) {
        return new Area(x * TILE, y * TILE, w * TILE, h * TILE);
    }

    private static Obstacle spiralRebar(double centerX, double centerY) {
        // 두 바퀴를 도는 동안 궤도가 커졌다 작아진다.
        return curvedRoute(Kind.REBAR, 96, 150, 0.35, phase -> {
            double angle = 4 * Math.PI * phase + Math.PI / 2;
            // 접속 시 좌표를 비교하므로 컴퓨터마다 같은 계산 결과를 사용한다.
            double scale = 0.22 + 0.78 * StrictMath.pow(StrictMath.sin(Math.PI * phase), 2);
            return new Point(centerX + 36 * scale * StrictMath.cos(angle),
                centerY + 116 * scale * StrictMath.sin(angle));
        });
    }

    private static Obstacle figureEightTruck(double centerX, double centerY) {
        return curvedRoute(Kind.REMICON, 64, 180, 0.25, phase -> {
            double angle = 2 * Math.PI * phase - Math.PI / 2;
            return new Point(centerX + 148 * StrictMath.sin(angle), centerY + 26 * StrictMath.sin(2 * angle));
        });
    }

    private static Obstacle weavingTruck() {
        return curvedRoute(Kind.REMICON, 72, 165, 0.30, phase -> {
            double angle = 2 * Math.PI * phase;
            return new Point(510 - 210 * StrictMath.cos(angle), 220 + 26 * StrictMath.sin(3 * angle));
        });
    }

    private static Obstacle curvedRoute(Kind kind, int segments, double speed, double pauseAtStart,
                                        DoubleFunction<Point> path) {
        Point start = path.apply(0);
        List<Leg> legs = new ArrayList<>(segments);
        for (int i = 1; i < segments; i++) {
            legs.add(new Leg(path.apply((double) i / segments), speed, 0));
        }
        legs.add(new Leg(start, speed, pauseAtStart));
        return new Obstacle(kind, start, legs);
    }

    // 첫 경유점에서 경고를 표시하고, 두 번째 구간에서 맵을 가로지른다.
    private static Obstacle crossing(Kind kind, Point start, Leg approach, Leg flight, Leg... outsideReturn) {
        List<Leg> legs = new ArrayList<>();
        legs.add(approach);
        legs.add(flight);
        legs.addAll(List.of(outsideReturn));
        return new Obstacle(kind, start, legs, new Crossing(approach.target(), flight.target()));
    }
}

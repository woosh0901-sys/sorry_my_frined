package game;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.function.DoubleFunction;

/**
 * 스테이지 한 판의 좌표 정보. 단위는 1280×720 화면 기준 px이고 Figma 시안 좌표와 같다.
 * 캐릭터 좌표는 발밑 가운데를 기준으로 한다. 화면과 판정(서버)이 같은 값을 쓴다.
 */
public record Stage(int number, String title, String background, List<Area> paths, Area finish,
                    Point start, List<Point> coins, List<Obstacle> obstacles) {
    public static final int TILE = 40;

    public record Point(double x, double y) { }

    public record Area(double x, double y, double width, double height) {
        public boolean contains(double px, double py) {
            return px >= x && px <= x + width && py >= y && py <= y + height;
        }
    }

    /** 장애물 종류. length·thickness는 이동 방향 기준 충돌 상자 크기다. */
    public enum Kind {
        REMICON("remicon", 0.72, 84, 40, 10),
        REBAR("rebar", 0.68, 96, 22, 7),
        LOG(null, 1, 112, 38, 0);

        public final String sprite;
        public final double scale, length, thickness;
        /** 그림 속 속도선 때문에 몸체가 오른쪽으로 치우친 만큼의 보정값. */
        public final double centerOffset;

        Kind(String sprite, double scale, double length, double thickness, double centerOffset) {
            this.sprite = sprite;
            this.scale = scale;
            this.length = length;
            this.thickness = thickness;
            this.centerOffset = centerOffset;
        }
    }

    /** 목표 지점까지의 속도(px/s)와 도착 후 대기 시간(초). */
    public record Leg(Point target, double speed, double pauseSeconds) {
        public Leg(double x, double y, double speed, double pauseSeconds) {
            this(new Point(x, y), speed, pauseSeconds);
        }

        public Leg {
            Objects.requireNonNull(target);
            if (!Double.isFinite(speed) || speed <= 0 || !Double.isFinite(pauseSeconds) || pauseSeconds < 0) {
                throw new IllegalArgumentException("장애물 속도와 대기 시간을 확인하세요.");
            }
        }
    }

    public record Crossing(Point launch, Point exit) {
        public boolean waitingAt(double x, double y) {
            return launch.x() == x && launch.y() == y;
        }
    }

    /** 출발점으로 돌아오는 경로를 순서대로 반복한다. */
    public record Obstacle(Kind kind, Point start, List<Leg> legs, Crossing crossing) {
        public Obstacle(Kind kind, Point start, List<Leg> legs) {
            this(kind, start, legs, null);
        }

        public Obstacle(Kind kind, double x1, double y1, double x2, double y2, double speed) {
            this(kind, new Point(x1, y1), List.of(new Leg(x2, y2, speed, 0), new Leg(x1, y1, speed, 0)));
        }

        public Obstacle {
            Objects.requireNonNull(kind);
            Objects.requireNonNull(start);
            legs = List.copyOf(legs);
            if (legs.isEmpty() || !legs.get(legs.size() - 1).target().equals(start)) {
                throw new IllegalArgumentException("장애물 경로는 출발점으로 돌아와야 합니다.");
            }
            double cycle = 0;
            Point previous = start;
            for (Leg leg : legs) {
                double distance = Math.hypot(leg.target().x() - previous.x(), leg.target().y() - previous.y());
                double duration = distance / leg.speed();
                if (!Double.isFinite(duration) || duration <= 0) {
                    throw new IllegalArgumentException("연속 경유점은 유효한 서로 다른 좌표여야 합니다.");
                }
                cycle += duration + leg.pauseSeconds();
                previous = leg.target();
            }
            if (!Double.isFinite(cycle)) throw new IllegalArgumentException("장애물 순환 시간이 너무 깁니다.");
        }

        public double x1() { return start.x(); }
        public double y1() { return start.y(); }
        public double x2() { return legs.get(0).target().x(); }
        public double y2() { return legs.get(0).target().y(); }
    }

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

    /** 좌표·장애물 순서·경로가 다른 버전끼리 접속하는 것을 막는다. */
    public static String fingerprint() {
        // record.toString() 대신 필드 순서와 숫자의 바이트 표현을 고정한다.
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             DataOutputStream data = new DataOutputStream(bytes)) {
            data.writeUTF("stage-data-v2");
            data.writeInt(TILE);
            data.writeInt(ALL.size());
            for (Stage stage : ALL) {
                data.writeInt(stage.number());
                data.writeUTF(stage.title());
                data.writeUTF(stage.background());
                data.writeInt(stage.paths().size());
                for (Area area : stage.paths()) writeArea(data, area);
                writeArea(data, stage.finish());
                writePoint(data, stage.start());
                data.writeInt(stage.coins().size());
                for (Point coin : stage.coins()) writePoint(data, coin);
                data.writeInt(stage.obstacles().size());
                for (Obstacle obstacle : stage.obstacles()) {
                    data.writeUTF(obstacle.kind().name());
                    writePoint(data, obstacle.start());
                    data.writeInt(obstacle.legs().size());
                    for (Leg leg : obstacle.legs()) {
                        writePoint(data, leg.target());
                        data.writeDouble(leg.speed());
                        data.writeDouble(leg.pauseSeconds());
                    }
                    data.writeBoolean(obstacle.crossing() != null);
                    if (obstacle.crossing() != null) {
                        writePoint(data, obstacle.crossing().launch());
                        writePoint(data, obstacle.crossing().exit());
                    }
                }
            }
            data.writeInt(Kind.values().length);
            for (Kind kind : Kind.values()) {
                data.writeUTF(kind.name());
                data.writeBoolean(kind.sprite != null);
                if (kind.sprite != null) data.writeUTF(kind.sprite);
                data.writeDouble(kind.scale);
                data.writeDouble(kind.length);
                data.writeDouble(kind.thickness);
                data.writeDouble(kind.centerOffset);
            }
            data.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("스테이지 버전을 확인할 수 없습니다.", ex);
        }
    }

    private static void writePoint(DataOutputStream data, Point point) throws IOException {
        data.writeDouble(point.x());
        data.writeDouble(point.y());
    }

    private static void writeArea(DataOutputStream data, Area area) throws IOException {
        data.writeDouble(area.x());
        data.writeDouble(area.y());
        data.writeDouble(area.width());
        data.writeDouble(area.height());
    }

    /** 번호에 맞는 스테이지. 없으면 null. */
    public static Stage of(int number) {
        return number >= 1 && number <= ALL.size() ? ALL.get(number - 1) : null;
    }
}

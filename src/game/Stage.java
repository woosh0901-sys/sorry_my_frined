package game;

import java.util.List;
import java.util.Objects;

/**
 * 스테이지 한 판의 좌표 정보. 단위는 1280×720 화면 기준 px이고 Figma 시안 좌표와 같다.
 * 캐릭터 좌표는 발밑 가운데를 기준으로 한다. 화면과 판정(서버)이 같은 값을 쓴다.
 * 실제 스테이지 배치는 {@link Stages}에 있다.
 */
public record Stage(int number, String title, String background, List<Area> paths, Area finish,
                    Point start, List<Point> coins, List<Obstacle> obstacles) {
    public record Point(double x, double y) { }

    public record Area(double x, double y, double width, double height) {
        public boolean contains(double px, double py) {
            return px >= x && px <= x + width && py >= y && py <= y + height;
        }
    }

    /** 장애물 종류. length·thickness는 이동 방향 기준 충돌 상자 크기다. */
    public enum Kind {
        REMICON("remicon", 0.72, 84, 40, 10, false),
        REBAR("rebar", 0.68, 96, 22, 7, true),
        /** 통나무는 PNG 없이 도형으로 그린다. */
        LOG(null, 1, 112, 38, 0, true);

        private final String sprite;
        private final double scale, length, thickness, centerOffset;
        private final boolean rotates;

        Kind(String sprite, double scale, double length, double thickness, double centerOffset, boolean rotates) {
            this.sprite = sprite;
            this.scale = scale;
            this.length = length;
            this.thickness = thickness;
            this.centerOffset = centerOffset;
            this.rotates = rotates;
        }

        public String sprite() { return sprite; }
        public double scale() { return scale; }
        public double length() { return length; }
        public double thickness() { return thickness; }
        /** 그림 속 속도선 때문에 몸체가 오른쪽으로 치우친 만큼의 보정값. */
        public double centerOffset() { return centerOffset; }
        /** 이동 방향으로 회전하는지 여부. 레미콘만 수평을 유지한다. 그림과 충돌 판정이 함께 따른다. */
        public boolean rotates() { return rotates; }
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

    /** 화면을 가로지르는 구간. launch에서 기다리는 동안 exit까지 경고선을 보여 준다. */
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
}

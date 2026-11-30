package game;

import java.util.ArrayList;
import java.util.List;

/** 경유점 사이를 이동하고 도착 지점에서는 지정된 시간 동안 정지한다. */
final class ObstacleMotion {
    private record Segment(Stage.Point from, Stage.Point to, double travelSeconds, double pauseSeconds) { }

    private final List<Segment> segments;
    private final double cycleSeconds;
    private double time;
    private double x;
    private double y;
    private double headingX;
    private double headingY;

    ObstacleMotion(Stage.Obstacle obstacle) {
        segments = new ArrayList<>(obstacle.legs().size());
        Stage.Point from = obstacle.start();
        double seconds = 0;
        for (Stage.Leg leg : obstacle.legs()) {
            Stage.Point to = leg.target();
            double travel = Math.hypot(to.x() - from.x(), to.y() - from.y()) / leg.speed();
            segments.add(new Segment(from, to, travel, leg.pauseSeconds()));
            seconds += travel + leg.pauseSeconds();
            from = to;
        }
        cycleSeconds = seconds;
        x = obstacle.x1();
        y = obstacle.y1();
        updateHeading(obstacle.x2() - x, obstacle.y2() - y);
    }

    void step(double dt) {
        time = (time + dt) % cycleSeconds;
        double remaining = time;
        for (Segment segment : segments) {
            if (remaining < segment.travelSeconds()) {
                double progress = remaining / segment.travelSeconds();
                setPosition(segment.from().x() + (segment.to().x() - segment.from().x()) * progress,
                    segment.from().y() + (segment.to().y() - segment.from().y()) * progress);
                return;
            }
            remaining -= segment.travelSeconds();
            if (remaining < segment.pauseSeconds()) {
                setPosition(segment.to().x(), segment.to().y());
                return;
            }
            remaining -= segment.pauseSeconds();
        }
        Segment last = segments.get(segments.size() - 1);
        setPosition(last.to().x(), last.to().y());
    }

    private void setPosition(double nextX, double nextY) {
        double dx = nextX - x;
        double dy = nextY - y;
        // 화면도 위치 변화로 방향을 추정한다. 멈춰 있을 때는 마지막 방향을 유지한다.
        if (Math.hypot(dx, dy) > 0.01) updateHeading(dx, dy);
        x = nextX;
        y = nextY;
    }

    private void updateHeading(double dx, double dy) {
        double length = Math.hypot(dx, dy);
        headingX = dx / length;
        headingY = dy / length;
    }

    double x() { return x; }
    double y() { return y; }
    double headingX() { return headingX; }
    double headingY() { return headingY; }
}

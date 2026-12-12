package game;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 스테이지 데이터의 해시. 좌표·장애물 순서·경로가 다른 버전끼리 접속하는 것을 막는다.
 * record.toString()은 실행 환경에 따라 달라질 수 있어, 필드 순서와 숫자의 바이트 표현을 직접 고정한다.
 */
public final class StageFingerprint {
    /** 아래에서 기록하는 순서나 항목을 바꾸면 함께 올린다. */
    private static final String FORMAT_VERSION = "stage-data-v3";

    private StageFingerprint() { }

    public static String compute() {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             DataOutputStream data = new DataOutputStream(bytes)) {
            data.writeUTF(FORMAT_VERSION);
            data.writeInt(Stages.TILE);
            data.writeInt(Stages.all().size());
            for (Stage stage : Stages.all()) writeStage(data, stage);
            data.writeInt(Stage.Kind.values().length);
            for (Stage.Kind kind : Stage.Kind.values()) writeKind(data, kind);
            data.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("스테이지 버전을 확인할 수 없습니다.", ex);
        }
    }

    private static void writeStage(DataOutputStream data, Stage stage) throws IOException {
        data.writeInt(stage.number());
        data.writeUTF(stage.title());
        data.writeUTF(stage.background());
        data.writeInt(stage.paths().size());
        for (Stage.Area area : stage.paths()) writeArea(data, area);
        writeArea(data, stage.finish());
        writePoint(data, stage.start());
        data.writeInt(stage.coins().size());
        for (Stage.Point coin : stage.coins()) writePoint(data, coin);
        data.writeInt(stage.obstacles().size());
        for (Stage.Obstacle obstacle : stage.obstacles()) writeObstacle(data, obstacle);
    }

    private static void writeObstacle(DataOutputStream data, Stage.Obstacle obstacle) throws IOException {
        data.writeUTF(obstacle.kind().name());
        writePoint(data, obstacle.start());
        data.writeInt(obstacle.legs().size());
        for (Stage.Leg leg : obstacle.legs()) {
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

    private static void writeKind(DataOutputStream data, Stage.Kind kind) throws IOException {
        data.writeUTF(kind.name());
        data.writeBoolean(kind.sprite() != null);
        if (kind.sprite() != null) data.writeUTF(kind.sprite());
        data.writeDouble(kind.scale());
        data.writeDouble(kind.length());
        data.writeDouble(kind.thickness());
        data.writeDouble(kind.centerOffset());
        data.writeBoolean(kind.rotates());
    }

    private static void writeArea(DataOutputStream data, Stage.Area area) throws IOException {
        data.writeDouble(area.x());
        data.writeDouble(area.y());
        data.writeDouble(area.width());
        data.writeDouble(area.height());
    }

    private static void writePoint(DataOutputStream data, Stage.Point point) throws IOException {
        data.writeDouble(point.x());
        data.writeDouble(point.y());
    }
}

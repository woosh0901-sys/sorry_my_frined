package ui;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

/** 클래스패스의 PNG를 읽는다. 여러 화면이 같은 그림을 쓰므로 한 번 읽은 그림은 다시 읽지 않는다. */
public final class ImageAssets {
    private static final Map<String, BufferedImage> CACHE = new ConcurrentHashMap<>();

    private ImageAssets() { }

    /** resources/images 아래의 그림. 예: {@code load("game/coin")} */
    public static BufferedImage load(String name) {
        return CACHE.computeIfAbsent(name, ImageAssets::read);
    }

    private static BufferedImage read(String name) {
        String path = "/images/" + name + ".png";
        try (InputStream stream = ImageAssets.class.getResourceAsStream(path)) {
            if (stream == null) throw new IllegalStateException("이미지 파일이 없습니다: " + path);
            BufferedImage image = ImageIO.read(stream);
            if (image == null) throw new IllegalStateException("PNG 형식이 아닙니다: " + path);
            return image;
        } catch (IOException ex) {
            throw new IllegalStateException("이미지를 읽을 수 없습니다: " + path, ex);
        }
    }
}

package main;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import ui.ImageAssets;
import ui.ScaledPanel;
import ui.Theme;

/** 메인 메뉴와 입력 화면이 함께 쓰는 배경(등굣길과 상상부기). 배치는 Figma "Main Menu v2 – 등굣길"을 따른다. */
final class MenuBackdrop {
    // 배경 PNG는 2배로 내보내 1280×720에 맞춰 그린다.
    private final BufferedImage background = ImageAssets.load("menu-bg");
    private final BufferedImage bugi = ImageAssets.load("game/bugi-down");

    void paint(Graphics2D g) {
        g.drawImage(background, 0, 0, ScaledPanel.WIDTH, ScaledPanel.HEIGHT, null);
        g.setColor(Theme.withAlpha(Theme.OUTLINE, 51));
        g.fillOval(893, 676, 74, 14);
        g.drawImage(bugi, 883, 524, 94, 160, null);
    }
}

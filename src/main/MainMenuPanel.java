package main;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.swing.KeyStroke;
import ui.ImageAssets;
import ui.KeyBindings;
import ui.ScaledPanel;

/** 메인 메뉴. 버튼을 보여 주기만 하고, 누른 뒤의 동작은 Actions로 전달한다. */
@SuppressWarnings("serial")
final class MainMenuPanel extends ScaledPanel {
    interface Actions {
        void createRoom();
        void joinRoom();
        void howToPlay();
        void settings();
        void exit();
    }

    private final MenuBackdrop backdrop = new MenuBackdrop();
    private final BufferedImage keys = ImageAssets.load("wasd");
    private final BufferedImage title = ImageAssets.load("title");
    private final BufferedImage footer = ImageAssets.load("footer");

    MainMenuPanel(Actions actions) {
        setBackground(new Color(0xF2F7F0));
        addButton("create-room", "방 만들기", 486, 267, 308, 63, actions::createRoom);
        addButton("join-room", "참여하기", 486, 341, 308, 63, actions::joinRoom);
        addButton("how-to-play", "게임 방법", 486, 415, 308, 63, actions::howToPlay);
        addButton("exit", "게임 종료", 486, 489, 308, 63, actions::exit);
        addButton("settings", "설정", 1170, 22, 92, 40, actions::settings);
        KeyBindings.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, KeyStroke.getKeyStroke("ESCAPE"),
            "exit", actions::exit);
    }

    private void addButton(String asset, String label, int x, int y, int w, int h, Runnable action) {
        ImageButton button = place(new ImageButton(ImageAssets.load(asset), label), x, y, w, h);
        button.addActionListener(event -> action.run());
    }

    @Override protected void paintScene(Graphics2D g) {
        backdrop.paint(g);
        g.drawImage(keys, 676, 548, null);
        g.drawImage(title, 330, 61, 620, 168, null);
        g.drawImage(footer, (WIDTH - footer.getWidth()) / 2, 689, null);
    }
}

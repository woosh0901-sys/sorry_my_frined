package main;

import java.awt.Color;
import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.awt.event.ActionEvent;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.KeyStroke;
import ui.CardButton;
import ui.RoundField;
import ui.ScaledPanel;
import ui.Theme;

/** 방 만들기·참여하기 입력 화면. 메인 메뉴 배경을 어둡게 깔고 그 위에 입력 카드를 띄운다 (Figma "방 만들기/참여하기 – 등굣길"). */
@SuppressWarnings("serial")
final class RoomFormPanel extends ScaledPanel {
    // 입력값 검사와 접속은 Main에서 하고, 결과는 showError()와 setBusy()로 돌려받는다.
    interface Actions {
        void submit(String nickname, String address, String port);
        void cancel();
    }

    private static final double CARD_WIDTH = 463, PAD = 36, FIELD_STEP = 94, FIELD_HEIGHT = 48;
    private final BufferedImage background = ImageAssets.load("menu-bg");
    private final BufferedImage bugi = ImageAssets.load("game/bugi-down");
    private final boolean host;
    private final RoundField nickname = new RoundField("", "1~20자로 입력", 19);
    private final RoundField address = new RoundField("127.0.0.1", "예: 192.168.0.12", 19);
    private final RoundField port;
    private final List<RoundField> fields;
    private final CardButton cancel, confirm;
    private final double cardX, cardY, cardHeight;
    private String error;

    RoomFormPanel(boolean host, int defaultPort, Actions actions) {
        this.host = host;
        port = new RoundField(String.valueOf(defaultPort), null, 19);
        fields = host ? List.of(nickname, port) : List.of(nickname, address, port);
        cardHeight = 30 + 68 + 18 + fields.size() * FIELD_STEP + 24 + 58 + 30;
        cardX = (WIDTH - CARD_WIDTH) / 2;
        cardY = (HEIGHT - cardHeight) / 2;
        for (int i = 0; i < fields.size(); i++) {
            place(fields.get(i), cardX + PAD, fieldTop(i), CARD_WIDTH - PAD * 2, FIELD_HEIGHT);
        }
        double buttonY = cardY + cardHeight - 30 - 58;
        cancel = place(new CardButton("취소", false, 20), cardX + PAD, buttonY, 184, 58);
        confirm = place(new CardButton(host ? "만들기" : "참여하기", true, 20), cardX + CARD_WIDTH - PAD - 184, buttonY, 184, 58);

        Runnable submit = () -> {
            if (confirm.isEnabled()) actions.submit(nickname.getText().strip(), address.getText().strip(), port.getText().strip());
        };
        cancel.addActionListener(event -> actions.cancel());
        confirm.addActionListener(event -> submit.run());
        fields.forEach(field -> field.addActionListener(event -> submit.run()));
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke("ESCAPE"), "cancel");
        getActionMap().put("cancel", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { if (cancel.isEnabled()) actions.cancel(); }
        });
    }

    private double fieldTop(int index) {
        return cardY + 30 + 68 + 18 + 28 + index * FIELD_STEP;
    }

    void showError(String message) {
        error = message;
        repaint();
    }

    // 접속하는 동안에는 입력과 버튼을 잠근다.
    void setBusy(boolean busy) {
        fields.forEach(field -> field.setEnabled(!busy));
        cancel.setEnabled(!busy);
        confirm.setEnabled(!busy);
        confirm.setText(busy ? "연결 중…" : host ? "만들기" : "참여하기");
        if (busy) error = null;
        repaint();
    }

    @Override public void addNotify() {
        super.addNotify();
        EventQueue.invokeLater(nickname::requestFocusInWindow);
    }

    @Override protected void paintScene(Graphics2D g) {
        g.drawImage(background, 0, 0, WIDTH, HEIGHT, null);
        g.setColor(new Color(47, 74, 69, 51));
        g.fillOval(893, 676, 74, 14);
        g.drawImage(bugi, 883, 524, 94, 160, null);
        g.setColor(new Color(47, 74, 69, 115));
        g.fillRect(0, 0, WIDTH, HEIGHT);

        Theme.card(g, cardX, cardY, CARD_WIDTH, cardHeight, 28, Theme.CREAM, 6, 3.5f);
        double center = WIDTH / 2.0;
        Theme.centered(g, host ? "방 만들기" : "참여하기", 34, Theme.OUTLINE, center, cardY + 51);
        Theme.centered(g, host ? "방을 열고 친구에게 주소와 포트를 알려 주세요" : "방장에게 받은 주소와 포트를 입력하세요",
            16, Theme.TEAL, center, cardY + 88);
        List<String> labels = host ? List.of("닉네임", "포트") : List.of("닉네임", "방 주소", "포트");
        for (int i = 0; i < labels.size(); i++) {
            Theme.text(g, labels.get(i), 17, Theme.TEAL, cardX + PAD, fieldTop(i) - 16);
        }
        if (error != null) {
            double y = fieldTop(fields.size() - 1) + FIELD_HEIGHT + 15;
            Theme.centered(g, error, 15, Theme.ERROR, center, y);
        }
    }
}

package main;

import java.awt.EventQueue;
import java.awt.Graphics2D;
import java.util.List;
import javax.swing.KeyStroke;
import protocol.JoinError;
import protocol.Protocol;
import ui.CardButton;
import ui.KeyBindings;
import ui.RoundField;
import ui.ScaledPanel;
import ui.Theme;

/**
 * 방 만들기·참여하기 입력 화면. 메인 메뉴 배경을 어둡게 깔고 그 위에 입력 카드를 띄운다.
 * 입력값을 검사해 올바를 때만 Actions로 넘긴다. 배치는 Figma "방 만들기/참여하기 – 등굣길"을 따른다.
 */
@SuppressWarnings("serial")
final class RoomFormPanel extends ScaledPanel {
    /** 접속은 밖에서 하고, 결과는 form의 setBusy()와 showError()로 돌려준다. */
    interface Actions {
        void submit(RoomRequest request, RoomFormPanel form);
        void cancel();
    }

    private record LabeledField(String label, RoundField input) { }

    private static final double CARD_WIDTH = 463, PADDING_X = 36, PADDING_Y = 30;
    private static final double HEADER_HEIGHT = 86, ERROR_HEIGHT = 24;
    private static final double LABEL_HEIGHT = 28, FIELD_HEIGHT = 48, FIELD_STEP = 94;
    private static final double BUTTON_WIDTH = 184, BUTTON_HEIGHT = 58;

    private final boolean host;
    private final Actions actions;
    private final MenuBackdrop backdrop = new MenuBackdrop();
    private final RoundField nickname = new RoundField("", "1~20자로 입력", 19);
    private final RoundField address = new RoundField("127.0.0.1", "예: 192.168.0.12", 19);
    private final RoundField port = new RoundField(String.valueOf(Protocol.DEFAULT_PORT), null, 19);
    private final List<LabeledField> fields;
    private final CardButton cancel, confirm;
    private final double cardX, cardY, cardHeight;
    /** 카드 아래쪽에 보여 줄 안내. 없으면 null. */
    private String error;

    RoomFormPanel(boolean host, Actions actions) {
        this.host = host;
        this.actions = actions;
        LabeledField nicknameField = new LabeledField("닉네임", nickname);
        LabeledField addressField = new LabeledField("방 주소", address);
        LabeledField portField = new LabeledField("포트", port);
        fields = host ? List.of(nicknameField, portField) : List.of(nicknameField, addressField, portField);

        cardHeight = PADDING_Y + HEADER_HEIGHT + fields.size() * FIELD_STEP + ERROR_HEIGHT + BUTTON_HEIGHT + PADDING_Y;
        cardX = (WIDTH - CARD_WIDTH) / 2;
        cardY = (HEIGHT - cardHeight) / 2;
        for (int i = 0; i < fields.size(); i++) {
            RoundField input = fields.get(i).input();
            place(input, cardX + PADDING_X, fieldTop(i), CARD_WIDTH - PADDING_X * 2, FIELD_HEIGHT);
            input.addActionListener(event -> submit());
        }
        double buttonY = cardY + cardHeight - PADDING_Y - BUTTON_HEIGHT;
        cancel = place(new CardButton("취소", false, 20), cardX + PADDING_X, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT);
        confirm = place(new CardButton(title(), true, 20),
            cardX + CARD_WIDTH - PADDING_X - BUTTON_WIDTH, buttonY, BUTTON_WIDTH, BUTTON_HEIGHT);
        cancel.addActionListener(event -> actions.cancel());
        confirm.addActionListener(event -> submit());
        KeyBindings.bind(this, WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, KeyStroke.getKeyStroke("ESCAPE"), "cancel", () -> {
            if (cancel.isEnabled()) actions.cancel();
        });
    }

    private String title() {
        return host ? "만들기" : "참여하기";
    }

    private double fieldTop(int index) {
        return cardY + PADDING_Y + HEADER_HEIGHT + LABEL_HEIGHT + index * FIELD_STEP;
    }

    private void submit() {
        if (!confirm.isEnabled()) return;
        try {
            actions.submit(readRequest(), this);
        } catch (IllegalArgumentException ex) {
            showError(ex.getMessage());
        }
    }

    private RoomRequest readRequest() {
        String name = nickname.getText().strip(), roomAddress = address.getText().strip();
        if (!Protocol.isValidName(name)) throw new IllegalArgumentException(JoinError.INVALID_NAME.description());
        if (!host && roomAddress.isEmpty()) throw new IllegalArgumentException("방 주소를 입력하세요.");
        return new RoomRequest(host, name, roomAddress, Protocol.parsePort(port.getText()));
    }

    void showError(String message) {
        error = message;
        repaint();
    }

    /** 접속하는 동안에는 입력과 버튼을 잠근다. */
    void setBusy(boolean busy) {
        fields.forEach(field -> field.input().setEnabled(!busy));
        cancel.setEnabled(!busy);
        confirm.setEnabled(!busy);
        confirm.setText(busy ? "연결 중…" : title());
        if (busy) error = null;
        repaint();
    }

    @Override public void addNotify() {
        super.addNotify();
        EventQueue.invokeLater(nickname::requestFocusInWindow);
    }

    @Override protected void paintScene(Graphics2D g) {
        backdrop.paint(g);
        g.setColor(Theme.withAlpha(Theme.OUTLINE, 115));
        g.fillRect(0, 0, WIDTH, HEIGHT);

        Theme.card(g, cardX, cardY, CARD_WIDTH, cardHeight, 28, Theme.CREAM, 6, 3.5f);
        double center = WIDTH / 2.0;
        Theme.centered(g, host ? "방 만들기" : "참여하기", 34, Theme.OUTLINE, center, cardY + 51);
        Theme.centered(g, host ? "방을 열고 친구에게 주소와 포트를 알려 주세요" : "방장에게 받은 주소와 포트를 입력하세요",
            16, Theme.TEAL, center, cardY + 88);
        for (int i = 0; i < fields.size(); i++) {
            Theme.text(g, fields.get(i).label(), 17, Theme.TEAL, cardX + PADDING_X, fieldTop(i) - 16);
        }
        if (error != null) {
            double y = fieldTop(fields.size() - 1) + FIELD_HEIGHT + 15;
            Theme.centered(g, error, 15, Theme.ERROR, center, y);
        }
    }
}

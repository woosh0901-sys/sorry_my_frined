package ui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import javax.swing.JButton;
import javax.swing.KeyStroke;

/** 기본 버튼 모양을 지우고 직접 그리는 버튼의 공통 설정. 동작(클릭, Enter, 포커스)은 JButton에 맡긴다. */
@SuppressWarnings("serial")
public abstract class FlatButton extends JButton {
    protected static final Color FOCUS_RING = new Color(0xDC9853);

    protected FlatButton(String label) {
        super(label);
        getAccessibleContext().setAccessibleName(label);
        setBorderPainted(false);
        setContentAreaFilled(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        KeyBindings.bind(this, WHEN_FOCUSED, KeyStroke.getKeyStroke("ENTER"), "activate", this::doClick);
        getModel().addChangeListener(event -> repaint());
        addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) { repaint(); }
            @Override public void focusLost(FocusEvent event) { repaint(); }
        });
    }

    /** 마우스나 키로 눌린 채 버튼 위에 있는 상태. */
    protected final boolean isHeldDown() {
        return getModel().isArmed() && getModel().isPressed();
    }
}

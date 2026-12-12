package ui;

import java.awt.event.ActionEvent;
import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.KeyStroke;

/** Swing의 InputMap·ActionMap 등록을 한 줄로 줄인다. */
public final class KeyBindings {
    private KeyBindings() { }

    /** condition은 JComponent.WHEN_FOCUSED처럼 키를 받을 범위이고, name은 컴포넌트 안에서 겹치지 않아야 한다. */
    @SuppressWarnings("serial")
    public static void bind(JComponent target, int condition, KeyStroke stroke, String name, Runnable action) {
        target.getInputMap(condition).put(stroke, name);
        target.getActionMap().put(name, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { action.run(); }
        });
    }
}

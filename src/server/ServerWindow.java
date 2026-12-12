package server;

import java.awt.BorderLayout;
import java.awt.EventQueue;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import protocol.Protocol;

/** 서버만 따로 실행할 때 쓰는 창. 포트를 정해 서버를 열고 기록을 보여 준다. 창을 닫으면 서버도 닫힌다. */
@SuppressWarnings("serial")
final class ServerWindow extends JFrame {
    private final JTextArea messages = new JTextArea(14, 32);
    private final JTextField port = new JTextField(String.valueOf(Protocol.DEFAULT_PORT), 6);
    private final JButton start = new JButton("서버 시작");
    /** 시작하기 전에는 null. */
    private JavaChatServer server;

    private ServerWindow() {
        super("채팅 서버");
        messages.setEditable(false);
        start.addActionListener(event -> startServer());
        JPanel controls = new JPanel();
        controls.add(new JLabel("포트"));
        controls.add(port);
        controls.add(start);
        add(new JScrollPane(messages), BorderLayout.CENTER);
        add(controls, BorderLayout.SOUTH);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) {
                if (server != null) server.close();
            }
        });
        pack();
        setLocationByPlatform(true);
    }

    static void open() {
        EventQueue.invokeLater(() -> new ServerWindow().setVisible(true));
    }

    private void startServer() {
        try {
            // 기록은 서버 스레드에서 오므로 Swing 스레드로 넘겨 표시한다.
            server = new JavaChatServer(Protocol.parsePort(port.getText()),
                message -> EventQueue.invokeLater(() -> append(message)));
            start.setEnabled(false);
            port.setEditable(false);
        } catch (IllegalArgumentException | IOException ex) {
            append("서버를 시작할 수 없습니다. " + ex.getMessage());
        }
    }

    private void append(String message) {
        messages.append(message + "\n");
    }
}

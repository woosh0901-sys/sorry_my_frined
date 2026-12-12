package protocol;

import java.util.StringJoiner;

/**
 * 받은 명령 한 줄을 공백으로 나눠 읽는다. 값이 모자라거나 숫자가 아니면 IllegalArgumentException을 던지므로,
 * 받는 쪽은 한곳에서 잡아 잘못된 메시지를 무시할 수 있다.
 */
public final class Message {
    private static final String SEPARATOR = " ";

    private final String raw;
    private final String[] fields;

    private Message(String raw) {
        this.raw = raw;
        fields = raw.split(SEPARATOR, -1);
    }

    public static Message parse(String raw) {
        return new Message(raw);
    }

    /** 명령과 값을 규약에 맞는 한 줄로 합친다. 예: {@code format("/POS", 1.0, 2.0)} → {@code "/POS 1.0 2.0"} */
    public static String format(String command, Object... values) {
        StringJoiner line = new StringJoiner(SEPARATOR).add(command);
        for (Object value : values) line.add(String.valueOf(value));
        return line.toString();
    }

    public String command() {
        return fields[0];
    }

    /** 명령 뒤에 붙은 값의 개수. */
    public int valueCount() {
        return fields.length - 1;
    }

    /** index번째 값(0부터). */
    public String text(int index) {
        if (index < 0 || index >= valueCount()) {
            throw new IllegalArgumentException("메시지에 값이 부족합니다: " + raw);
        }
        return fields[index + 1];
    }

    public int integer(int index) {
        return Integer.parseInt(text(index));
    }

    public long longInteger(int index) {
        return Long.parseLong(text(index));
    }

    public double decimal(int index) {
        return Double.parseDouble(text(index));
    }

    /** index번째 값부터 끝까지. 공백이 들어갈 수 있는 닉네임은 항상 마지막에 두고 이 메서드로 읽는다. */
    public String rest(int index) {
        text(index);
        return raw.split(SEPARATOR, index + 2)[index + 1];
    }
}

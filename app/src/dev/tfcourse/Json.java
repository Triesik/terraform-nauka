package dev.tfcourse;

import java.util.List;
import java.util.StringJoiner;

final class Json {

    private Json() {
    }

    static String object(Object... keyValues) {
        StringJoiner joiner = new StringJoiner(",", "{", "}");
        for (int i = 0; i < keyValues.length; i += 2) {
            joiner.add(quote(keyValues[i].toString()) + ":" + value(keyValues[i + 1]));
        }
        return joiner.toString();
    }

    static String array(List<String> serializedValues) {
        return "[" + String.join(",", serializedValues) + "]";
    }

    private static String value(Object v) {
        if (v == null) return "null";
        if (v instanceof Number || v instanceof Boolean) return v.toString();
        return quote(v.toString());
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append("\\u%04x".formatted((int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }
}

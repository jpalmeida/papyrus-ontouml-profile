package org.example.ontouml.validation.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The little JSON this bundle needs for the rule inventory and its overlay: objects, arrays,
 * strings, numbers, booleans and null, read into maps and lists and written back with stable
 * formatting. Kept here so that the validation core has no dependency beyond EMF, UML2, OCL and
 * Epsilon.
 */
final class Json {
    private final String text;
    private int position;

    private Json(String text) {
        this.text = text;
    }

    static Object parse(String text) {
        var json = new Json(text);
        Object value = json.value();
        json.whitespace();
        if (json.position != text.length()) {
            throw json.error("Unexpected text after the JSON value");
        }
        return value;
    }

    private Object value() {
        whitespace();
        if (position >= text.length()) {
            throw error("Unexpected end of JSON");
        }
        char next = text.charAt(position);
        switch (next) {
            case '{':
                return object();
            case '[':
                return array();
            case '"':
                return string();
            default:
                if (text.startsWith("true", position)) {
                    position += 4;
                    return Boolean.TRUE;
                }
                if (text.startsWith("false", position)) {
                    position += 5;
                    return Boolean.FALSE;
                }
                if (text.startsWith("null", position)) {
                    position += 4;
                    return null;
                }
                return number();
        }
    }

    private Map<String, Object> object() {
        var object = new LinkedHashMap<String, Object>();
        position++;
        whitespace();
        if (peek('}')) {
            position++;
            return object;
        }
        while (true) {
            whitespace();
            if (!peek('"')) {
                throw error("Expected a member name");
            }
            String name = string();
            whitespace();
            expect(':');
            if (object.containsKey(name)) {
                throw error("Duplicate member " + name);
            }
            object.put(name, value());
            whitespace();
            if (peek(',')) {
                position++;
            } else {
                expect('}');
                return object;
            }
        }
    }

    private List<Object> array() {
        var array = new ArrayList<Object>();
        position++;
        whitespace();
        if (peek(']')) {
            position++;
            return array;
        }
        while (true) {
            array.add(value());
            whitespace();
            if (peek(',')) {
                position++;
            } else {
                expect(']');
                return array;
            }
        }
    }

    private String string() {
        expect('"');
        var builder = new StringBuilder();
        while (position < text.length()) {
            char next = text.charAt(position++);
            if (next == '"') {
                return builder.toString();
            }
            if (next != '\\') {
                builder.append(next);
                continue;
            }
            char escaped = text.charAt(position++);
            switch (escaped) {
                case 'n' -> builder.append('\n');
                case 't' -> builder.append('\t');
                case 'r' -> builder.append('\r');
                case 'b' -> builder.append('\b');
                case 'f' -> builder.append('\f');
                case 'u' -> {
                    builder.append((char) Integer.parseInt(text.substring(position, position + 4), 16));
                    position += 4;
                }
                default -> builder.append(escaped);
            }
        }
        throw error("Unterminated string");
    }

    private Number number() {
        int start = position;
        while (position < text.length() && "+-0123456789.eE".indexOf(text.charAt(position)) >= 0) {
            position++;
        }
        if (start == position) {
            throw error("Unexpected character '" + text.charAt(position) + "'");
        }
        String literal = text.substring(start, position);
        return literal.matches("-?\\d+") ? (Number) Long.valueOf(literal) : (Number) Double.valueOf(literal);
    }

    private void whitespace() {
        while (position < text.length() && Character.isWhitespace(text.charAt(position))) {
            position++;
        }
    }

    private boolean peek(char expected) {
        return position < text.length() && text.charAt(position) == expected;
    }

    private void expect(char expected) {
        if (!peek(expected)) {
            throw error("Expected '" + expected + "'");
        }
        position++;
    }

    private IllegalArgumentException error(String message) {
        int line = 1;
        for (int index = 0; index < Math.min(position, text.length()); index++) {
            if (text.charAt(index) == '\n') {
                line++;
            }
        }
        return new IllegalArgumentException(message + " at line " + line);
    }

    /** Writes a value with two-space indentation; maps keep their order. */
    static String write(Object value) {
        var builder = new StringBuilder();
        write(value, builder, "");
        return builder.append('\n').toString();
    }

    private static void write(Object value, StringBuilder out, String indent) {
        if (value instanceof Map<?, ?> map) {
            if (map.isEmpty()) {
                out.append("{}");
                return;
            }
            out.append("{\n");
            int index = 0;
            for (var entry : map.entrySet()) {
                out.append(indent).append("  ");
                quote(String.valueOf(entry.getKey()), out);
                out.append(": ");
                write(entry.getValue(), out, indent + "  ");
                out.append(++index < map.size() ? ",\n" : "\n");
            }
            out.append(indent).append('}');
        } else if (value instanceof List<?> list) {
            if (list.isEmpty()) {
                out.append("[]");
                return;
            }
            boolean simple = list.stream().noneMatch(item -> item instanceof Map || item instanceof List);
            if (simple) {
                out.append('[');
                for (int index = 0; index < list.size(); index++) {
                    write(list.get(index), out, indent);
                    if (index + 1 < list.size()) {
                        out.append(", ");
                    }
                }
                out.append(']');
                return;
            }
            out.append("[\n");
            for (int index = 0; index < list.size(); index++) {
                out.append(indent).append("  ");
                write(list.get(index), out, indent + "  ");
                out.append(index + 1 < list.size() ? ",\n" : "\n");
            }
            out.append(indent).append(']');
        } else if (value instanceof String string) {
            quote(string, out);
        } else {
            out.append(value);
        }
    }

    private static void quote(String value, StringBuilder out) {
        out.append('"');
        for (char next : value.toCharArray()) {
            switch (next) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\t' -> out.append("\\t");
                case '\r' -> out.append("\\r");
                default -> {
                    if (next < 0x20) {
                        out.append(String.format("\\u%04x", (int) next));
                    } else {
                        out.append(next);
                    }
                }
            }
        }
        out.append('"');
    }
}

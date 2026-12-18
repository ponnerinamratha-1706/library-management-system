package com.library.api;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Json {
    private Json() {
    }

    static Object parse(String input) {
        Parser parser = new Parser(input);
        Object value = parser.value();
        parser.whitespace();
        if (!parser.finished()) {
            throw new IllegalArgumentException("Unexpected content after JSON value");
        }
        return value;
    }

    static String stringify(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof String text) {
            return quote(text);
        }
        if (value instanceof java.time.temporal.TemporalAccessor || value instanceof Enum<?>) {
            return quote(value.toString());
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        if (value.getClass().isRecord()) {
            Map<String, Object> properties = new LinkedHashMap<>();
            try {
                for (java.lang.reflect.RecordComponent component : value.getClass().getRecordComponents()) {
                    properties.put(component.getName(), component.getAccessor().invoke(value));
                }
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException("Unable to serialize record " + value.getClass().getName(), exception);
            }
            return stringify(properties);
        }
        if (value instanceof Map<?, ?> map) {
            List<String> entries = new ArrayList<>();
            map.forEach((key, item) -> entries.add(quote(String.valueOf(key)) + ":" + stringify(item)));
            return "{" + String.join(",", entries) + "}";
        }
        if (value instanceof Iterable<?> values) {
            List<String> items = new ArrayList<>();
            values.forEach(item -> items.add(stringify(item)));
            return "[" + String.join(",", items) + "]";
        }
        throw new IllegalArgumentException("Unsupported JSON value: " + value.getClass().getName());
    }

    private static String quote(String text) {
        StringBuilder result = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            switch (character) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                case '\b' -> result.append("\\b");
                case '\f' -> result.append("\\f");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");
                default -> {
                    if (character < 0x20) {
                        result.append(String.format("\\u%04x", (int) character));
                    } else {
                        result.append(character);
                    }
                }
            }
        }
        return result.append('"').toString();
    }

    private static final class Parser {
        private final String input;
        private int index;

        private Parser(String input) {
            this.input = input;
        }

        private Object value() {
            whitespace();
            if (finished()) {
                throw invalid();
            }
            return switch (input.charAt(index)) {
                case '{' -> object();
                case '[' -> array();
                case '"' -> string();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> number();
            };
        }

        private Map<String, Object> object() {
            index++;
            Map<String, Object> result = new LinkedHashMap<>();
            whitespace();
            if (consume('}')) {
                return result;
            }
            do {
                whitespace();
                if (finished() || input.charAt(index) != '"') {
                    throw invalid();
                }
                String key = string();
                whitespace();
                expect(':');
                result.put(key, value());
                whitespace();
            } while (consume(','));
            expect('}');
            return result;
        }

        private List<Object> array() {
            index++;
            List<Object> result = new ArrayList<>();
            whitespace();
            if (consume(']')) {
                return result;
            }
            do {
                result.add(value());
                whitespace();
            } while (consume(','));
            expect(']');
            return result;
        }

        private String string() {
            expect('"');
            StringBuilder result = new StringBuilder();
            while (!finished()) {
                char character = input.charAt(index++);
                if (character == '"') {
                    return result.toString();
                }
                if (character < 0x20) {
                    throw invalid();
                }
                if (character == '\\') {
                    if (finished()) {
                        throw invalid();
                    }
                    char escaped = input.charAt(index++);
                    switch (escaped) {
                        case '"', '\\', '/' -> result.append(escaped);
                        case 'b' -> result.append('\b');
                        case 'f' -> result.append('\f');
                        case 'n' -> result.append('\n');
                        case 'r' -> result.append('\r');
                        case 't' -> result.append('\t');
                        case 'u' -> result.append(unicode());
                        default -> throw invalid();
                    }
                } else {
                    result.append(character);
                }
            }
            throw invalid();
        }

        private char unicode() {
            if (index + 4 > input.length()) {
                throw invalid();
            }
            try {
                char value = (char) Integer.parseInt(input.substring(index, index + 4), 16);
                index += 4;
                return value;
            } catch (NumberFormatException exception) {
                throw invalid();
            }
        }

        private Object number() {
            int start = index;
            if (consume('-')) {
                // The required digits are consumed below.
            }
            digits();
            if (consume('.')) {
                digits();
            }
            if (consume('e') || consume('E')) {
                if (!consume('+')) {
                    consume('-');
                }
                digits();
            }
            try {
                return new BigDecimal(input.substring(start, index));
            } catch (NumberFormatException exception) {
                throw invalid();
            }
        }

        private void digits() {
            int start = index;
            while (!finished() && Character.isDigit(input.charAt(index))) {
                index++;
            }
            if (start == index) {
                throw invalid();
            }
        }

        private Object literal(String text, Object value) {
            if (!input.startsWith(text, index)) {
                throw invalid();
            }
            index += text.length();
            return value;
        }

        private void whitespace() {
            while (!finished() && Character.isWhitespace(input.charAt(index))) {
                index++;
            }
        }

        private boolean consume(char expected) {
            if (!finished() && input.charAt(index) == expected) {
                index++;
                return true;
            }
            return false;
        }

        private void expect(char expected) {
            if (!consume(expected)) {
                throw invalid();
            }
        }

        private boolean finished() {
            return index >= input.length();
        }

        private IllegalArgumentException invalid() {
            return new IllegalArgumentException("Invalid JSON at position " + index);
        }
    }
}

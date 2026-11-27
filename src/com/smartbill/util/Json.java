package com.smartbill.util;

import java.util.LinkedHashMap;
import java.util.Map;

/** Tiny JSON helper: reads flat objects like {"units":250,"month":"2026-11"} and quotes strings. */
public final class Json {
    private Json() { }

    public static Map<String, String> parseObject(String text) {
        return new Parser(text == null ? "" : text).object();
    }

    public static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.append('"').toString();
    }

    private static final class Parser {
        private final String s;
        private int i = 0;

        Parser(String s) { this.s = s; }

        Map<String, String> object() {
            Map<String, String> map = new LinkedHashMap<>();
            ws();
            expect('{');
            ws();
            if (peek() == '}') { i++; return finish(map); }
            while (true) {
                ws();
                String key = string();
                ws();
                expect(':');
                ws();
                map.put(key, value());
                ws();
                char c = next();
                if (c == '}') return finish(map);
                if (c != ',') throw bad("expected , or }");
            }
        }

        private Map<String, String> finish(Map<String, String> map) {
            ws();
            if (i != s.length()) throw bad("unexpected text after the object");
            return map;
        }

        private String value() {
            char c = peek();
            if (c == '"') return string();
            if (c == '{' || c == '[') throw bad("nested values are not supported");
            int start = i;
            while (i < s.length() && ",}".indexOf(s.charAt(i)) < 0) i++;
            String token = s.substring(start, i).trim();
            if (token.isEmpty()) throw bad("missing value");
            return token.equals("null") ? "" : token;
        }

        private String string() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (true) {
                char c = next();
                if (c == '"') return sb.toString();
                if (c != '\\') { sb.append(c); continue; }
                char e = next();
                switch (e) {
                    case '"', '\\', '/' -> sb.append(e);
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> {
                        if (i + 4 > s.length()) throw bad("bad \\u escape");
                        sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                        i += 4;
                    }
                    default -> throw bad("bad escape");
                }
            }
        }

        private void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        private char peek() { return i < s.length() ? s.charAt(i) : '\0'; }
        private char next() { if (i >= s.length()) throw bad("unexpected end"); return s.charAt(i++); }
        private void expect(char c) { if (next() != c) throw bad("expected " + c); }
        private IllegalArgumentException bad(String why) { return new IllegalArgumentException("Invalid JSON: " + why); }
    }
}

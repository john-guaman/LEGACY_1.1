package com.corebank.web;

import com.corebank.BankException;
import java.util.Hashtable;

/** JSON minimo: escritura de cadenas y lectura de objetos planos. */
public final class Json {

    private Json() {
    }

    /** Devuelve la cadena entre comillas con escapes JSON. */
    public static String quote(String s) {
        if (s == null) {
            return "null";
        }
        StringBuffer sb = new StringBuffer(s.length() + 2);
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        String hex = Integer.toHexString(c);
                        sb.append("\\u");
                        for (int k = hex.length(); k < 4; k++) {
                            sb.append('0');
                        }
                        sb.append(hex);
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
        return sb.toString();
    }

    /**
     * Lee un objeto JSON plano ({"a":"x","b":12,"c":true}) a un Hashtable
     * String -> String. Los anidados no se admiten.
     */
    public static Hashtable parseObject(String text) throws BankException {
        Hashtable result = new Hashtable();
        if (text == null || text.trim().length() == 0) {
            return result;
        }
        int[] pos = new int[] {0};
        skipWs(text, pos);
        expect(text, pos, '{');
        skipWs(text, pos);
        if (peek(text, pos) == '}') {
            return result;
        }
        while (true) {
            skipWs(text, pos);
            String key = readString(text, pos);
            skipWs(text, pos);
            expect(text, pos, ':');
            skipWs(text, pos);
            String value = readValue(text, pos);
            result.put(key, value);
            skipWs(text, pos);
            char c = next(text, pos);
            if (c == '}') {
                break;
            }
            if (c != ',') {
                throw new BankException("JSON invalido");
            }
        }
        return result;
    }

    private static char peek(String s, int[] pos) throws BankException {
        if (pos[0] >= s.length()) {
            throw new BankException("JSON incompleto");
        }
        return s.charAt(pos[0]);
    }

    private static char next(String s, int[] pos) throws BankException {
        char c = peek(s, pos);
        pos[0]++;
        return c;
    }

    private static void expect(String s, int[] pos, char want) throws BankException {
        if (next(s, pos) != want) {
            throw new BankException("JSON invalido: se esperaba " + want);
        }
    }

    private static void skipWs(String s, int[] pos) {
        while (pos[0] < s.length() && Character.isWhitespace(s.charAt(pos[0]))) {
            pos[0]++;
        }
    }

    private static String readValue(String s, int[] pos) throws BankException {
        char c = peek(s, pos);
        if (c == '"') {
            return readString(s, pos);
        }
        if (c == '{' || c == '[') {
            throw new BankException("JSON anidado no soportado");
        }
        int start = pos[0];
        while (pos[0] < s.length()) {
            char d = s.charAt(pos[0]);
            if (d == ',' || d == '}' || Character.isWhitespace(d)) {
                break;
            }
            pos[0]++;
        }
        String token = s.substring(start, pos[0]);
        if (token.equals("null")) {
            return "";
        }
        return token;
    }

    private static String readString(String s, int[] pos) throws BankException {
        expect(s, pos, '"');
        StringBuffer sb = new StringBuffer();
        while (true) {
            char c = next(s, pos);
            if (c == '"') {
                break;
            }
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            char e = next(s, pos);
            switch (e) {
                case 'n':
                    sb.append('\n');
                    break;
                case 'r':
                    sb.append('\r');
                    break;
                case 't':
                    sb.append('\t');
                    break;
                case 'b':
                    sb.append('\b');
                    break;
                case 'f':
                    sb.append('\f');
                    break;
                case 'u':
                    if (pos[0] + 4 > s.length()) {
                        throw new BankException("JSON invalido: escape \\u");
                    }
                    try {
                        sb.append((char) Integer.parseInt(s.substring(pos[0], pos[0] + 4), 16));
                    } catch (NumberFormatException ex) {
                        throw new BankException("JSON invalido: escape \\u");
                    }
                    pos[0] += 4;
                    break;
                default:
                    sb.append(e);
            }
        }
        return sb.toString();
    }
}

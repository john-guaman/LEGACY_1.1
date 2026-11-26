package com.corebank.web;

import java.util.Hashtable;
import java.util.StringTokenizer;

/** Decodificacion de application/x-www-form-urlencoded (formularios HTML clasicos). */
public final class Form {

    private Form() {
    }

    /** "a=1&b=hola+mundo" -> Hashtable String -> String. */
    public static Hashtable parse(String s) {
        Hashtable result = new Hashtable();
        if (s == null || s.length() == 0) {
            return result;
        }
        StringTokenizer st = new StringTokenizer(s, "&");
        while (st.hasMoreTokens()) {
            String pair = st.nextToken();
            int eq = pair.indexOf('=');
            String key = (eq < 0) ? pair : pair.substring(0, eq);
            String value = (eq < 0) ? "" : pair.substring(eq + 1);
            if (key.length() > 0) {
                result.put(decode(key), decode(value));
            }
        }
        return result;
    }

    /** '+' es espacio y %XX es un byte; se interpreta como ISO-8859-1. */
    public static String decode(String s) {
        StringBuffer sb = new StringBuffer(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '+') {
                sb.append(' ');
            } else if (c == '%' && i + 2 < s.length() && isHex(s.charAt(i + 1))
                    && isHex(s.charAt(i + 2))) {
                sb.append((char) Integer.parseInt(s.substring(i + 1, i + 3), 16));
                i += 2;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }
}

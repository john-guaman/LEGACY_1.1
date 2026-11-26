package com.corebank;

/**
 * Utilidades de dinero. Todos los montos se manejan como long en centavos
 * para evitar errores de punto flotante.
 */
public final class Money {

    private Money() {
    }

    private static boolean isDigits(String s) {
        if (s.length() == 0) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /** Convierte "123", "123.4" o "123.45" a centavos. Solo valores positivos. */
    public static long parse(String text) throws BankException {
        if (text == null) {
            throw new BankException("Monto vacio");
        }
        String s = text.trim();
        if (s.length() == 0 || s.equals(".")) {
            throw new BankException("Monto invalido: " + text);
        }
        int dot = s.indexOf('.');
        String whole = (dot < 0) ? s : s.substring(0, dot);
        String frac = (dot < 0) ? "" : s.substring(dot + 1);
        if (whole.length() == 0) {
            whole = "0";
        }
        if (!isDigits(whole) || (frac.length() > 0 && !isDigits(frac))) {
            throw new BankException("Monto invalido: " + text);
        }
        if (frac.length() > 2) {
            throw new BankException("Maximo 2 decimales: " + text);
        }
        while (frac.length() < 2) {
            frac = frac + "0";
        }
        if (whole.length() > 15) {
            throw new BankException("Monto demasiado grande: " + text);
        }
        return Long.parseLong(whole) * 100L + Long.parseLong(frac);
    }

    /** Formatea centavos como "-1234.05". */
    public static String format(long cents) {
        boolean neg = cents < 0;
        long abs = neg ? -cents : cents;
        long whole = abs / 100L;
        long frac = abs % 100L;
        StringBuffer sb = new StringBuffer();
        if (neg) {
            sb.append('-');
        }
        sb.append(whole);
        sb.append('.');
        if (frac < 10) {
            sb.append('0');
        }
        sb.append(frac);
        return sb.toString();
    }
}

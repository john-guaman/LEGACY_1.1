package com.corebank.web;

import java.io.UnsupportedEncodingException;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Generacion de HTML 3.2. Nada de CSS3, scripts ni etiquetas modernas:
 * tablas para maquetar, atributos bgcolor/border/cellpadding y una hoja CSS1.
 * La salida se codifica en ISO-8859-1 como se hacia en 1997.
 */
public final class Html {
    public static final String NAVY = "#000080";
    public static final String GRAY = "#C0C0C0";

    private Html() {
    }

    /** Escapa texto para HTML; fuera de Latin-1 usa entidades numericas. */
    public static String esc(String s) {
        if (s == null) {
            return "";
        }
        StringBuffer sb = new StringBuffer(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '<':
                    sb.append("&lt;");
                    break;
                case '>':
                    sb.append("&gt;");
                    break;
                case '&':
                    sb.append("&amp;");
                    break;
                case '"':
                    sb.append("&quot;");
                    break;
                default:
                    if (c > 255) {
                        sb.append("&#").append((int) c).append(';');
                    } else if (c < 32 && c != '\n' && c != '\t') {
                        sb.append(' ');
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    public static byte[] latin1(String s) {
        try {
            return s.getBytes("ISO8859_1");
        } catch (UnsupportedEncodingException e) {
            return s.getBytes();
        }
    }

    /** "-1234567.5" -> "-1,234,567.50" (el servidor ya entrega dos decimales). */
    public static String money(String s) {
        boolean neg = s.startsWith("-");
        String body = neg ? s.substring(1) : s;
        int dot = body.indexOf('.');
        String whole = (dot < 0) ? body : body.substring(0, dot);
        String frac = (dot < 0) ? "" : body.substring(dot);
        StringBuffer sb = new StringBuffer();
        int len = whole.length();
        for (int i = 0; i < len; i++) {
            sb.append(whole.charAt(i));
            int left = len - i - 1;
            if (left > 0 && left % 3 == 0) {
                sb.append(',');
            }
        }
        return (neg ? "-" : "") + sb.toString() + frac;
    }

    /** Monto formateado, en rojo si es negativo. */
    public static String amount(String s) {
        String m = money(s);
        if (s.startsWith("-")) {
            return "<font color=\"#CC0000\">" + m + "</font>";
        }
        return m;
    }

    public static String date(long ms) {
        if (ms == 0) {
            return "-";
        }
        return new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date(ms));
    }

    public static String day(long ms) {
        if (ms == 0) {
            return "-";
        }
        return new SimpleDateFormat("dd/MM/yyyy").format(new Date(ms));
    }

    // ------------------------------------------------------------------
    // Piezas de pagina
    // ------------------------------------------------------------------

    /** El titulo ya debe venir escapado (puede llevar entidades como &eacute;). */
    public static String head(String title) {
        return "<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 3.2 Final//EN\">\n"
                + "<HTML>\n<HEAD>\n"
                + "<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=iso-8859-1\">\n"
                + "<TITLE>" + title + "</TITLE>\n"
                + "<LINK REL=\"stylesheet\" TYPE=\"text/css\" HREF=\"/css/style.css\">\n"
                + "</HEAD>\n"
                + "<BODY BGCOLOR=\"#FFFFFF\" TEXT=\"#000000\" LINK=\"#0000FF\" "
                + "VLINK=\"#800080\" ALINK=\"#FF0000\">\n";
    }

    public static String foot() {
        return "</BODY>\n</HTML>\n";
    }

    public static String link(String href, String htmlText) {
        return "<A HREF=\"" + href + "\">" + htmlText + "</A>";
    }

    public static String input(String name, int size, String value) {
        return "<INPUT TYPE=\"text\" NAME=\"" + name + "\" SIZE=\"" + size
                + "\" MAXLENGTH=\"60\" VALUE=\"" + esc(value) + "\">";
    }

    public static String hidden(String name, String value) {
        return "<INPUT TYPE=\"hidden\" NAME=\"" + name + "\" VALUE=\"" + esc(value) + "\">";
    }

    public static String submit(String label) {
        return "<INPUT TYPE=\"submit\" VALUE=\"" + label + "\">";
    }

    /** Fila de formulario: etiqueta a la derecha y control a la izquierda. */
    public static String formRow(String label, String control) {
        return "<TR><TD ALIGN=\"right\" VALIGN=\"top\"><B>" + label + ":</B></TD><TD>"
                + control + "</TD></TR>\n";
    }

    /** Recuadro con titulo azul marino, al estilo de las intranets de la epoca. */
    public static String box(String title, String content) {
        return "<TABLE BORDER=\"1\" CELLPADDING=\"4\" CELLSPACING=\"0\" WIDTH=\"100%\">\n"
                + "<TR BGCOLOR=\"" + NAVY + "\"><TD><FONT COLOR=\"#FFFFFF\"><B>" + title
                + "</B></FONT></TD></TR>\n<TR><TD>" + content + "</TD></TR>\n</TABLE>\n<BR>\n";
    }
}

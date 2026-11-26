package com.corebank.web;

/** Tabla HTML 3.2 con cabecera azul marino y filas alternadas. Las celdas son HTML ya escapado. */
public class Tbl {
    private final StringBuffer sb = new StringBuffer();
    private final boolean[] right;
    private int rows = 0;

    public Tbl(String[] headers, boolean[] right) {
        this.right = right;
        sb.append("<TABLE BORDER=\"1\" CELLPADDING=\"4\" CELLSPACING=\"0\" WIDTH=\"100%\">\n");
        sb.append("<TR BGCOLOR=\"").append(Html.NAVY).append("\">");
        for (int i = 0; i < headers.length; i++) {
            sb.append("<TH ALIGN=\"").append(right[i] ? "right" : "left").append("\">")
                    .append("<FONT COLOR=\"#FFFFFF\">").append(headers[i]).append("</FONT></TH>");
        }
        sb.append("</TR>\n");
    }

    public Tbl row(String[] cells) {
        sb.append((rows % 2 == 0) ? "<TR>" : "<TR BGCOLOR=\"#EEEEEE\">");
        for (int i = 0; i < cells.length; i++) {
            sb.append("<TD").append(right[i] ? " ALIGN=\"right\"" : "").append(">")
                    .append(cells[i]).append("</TD>");
        }
        sb.append("</TR>\n");
        rows++;
        return this;
    }

    public int size() {
        return rows;
    }

    /** Cierra la tabla; si no hay filas devuelve un aviso en su lugar. */
    public String end(String emptyText) {
        if (rows == 0) {
            return "<P><I>" + emptyText + "</I></P>\n";
        }
        return sb.toString() + "</TABLE>\n<BR>\n";
    }
}

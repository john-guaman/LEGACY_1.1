package com.corebank.web;

import java.util.Hashtable;

/** Peticion HTTP ya leida; los parametros combinan query string y cuerpo de formulario. */
public class HttpRequest {
    private final String method;
    private final String path;
    private final Hashtable headers;
    private final Hashtable params;

    public HttpRequest(String method, String path, Hashtable headers, Hashtable params) {
        this.method = method;
        this.path = path;
        this.headers = headers;
        this.params = params;
    }

    public String getMethod() {
        return method;
    }

    /** Ruta sin query string. */
    public String getPath() {
        return path;
    }

    /** Cabecera por nombre (minusculas) o null. */
    public String getHeader(String lowerCaseName) {
        return (String) headers.get(lowerCaseName);
    }

    /** Parametro del formulario o de la URL, sin espacios en los extremos; "" si falta. */
    public String param(String name) {
        String v = (String) params.get(name);
        return (v == null) ? "" : v.trim();
    }

    /** Valor de una cookie o null. */
    public String cookie(String name) {
        String all = getHeader("cookie");
        if (all == null) {
            return null;
        }
        java.util.StringTokenizer st = new java.util.StringTokenizer(all, ";");
        while (st.hasMoreTokens()) {
            String pair = st.nextToken().trim();
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                return pair.substring(eq + 1);
            }
        }
        return null;
    }
}

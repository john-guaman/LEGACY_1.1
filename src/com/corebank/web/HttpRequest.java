package com.corebank.web;

import java.util.Hashtable;

/** Peticion HTTP ya leida. */
public class HttpRequest {
    private final String method;
    private final String path;
    private final Hashtable headers;
    private final String body;

    public HttpRequest(String method, String path, Hashtable headers, String body) {
        this.method = method;
        this.path = path;
        this.headers = headers;
        this.body = body;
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

    public String getBody() {
        return body;
    }
}

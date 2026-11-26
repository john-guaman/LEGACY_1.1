package com.corebank.web;

import java.util.Vector;

/** Respuesta HTTP lista para escribirse. */
public class HttpResponse {
    private final int status;
    private final String contentType;
    private final byte[] body;
    private final Vector headers = new Vector();

    public HttpResponse(int status, String contentType, byte[] body) {
        this.status = status;
        this.contentType = contentType;
        this.body = body;
    }

    public static HttpResponse html(int status, String html) {
        return new HttpResponse(status, "text/html; charset=iso-8859-1", Html.latin1(html));
    }

    public static HttpResponse text(int status, String text) {
        return new HttpResponse(status, "text/plain; charset=iso-8859-1", Html.latin1(text));
    }

    /** Redireccion 302 (se usa tras cada POST, como en cualquier CGI de la epoca). */
    public static HttpResponse redirect(String location) {
        HttpResponse r = html(302, Html.head("Redireccionando")
                + "<P>Ir a " + Html.link(location, "esta pagina") + ".</P>" + Html.foot());
        r.header("Location", location);
        return r;
    }

    /** Agrega una cabecera extra. */
    public HttpResponse header(String name, String value) {
        headers.addElement(name + ": " + value);
        return this;
    }

    public int getStatus() {
        return status;
    }

    public String getContentType() {
        return contentType;
    }

    public byte[] getBody() {
        return body;
    }

    /** Vector de String "Nombre: valor". */
    public Vector getHeaders() {
        return headers;
    }

    public static String reason(int status) {
        switch (status) {
            case 200:
                return "OK";
            case 302:
                return "Moved Temporarily";
            case 400:
                return "Bad Request";
            case 403:
                return "Forbidden";
            case 404:
                return "Not Found";
            case 405:
                return "Method Not Allowed";
            case 413:
                return "Request Entity Too Large";
            default:
                return "Internal Server Error";
        }
    }
}

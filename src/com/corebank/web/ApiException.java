package com.corebank.web;

/** Error de la API con codigo HTTP (401, 403, 404...). */
public class ApiException extends Exception {
    static final long serialVersionUID = 1L;

    private final int status;

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int getStatus() {
        return status;
    }
}

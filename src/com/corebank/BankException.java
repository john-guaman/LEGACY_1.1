package com.corebank;

/**
 * Error de negocio del core bancario (checked).
 * Compatible con JDK 1.1: sin encadenamiento de excepciones.
 */
public class BankException extends Exception {
    static final long serialVersionUID = 1L;

    public BankException(String message) {
        super(message);
    }
}

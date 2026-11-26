package com.corebank;

import java.io.Serializable;
import java.util.Vector;

/** Transaccion contable: conjunto balanceado de asientos. */
public class Transaction implements Serializable {
    static final long serialVersionUID = 1L;

    private final long id;
    private final String reference;
    private final String description;
    private final long timestamp;
    private final Vector entries;

    Transaction(long id, String reference, String description, long timestamp, Vector entries) {
        this.id = id;
        this.reference = reference;
        this.description = description;
        this.timestamp = timestamp;
        this.entries = entries;
    }

    public long getId() {
        return id;
    }

    /** Referencia externa para idempotencia (puede ser null). */
    public String getReference() {
        return reference;
    }

    public String getDescription() {
        return description;
    }

    public long getTimestamp() {
        return timestamp;
    }

    /** Vector de Entry. */
    public Vector getEntries() {
        return entries;
    }
}

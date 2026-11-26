package com.corebank;

import java.io.Serializable;
import java.util.Vector;

/** Cliente del banco (identificado por documento unico). */
public class Customer implements Serializable {
    static final long serialVersionUID = 1L;

    private final String id;
    private final String documentId;
    private final String name;
    private final Vector accountNumbers = new Vector();

    public Customer(String id, String documentId, String name) {
        this.id = id;
        this.documentId = documentId;
        this.name = name;
    }

    public String getId() {
        return id;
    }

    public String getDocumentId() {
        return documentId;
    }

    public String getName() {
        return name;
    }

    /** Vector de String con los numeros de cuenta. */
    public Vector getAccountNumbers() {
        return accountNumbers;
    }

    void addAccount(String accountNumber) {
        accountNumbers.addElement(accountNumber);
    }

    public String toString() {
        return id + " " + documentId + " " + name;
    }
}

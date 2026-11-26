package com.corebank;

import java.io.Serializable;
import java.util.Vector;

/**
 * Cuenta del libro mayor. Las cuentas de cliente (corriente/ahorro) son de
 * naturaleza acreedora (pasivo del banco); las cuentas GL pueden ser
 * deudoras (activo/gasto) o acreedoras (ingreso).
 */
public class Account implements Serializable {
    static final long serialVersionUID = 1L;

    public static final int CHECKING = 1;
    public static final int SAVINGS = 2;
    public static final int GL_DEBIT_NORMAL = 3;
    public static final int GL_CREDIT_NORMAL = 4;

    public static final int ACTIVE = 1;
    public static final int FROZEN = 2;
    public static final int CLOSED = 3;

    private final String number;
    private final String customerId;
    private final int type;
    private final long overdraftLimit;
    private long balance;
    private int status = ACTIVE;
    private final Vector entries = new Vector();

    Account(String number, String customerId, int type, long overdraftLimit) {
        this.number = number;
        this.customerId = customerId;
        this.type = type;
        this.overdraftLimit = overdraftLimit;
    }

    public String getNumber() {
        return number;
    }

    public String getCustomerId() {
        return customerId;
    }

    public int getType() {
        return type;
    }

    public long getOverdraftLimit() {
        return overdraftLimit;
    }

    public long getBalance() {
        return balance;
    }

    public int getStatus() {
        return status;
    }

    /** Vector de Entry (historial de la cuenta). */
    public Vector getEntries() {
        return entries;
    }

    void setStatus(int status) {
        this.status = status;
    }

    boolean isCustomerAccount() {
        return type == CHECKING || type == SAVINGS;
    }

    /** true si los debitos aumentan el saldo. */
    boolean isDebitNormal() {
        return type == GL_DEBIT_NORMAL;
    }

    /** Efecto de un asiento sobre el saldo de esta cuenta (con signo). */
    long delta(int side, long amount) {
        boolean sameAsNormal = (side == Entry.DEBIT) == isDebitNormal();
        return sameAsNormal ? amount : -amount;
    }

    void applyDelta(long delta) {
        balance += delta;
    }

    public static String typeName(int type) {
        switch (type) {
            case CHECKING:
                return "CORRIENTE";
            case SAVINGS:
                return "AHORRO";
            case GL_DEBIT_NORMAL:
                return "GL-DEUDORA";
            case GL_CREDIT_NORMAL:
                return "GL-ACREEDORA";
            default:
                return "DESCONOCIDO";
        }
    }

    public static String statusName(int status) {
        switch (status) {
            case ACTIVE:
                return "ACTIVA";
            case FROZEN:
                return "CONGELADA";
            case CLOSED:
                return "CERRADA";
            default:
                return "DESCONOCIDO";
        }
    }
}

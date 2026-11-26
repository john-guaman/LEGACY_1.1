package com.corebank.cash;

import java.io.Serializable;

/**
 * Caja de un cajero. El id coincide con el numero de su cuenta contable GL
 * (deudora), cuyo saldo es el efectivo que la caja tiene segun libros.
 */
public class Till implements Serializable {
    static final long serialVersionUID = 1L;

    public static final int OPEN = 1;
    public static final int CLOSED = 2;

    private final String id;
    private final String teller;
    private final long openedAt;
    private final long openingAmount;
    private int status = OPEN;
    private long closedAt;
    private long countedAmount;
    private long difference;
    private int deposits;
    private int withdrawals;

    Till(String id, String teller, long openedAt, long openingAmount) {
        this.id = id;
        this.teller = teller;
        this.openedAt = openedAt;
        this.openingAmount = openingAmount;
    }

    public String getId() {
        return id;
    }

    public String getTeller() {
        return teller;
    }

    public long getOpenedAt() {
        return openedAt;
    }

    public long getOpeningAmount() {
        return openingAmount;
    }

    public int getStatus() {
        return status;
    }

    public long getClosedAt() {
        return closedAt;
    }

    public long getCountedAmount() {
        return countedAmount;
    }

    /** Contado menos esperado: negativo = faltante, positivo = sobrante. */
    public long getDifference() {
        return difference;
    }

    public int getDeposits() {
        return deposits;
    }

    public int getWithdrawals() {
        return withdrawals;
    }

    public boolean isOpen() {
        return status == OPEN;
    }

    void countDeposit() {
        deposits++;
    }

    void countWithdrawal() {
        withdrawals++;
    }

    void close(long closedAt, long counted, long difference) {
        this.status = CLOSED;
        this.closedAt = closedAt;
        this.countedAmount = counted;
        this.difference = difference;
    }
}

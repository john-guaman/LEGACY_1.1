package com.corebank;

import java.io.Serializable;

/** Asiento contable (una pata de una transaccion de partida doble). */
public class Entry implements Serializable {
    static final long serialVersionUID = 1L;

    public static final int DEBIT = 1;
    public static final int CREDIT = 2;

    private final String accountNumber;
    private final int side;
    private final long amount;
    private long transactionId;
    private long timestamp;
    private String description;
    private long balanceAfter;

    public Entry(String accountNumber, int side, long amount) {
        this.accountNumber = accountNumber;
        this.side = side;
        this.amount = amount;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public int getSide() {
        return side;
    }

    public long getAmount() {
        return amount;
    }

    public long getTransactionId() {
        return transactionId;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getDescription() {
        return description;
    }

    public long getBalanceAfter() {
        return balanceAfter;
    }

    void stamp(long transactionId, long timestamp, String description, long balanceAfter) {
        this.transactionId = transactionId;
        this.timestamp = timestamp;
        this.description = description;
        this.balanceAfter = balanceAfter;
    }

    /** Copia sin sellar, para registrar el asiento en la cuenta. */
    Entry copy() {
        Entry e = new Entry(accountNumber, side, amount);
        e.transactionId = transactionId;
        e.timestamp = timestamp;
        e.description = description;
        e.balanceAfter = balanceAfter;
        return e;
    }
}

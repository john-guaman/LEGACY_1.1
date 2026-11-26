package com.corebank.loan;

import java.io.Serializable;

/** Cuota de un plan de pagos. */
public class Installment implements Serializable {
    static final long serialVersionUID = 1L;

    private final int number;
    private final long dueDate;
    private final long payment;
    private final long principal;
    private final long interest;
    private final long balanceAfter;
    private boolean paid;
    private long paidAt;

    Installment(int number, long dueDate, long payment, long principal, long interest,
            long balanceAfter) {
        this.number = number;
        this.dueDate = dueDate;
        this.payment = payment;
        this.principal = principal;
        this.interest = interest;
        this.balanceAfter = balanceAfter;
    }

    public int getNumber() {
        return number;
    }

    public long getDueDate() {
        return dueDate;
    }

    public long getPayment() {
        return payment;
    }

    public long getPrincipal() {
        return principal;
    }

    public long getInterest() {
        return interest;
    }

    /** Saldo de capital despues de pagar esta cuota. */
    public long getBalanceAfter() {
        return balanceAfter;
    }

    public boolean isPaid() {
        return paid;
    }

    public long getPaidAt() {
        return paidAt;
    }

    void markPaid(long when) {
        paid = true;
        paidAt = when;
    }
}

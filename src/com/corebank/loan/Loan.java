package com.corebank.loan;

import java.io.Serializable;
import java.util.Vector;

/** Prestamo con plan de amortizacion (sistema frances, cuota fija). */
public class Loan implements Serializable {
    static final long serialVersionUID = 1L;

    public static final int PENDING = 1;
    public static final int ACTIVE = 2;
    public static final int PAID = 3;

    private final String id;
    private final String customerId;
    private final String accountNumber;
    private final long principal;
    private final int annualBasisPoints;
    private final int months;
    private final long createdAt;
    private int status = PENDING;
    private long disbursedAt;
    private Vector installments;

    Loan(String id, String customerId, String accountNumber, long principal,
            int annualBasisPoints, int months, long createdAt, Vector installments) {
        this.id = id;
        this.customerId = customerId;
        this.accountNumber = accountNumber;
        this.principal = principal;
        this.annualBasisPoints = annualBasisPoints;
        this.months = months;
        this.createdAt = createdAt;
        this.installments = installments;
    }

    public String getId() {
        return id;
    }

    public String getCustomerId() {
        return customerId;
    }

    /** Cuenta del cliente donde se desembolsa y desde donde se cobran las cuotas. */
    public String getAccountNumber() {
        return accountNumber;
    }

    public long getPrincipal() {
        return principal;
    }

    public int getAnnualBasisPoints() {
        return annualBasisPoints;
    }

    public int getMonths() {
        return months;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public int getStatus() {
        return status;
    }

    public long getDisbursedAt() {
        return disbursedAt;
    }

    /** Vector de Installment. Antes del desembolso es solo una proyeccion. */
    public Vector getInstallments() {
        return installments;
    }

    /** Capital pendiente de pago. */
    public long outstandingPrincipal() {
        if (status == PENDING) {
            return 0L;
        }
        long total = 0;
        for (int i = 0; i < installments.size(); i++) {
            Installment in = (Installment) installments.elementAt(i);
            if (!in.isPaid()) {
                total += in.getPrincipal();
            }
        }
        return total;
    }

    /** Proxima cuota sin pagar o null. */
    public Installment nextInstallment() {
        for (int i = 0; i < installments.size(); i++) {
            Installment in = (Installment) installments.elementAt(i);
            if (!in.isPaid()) {
                return in;
            }
        }
        return null;
    }

    void activate(long when, Vector schedule) {
        status = ACTIVE;
        disbursedAt = when;
        installments = schedule;
    }

    void markPaidOff() {
        status = PAID;
    }

    public static String statusName(int status) {
        switch (status) {
            case PENDING:
                return "PENDIENTE";
            case ACTIVE:
                return "VIGENTE";
            case PAID:
                return "CANCELADO";
            default:
                return "DESCONOCIDO";
        }
    }
}

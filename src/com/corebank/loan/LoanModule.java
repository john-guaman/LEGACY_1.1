package com.corebank.loan;

import com.corebank.Account;
import com.corebank.Bank;
import com.corebank.BankException;
import com.corebank.Customer;
import com.corebank.Entry;
import com.corebank.Transaction;
import java.io.Serializable;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Vector;

/**
 * Modulo de Prestamos.
 *
 * Flujo contable:
 *  - Desembolso:  D GL-LOANS (cartera)   C cuenta del cliente
 *  - Cobro cuota: D cuenta del cliente   C GL-LOANS (capital)
 *                                        C GL-INTEREST-INC (interes)
 *
 * Todo con aritmetica entera en centavos salvo el calculo de la cuota fija,
 * que usa Math.pow y se redondea al centavo; la ultima cuota absorbe el resto.
 */
public class LoanModule implements Serializable {
    static final long serialVersionUID = 1L;

    public static final long MAX_PRINCIPAL = 1000000000L; // 10,000,000.00
    public static final int MAX_BASIS_POINTS = 10000; // 100.00% anual
    public static final int MAX_MONTHS = 360;

    private final Bank bank;
    private final Vector loans = new Vector();
    private long loanSeq = 0;

    public LoanModule(Bank bank) {
        this.bank = bank;
    }

    /** Solicita un prestamo (queda PENDIENTE hasta que se desembolse). */
    public synchronized Loan create(String customerId, String accountNumber, long principal,
            int annualBasisPoints, int months) throws BankException {
        Customer c = bank.getCustomer(customerId);
        Account a = bank.getAccount(accountNumber);
        if (!customerId.equals(a.getCustomerId())) {
            throw new BankException("La cuenta no pertenece al cliente");
        }
        if (a.getStatus() != Account.ACTIVE) {
            throw new BankException("La cuenta destino debe estar activa");
        }
        if (principal <= 0 || principal > MAX_PRINCIPAL) {
            throw new BankException("Capital fuera de rango (max "
                    + com.corebank.Money.format(MAX_PRINCIPAL) + ")");
        }
        if (annualBasisPoints <= 0 || annualBasisPoints > MAX_BASIS_POINTS) {
            throw new BankException("Tasa anual fuera de rango (0.01% a 100%)");
        }
        if (months < 1 || months > MAX_MONTHS) {
            throw new BankException("Plazo fuera de rango (1 a " + MAX_MONTHS + " meses)");
        }
        loanSeq++;
        long now = System.currentTimeMillis();
        Loan loan = new Loan("L" + pad(loanSeq), c.getId(), accountNumber, principal,
                annualBasisPoints, months, now,
                buildSchedule(principal, annualBasisPoints, months, now));
        loans.addElement(loan);
        return loan;
    }

    /** Aprueba y desembolsa: acredita el capital en la cuenta del cliente. */
    public synchronized Transaction disburse(String loanId) throws BankException {
        Loan loan = getLoan(loanId);
        if (loan.getStatus() != Loan.PENDING) {
            throw new BankException("El prestamo no esta pendiente");
        }
        Vector e = new Vector();
        e.addElement(new Entry(Bank.GL_LOANS, Entry.DEBIT, loan.getPrincipal()));
        e.addElement(new Entry(loan.getAccountNumber(), Entry.CREDIT, loan.getPrincipal()));
        Transaction tx = bank.post(null, "Desembolso prestamo " + loan.getId(), e);
        long now = System.currentTimeMillis();
        loan.activate(now, buildSchedule(loan.getPrincipal(), loan.getAnnualBasisPoints(),
                loan.getMonths(), now));
        return tx;
    }

    /** Cobra la proxima cuota debitando la cuenta del cliente. */
    public synchronized Transaction payNext(String loanId) throws BankException {
        Loan loan = getLoan(loanId);
        if (loan.getStatus() != Loan.ACTIVE) {
            throw new BankException("El prestamo no esta vigente");
        }
        Installment in = loan.nextInstallment();
        if (in == null) {
            throw new BankException("No hay cuotas pendientes");
        }
        Vector e = new Vector();
        e.addElement(new Entry(loan.getAccountNumber(), Entry.DEBIT, in.getPayment()));
        if (in.getPrincipal() > 0) {
            e.addElement(new Entry(Bank.GL_LOANS, Entry.CREDIT, in.getPrincipal()));
        }
        if (in.getInterest() > 0) {
            e.addElement(new Entry(Bank.GL_INTEREST_INCOME, Entry.CREDIT, in.getInterest()));
        }
        Transaction tx = bank.post(null,
                "Cuota " + in.getNumber() + "/" + loan.getMonths() + " prestamo " + loan.getId(),
                e);
        in.markPaid(System.currentTimeMillis());
        if (loan.nextInstallment() == null) {
            loan.markPaidOff();
        }
        return tx;
    }

    public synchronized Loan getLoan(String loanId) throws BankException {
        for (int i = 0; i < loans.size(); i++) {
            Loan l = (Loan) loans.elementAt(i);
            if (l.getId().equals(loanId)) {
                return l;
            }
        }
        throw new BankException("Prestamo inexistente: " + loanId);
    }

    /** Vector de Loan, mas recientes primero. */
    public synchronized Vector listLoans() {
        Vector result = new Vector();
        for (int i = loans.size() - 1; i >= 0; i--) {
            result.addElement(loans.elementAt(i));
        }
        return result;
    }

    public synchronized int activeCount() {
        int n = 0;
        for (int i = 0; i < loans.size(); i++) {
            if (((Loan) loans.elementAt(i)).getStatus() == Loan.ACTIVE) {
                n++;
            }
        }
        return n;
    }

    /** Saldo de cartera segun libros (GL-LOANS). */
    public synchronized long portfolioBalance() throws BankException {
        return bank.getAccount(Bank.GL_LOANS).getBalance();
    }

    // ------------------------------------------------------------------

    /** Plan de amortizacion frances. Devuelve un Vector de Installment. */
    public static Vector buildSchedule(long principal, int annualBasisPoints, int months,
            long startMillis) {
        double r = annualBasisPoints / 120000.0;
        double raw = principal * r / (1.0 - Math.pow(1.0 + r, -months));
        long fixedPayment = Math.round(raw);

        Vector result = new Vector();
        long outstanding = principal;
        for (int k = 1; k <= months; k++) {
            long interest = outstanding * annualBasisPoints / 120000L;
            long capital;
            long payment;
            if (k == months) {
                capital = outstanding;
                payment = capital + interest;
            } else {
                capital = fixedPayment - interest;
                if (capital > outstanding) {
                    capital = outstanding;
                }
                if (capital < 0) {
                    capital = 0;
                }
                payment = capital + interest;
            }
            outstanding -= capital;
            result.addElement(new Installment(k, dueDate(startMillis, k), payment, capital,
                    interest, outstanding));
        }
        return result;
    }

    private static long dueDate(long startMillis, int monthsAhead) {
        GregorianCalendar cal = new GregorianCalendar();
        cal.setTime(new Date(startMillis));
        cal.add(Calendar.MONTH, monthsAhead);
        return cal.getTime().getTime();
    }

    private static String pad(long n) {
        String s = String.valueOf(n);
        while (s.length() < 4) {
            s = "0" + s;
        }
        return s;
    }
}

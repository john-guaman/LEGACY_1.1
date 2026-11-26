package com.corebank.cash;

import com.corebank.Account;
import com.corebank.Bank;
import com.corebank.BankException;
import com.corebank.Entry;
import com.corebank.Transaction;
import java.io.Serializable;
import java.util.Vector;

/**
 * Modulo de Caja y Boveda.
 *
 * Flujo contable (todo en partida doble sobre el libro mayor de Bank):
 *  - Fondeo de boveda:   D GL-CASH            C GL-CAPITAL
 *  - Apertura de caja:   D TILL-n             C GL-CASH
 *  - Deposito en caja:   D TILL-n             C cuenta del cliente
 *  - Retiro en caja:     D cuenta del cliente C TILL-n
 *  - Cierre de caja:     D GL-CASH (contado)  C TILL-n (esperado)
 *                        y la diferencia contra GL-OVERSHORT
 */
public class CashModule implements Serializable {
    static final long serialVersionUID = 1L;

    private final Bank bank;
    private final Vector tills = new Vector();
    private long tillSeq = 0;

    public CashModule(Bank bank) {
        this.bank = bank;
    }

    public synchronized long vaultBalance() throws BankException {
        return bank.getAccount(Bank.GL_CASH).getBalance();
    }

    /** Ingreso de capital/efectivo a la boveda. */
    public synchronized Transaction fundVault(long amount, String reference)
            throws BankException {
        Vector e = new Vector();
        e.addElement(new Entry(Bank.GL_CASH, Entry.DEBIT, amount));
        e.addElement(new Entry(Bank.GL_CAPITAL, Entry.CREDIT, amount));
        return bank.post(reference, "Fondeo de boveda", e);
    }

    public synchronized Till openTill(String teller, long openingAmount) throws BankException {
        if (teller == null || teller.length() == 0) {
            throw new BankException("Cajero requerido");
        }
        if (findOpenTillOf(teller) != null) {
            throw new BankException("El cajero " + teller + " ya tiene una caja abierta");
        }
        if (openingAmount < 0) {
            throw new BankException("Monto de apertura invalido");
        }
        if (openingAmount > vaultBalance()) {
            throw new BankException("La boveda no tiene efectivo suficiente (disponible: "
                    + com.corebank.Money.format(vaultBalance()) + ")");
        }
        tillSeq++;
        String id = "TILL-" + pad(tillSeq);
        bank.openGlAccount(id, Account.GL_DEBIT_NORMAL);
        Till t = new Till(id, teller, System.currentTimeMillis(), openingAmount);
        if (openingAmount > 0) {
            Vector e = new Vector();
            e.addElement(new Entry(id, Entry.DEBIT, openingAmount));
            e.addElement(new Entry(Bank.GL_CASH, Entry.CREDIT, openingAmount));
            bank.post(null, "Apertura de caja " + id + " (" + teller + ")", e);
        }
        tills.addElement(t);
        return t;
    }

    public synchronized Transaction deposit(String tillId, String account, long amount,
            String reference) throws BankException {
        Till t = requireOpen(tillId);
        requireCustomerAccount(account);
        Vector e = new Vector();
        e.addElement(new Entry(t.getId(), Entry.DEBIT, amount));
        e.addElement(new Entry(account, Entry.CREDIT, amount));
        Transaction tx = bank.post(reference, "Deposito en caja " + t.getId(), e);
        t.countDeposit();
        return tx;
    }

    public synchronized Transaction withdraw(String tillId, String account, long amount,
            String reference) throws BankException {
        Till t = requireOpen(tillId);
        requireCustomerAccount(account);
        if (amount > tillBalance(t.getId())) {
            throw new BankException("La caja no tiene efectivo suficiente (disponible: "
                    + com.corebank.Money.format(tillBalance(t.getId())) + ")");
        }
        Vector e = new Vector();
        e.addElement(new Entry(account, Entry.DEBIT, amount));
        e.addElement(new Entry(t.getId(), Entry.CREDIT, amount));
        Transaction tx = bank.post(reference, "Retiro en caja " + t.getId(), e);
        t.countWithdrawal();
        return tx;
    }

    /** Cierra la caja contra el efectivo contado fisicamente. */
    public synchronized Till closeTill(String tillId, long counted) throws BankException {
        Till t = requireOpen(tillId);
        if (counted < 0) {
            throw new BankException("Monto contado invalido");
        }
        long expected = tillBalance(t.getId());
        long diff = counted - expected;

        Vector e = new Vector();
        if (counted > 0) {
            e.addElement(new Entry(Bank.GL_CASH, Entry.DEBIT, counted));
        }
        if (expected > 0) {
            e.addElement(new Entry(t.getId(), Entry.CREDIT, expected));
        }
        if (diff < 0) {
            e.addElement(new Entry(Bank.GL_OVERSHORT, Entry.DEBIT, -diff));
        } else if (diff > 0) {
            e.addElement(new Entry(Bank.GL_OVERSHORT, Entry.CREDIT, diff));
        }
        if (e.size() >= 2) {
            bank.post(null, "Cierre de caja " + t.getId(), e);
        }
        t.close(System.currentTimeMillis(), counted, diff);
        return t;
    }

    public synchronized long tillBalance(String tillId) throws BankException {
        return bank.getAccount(tillId).getBalance();
    }

    public synchronized Till getTill(String tillId) throws BankException {
        for (int i = 0; i < tills.size(); i++) {
            Till t = (Till) tills.elementAt(i);
            if (t.getId().equals(tillId)) {
                return t;
            }
        }
        throw new BankException("Caja inexistente: " + tillId);
    }

    /** Vector de Till, mas recientes primero. */
    public synchronized Vector listTills() {
        Vector result = new Vector();
        for (int i = tills.size() - 1; i >= 0; i--) {
            result.addElement(tills.elementAt(i));
        }
        return result;
    }

    public synchronized int openTillCount() {
        int n = 0;
        for (int i = 0; i < tills.size(); i++) {
            if (((Till) tills.elementAt(i)).isOpen()) {
                n++;
            }
        }
        return n;
    }

    private Till findOpenTillOf(String teller) {
        for (int i = 0; i < tills.size(); i++) {
            Till t = (Till) tills.elementAt(i);
            if (t.isOpen() && t.getTeller().equals(teller)) {
                return t;
            }
        }
        return null;
    }

    private Till requireOpen(String tillId) throws BankException {
        Till t = getTill(tillId);
        if (!t.isOpen()) {
            throw new BankException("La caja " + tillId + " esta cerrada");
        }
        return t;
    }

    private void requireCustomerAccount(String number) throws BankException {
        Account a = bank.getAccount(number);
        if (a.getType() != Account.CHECKING && a.getType() != Account.SAVINGS) {
            throw new BankException("Solo se opera sobre cuentas de clientes");
        }
    }

    private static String pad(long n) {
        String s = String.valueOf(n);
        while (s.length() < 4) {
            s = "0" + s;
        }
        return s;
    }
}

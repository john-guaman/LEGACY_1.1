package com.corebank;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.Date;
import java.util.Enumeration;
import java.util.Hashtable;
import java.util.Vector;

/**
 * Nucleo bancario: clientes, cuentas y libro mayor de partida doble.
 *
 * Reglas:
 *  - Toda transaccion es un conjunto de asientos con debitos == creditos.
 *  - La transaccion se valida completa antes de aplicarse (todo o nada).
 *  - Una referencia externa no puede usarse dos veces (idempotencia).
 *  - Cuentas CONGELADAS aceptan creditos pero no debitos; CERRADAS nada.
 *
 * Escrito en estilo JDK 1.1: Vector/Hashtable, sin generics ni for-each.
 */
public class Bank implements Serializable {
    static final long serialVersionUID = 1L;

    public static final String GL_CASH = "GL-CASH";
    public static final String GL_INTEREST_EXPENSE = "GL-INTEREST-EXP";
    public static final String GL_FEE_INCOME = "GL-FEE-INC";
    public static final String GL_CAPITAL = "GL-CAPITAL";
    public static final String GL_LOANS = "GL-LOANS";
    public static final String GL_INTEREST_INCOME = "GL-INTEREST-INC";
    public static final String GL_OVERSHORT = "GL-OVERSHORT";

    private final Hashtable customers = new Hashtable();
    private final Hashtable customersByDocument = new Hashtable();
    private final Hashtable accounts = new Hashtable();
    private final Hashtable references = new Hashtable();
    private final Vector transactions = new Vector();
    private long customerSeq = 0;
    private long accountSeq = 0;
    private long transactionSeq = 0;

    public Bank() {
        accounts.put(GL_CASH, new Account(GL_CASH, null, Account.GL_DEBIT_NORMAL, 0L));
        accounts.put(GL_INTEREST_EXPENSE,
                new Account(GL_INTEREST_EXPENSE, null, Account.GL_DEBIT_NORMAL, 0L));
        accounts.put(GL_FEE_INCOME,
                new Account(GL_FEE_INCOME, null, Account.GL_CREDIT_NORMAL, 0L));
        accounts.put(GL_CAPITAL, new Account(GL_CAPITAL, null, Account.GL_CREDIT_NORMAL, 0L));
        accounts.put(GL_LOANS, new Account(GL_LOANS, null, Account.GL_DEBIT_NORMAL, 0L));
        accounts.put(GL_INTEREST_INCOME,
                new Account(GL_INTEREST_INCOME, null, Account.GL_CREDIT_NORMAL, 0L));
        accounts.put(GL_OVERSHORT, new Account(GL_OVERSHORT, null, Account.GL_DEBIT_NORMAL, 0L));
    }

    /** Crea una cuenta contable interna (usada por los modulos, p. ej. cajas). */
    public synchronized Account openGlAccount(String number, int type) throws BankException {
        if (type != Account.GL_DEBIT_NORMAL && type != Account.GL_CREDIT_NORMAL) {
            throw new BankException("Tipo GL invalido");
        }
        if (accounts.containsKey(number)) {
            throw new BankException("Cuenta GL ya existe: " + number);
        }
        Account a = new Account(number, null, type, 0L);
        accounts.put(number, a);
        return a;
    }

    /** Vector de Account (clientes y GL), ordenado por numero. */
    public synchronized Vector allAccounts() {
        return sortedValues(accounts);
    }

    /** Vector de Customer, ordenado por id. */
    public synchronized Vector allCustomers() {
        return sortedValues(customers);
    }

    private static Vector sortedValues(Hashtable table) {
        Vector keys = new Vector();
        Enumeration en = table.keys();
        while (en.hasMoreElements()) {
            keys.addElement(en.nextElement());
        }
        // insercion: JDK 1.1 no tiene Collections.sort
        for (int i = 1; i < keys.size(); i++) {
            String k = (String) keys.elementAt(i);
            int j = i - 1;
            while (j >= 0 && ((String) keys.elementAt(j)).compareTo(k) > 0) {
                keys.setElementAt(keys.elementAt(j), j + 1);
                j--;
            }
            keys.setElementAt(k, j + 1);
        }
        Vector result = new Vector();
        for (int i = 0; i < keys.size(); i++) {
            result.addElement(table.get(keys.elementAt(i)));
        }
        return result;
    }

    private static String pad(long value, int width) {
        String s = String.valueOf(value);
        StringBuffer sb = new StringBuffer();
        for (int i = s.length(); i < width; i++) {
            sb.append('0');
        }
        sb.append(s);
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Clientes y cuentas
    // ------------------------------------------------------------------

    public synchronized Customer openCustomer(String documentId, String name)
            throws BankException {
        if (documentId == null || documentId.trim().length() == 0) {
            throw new BankException("Documento requerido");
        }
        if (name == null || name.trim().length() == 0) {
            throw new BankException("Nombre requerido");
        }
        String doc = documentId.trim();
        if (customersByDocument.containsKey(doc)) {
            throw new BankException("Ya existe un cliente con documento " + doc);
        }
        customerSeq++;
        Customer c = new Customer("C" + pad(customerSeq, 6), doc, name.trim());
        customers.put(c.getId(), c);
        customersByDocument.put(doc, c);
        return c;
    }

    public synchronized Account openAccount(String customerId, int type, long overdraftLimit)
            throws BankException {
        Customer c = getCustomer(customerId);
        if (type != Account.CHECKING && type != Account.SAVINGS) {
            throw new BankException("Tipo de cuenta invalido");
        }
        if (overdraftLimit < 0) {
            throw new BankException("Sobregiro invalido");
        }
        if (type == Account.SAVINGS && overdraftLimit != 0) {
            throw new BankException("Las cuentas de ahorro no admiten sobregiro");
        }
        accountSeq++;
        Account a = new Account(pad(accountSeq, 10), c.getId(), type, overdraftLimit);
        accounts.put(a.getNumber(), a);
        c.addAccount(a.getNumber());
        return a;
    }

    public synchronized Customer getCustomer(String customerId) throws BankException {
        Customer c = (Customer) customers.get(customerId);
        if (c == null) {
            throw new BankException("Cliente inexistente: " + customerId);
        }
        return c;
    }

    public synchronized Account getAccount(String number) throws BankException {
        Account a = (Account) accounts.get(number);
        if (a == null) {
            throw new BankException("Cuenta inexistente: " + number);
        }
        return a;
    }

    public synchronized void freeze(String number) throws BankException {
        Account a = requireCustomerAccount(number);
        if (a.getStatus() == Account.CLOSED) {
            throw new BankException("La cuenta esta cerrada");
        }
        a.setStatus(Account.FROZEN);
    }

    public synchronized void unfreeze(String number) throws BankException {
        Account a = requireCustomerAccount(number);
        if (a.getStatus() != Account.FROZEN) {
            throw new BankException("La cuenta no esta congelada");
        }
        a.setStatus(Account.ACTIVE);
    }

    public synchronized void close(String number) throws BankException {
        Account a = requireCustomerAccount(number);
        if (a.getStatus() == Account.CLOSED) {
            throw new BankException("La cuenta ya esta cerrada");
        }
        if (a.getBalance() != 0) {
            throw new BankException("Solo se puede cerrar con saldo cero (saldo: "
                    + Money.format(a.getBalance()) + ")");
        }
        a.setStatus(Account.CLOSED);
    }

    private Account requireCustomerAccount(String number) throws BankException {
        Account a = getAccount(number);
        if (!a.isCustomerAccount()) {
            throw new BankException("Operacion no permitida sobre cuentas GL");
        }
        return a;
    }

    // ------------------------------------------------------------------
    // Operaciones
    // ------------------------------------------------------------------

    /** Deposito en efectivo: debita GL-CASH, acredita la cuenta. */
    public synchronized Transaction deposit(String account, long amount, String reference,
            String description) throws BankException {
        requireCustomerAccount(account);
        Vector e = new Vector();
        e.addElement(new Entry(GL_CASH, Entry.DEBIT, amount));
        e.addElement(new Entry(account, Entry.CREDIT, amount));
        return post(reference, describe(description, "Deposito"), e);
    }

    /** Retiro en efectivo: debita la cuenta, acredita GL-CASH. */
    public synchronized Transaction withdraw(String account, long amount, String reference,
            String description) throws BankException {
        requireCustomerAccount(account);
        Vector e = new Vector();
        e.addElement(new Entry(account, Entry.DEBIT, amount));
        e.addElement(new Entry(GL_CASH, Entry.CREDIT, amount));
        return post(reference, describe(description, "Retiro"), e);
    }

    /** Transferencia entre cuentas de clientes. */
    public synchronized Transaction transfer(String from, String to, long amount,
            String reference, String description) throws BankException {
        if (from.equals(to)) {
            throw new BankException("Origen y destino son la misma cuenta");
        }
        requireCustomerAccount(from);
        requireCustomerAccount(to);
        Vector e = new Vector();
        e.addElement(new Entry(from, Entry.DEBIT, amount));
        e.addElement(new Entry(to, Entry.CREDIT, amount));
        return post(reference, describe(description, "Transferencia"), e);
    }

    /** Cobro de comision: debita la cuenta, acredita GL-FEE-INC. */
    public synchronized Transaction chargeFee(String account, long amount, String reference,
            String description) throws BankException {
        requireCustomerAccount(account);
        Vector e = new Vector();
        e.addElement(new Entry(account, Entry.DEBIT, amount));
        e.addElement(new Entry(GL_FEE_INCOME, Entry.CREDIT, amount));
        return post(reference, describe(description, "Comision"), e);
    }

    /**
     * Acredita un mes de interes a todas las cuentas de ahorro activas con
     * saldo positivo. La tasa se expresa en puntos basicos anuales
     * (500 = 5.00%). Devuelve cuantas cuentas recibieron interes.
     */
    public synchronized int applyMonthlyInterest(int annualBasisPoints) throws BankException {
        if (annualBasisPoints <= 0) {
            throw new BankException("Tasa invalida");
        }
        int count = 0;
        Vector numbers = new Vector();
        Enumeration en = accounts.keys();
        while (en.hasMoreElements()) {
            numbers.addElement(en.nextElement());
        }
        for (int i = 0; i < numbers.size(); i++) {
            Account a = (Account) accounts.get((String) numbers.elementAt(i));
            if (a.getType() != Account.SAVINGS || a.getStatus() != Account.ACTIVE
                    || a.getBalance() <= 0) {
                continue;
            }
            long interest = a.getBalance() * (long) annualBasisPoints / 120000L;
            if (interest <= 0) {
                continue;
            }
            Vector e = new Vector();
            e.addElement(new Entry(GL_INTEREST_EXPENSE, Entry.DEBIT, interest));
            e.addElement(new Entry(a.getNumber(), Entry.CREDIT, interest));
            post(null, "Interes mensual", e);
            count++;
        }
        return count;
    }

    private static String describe(String description, String fallback) {
        if (description == null || description.trim().length() == 0) {
            return fallback;
        }
        return description.trim();
    }

    // ------------------------------------------------------------------
    // Motor de partida doble
    // ------------------------------------------------------------------

    /**
     * Valida y aplica una transaccion (todo o nada).
     *
     * @param reference referencia externa unica, o null
     * @param entries   Vector de Entry
     */
    public synchronized Transaction post(String reference, String description, Vector entries)
            throws BankException {
        if (reference != null && references.containsKey(reference)) {
            throw new BankException("Referencia duplicada: " + reference);
        }
        if (entries == null || entries.size() < 2) {
            throw new BankException("La transaccion requiere al menos dos asientos");
        }

        long debits = 0;
        long credits = 0;
        Hashtable projected = new Hashtable();
        for (int i = 0; i < entries.size(); i++) {
            Entry en = (Entry) entries.elementAt(i);
            if (en.getAmount() <= 0) {
                throw new BankException("El monto debe ser mayor que cero");
            }
            if (en.getSide() == Entry.DEBIT) {
                debits += en.getAmount();
            } else if (en.getSide() == Entry.CREDIT) {
                credits += en.getAmount();
            } else {
                throw new BankException("Lado de asiento invalido");
            }

            Account a = getAccount(en.getAccountNumber());
            if (a.getStatus() == Account.CLOSED) {
                throw new BankException("Cuenta cerrada: " + a.getNumber());
            }
            long delta = a.delta(en.getSide(), en.getAmount());
            if (a.getStatus() == Account.FROZEN && delta < 0) {
                throw new BankException("Cuenta congelada: " + a.getNumber());
            }
            Long current = (Long) projected.get(a.getNumber());
            long balance = (current == null) ? a.getBalance() : current.longValue();
            balance += delta;
            if (a.isCustomerAccount() && balance < -a.getOverdraftLimit()) {
                throw new BankException("Fondos insuficientes en cuenta " + a.getNumber());
            }
            projected.put(a.getNumber(), new Long(balance));
        }
        if (debits != credits) {
            throw new BankException("Transaccion descuadrada: debitos "
                    + Money.format(debits) + " creditos " + Money.format(credits));
        }

        // Aplicacion: a partir de aqui no puede fallar la validacion.
        transactionSeq++;
        long now = System.currentTimeMillis();
        Vector applied = new Vector();
        for (int i = 0; i < entries.size(); i++) {
            Entry src = (Entry) entries.elementAt(i);
            Account a = getAccount(src.getAccountNumber());
            a.applyDelta(a.delta(src.getSide(), src.getAmount()));
            Entry stored = new Entry(src.getAccountNumber(), src.getSide(), src.getAmount());
            stored.stamp(transactionSeq, now, description, a.getBalance());
            a.getEntries().addElement(stored);
            applied.addElement(stored.copy());
        }
        Transaction tx = new Transaction(transactionSeq, reference, description, now, applied);
        transactions.addElement(tx);
        if (reference != null) {
            references.put(reference, new Long(transactionSeq));
        }
        return tx;
    }

    // ------------------------------------------------------------------
    // Consultas y control
    // ------------------------------------------------------------------

    public synchronized int getTransactionCount() {
        return transactions.size();
    }

    /** Suma de saldos de cuentas deudoras menos la suma de las acreedoras. Debe ser 0. */
    public synchronized long trialBalanceDifference() {
        long debitNormal = 0;
        long creditNormal = 0;
        Enumeration en = accounts.elements();
        while (en.hasMoreElements()) {
            Account a = (Account) en.nextElement();
            if (a.isDebitNormal()) {
                debitNormal += a.getBalance();
            } else {
                creditNormal += a.getBalance();
            }
        }
        return debitNormal - creditNormal;
    }

    public synchronized boolean isBalanced() {
        return trialBalanceDifference() == 0;
    }

    public synchronized Vector accountsOf(String customerId) throws BankException {
        Customer c = getCustomer(customerId);
        Vector result = new Vector();
        Vector numbers = c.getAccountNumbers();
        for (int i = 0; i < numbers.size(); i++) {
            result.addElement(getAccount((String) numbers.elementAt(i)));
        }
        return result;
    }

    public synchronized String statement(String number) throws BankException {
        Account a = getAccount(number);
        StringBuffer sb = new StringBuffer();
        sb.append("Cuenta ").append(a.getNumber()).append(" [")
                .append(Account.typeName(a.getType())).append(", ")
                .append(Account.statusName(a.getStatus())).append("]\n");
        sb.append("Saldo: ").append(Money.format(a.getBalance())).append('\n');
        Vector entries = a.getEntries();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = (Entry) entries.elementAt(i);
            sb.append(new Date(e.getTimestamp()).toString()).append("  tx#")
                    .append(e.getTransactionId()).append("  ")
                    .append(e.getSide() == Entry.DEBIT ? "D " : "C ")
                    .append(Money.format(e.getAmount())).append("  saldo ")
                    .append(Money.format(e.getBalanceAfter())).append("  ")
                    .append(e.getDescription()).append('\n');
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------
    // Persistencia (serializacion Java 1.1)
    // ------------------------------------------------------------------

    public synchronized void save(File file) throws IOException {
        File tmp = new File(file.getPath() + ".tmp");
        ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(tmp));
        try {
            out.writeObject(this);
        } finally {
            out.close();
        }
        if (file.exists() && !file.delete()) {
            throw new IOException("No se pudo reemplazar " + file);
        }
        if (!tmp.renameTo(file)) {
            throw new IOException("No se pudo renombrar " + tmp);
        }
    }

    public static Bank load(File file) throws IOException, ClassNotFoundException {
        ObjectInputStream in = new ObjectInputStream(new FileInputStream(file));
        try {
            return (Bank) in.readObject();
        } finally {
            in.close();
        }
    }
}

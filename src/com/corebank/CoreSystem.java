package com.corebank;

import com.corebank.cash.CashModule;
import com.corebank.loan.LoanModule;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;

/** Agrupa el nucleo contable y los modulos de negocio. Se persiste como una unidad. */
public class CoreSystem implements Serializable {
    static final long serialVersionUID = 1L;

    private final Bank bank;
    private final CashModule cash;
    private final LoanModule loans;

    public CoreSystem() {
        bank = new Bank();
        cash = new CashModule(bank);
        loans = new LoanModule(bank);
    }

    public Bank getBank() {
        return bank;
    }

    public CashModule getCash() {
        return cash;
    }

    public LoanModule getLoans() {
        return loans;
    }

    /** Datos de ejemplo para ver el front con contenido. */
    public void seedDemo() throws BankException {
        cash.fundVault(Money.parse("1000000"), "SEED-VAULT");
        Customer ana = bank.openCustomer("1712345678", "Ana Perez");
        Customer luis = bank.openCustomer("0923456789", "Luis Mora");
        Account anaChk = bank.openAccount(ana.getId(), Account.CHECKING, Money.parse("500"));
        Account anaSav = bank.openAccount(ana.getId(), Account.SAVINGS, 0L);
        Account luisChk = bank.openAccount(luis.getId(), Account.CHECKING, 0L);
        bank.deposit(anaChk.getNumber(), Money.parse("2500"), "SEED-1", "Sueldo");
        bank.deposit(anaSav.getNumber(), Money.parse("12000"), "SEED-2", "Ahorro inicial");
        bank.deposit(luisChk.getNumber(), Money.parse("800.50"), "SEED-3", "Apertura");
        loans.create(luis.getId(), luisChk.getNumber(), Money.parse("5000"), 1200, 12);
    }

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

    public static CoreSystem load(File file) throws IOException, ClassNotFoundException {
        ObjectInputStream in = new ObjectInputStream(new FileInputStream(file));
        try {
            return (CoreSystem) in.readObject();
        } finally {
            in.close();
        }
    }
}

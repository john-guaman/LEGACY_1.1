package com.corebank;

import java.io.File;
import java.util.Vector;

/** Pruebas sin dependencias (no hay JUnit en JDK 1.1). Sale con codigo 1 si algo falla. */
public class BankTest {
    private static int run = 0;
    private static int failed = 0;

    private static void check(boolean cond, String name) {
        run++;
        if (!cond) {
            failed++;
            System.out.println("FALLO: " + name);
        }
    }

    private static void checkFails(Bank bank, Runnable0 op, String name) {
        run++;
        try {
            op.run();
            failed++;
            System.out.println("FALLO (debia lanzar BankException): " + name);
        } catch (BankException e) {
            // esperado
        }
    }

    /** Interfaz propia: java.lang.Runnable no permite excepciones checked. */
    interface Runnable0 {
        void run() throws BankException;
    }

    private static void checkMoney() throws Exception {
        check(Money.parse("12") == 1200L, "parse entero");
        check(Money.parse("12.3") == 1230L, "parse un decimal");
        check(Money.parse("0.05") == 5L, "parse centavos");
        check(Money.parse(".5") == 50L, "parse sin entero");
        check("-12.05".equals(Money.format(-1205L)), "format negativo");
        check("0.07".equals(Money.format(7L)), "format centavos");
        String[] bad = {"", "abc", "-5", "1.234", "1.2.3", "1e3"};
        for (int i = 0; i < bad.length; i++) {
            try {
                Money.parse(bad[i]);
                check(false, "parse invalido: " + bad[i]);
            } catch (BankException e) {
                check(true, "parse invalido");
            }
        }
    }

    public static void main(String[] args) throws Exception {
        checkMoney();

        final Bank bank = new Bank();
        Customer ana = bank.openCustomer("1700000001", "Ana Perez");
        Customer luis = bank.openCustomer("1700000002", "Luis Mora");
        final Account chk = bank.openAccount(ana.getId(), Account.CHECKING, 5000L);
        final Account sav = bank.openAccount(ana.getId(), Account.SAVINGS, 0L);
        final Account luisChk = bank.openAccount(luis.getId(), Account.CHECKING, 0L);

        // Clientes
        checkFails(bank, new Runnable0() {
            public void run() throws BankException {
                bank.openCustomer("1700000001", "Duplicado");
            }
        }, "documento duplicado");
        check(bank.accountsOf(ana.getId()).size() == 2, "cuentas de Ana");

        // Deposito / retiro
        bank.deposit(chk.getNumber(), 100000L, "R1", "Sueldo");
        check(chk.getBalance() == 100000L, "saldo tras deposito");
        bank.withdraw(chk.getNumber(), 30000L, null, null);
        check(chk.getBalance() == 70000L, "saldo tras retiro");

        // Idempotencia
        checkFails(bank, new Runnable0() {
            public void run() throws BankException {
                bank.deposit(chk.getNumber(), 100L, "R1", null);
            }
        }, "referencia duplicada");
        check(chk.getBalance() == 70000L, "referencia duplicada no altera saldo");

        // Sobregiro
        bank.withdraw(chk.getNumber(), 74000L, null, null);
        check(chk.getBalance() == -4000L, "uso de sobregiro");
        checkFails(bank, new Runnable0() {
            public void run() throws BankException {
                bank.withdraw(chk.getNumber(), 2000L, null, null);
            }
        }, "excede sobregiro");
        check(chk.getBalance() == -4000L, "saldo intacto tras rechazo");
        bank.deposit(chk.getNumber(), 34000L, null, null);
        check(chk.getBalance() == 30000L, "saldo antes de transferir");

        // Ahorro sin sobregiro
        checkFails(bank, new Runnable0() {
            public void run() throws BankException {
                bank.withdraw(sav.getNumber(), 1L, null, null);
            }
        }, "ahorro sin fondos");

        // Transferencia
        bank.transfer(chk.getNumber(), luisChk.getNumber(), 25000L, "T1", "Pago");
        check(luisChk.getBalance() == 25000L, "destino recibe");
        check(chk.getBalance() == 5000L, "origen debitado");
        checkFails(bank, new Runnable0() {
            public void run() throws BankException {
                bank.transfer(chk.getNumber(), chk.getNumber(), 1L, null, null);
            }
        }, "transferencia a la misma cuenta");

        // Atomicidad: transaccion con una pata invalida no deja rastro
        int before = bank.getTransactionCount();
        Vector bad = new Vector();
        bad.addElement(new Entry(luisChk.getNumber(), Entry.DEBIT, 100L));
        bad.addElement(new Entry("9999999999", Entry.CREDIT, 100L));
        try {
            bank.post(null, "mala", bad);
            check(false, "cuenta inexistente en post");
        } catch (BankException e) {
            check(true, "cuenta inexistente en post");
        }
        check(bank.getTransactionCount() == before, "post fallido no registra transaccion");
        check(luisChk.getBalance() == 25000L, "post fallido no altera saldos");

        // Transaccion descuadrada
        Vector unbalanced = new Vector();
        unbalanced.addElement(new Entry(luisChk.getNumber(), Entry.DEBIT, 100L));
        unbalanced.addElement(new Entry(Bank.GL_CASH, Entry.CREDIT, 99L));
        try {
            bank.post(null, "descuadrada", unbalanced);
            check(false, "descuadrada");
        } catch (BankException e) {
            check(true, "descuadrada");
        }

        // Congelar
        bank.freeze(luisChk.getNumber());
        checkFails(bank, new Runnable0() {
            public void run() throws BankException {
                bank.withdraw(luisChk.getNumber(), 100L, null, null);
            }
        }, "debito en cuenta congelada");
        bank.deposit(luisChk.getNumber(), 100L, null, null);
        check(luisChk.getBalance() == 25100L, "credito en cuenta congelada");
        bank.unfreeze(luisChk.getNumber());
        bank.withdraw(luisChk.getNumber(), 25100L, null, null);

        // Cierre
        checkFails(bank, new Runnable0() {
            public void run() throws BankException {
                bank.close(chk.getNumber());
            }
        }, "cierre con saldo");
        bank.close(luisChk.getNumber());
        check(luisChk.getStatus() == Account.CLOSED, "cuenta cerrada");
        checkFails(bank, new Runnable0() {
            public void run() throws BankException {
                bank.deposit(luisChk.getNumber(), 100L, null, null);
            }
        }, "deposito en cuenta cerrada");

        // Interes y comisiones
        bank.deposit(sav.getNumber(), 1200000L, null, null);
        int n = bank.applyMonthlyInterest(600);
        check(n == 1, "una cuenta de ahorro con interes");
        check(sav.getBalance() == 1200000L + 6000L, "interes 6% anual / 12 sobre 12000.00");
        long feeBefore = bank.getAccount(Bank.GL_FEE_INCOME).getBalance();
        bank.chargeFee(sav.getNumber(), 150L, null, "Mantenimiento");
        check(bank.getAccount(Bank.GL_FEE_INCOME).getBalance() == feeBefore + 150L,
                "comision acreditada al GL");

        // Cuadre global
        check(bank.isBalanced(), "balance de comprobacion cuadrado");
        check(bank.statement(sav.getNumber()).indexOf("Mantenimiento") >= 0,
                "estado de cuenta incluye descripcion");

        // Persistencia
        File f = new File("bank-test.dat");
        bank.save(f);
        Bank loaded = Bank.load(f);
        f.delete();
        check(loaded.getAccount(sav.getNumber()).getBalance() == sav.getBalance(),
                "saldo persistido");
        check(loaded.getTransactionCount() == bank.getTransactionCount(),
                "transacciones persistidas");
        check(loaded.isBalanced(), "cuadre tras recarga");
        try {
            loaded.deposit(chk.getNumber(), 1L, "R1", null);
            check(false, "referencias persistidas");
        } catch (BankException e) {
            check(true, "referencias persistidas");
        }

        System.out.println(run + " verificaciones, " + failed + " fallos");
        System.exit(failed == 0 ? 0 : 1);
    }
}

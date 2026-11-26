package com.corebank;

import com.corebank.cash.CashModule;
import com.corebank.cash.Till;
import com.corebank.loan.Installment;
import com.corebank.loan.Loan;
import com.corebank.loan.LoanModule;
import com.corebank.web.Form;
import com.corebank.web.Html;
import java.util.Hashtable;
import java.util.Vector;

/** Pruebas de los modulos de Caja y Prestamos y del JSON. */
public class ModulesTest {
    private static int run = 0;
    private static int failed = 0;

    private static void check(boolean cond, String name) {
        run++;
        if (!cond) {
            failed++;
            System.out.println("FALLO: " + name);
        }
    }

    private static boolean fails(Throwing op) {
        try {
            op.run();
            return false;
        } catch (BankException e) {
            return true;
        }
    }

    interface Throwing {
        void run() throws BankException;
    }

    public static void main(String[] args) throws Exception {
        final CoreSystem core = new CoreSystem();
        final Bank bank = core.getBank();
        final CashModule cash = core.getCash();
        final LoanModule loans = core.getLoans();

        Customer ana = bank.openCustomer("1", "Ana");
        final Account acc = bank.openAccount(ana.getId(), Account.CHECKING, 0L);

        // Boveda y cajas
        cash.fundVault(Money.parse("10000"), "F1");
        check(cash.vaultBalance() == 1000000L, "boveda fondeada");
        final Till t = cash.openTill("cajero1", Money.parse("2000"));
        check(cash.vaultBalance() == 800000L, "boveda tras apertura");
        check(cash.tillBalance(t.getId()) == 200000L, "caja con efectivo inicial");
        check(fails(new Throwing() {
            public void run() throws BankException {
                cash.openTill("cajero1", 0L);
            }
        }), "segunda caja abierta del mismo cajero");
        check(fails(new Throwing() {
            public void run() throws BankException {
                cash.openTill("cajero2", Money.parse("999999"));
            }
        }), "apertura mayor que boveda");

        cash.deposit(t.getId(), acc.getNumber(), Money.parse("500"), null);
        check(acc.getBalance() == 50000L, "deposito acredita cuenta");
        check(cash.tillBalance(t.getId()) == 250000L, "deposito aumenta caja");
        cash.withdraw(t.getId(), acc.getNumber(), Money.parse("100"), null);
        check(acc.getBalance() == 40000L, "retiro debita cuenta");
        check(fails(new Throwing() {
            public void run() throws BankException {
                cash.withdraw(t.getId(), acc.getNumber(), Money.parse("5000"), null);
            }
        }), "retiro sin fondos en cuenta");
        check(bank.isBalanced(), "cuadre con caja");

        // Cierre con faltante de 10.00
        long expected = cash.tillBalance(t.getId());
        cash.closeTill(t.getId(), expected - 1000L);
        check(!t.isOpen(), "caja cerrada");
        check(t.getDifference() == -1000L, "faltante registrado");
        check(bank.getAccount(Bank.GL_OVERSHORT).getBalance() == 1000L, "faltante en GL");
        check(cash.tillBalance(t.getId()) == 0L, "caja en cero al cerrar");
        check(bank.isBalanced(), "cuadre tras cierre");
        check(fails(new Throwing() {
            public void run() throws BankException {
                cash.deposit(t.getId(), acc.getNumber(), 100L, null);
            }
        }), "operar en caja cerrada");

        // Cierre con sobrante
        Till t2 = cash.openTill("cajero1", Money.parse("100"));
        cash.closeTill(t2.getId(), Money.parse("105"));
        check(t2.getDifference() == 500L, "sobrante registrado");
        check(bank.isBalanced(), "cuadre tras sobrante");

        // Prestamos: plan de amortizacion
        Vector sched = LoanModule.buildSchedule(1200000L, 1200, 12, 0L);
        check(sched.size() == 12, "12 cuotas");
        long sumPrincipal = 0;
        for (int i = 0; i < sched.size(); i++) {
            sumPrincipal += ((Installment) sched.elementAt(i)).getPrincipal();
        }
        check(sumPrincipal == 1200000L, "el capital amortizado suma el principal");
        check(((Installment) sched.elementAt(11)).getBalanceAfter() == 0L, "saldo final cero");
        long pay = ((Installment) sched.elementAt(0)).getPayment();
        check(pay >= 106000L && pay <= 107000L, "cuota ~106.62 para 12000 al 12% en 12 meses");

        // Prestamos: flujo
        final Loan loan = loans.create(ana.getId(), acc.getNumber(), Money.parse("3000"), 1800, 6);
        check(loan.getStatus() == Loan.PENDING, "prestamo pendiente");
        check(fails(new Throwing() {
            public void run() throws BankException {
                loans.payNext(loan.getId());
            }
        }), "cobrar prestamo no desembolsado");
        long before = acc.getBalance();
        loans.disburse(loan.getId());
        check(acc.getBalance() == before + 300000L, "desembolso acredita la cuenta");
        check(loans.portfolioBalance() == 300000L, "cartera en GL");
        check(fails(new Throwing() {
            public void run() throws BankException {
                loans.disburse(loan.getId());
            }
        }), "doble desembolso");

        bank.deposit(acc.getNumber(), Money.parse("1000"), null, null);
        for (int i = 0; i < 6; i++) {
            loans.payNext(loan.getId());
        }
        check(loan.getStatus() == Loan.PAID, "prestamo cancelado");
        check(loans.portfolioBalance() == 0L, "cartera en cero");
        check(bank.getAccount(Bank.GL_INTEREST_INCOME).getBalance() > 0L, "interes devengado");
        check(bank.isBalanced(), "cuadre final");
        check(fails(new Throwing() {
            public void run() throws BankException {
                loans.create("C999999", acc.getNumber(), 100L, 100, 1);
            }
        }), "cliente inexistente");
        check(fails(new Throwing() {
            public void run() throws BankException {
                loans.create(core.getBank().getCustomer("C000001").getId(), acc.getNumber(),
                        100L, 100, 1000);
            }
        }), "plazo fuera de rango");

        // Formularios y HTML
        Hashtable h = Form.parse("a=x%22y&b=hola+mundo&c=%F1&d");
        check("x\"y".equals(h.get("a")), "form: escape %22");
        check("hola mundo".equals(h.get("b")), "form: + es espacio");
        check("\u00f1".equals(h.get("c")), "form: byte latin-1");
        check("".equals(h.get("d")), "form: clave sin valor");
        check("100%".equals(Form.decode("100%")), "form: % suelto se conserva");
        check("&lt;b&gt; &amp; &quot;".equals(Html.esc("<b> & \"")), "html: escape");
        check("&#8364;".equals(Html.esc("\u20ac")), "html: entidad fuera de Latin-1");
        check("1,234,567.50".equals(Html.money("1234567.50")), "html: miles");
        check("-12.05".equals(Html.money("-12.05")), "html: negativo corto");
        check("-1,000.00".equals(Html.money("-1000.00")), "html: negativo con miles");
        check("0.07".equals(Html.money("0.07")), "html: centavos");

        // Persistencia del sistema completo
        java.io.File f = new java.io.File("core-test.dat");
        core.save(f);
        CoreSystem back = CoreSystem.load(f);
        f.delete();
        check(back.getBank().isBalanced(), "sistema recargado cuadrado");
        check(back.getLoans().listLoans().size() == 1, "prestamos persistidos");
        check(back.getCash().listTills().size() == 2, "cajas persistidas");

        System.out.println(run + " verificaciones, " + failed + " fallos");
        System.exit(failed == 0 ? 0 : 1);
    }
}

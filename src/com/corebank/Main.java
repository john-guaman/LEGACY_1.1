package com.corebank;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.StringTokenizer;
import java.util.Vector;

/** Consola interactiva del core bancario. Uso: java com.corebank.Main [archivo.dat] */
public class Main {

    private static final String HELP =
            "Comandos:\n"
            + "  customer <documento> <nombre...>      crea cliente\n"
            + "  account <cliente> <checking|savings> [sobregiro]\n"
            + "  accounts <cliente>                    lista cuentas del cliente\n"
            + "  deposit <cuenta> <monto> [ref]\n"
            + "  withdraw <cuenta> <monto> [ref]\n"
            + "  transfer <origen> <destino> <monto> [ref]\n"
            + "  fee <cuenta> <monto> [ref]\n"
            + "  balance <cuenta>\n"
            + "  statement <cuenta>\n"
            + "  freeze|unfreeze|close <cuenta>\n"
            + "  interest <puntos-basicos-anuales>     ej: 500 = 5%\n"
            + "  trial                                 verifica cuadre contable\n"
            + "  save | help | quit";

    public static void main(String[] args) throws Exception {
        File file = new File(args.length > 0 ? args[0] : "bank.dat");
        Bank bank;
        if (file.exists()) {
            bank = Bank.load(file);
            System.out.println("Datos cargados de " + file);
        } else {
            bank = new Bank();
        }
        System.out.println("Core bancario. Escribe 'help' para ver comandos.");

        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        while (true) {
            System.out.print("> ");
            System.out.flush();
            String line = in.readLine();
            if (line == null) {
                break;
            }
            line = line.trim();
            if (line.length() == 0) {
                continue;
            }
            if (line.equals("quit") || line.equals("exit")) {
                break;
            }
            try {
                run(bank, file, line);
            } catch (BankException e) {
                System.out.println("ERROR: " + e.getMessage());
            } catch (IOException e) {
                System.out.println("ERROR de E/S: " + e.getMessage());
            }
        }
        try {
            bank.save(file);
            System.out.println("Guardado en " + file);
        } catch (IOException e) {
            System.out.println("No se pudo guardar: " + e.getMessage());
        }
    }

    private static String arg(Vector t, int i) throws BankException {
        if (i >= t.size()) {
            throw new BankException("Faltan argumentos (ver 'help')");
        }
        return (String) t.elementAt(i);
    }

    private static String optional(Vector t, int i) {
        return (i < t.size()) ? (String) t.elementAt(i) : null;
    }

    private static void run(Bank bank, File file, String line)
            throws BankException, IOException {
        StringTokenizer st = new StringTokenizer(line);
        Vector t = new Vector();
        while (st.hasMoreTokens()) {
            t.addElement(st.nextToken());
        }
        String cmd = ((String) t.elementAt(0)).toLowerCase();

        if (cmd.equals("help")) {
            System.out.println(HELP);
        } else if (cmd.equals("customer")) {
            String doc = arg(t, 1);
            StringBuffer name = new StringBuffer();
            for (int i = 2; i < t.size(); i++) {
                if (i > 2) {
                    name.append(' ');
                }
                name.append((String) t.elementAt(i));
            }
            Customer c = bank.openCustomer(doc, name.toString());
            System.out.println("Cliente creado: " + c);
        } else if (cmd.equals("account")) {
            String kind = arg(t, 2).toLowerCase();
            int type;
            if (kind.equals("checking")) {
                type = Account.CHECKING;
            } else if (kind.equals("savings")) {
                type = Account.SAVINGS;
            } else {
                throw new BankException("Tipo: checking o savings");
            }
            long od = (optional(t, 3) == null) ? 0L : Money.parse(optional(t, 3));
            Account a = bank.openAccount(arg(t, 1), type, od);
            System.out.println("Cuenta creada: " + a.getNumber());
        } else if (cmd.equals("accounts")) {
            Vector list = bank.accountsOf(arg(t, 1));
            for (int i = 0; i < list.size(); i++) {
                Account a = (Account) list.elementAt(i);
                System.out.println(a.getNumber() + "  " + Account.typeName(a.getType())
                        + "  " + Money.format(a.getBalance()) + "  "
                        + Account.statusName(a.getStatus()));
            }
        } else if (cmd.equals("deposit")) {
            Transaction tx = bank.deposit(arg(t, 1), Money.parse(arg(t, 2)),
                    optional(t, 3), null);
            System.out.println("OK tx#" + tx.getId());
        } else if (cmd.equals("withdraw")) {
            Transaction tx = bank.withdraw(arg(t, 1), Money.parse(arg(t, 2)),
                    optional(t, 3), null);
            System.out.println("OK tx#" + tx.getId());
        } else if (cmd.equals("transfer")) {
            Transaction tx = bank.transfer(arg(t, 1), arg(t, 2), Money.parse(arg(t, 3)),
                    optional(t, 4), null);
            System.out.println("OK tx#" + tx.getId());
        } else if (cmd.equals("fee")) {
            Transaction tx = bank.chargeFee(arg(t, 1), Money.parse(arg(t, 2)),
                    optional(t, 3), null);
            System.out.println("OK tx#" + tx.getId());
        } else if (cmd.equals("balance")) {
            System.out.println(Money.format(bank.getAccount(arg(t, 1)).getBalance()));
        } else if (cmd.equals("statement")) {
            System.out.print(bank.statement(arg(t, 1)));
        } else if (cmd.equals("freeze")) {
            bank.freeze(arg(t, 1));
            System.out.println("Cuenta congelada");
        } else if (cmd.equals("unfreeze")) {
            bank.unfreeze(arg(t, 1));
            System.out.println("Cuenta activa");
        } else if (cmd.equals("close")) {
            bank.close(arg(t, 1));
            System.out.println("Cuenta cerrada");
        } else if (cmd.equals("interest")) {
            int bp;
            try {
                bp = Integer.parseInt(arg(t, 1));
            } catch (NumberFormatException e) {
                throw new BankException("Tasa invalida");
            }
            System.out.println("Cuentas con interes: " + bank.applyMonthlyInterest(bp));
        } else if (cmd.equals("trial")) {
            long diff = bank.trialBalanceDifference();
            System.out.println(diff == 0 ? "CUADRADO" : "DESCUADRE: " + Money.format(diff));
        } else if (cmd.equals("save")) {
            bank.save(file);
            System.out.println("Guardado en " + file);
        } else {
            throw new BankException("Comando desconocido: " + cmd + " (ver 'help')");
        }
    }
}

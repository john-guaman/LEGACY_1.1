package com.corebank.web;

import com.corebank.Account;
import com.corebank.Bank;
import com.corebank.BankException;
import com.corebank.CoreSystem;
import com.corebank.Customer;
import com.corebank.Entry;
import com.corebank.Money;
import com.corebank.cash.CashModule;
import com.corebank.cash.Till;
import com.corebank.loan.Installment;
import com.corebank.loan.Loan;
import com.corebank.loan.LoanModule;
import java.io.File;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Hashtable;
import java.util.StringTokenizer;
import java.util.Vector;

/**
 * API JSON del core. Todas las llamadas se serializan con un unico candado
 * sobre el CoreSystem y cada POST exitoso persiste el estado.
 */
public class Api {
    private final CoreSystem core;
    private final Bank bank;
    private final CashModule cash;
    private final LoanModule loans;
    private final File dataFile;
    private final Hashtable users = new Hashtable();
    private final Hashtable sessions = new Hashtable();
    private final SecureRandom random = new SecureRandom();

    public Api(CoreSystem core, File dataFile) {
        this.core = core;
        this.bank = core.getBank();
        this.cash = core.getCash();
        this.loans = core.getLoans();
        this.dataFile = dataFile;
        addUser(new User("admin", "admin1234", User.ADMIN, "Admin"));
        addUser(new User("cajero1", "caja1234", User.TELLER, "Cajero 1"));
        addUser(new User("cajero2", "caja5678", User.TELLER, "Cajero 2"));
    }

    private void addUser(User u) {
        users.put(u.getName(), u);
    }

    // ------------------------------------------------------------------
    // Entrada
    // ------------------------------------------------------------------

    public HttpResponse handle(HttpRequest req) {
        try {
            synchronized (core) {
                HttpResponse r = dispatch(req);
                if (req.getMethod().equals("POST") && r.getStatus() == 200
                        && !req.getPath().equals("/api/login")) {
                    persist();
                }
                return r;
            }
        } catch (ApiException e) {
            return error(e.getStatus(), e.getMessage());
        } catch (BankException e) {
            return error(400, e.getMessage());
        } catch (Exception e) {
            e.printStackTrace();
            return error(500, "Error interno");
        }
    }

    private void persist() {
        try {
            core.save(dataFile);
        } catch (IOException e) {
            System.err.println("No se pudo guardar el estado: " + e.getMessage());
        }
    }

    private static HttpResponse error(int status, String message) {
        return HttpResponse.json(status, new JsonObject().put("error", message).toString());
    }

    private static HttpResponse ok(String json) {
        return HttpResponse.json(200, json);
    }

    private static Vector segments(String path) {
        Vector parts = new Vector();
        StringTokenizer st = new StringTokenizer(path, "/");
        while (st.hasMoreTokens()) {
            parts.addElement(st.nextToken());
        }
        return parts;
    }

    private static String part(Vector p, int i) {
        return (i < p.size()) ? (String) p.elementAt(i) : "";
    }

    // ------------------------------------------------------------------
    // Enrutamiento
    // ------------------------------------------------------------------

    private HttpResponse dispatch(HttpRequest req) throws ApiException, BankException {
        String method = req.getMethod();
        Vector p = segments(req.getPath());
        String r1 = part(p, 1);
        String r2 = part(p, 2);
        String r3 = part(p, 3);
        boolean get = method.equals("GET");
        boolean post = method.equals("POST");

        if (r1.equals("login") && post) {
            return login(req);
        }
        User user = authenticate(req);

        if (r1.equals("me") && get) {
            return ok(userJson(user).toString());
        }
        if (r1.equals("dashboard") && get) {
            return ok(dashboard().toString());
        }

        // Clientes
        if (r1.equals("customers")) {
            if (r2.length() == 0 && get) {
                return ok(customers().toString());
            }
            if (r2.length() == 0 && post) {
                Hashtable b = body(req);
                Customer c = bank.openCustomer(str(b, "documentId"), str(b, "name"));
                return ok(customerJson(c).toString());
            }
            if (r2.length() > 0 && r3.length() == 0 && get) {
                return ok(customerDetail(bank.getCustomer(r2)).toString());
            }
        }

        // Cuentas
        if (r1.equals("accounts")) {
            if (r2.length() == 0 && post) {
                Hashtable b = body(req);
                String kind = str(b, "type");
                int type = kind.equals("SAVINGS") ? Account.SAVINGS : Account.CHECKING;
                long od = (str(b, "overdraft").length() == 0) ? 0L
                        : Money.parse(str(b, "overdraft"));
                Account a = bank.openAccount(str(b, "customerId"), type, od);
                return ok(accountJson(a).toString());
            }
            if (r2.length() > 0 && r3.length() == 0 && get) {
                return ok(accountDetail(bank.getAccount(r2)).toString());
            }
            if (r2.length() > 0 && post) {
                if (r3.equals("freeze")) {
                    bank.freeze(r2);
                } else if (r3.equals("unfreeze")) {
                    bank.unfreeze(r2);
                } else if (r3.equals("close")) {
                    requireAdmin(user);
                    bank.close(r2);
                } else {
                    throw new ApiException(404, "Accion desconocida");
                }
                return ok(accountDetail(bank.getAccount(r2)).toString());
            }
        }

        if (r1.equals("transfers") && post) {
            Hashtable b = body(req);
            bank.transfer(str(b, "from"), str(b, "to"), Money.parse(str(b, "amount")),
                    optional(b, "reference"), optional(b, "description"));
            return ok(new JsonObject().put("ok", true).toString());
        }

        // Caja
        if (r1.equals("cash")) {
            return cashRoutes(req, user, r2, r3, part(p, 4));
        }

        // Prestamos
        if (r1.equals("loans")) {
            if (r2.length() == 0 && get) {
                return ok(loanList().toString());
            }
            if (r2.length() == 0 && post) {
                Hashtable b = body(req);
                Loan l = loans.create(str(b, "customerId"), str(b, "accountNumber"),
                        Money.parse(str(b, "principal")), (int) parseBasisPoints(str(b, "rate")),
                        parseInt(str(b, "months"), "Plazo"));
                return ok(loanJson(l, true).toString());
            }
            if (r2.length() > 0 && r3.length() == 0 && get) {
                return ok(loanJson(loans.getLoan(r2), true).toString());
            }
            if (r2.length() > 0 && post) {
                if (r3.equals("disburse")) {
                    requireAdmin(user);
                    loans.disburse(r2);
                } else if (r3.equals("pay")) {
                    loans.payNext(r2);
                } else {
                    throw new ApiException(404, "Accion desconocida");
                }
                return ok(loanJson(loans.getLoan(r2), true).toString());
            }
        }

        // Contabilidad
        if (r1.equals("gl") && get) {
            requireAdmin(user);
            return ok(glJson().toString());
        }

        throw new ApiException(404, "Ruta no encontrada");
    }

    private HttpResponse cashRoutes(HttpRequest req, User user, String r2, String r3, String r4)
            throws ApiException, BankException {
        boolean get = req.getMethod().equals("GET");
        boolean post = req.getMethod().equals("POST");

        if (r2.equals("vault")) {
            if (r3.length() == 0 && get) {
                return ok(new JsonObject().put("balance", Money.format(cash.vaultBalance()))
                        .toString());
            }
            if (r3.equals("fund") && post) {
                requireAdmin(user);
                Hashtable b = body(req);
                cash.fundVault(Money.parse(str(b, "amount")), optional(b, "reference"));
                return ok(new JsonObject().put("balance", Money.format(cash.vaultBalance()))
                        .toString());
            }
        }
        if (r2.equals("tills")) {
            if (r3.length() == 0 && get) {
                JsonArray arr = new JsonArray();
                Vector list = cash.listTills();
                for (int i = 0; i < list.size(); i++) {
                    Till t = (Till) list.elementAt(i);
                    if (user.isAdmin() || t.getTeller().equals(user.getName())) {
                        arr.add(tillJson(t));
                    }
                }
                return ok(arr.toString());
            }
            if (r3.length() == 0 && post) {
                Hashtable b = body(req);
                long opening = (str(b, "openingAmount").length() == 0) ? 0L
                        : Money.parse(str(b, "openingAmount"));
                Till t = cash.openTill(user.getName(), opening);
                return ok(tillJson(t).toString());
            }
            if (r3.length() > 0 && post) {
                Till t = cash.getTill(r3);
                if (!user.isAdmin() && !t.getTeller().equals(user.getName())) {
                    throw new ApiException(403, "Esa caja pertenece a otro cajero");
                }
                Hashtable b = body(req);
                if (r4.equals("deposit")) {
                    cash.deposit(r3, str(b, "account"), Money.parse(str(b, "amount")),
                            optional(b, "reference"));
                } else if (r4.equals("withdraw")) {
                    cash.withdraw(r3, str(b, "account"), Money.parse(str(b, "amount")),
                            optional(b, "reference"));
                } else if (r4.equals("close")) {
                    cash.closeTill(r3, Money.parse(str(b, "counted")));
                } else {
                    throw new ApiException(404, "Accion desconocida");
                }
                return ok(tillJson(cash.getTill(r3)).toString());
            }
        }
        throw new ApiException(404, "Ruta no encontrada");
    }

    // ------------------------------------------------------------------
    // Autenticacion
    // ------------------------------------------------------------------

    private HttpResponse login(HttpRequest req) throws ApiException, BankException {
        Hashtable b = body(req);
        User u = (User) users.get(str(b, "user").toLowerCase());
        if (u == null || !u.checkPin(str(b, "pin"))) {
            throw new ApiException(401, "Usuario o clave incorrectos");
        }
        String token = Long.toHexString(random.nextLong()) + Long.toHexString(random.nextLong());
        sessions.put(token, u);
        return ok(userJson(u).put("token", token).toString());
    }

    private User authenticate(HttpRequest req) throws ApiException {
        String token = req.getHeader("x-token");
        User u = (token == null) ? null : (User) sessions.get(token);
        if (u == null) {
            throw new ApiException(401, "Sesion no valida");
        }
        return u;
    }

    private static void requireAdmin(User u) throws ApiException {
        if (!u.isAdmin()) {
            throw new ApiException(403, "Requiere rol administrador");
        }
    }

    private static JsonObject userJson(User u) {
        return new JsonObject().put("user", u.getName()).put("name", u.getDisplayName())
                .put("role", u.getRole());
    }

    // ------------------------------------------------------------------
    // Entrada de datos
    // ------------------------------------------------------------------

    private static Hashtable body(HttpRequest req) throws BankException {
        return Json.parseObject(req.getBody());
    }

    private static String str(Hashtable b, String key) {
        String v = (String) b.get(key);
        return (v == null) ? "" : v.trim();
    }

    private static String optional(Hashtable b, String key) {
        String v = str(b, key);
        return (v.length() == 0) ? null : v;
    }

    private static int parseInt(String s, String what) throws BankException {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new BankException(what + " invalido");
        }
    }

    /** "12.5" (porcentaje anual) -> 1250 puntos basicos. */
    private static long parseBasisPoints(String s) throws BankException {
        return Money.parse(s);
    }

    // ------------------------------------------------------------------
    // Serializacion a JSON
    // ------------------------------------------------------------------

    private JsonObject dashboard() throws BankException {
        long deposits = 0;
        int customerAccounts = 0;
        Vector all = bank.allAccounts();
        for (int i = 0; i < all.size(); i++) {
            Account a = (Account) all.elementAt(i);
            if (a.getType() == Account.CHECKING || a.getType() == Account.SAVINGS) {
                customerAccounts++;
                deposits += a.getBalance();
            }
        }
        return new JsonObject()
                .put("customers", bank.allCustomers().size())
                .put("accounts", customerAccounts)
                .put("deposits", Money.format(deposits))
                .put("vault", Money.format(cash.vaultBalance()))
                .put("openTills", cash.openTillCount())
                .put("activeLoans", loans.activeCount())
                .put("portfolio", Money.format(loans.portfolioBalance()))
                .put("transactions", bank.getTransactionCount())
                .put("balanced", bank.isBalanced());
    }

    private JsonArray customers() throws BankException {
        JsonArray arr = new JsonArray();
        Vector list = bank.allCustomers();
        for (int i = 0; i < list.size(); i++) {
            arr.add(customerJson((Customer) list.elementAt(i)));
        }
        return arr;
    }

    private JsonObject customerJson(Customer c) throws BankException {
        long total = 0;
        Vector accs = bank.accountsOf(c.getId());
        for (int i = 0; i < accs.size(); i++) {
            total += ((Account) accs.elementAt(i)).getBalance();
        }
        return new JsonObject().put("id", c.getId()).put("documentId", c.getDocumentId())
                .put("name", c.getName()).put("accounts", accs.size())
                .put("totalBalance", Money.format(total));
    }

    private JsonObject customerDetail(Customer c) throws BankException {
        JsonArray arr = new JsonArray();
        Vector accs = bank.accountsOf(c.getId());
        for (int i = 0; i < accs.size(); i++) {
            arr.add(accountJson((Account) accs.elementAt(i)));
        }
        return customerJson(c).putRaw("accountList", arr.toString());
    }

    private JsonObject accountJson(Account a) throws BankException {
        String owner = "";
        if (a.getCustomerId() != null) {
            owner = bank.getCustomer(a.getCustomerId()).getName();
        }
        return new JsonObject().put("number", a.getNumber())
                .put("customerId", a.getCustomerId() == null ? "" : a.getCustomerId())
                .put("customerName", owner)
                .put("type", a.getType() == Account.SAVINGS ? "SAVINGS" : "CHECKING")
                .put("typeName", Account.typeName(a.getType()))
                .put("status", Account.statusName(a.getStatus()))
                .put("balance", Money.format(a.getBalance()))
                .put("overdraft", Money.format(a.getOverdraftLimit()));
    }

    private JsonObject accountDetail(Account a) throws BankException {
        JsonArray arr = new JsonArray();
        Vector entries = a.getEntries();
        int shown = 0;
        for (int i = entries.size() - 1; i >= 0 && shown < 100; i--, shown++) {
            Entry e = (Entry) entries.elementAt(i);
            arr.add(new JsonObject().put("tx", e.getTransactionId())
                    .put("date", e.getTimestamp())
                    .put("side", e.getSide() == Entry.DEBIT ? "D" : "C")
                    .put("amount", Money.format(e.getAmount()))
                    .put("balanceAfter", Money.format(e.getBalanceAfter()))
                    .put("description", e.getDescription()));
        }
        return accountJson(a).putRaw("entries", arr.toString());
    }

    private JsonObject tillJson(Till t) throws BankException {
        return new JsonObject().put("id", t.getId()).put("teller", t.getTeller())
                .put("status", t.isOpen() ? "OPEN" : "CLOSED")
                .put("openedAt", t.getOpenedAt()).put("closedAt", t.getClosedAt())
                .put("openingAmount", Money.format(t.getOpeningAmount()))
                .put("balance", Money.format(cash.tillBalance(t.getId())))
                .put("counted", Money.format(t.getCountedAmount()))
                .put("difference", Money.format(t.getDifference()))
                .put("deposits", t.getDeposits()).put("withdrawals", t.getWithdrawals());
    }

    private JsonArray loanList() throws BankException {
        JsonArray arr = new JsonArray();
        Vector list = loans.listLoans();
        for (int i = 0; i < list.size(); i++) {
            arr.add(loanJson((Loan) list.elementAt(i), false));
        }
        return arr;
    }

    private JsonObject loanJson(Loan l, boolean withSchedule) throws BankException {
        Customer c = bank.getCustomer(l.getCustomerId());
        Installment next = l.nextInstallment();
        JsonObject o = new JsonObject().put("id", l.getId()).put("customerId", c.getId())
                .put("customerName", c.getName()).put("accountNumber", l.getAccountNumber())
                .put("principal", Money.format(l.getPrincipal()))
                .put("rate", Money.format(l.getAnnualBasisPoints()))
                .put("months", l.getMonths())
                .put("status", Loan.statusName(l.getStatus()))
                .put("createdAt", l.getCreatedAt()).put("disbursedAt", l.getDisbursedAt())
                .put("outstanding", Money.format(l.outstandingPrincipal()))
                .put("payment", Money.format(firstPayment(l)));
        if (next != null && l.getStatus() == Loan.ACTIVE) {
            o.put("nextDue", next.getDueDate()).put("nextPayment",
                    Money.format(next.getPayment()));
        }
        if (withSchedule) {
            JsonArray arr = new JsonArray();
            Vector ins = l.getInstallments();
            for (int i = 0; i < ins.size(); i++) {
                Installment in = (Installment) ins.elementAt(i);
                arr.add(new JsonObject().put("number", in.getNumber())
                        .put("dueDate", in.getDueDate())
                        .put("payment", Money.format(in.getPayment()))
                        .put("principal", Money.format(in.getPrincipal()))
                        .put("interest", Money.format(in.getInterest()))
                        .put("balanceAfter", Money.format(in.getBalanceAfter()))
                        .put("paid", in.isPaid()));
            }
            o.putRaw("schedule", arr.toString());
        }
        return o;
    }

    private static long firstPayment(Loan l) {
        Vector ins = l.getInstallments();
        if (ins.size() == 0) {
            return 0L;
        }
        return ((Installment) ins.elementAt(0)).getPayment();
    }

    private JsonObject glJson() {
        JsonArray arr = new JsonArray();
        Vector all = bank.allAccounts();
        for (int i = 0; i < all.size(); i++) {
            Account a = (Account) all.elementAt(i);
            if (a.getCustomerId() != null) {
                continue;
            }
            arr.add(new JsonObject().put("number", a.getNumber())
                    .put("nature", a.getType() == Account.GL_DEBIT_NORMAL ? "DEUDORA" : "ACREEDORA")
                    .put("balance", Money.format(a.getBalance())));
        }
        return new JsonObject().putRaw("accounts", arr.toString())
                .put("difference", Money.format(bank.trialBalanceDifference()))
                .put("balanced", bank.isBalanced())
                .put("transactions", bank.getTransactionCount());
    }
}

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
import java.util.Vector;

/**
 * Sitio web del core: paginas HTML 3.2 generadas en el servidor, formularios
 * con POST y redireccion, frames y cookie de sesion. Sin JavaScript.
 *
 * Todas las peticiones se serializan con un unico candado sobre el CoreSystem
 * y cada POST exitoso (redireccion) persiste el estado.
 */
public class Site {
    private static class Session {
        final User user;
        String flash;

        Session(User user) {
            this.user = user;
        }
    }

    private static final String COOKIE = "sid";

    private final CoreSystem core;
    private final Bank bank;
    private final CashModule cash;
    private final LoanModule loans;
    private final File dataFile;
    private final Hashtable users = new Hashtable();
    private final Hashtable sessions = new Hashtable();
    private final SecureRandom random = new SecureRandom();
    private int hits = 0;

    public Site(CoreSystem core, File dataFile) {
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
                if (req.getMethod().equals("POST") && r.getStatus() == 302
                        && !req.getPath().equals("/login")) {
                    persist();
                }
                return r;
            }
        } catch (BankException e) {
            return errorPage(e.getMessage(), backTo(req));
        } catch (Exception e) {
            e.printStackTrace();
            return HttpResponse.html(500, Html.head("Error")
                    + "<H2>Error interno del servidor</H2><P>Intente de nuevo m&aacute;s tarde.</P>"
                    + Html.foot());
        }
    }

    private void persist() {
        try {
            core.save(dataFile);
        } catch (IOException e) {
            System.err.println("No se pudo guardar el estado: " + e.getMessage());
        }
    }

    private HttpResponse dispatch(HttpRequest req) throws BankException {
        String path = req.getPath();
        boolean post = req.getMethod().equals("POST");
        if (!post && !req.getMethod().equals("GET") && !req.getMethod().equals("HEAD")) {
            return HttpResponse.text(405, "Metodo no permitido");
        }

        if (path.equals("/login")) {
            return post ? doLogin(req) : loginPage("");
        }
        if (path.equals("/logout")) {
            String sid = req.cookie(COOKIE);
            if (sid != null) {
                sessions.remove(sid);
            }
            return HttpResponse.redirect("/login")
                    .header("Set-Cookie", COOKIE + "=; path=/; expires=Thu, 01-Jan-1970 00:00:00 GMT");
        }

        Session s = sessionOf(req);
        if (s == null) {
            return HttpResponse.redirect("/login");
        }

        // Marcos
        if (path.equals("/") || path.equals("/app")) {
            return frameset();
        }
        if (path.equals("/frame/top")) {
            return topFrame(s);
        }
        if (path.equals("/frame/nav")) {
            return navFrame(s);
        }

        if (path.equals("/home")) {
            return home(s);
        }

        // Clientes y cuentas
        if (path.equals("/customers")) {
            return customerList(s, req.param("q"));
        }
        if (path.equals("/customers/new")) {
            return post ? createCustomer(s, req) : customerForm(s);
        }
        if (path.equals("/customer")) {
            return customerPage(s, req.param("id"));
        }
        if (path.equals("/account/new")) {
            return post ? createAccount(s, req) : accountForm(s, req.param("customer"));
        }
        if (path.equals("/account")) {
            return accountPage(s, req.param("no"));
        }
        if (path.equals("/account/action") && post) {
            return accountAction(s, req);
        }
        if (path.equals("/transfer")) {
            return post ? doTransfer(s, req) : transferForm(s, req.param("from"));
        }

        // Caja
        if (path.equals("/cash")) {
            return cashPage(s);
        }
        if (path.equals("/cash/fund")) {
            return post ? fundVault(s, req) : fundForm(s);
        }
        if (path.equals("/cash/open") && post) {
            return openTill(s, req);
        }
        if (path.equals("/cash/op")) {
            return post ? tillOperation(s, req) : tillOpForm(s, req.param("till"), req.param("kind"));
        }
        if (path.equals("/cash/close")) {
            return post ? closeTill(s, req) : closeForm(s, req.param("till"));
        }

        // Prestamos
        if (path.equals("/loans")) {
            return loanList(s);
        }
        if (path.equals("/loan")) {
            return loanPage(s, req.param("id"));
        }
        if (path.equals("/loan/new")) {
            return post ? createLoan(s, req) : loanForm(s, req.param("customer"));
        }
        if (path.equals("/loan/disburse") && post) {
            return disburse(s, req);
        }
        if (path.equals("/loan/pay") && post) {
            return payLoan(s, req);
        }

        // Contabilidad
        if (path.equals("/gl")) {
            return ledger(s);
        }

        return HttpResponse.html(404, Html.head("No encontrado")
                + "<H2>404 - P&aacute;gina no encontrada</H2>"
                + Html.link("/home", "Volver al inicio") + Html.foot());
    }

    // ------------------------------------------------------------------
    // Sesion
    // ------------------------------------------------------------------

    private Session sessionOf(HttpRequest req) {
        String sid = req.cookie(COOKIE);
        return (sid == null) ? null : (Session) sessions.get(sid);
    }

    private HttpResponse doLogin(HttpRequest req) {
        User u = (User) users.get(req.param("user").toLowerCase());
        if (u == null || !u.checkPin(req.param("pin"))) {
            return loginPage("Usuario o clave incorrectos.");
        }
        String sid = Long.toHexString(random.nextLong()) + Long.toHexString(random.nextLong());
        sessions.put(sid, new Session(u));
        return HttpResponse.redirect("/app")
                .header("Set-Cookie", COOKIE + "=" + sid + "; path=/; HttpOnly");
    }

    /** Redirige guardando un mensaje que se muestra una vez en la pagina siguiente. */
    private static HttpResponse redirect(Session s, String location, String flash) {
        s.flash = flash;
        return HttpResponse.redirect(location);
    }

    private static String backTo(HttpRequest req) {
        String ref = req.getHeader("referer");
        if (ref != null && (ref.startsWith("http://") || ref.startsWith("https://"))
                && ref.indexOf('"') < 0 && ref.indexOf('<') < 0) {
            return ref;
        }
        return "/home";
    }

    // ------------------------------------------------------------------
    // Plantillas
    // ------------------------------------------------------------------

    private static HttpResponse errorPage(String message, String back) {
        return HttpResponse.html(200, Html.head("Error")
                + "<H2>No se pudo completar la operaci&oacute;n</H2>\n"
                + "<TABLE BORDER=\"2\" CELLPADDING=\"8\" CELLSPACING=\"0\" BGCOLOR=\"#FFFFCC\">"
                + "<TR><TD><FONT COLOR=\"#CC0000\"><B>Error:</B></FONT> " + Html.esc(message)
                + "</TD></TR></TABLE>\n<P>" + Html.link(Html.esc(back), "&lt;&lt; Volver")
                + "</P>\n" + Html.foot());
    }

    private static HttpResponse forbidden() {
        return HttpResponse.html(403, Html.head("Acceso denegado")
                + "<H2>Acceso denegado</H2><P>Esta opci&oacute;n requiere rol de administrador "
                + "o pertenece a otro usuario.</P><P>" + Html.link("/home", "Inicio") + "</P>"
                + Html.foot());
    }

    /** Pagina de contenido dentro del marco principal. */
    private static HttpResponse page(Session s, String title, String body) {
        StringBuffer sb = new StringBuffer();
        sb.append(Html.head(title));
        sb.append("<H2>").append(title).append("</H2>\n");
        if (s.flash != null) {
            sb.append("<TABLE BORDER=\"2\" CELLPADDING=\"6\" CELLSPACING=\"0\" BGCOLOR=\"#CCFFCC\">"
                    + "<TR><TD><B>Mensaje:</B> ").append(Html.esc(s.flash))
                    .append("</TD></TR></TABLE>\n<BR>\n");
            s.flash = null;
        }
        sb.append(body);
        sb.append("<HR NOSHADE>\n<FONT SIZE=\"1\">Core Bancario - JDK 1.1</FONT>\n");
        sb.append(Html.foot());
        return HttpResponse.html(200, sb.toString());
    }

    private static String form(String action, String rows, String button) {
        return "<FORM METHOD=\"POST\" ACTION=\"" + action + "\">\n<TABLE BORDER=\"0\" "
                + "CELLPADDING=\"3\" CELLSPACING=\"0\">\n" + rows
                + "<TR><TD></TD><TD>" + Html.submit(button) + "</TD></TR>\n</TABLE>\n</FORM>\n";
    }

    private static String button(String action, String hiddenName, String hiddenValue,
            String extraHidden, String label) {
        return "<FORM METHOD=\"POST\" ACTION=\"" + action + "\" CLASS=\"inline\">"
                + Html.hidden(hiddenName, hiddenValue) + extraHidden + Html.submit(label)
                + "</FORM>\n";
    }

    private static String kv(String key, String value) {
        return "<TR><TD BGCOLOR=\"#EEEEEE\"><B>" + key + "</B></TD><TD>" + value + "</TD></TR>\n";
    }

    private static String kvTable(String rows) {
        return "<TABLE BORDER=\"1\" CELLPADDING=\"4\" CELLSPACING=\"0\">\n" + rows
                + "</TABLE>\n<BR>\n";
    }

    // ------------------------------------------------------------------
    // Login y marcos
    // ------------------------------------------------------------------

    private HttpResponse loginPage(String error) {
        StringBuffer sb = new StringBuffer();
        sb.append(Html.head("Core Bancario - Ingreso"));
        sb.append("<BASE TARGET=\"_top\">\n");
        sb.append("<CENTER>\n<BR>\n");
        sb.append("<TABLE BORDER=\"0\" CELLPADDING=\"0\" CELLSPACING=\"0\"><TR>"
                + "<TD><IMG SRC=\"/images/logo.gif\" WIDTH=\"48\" HEIGHT=\"48\" ALT=\"[logo]\"></TD>"
                + "<TD>&nbsp;&nbsp;</TD><TD><H1>Core Bancario</H1></TD></TR></TABLE>\n");
        sb.append("<P><I>Sistema Integrado de Operaciones Bancarias</I></P>\n");
        sb.append("<TABLE BORDER=\"2\" CELLPADDING=\"10\" CELLSPACING=\"0\" BGCOLOR=\"" + Html.GRAY
                + "\"><TR><TD>\n");
        sb.append("<FORM METHOD=\"POST\" ACTION=\"/login\">\n<TABLE BORDER=\"0\" CELLPADDING=\"3\">\n");
        sb.append(Html.formRow("Usuario", "<INPUT TYPE=\"text\" NAME=\"user\" SIZE=\"16\" "
                + "MAXLENGTH=\"20\" VALUE=\"admin\">"));
        sb.append(Html.formRow("Clave", "<INPUT TYPE=\"password\" NAME=\"pin\" SIZE=\"16\" "
                + "MAXLENGTH=\"20\">"));
        sb.append("<TR><TD></TD><TD>").append(Html.submit("Ingresar")).append("</TD></TR>\n");
        sb.append("</TABLE>\n</FORM>\n</TD></TR></TABLE>\n");
        if (error.length() > 0) {
            sb.append("<P><FONT COLOR=\"#CC0000\"><B>").append(Html.esc(error))
                    .append("</B></FONT></P>\n");
        }
        sb.append("<P><FONT SIZE=\"1\">Demo: admin / admin1234 &nbsp;|&nbsp; cajero1 / caja1234 "
                + "&nbsp;|&nbsp; cajero2 / caja5678</FONT></P>\n");
        sb.append("<HR WIDTH=\"60%\">\n<FONT SIZE=\"1\">Optimizado para Netscape Navigator 3.0 e "
                + "Internet Explorer 3.0<BR>Resoluci&oacute;n 800x600, 256 colores</FONT>\n");
        sb.append("</CENTER>\n").append(Html.foot());
        return HttpResponse.html(200, sb.toString());
    }

    private HttpResponse frameset() {
        return HttpResponse.html(200,
                "<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 4.0 Frameset//EN\">\n<HTML>\n<HEAD>\n"
                + "<TITLE>Core Bancario</TITLE>\n</HEAD>\n"
                + "<FRAMESET ROWS=\"64,*\" FRAMEBORDER=\"1\" BORDER=\"1\">\n"
                + "  <FRAME SRC=\"/frame/top\" NAME=\"top\" SCROLLING=\"no\" NORESIZE>\n"
                + "  <FRAMESET COLS=\"160,*\" FRAMEBORDER=\"1\" BORDER=\"1\">\n"
                + "    <FRAME SRC=\"/frame/nav\" NAME=\"nav\" NORESIZE>\n"
                + "    <FRAME SRC=\"/home\" NAME=\"main\">\n"
                + "  </FRAMESET>\n"
                + "  <NOFRAMES><BODY><P>Este sistema usa marcos. "
                + "Use un navegador compatible con frames.</P></BODY></NOFRAMES>\n"
                + "</FRAMESET>\n</HTML>\n");
    }

    private HttpResponse topFrame(Session s) {
        return HttpResponse.html(200, Html.head("Encabezado")
                + "<TABLE BORDER=\"0\" CELLPADDING=\"4\" CELLSPACING=\"0\" WIDTH=\"100%\" BGCOLOR=\""
                + Html.NAVY + "\"><TR>"
                + "<TD WIDTH=\"56\"><IMG SRC=\"/images/logo.gif\" WIDTH=\"48\" HEIGHT=\"48\" "
                + "ALT=\"[logo]\"></TD>"
                + "<TD><FONT COLOR=\"#FFFFFF\" SIZE=\"5\"><B>Core Bancario</B></FONT><BR>"
                + "<FONT COLOR=\"#C0C0C0\" SIZE=\"1\">M&oacute;dulos: Caja y Pr&eacute;stamos</FONT></TD>"
                + "<TD ALIGN=\"right\"><FONT COLOR=\"#FFFFFF\" SIZE=\"2\">Usuario: <B>"
                + Html.esc(s.user.getDisplayName()) + "</B><BR>"
                + Html.date(System.currentTimeMillis()) + "</FONT></TD>"
                + "</TR></TABLE>\n" + Html.foot());
    }

    private HttpResponse navFrame(Session s) {
        StringBuffer sb = new StringBuffer();
        sb.append(Html.head("Men&uacute;"));
        sb.append("<BASE TARGET=\"main\">\n");
        sb.append("<TABLE BORDER=\"0\" CELLPADDING=\"3\" CELLSPACING=\"0\" WIDTH=\"100%\">\n");
        sb.append(navHead("N&uacute;cleo"));
        sb.append(navLink("/home", "Inicio"));
        sb.append(navLink("/customers", "Clientes y cuentas"));
        sb.append(navHead("M&oacute;dulo Caja"));
        sb.append(navLink("/cash", "Caja y b&oacute;veda"));
        sb.append(navHead("M&oacute;dulo Pr&eacute;stamos"));
        sb.append(navLink("/loans", "Pr&eacute;stamos"));
        if (s.user.isAdmin()) {
            sb.append(navHead("Contabilidad"));
            sb.append(navLink("/gl", "Libro mayor"));
        }
        sb.append("</TABLE>\n<BR>\n<HR>\n");
        sb.append("<A HREF=\"/logout\" TARGET=\"_top\">[ Salir ]</A>\n");
        sb.append(Html.foot());
        return HttpResponse.html(200, sb.toString());
    }

    private static String navHead(String title) {
        return "<TR BGCOLOR=\"" + Html.GRAY + "\"><TD><FONT SIZE=\"1\"><B>" + title
                + "</B></FONT></TD></TR>\n";
    }

    private static String navLink(String href, String text) {
        return "<TR><TD>&nbsp;<A HREF=\"" + href + "\">" + text + "</A></TD></TR>\n";
    }

    // ------------------------------------------------------------------
    // Inicio
    // ------------------------------------------------------------------

    private HttpResponse home(Session s) throws BankException {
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
        hits++;
        StringBuffer rows = new StringBuffer();
        rows.append(kv("Dep&oacute;sitos de clientes", "<DIV ALIGN=\"right\">"
                + Html.money(Money.format(deposits)) + "</DIV>"));
        rows.append(kv("Efectivo en b&oacute;veda", "<DIV ALIGN=\"right\">"
                + Html.money(Money.format(cash.vaultBalance())) + "</DIV>"));
        rows.append(kv("Cartera de pr&eacute;stamos", "<DIV ALIGN=\"right\">"
                + Html.money(Money.format(loans.portfolioBalance())) + "</DIV>"));
        rows.append(kv("Clientes", "<DIV ALIGN=\"right\">" + bank.allCustomers().size() + "</DIV>"));
        rows.append(kv("Cuentas de clientes", "<DIV ALIGN=\"right\">" + customerAccounts + "</DIV>"));
        rows.append(kv("Cajas abiertas", "<DIV ALIGN=\"right\">" + cash.openTillCount() + "</DIV>"));
        rows.append(kv("Pr&eacute;stamos vigentes", "<DIV ALIGN=\"right\">" + loans.activeCount()
                + "</DIV>"));
        rows.append(kv("Transacciones registradas", "<DIV ALIGN=\"right\">"
                + bank.getTransactionCount() + "</DIV>"));
        rows.append(kv("Control contable", bank.isBalanced()
                ? "<FONT COLOR=\"#006600\"><B>LIBRO CUADRADO</B></FONT>"
                : "<FONT COLOR=\"#CC0000\"><B>LIBRO DESCUADRADO</B></FONT>"));
        String counter = String.valueOf(hits);
        while (counter.length() < 6) {
            counter = "0" + counter;
        }
        return page(s, "Resumen del banco",
                "<P>Bienvenido, <B>" + Html.esc(s.user.getDisplayName()) + "</B>.</P>\n"
                + "<TABLE BORDER=\"1\" CELLPADDING=\"4\" CELLSPACING=\"0\" WIDTH=\"60%\">\n"
                + rows + "</TABLE>\n<BR>\n"
                + "<P><FONT SIZE=\"1\">Usted es el visitante n&uacute;mero <TT>" + counter
                + "</TT> de esta sesi&oacute;n del servidor.</FONT></P>\n");
    }

    // ------------------------------------------------------------------
    // Clientes y cuentas
    // ------------------------------------------------------------------

    private HttpResponse customerList(Session s, String q) throws BankException {
        String needle = q.toLowerCase();
        Tbl t = new Tbl(new String[] {"Id", "Documento", "Nombre", "Cuentas", "Saldo total"},
                new boolean[] {false, false, false, true, true});
        Vector list = bank.allCustomers();
        for (int i = 0; i < list.size(); i++) {
            Customer c = (Customer) list.elementAt(i);
            if (needle.length() > 0 && c.getName().toLowerCase().indexOf(needle) < 0
                    && c.getDocumentId().indexOf(needle) < 0) {
                continue;
            }
            long total = 0;
            Vector accs = bank.accountsOf(c.getId());
            for (int k = 0; k < accs.size(); k++) {
                total += ((Account) accs.elementAt(k)).getBalance();
            }
            t.row(new String[] {Html.link("/customer?id=" + c.getId(), c.getId()),
                Html.esc(c.getDocumentId()), Html.esc(c.getName()), String.valueOf(accs.size()),
                Html.amount(Money.format(total))});
        }
        return page(s, "Clientes",
                "<FORM METHOD=\"GET\" ACTION=\"/customers\">Buscar: "
                + Html.input("q", 24, q) + " " + Html.submit("Buscar") + "</FORM>\n"
                + "<P>" + Html.link("/customers/new", "[ Nuevo cliente ]") + "</P>\n"
                + t.end("No hay clientes que coincidan."));
    }

    private HttpResponse customerForm(Session s) {
        return page(s, "Nuevo cliente", form("/customers/new",
                Html.formRow("Documento de identidad", Html.input("documentId", 20, ""))
                + Html.formRow("Nombre completo", Html.input("name", 40, "")), "Crear cliente")
                + "<P>" + Html.link("/customers", "&lt;&lt; Volver a clientes") + "</P>\n");
    }

    private HttpResponse createCustomer(Session s, HttpRequest req) throws BankException {
        Customer c = bank.openCustomer(req.param("documentId"), req.param("name"));
        return redirect(s, "/customer?id=" + c.getId(), "Cliente " + c.getId() + " creado.");
    }

    private HttpResponse customerPage(Session s, String id) throws BankException {
        Customer c = bank.getCustomer(id);
        Tbl t = new Tbl(new String[] {"N&uacute;mero", "Tipo", "Estado", "Saldo"},
                new boolean[] {false, false, false, true});
        Vector accs = bank.accountsOf(id);
        for (int i = 0; i < accs.size(); i++) {
            Account a = (Account) accs.elementAt(i);
            t.row(new String[] {Html.link("/account?no=" + a.getNumber(), a.getNumber()),
                Account.typeName(a.getType()), Account.statusName(a.getStatus()),
                Html.amount(Money.format(a.getBalance()))});
        }
        return page(s, Html.esc(c.getName()),
                kvTable(kv("Id", c.getId()) + kv("Documento", Html.esc(c.getDocumentId())))
                + "<P>" + Html.link("/account/new?customer=" + id, "[ Abrir cuenta ]") + " "
                + Html.link("/loan/new?customer=" + id, "[ Solicitar pr&eacute;stamo ]") + "</P>\n"
                + Html.box("Cuentas", t.end("Este cliente a&uacute;n no tiene cuentas."))
                + "<P>" + Html.link("/customers", "&lt;&lt; Volver a clientes") + "</P>\n");
    }

    private HttpResponse accountForm(Session s, String customerId) throws BankException {
        Customer c = bank.getCustomer(customerId);
        return page(s, "Abrir cuenta para " + Html.esc(c.getName()), form("/account/new",
                Html.hidden("customerId", c.getId())
                + Html.formRow("Tipo", "<SELECT NAME=\"type\"><OPTION VALUE=\"CHECKING\">Corriente"
                        + "<OPTION VALUE=\"SAVINGS\">Ahorro</SELECT>")
                + Html.formRow("Sobregiro (solo corriente)", Html.input("overdraft", 12, "0.00")),
                "Abrir cuenta")
                + "<P>" + Html.link("/customer?id=" + c.getId(), "&lt;&lt; Volver") + "</P>\n");
    }

    private HttpResponse createAccount(Session s, HttpRequest req) throws BankException {
        int type = req.param("type").equals("SAVINGS") ? Account.SAVINGS : Account.CHECKING;
        long od = (req.param("overdraft").length() == 0) ? 0L : Money.parse(req.param("overdraft"));
        Account a = bank.openAccount(req.param("customerId"), type, od);
        return redirect(s, "/account?no=" + a.getNumber(), "Cuenta " + a.getNumber() + " abierta.");
    }

    private HttpResponse accountPage(Session s, String no) throws BankException {
        Account a = bank.getAccount(no);
        if (a.getCustomerId() == null) {
            throw new BankException("Las cuentas contables se consultan en el libro mayor");
        }
        Customer owner = bank.getCustomer(a.getCustomerId());
        StringBuffer actions = new StringBuffer();
        if (a.getStatus() == Account.ACTIVE) {
            actions.append(Html.link("/transfer?from=" + no, "[ Transferir ]")).append(' ');
            actions.append(button("/account/action", "no", no, Html.hidden("action", "freeze"),
                    "Congelar"));
        }
        if (a.getStatus() == Account.FROZEN) {
            actions.append(button("/account/action", "no", no, Html.hidden("action", "unfreeze"),
                    "Descongelar"));
        }
        if (a.getStatus() != Account.CLOSED && s.user.isAdmin()) {
            actions.append(' ').append(button("/account/action", "no", no,
                    Html.hidden("action", "close"), "Cerrar cuenta"));
        }
        Tbl t = new Tbl(new String[] {"Fecha", "Tx", "Detalle", "D&eacute;bito", "Cr&eacute;dito",
            "Saldo"}, new boolean[] {false, false, false, true, true, true});
        Vector entries = a.getEntries();
        int shown = 0;
        for (int i = entries.size() - 1; i >= 0 && shown < 100; i--, shown++) {
            Entry e = (Entry) entries.elementAt(i);
            String amount = Html.money(Money.format(e.getAmount()));
            t.row(new String[] {Html.date(e.getTimestamp()), "#" + e.getTransactionId(),
                Html.esc(e.getDescription()), e.getSide() == Entry.DEBIT ? amount : "&nbsp;",
                e.getSide() == Entry.CREDIT ? amount : "&nbsp;",
                Html.amount(Money.format(e.getBalanceAfter()))});
        }
        return page(s, "Cuenta " + no,
                kvTable(kv("Titular", Html.link("/customer?id=" + owner.getId(),
                        Html.esc(owner.getName())))
                        + kv("Tipo", Account.typeName(a.getType()))
                        + kv("Estado", Account.statusName(a.getStatus()))
                        + kv("Saldo", "<B>" + Html.amount(Money.format(a.getBalance())) + "</B>")
                        + kv("Sobregiro autorizado", Html.money(Money.format(a.getOverdraftLimit()))))
                + "<P>" + actions + "</P>\n"
                + Html.box("Movimientos (&uacute;ltimos 100)", t.end("Sin movimientos."))
                + "<P>" + Html.link("/customer?id=" + owner.getId(), "&lt;&lt; Volver al cliente")
                + "</P>\n");
    }

    private HttpResponse accountAction(Session s, HttpRequest req) throws BankException {
        String no = req.param("no");
        String action = req.param("action");
        String msg;
        if (action.equals("freeze")) {
            bank.freeze(no);
            msg = "Cuenta congelada.";
        } else if (action.equals("unfreeze")) {
            bank.unfreeze(no);
            msg = "Cuenta activada.";
        } else if (action.equals("close")) {
            if (!s.user.isAdmin()) {
                return forbidden();
            }
            bank.close(no);
            msg = "Cuenta cerrada.";
        } else {
            throw new BankException("Acción desconocida");
        }
        return redirect(s, "/account?no=" + no, msg);
    }

    private HttpResponse transferForm(Session s, String from) throws BankException {
        bank.getAccount(from);
        return page(s, "Transferir desde " + from, form("/transfer",
                Html.hidden("from", from)
                + Html.formRow("Cuenta destino", Html.input("to", 14, ""))
                + Html.formRow("Monto", Html.input("amount", 12, ""))
                + Html.formRow("Concepto (opcional)", Html.input("description", 30, ""))
                + Html.formRow("Referencia &uacute;nica (opcional)", Html.input("reference", 20, "")),
                "Transferir")
                + "<P>" + Html.link("/account?no=" + from, "&lt;&lt; Volver a la cuenta") + "</P>\n");
    }

    private HttpResponse doTransfer(Session s, HttpRequest req) throws BankException {
        String from = req.param("from");
        bank.transfer(from, req.param("to"), Money.parse(req.param("amount")),
                optional(req, "reference"), optional(req, "description"));
        return redirect(s, "/account?no=" + from, "Transferencia realizada.");
    }

    private static String optional(HttpRequest req, String name) {
        String v = req.param(name);
        return (v.length() == 0) ? null : v;
    }

    // ------------------------------------------------------------------
    // Modulo Caja
    // ------------------------------------------------------------------

    private HttpResponse cashPage(Session s) throws BankException {
        Till mine = null;
        Vector list = cash.listTills();
        for (int i = 0; i < list.size(); i++) {
            Till t = (Till) list.elementAt(i);
            if (t.isOpen() && t.getTeller().equals(s.user.getName())) {
                mine = t;
            }
        }
        StringBuffer body = new StringBuffer();
        body.append(kvTable(kv("Efectivo en b&oacute;veda", "<B>"
                + Html.money(Money.format(cash.vaultBalance())) + "</B>")
                + kv("Cajas abiertas", String.valueOf(cash.openTillCount()))));
        if (s.user.isAdmin()) {
            body.append("<P>").append(Html.link("/cash/fund", "[ Fondear b&oacute;veda ]"))
                    .append("</P>\n");
        }

        if (mine != null) {
            String ops = "<P>" + Html.link("/cash/op?till=" + mine.getId() + "&kind=deposit",
                    "[ Dep&oacute;sito ]") + " "
                    + Html.link("/cash/op?till=" + mine.getId() + "&kind=withdraw", "[ Retiro ]")
                    + " " + Html.link("/cash/close?till=" + mine.getId(), "[ Cerrar caja ]")
                    + "</P>\n";
            body.append(Html.box("Mi caja " + mine.getId(), kvTable(
                    kv("Abierta", Html.date(mine.getOpenedAt()))
                    + kv("Efectivo inicial", Html.money(Money.format(mine.getOpeningAmount())))
                    + kv("Efectivo actual", "<B>" + Html.money(
                            Money.format(cash.tillBalance(mine.getId()))) + "</B>")
                    + kv("Operaciones", mine.getDeposits() + " dep&oacute;sitos, "
                            + mine.getWithdrawals() + " retiros")) + ops));
        } else {
            body.append(Html.box("Abrir mi caja", "<P>El efectivo inicial sale de la b&oacute;veda.</P>"
                    + form("/cash/open", Html.formRow("Efectivo inicial",
                            Html.input("openingAmount", 12, "0.00")), "Abrir caja")));
        }

        Tbl t = new Tbl(new String[] {"Caja", "Cajero", "Estado", "Apertura", "Inicial", "Efectivo",
            "Dif. al cierre"}, new boolean[] {false, false, false, false, true, true, true});
        for (int i = 0; i < list.size(); i++) {
            Till x = (Till) list.elementAt(i);
            if (!s.user.isAdmin() && !x.getTeller().equals(s.user.getName())) {
                continue;
            }
            t.row(new String[] {x.getId(), Html.esc(x.getTeller()),
                x.isOpen() ? "ABIERTA" : "CERRADA", Html.date(x.getOpenedAt()),
                Html.money(Money.format(x.getOpeningAmount())),
                Html.money(Money.format(cash.tillBalance(x.getId()))),
                x.isOpen() ? "-" : Html.amount(Money.format(x.getDifference()))});
        }
        body.append(Html.box("Cajas", t.end("A&uacute;n no hay cajas.")));
        return page(s, "Caja y b&oacute;veda", body.toString());
    }

    private HttpResponse fundForm(Session s) {
        if (!s.user.isAdmin()) {
            return forbidden();
        }
        return page(s, "Fondear b&oacute;veda", "<P>Ingresa efectivo a la b&oacute;veda (contra capital).</P>"
                + form("/cash/fund", Html.formRow("Monto", Html.input("amount", 14, ""))
                + Html.formRow("Referencia (opcional)", Html.input("reference", 20, "")), "Fondear")
                + "<P>" + Html.link("/cash", "&lt;&lt; Volver") + "</P>\n");
    }

    private HttpResponse fundVault(Session s, HttpRequest req) throws BankException {
        if (!s.user.isAdmin()) {
            return forbidden();
        }
        cash.fundVault(Money.parse(req.param("amount")), optional(req, "reference"));
        return redirect(s, "/cash", "Bóveda fondeada.");
    }

    private HttpResponse openTill(Session s, HttpRequest req) throws BankException {
        long opening = (req.param("openingAmount").length() == 0) ? 0L
                : Money.parse(req.param("openingAmount"));
        Till t = cash.openTill(s.user.getName(), opening);
        return redirect(s, "/cash", "Caja " + t.getId() + " abierta.");
    }

    /** Devuelve la caja si el usuario puede operarla; lanza BankException si no existe. */
    private Till ownTill(Session s, String id) throws BankException {
        Till t = cash.getTill(id);
        if (!s.user.isAdmin() && !t.getTeller().equals(s.user.getName())) {
            return null;
        }
        return t;
    }

    private HttpResponse tillOpForm(Session s, String id, String kind) throws BankException {
        Till t = ownTill(s, id);
        if (t == null) {
            return forbidden();
        }
        boolean deposit = kind.equals("deposit");
        return page(s, (deposit ? "Dep&oacute;sito" : "Retiro") + " en caja " + id, form("/cash/op",
                Html.hidden("till", id) + Html.hidden("kind", deposit ? "deposit" : "withdraw")
                + Html.formRow("Cuenta del cliente", Html.input("account", 14, ""))
                + Html.formRow("Monto", Html.input("amount", 12, ""))
                + Html.formRow("Referencia &uacute;nica (opcional)", Html.input("reference", 20, "")),
                deposit ? "Depositar" : "Retirar")
                + "<P>" + Html.link("/cash", "&lt;&lt; Volver a caja") + "</P>\n");
    }

    private HttpResponse tillOperation(Session s, HttpRequest req) throws BankException {
        String id = req.param("till");
        if (ownTill(s, id) == null) {
            return forbidden();
        }
        long amount = Money.parse(req.param("amount"));
        if (req.param("kind").equals("deposit")) {
            cash.deposit(id, req.param("account"), amount, optional(req, "reference"));
            return redirect(s, "/cash", "Depósito registrado.");
        }
        cash.withdraw(id, req.param("account"), amount, optional(req, "reference"));
        return redirect(s, "/cash", "Retiro registrado.");
    }

    private HttpResponse closeForm(Session s, String id) throws BankException {
        Till t = ownTill(s, id);
        if (t == null) {
            return forbidden();
        }
        return page(s, "Cerrar caja " + id, "<P>Esperado seg&uacute;n libros: <B>"
                + Html.money(Money.format(cash.tillBalance(id))) + "</B>. La diferencia se registra "
                + "como sobrante o faltante.</P>"
                + form("/cash/close", Html.hidden("till", id)
                + Html.formRow("Efectivo contado", Html.input("counted", 12, "")), "Cerrar caja")
                + "<P>" + Html.link("/cash", "&lt;&lt; Volver a caja") + "</P>\n");
    }

    private HttpResponse closeTill(Session s, HttpRequest req) throws BankException {
        String id = req.param("till");
        if (ownTill(s, id) == null) {
            return forbidden();
        }
        Till t = cash.closeTill(id, Money.parse(req.param("counted")));
        String d = Money.format(t.getDifference());
        String msg = t.getDifference() == 0 ? "Caja cuadrada."
                : (t.getDifference() < 0 ? "Faltante de " + Html.money(d.substring(1))
                        : "Sobrante de " + Html.money(d)) + ".";
        return redirect(s, "/cash", "Caja cerrada. " + msg);
    }

    // ------------------------------------------------------------------
    // Modulo Prestamos
    // ------------------------------------------------------------------

    private HttpResponse loanList(Session s) throws BankException {
        Tbl t = new Tbl(new String[] {"Id", "Cliente", "Capital", "Tasa", "Meses", "Cuota",
            "Pendiente", "Estado"}, new boolean[] {false, false, true, true, true, true, true, false});
        Vector list = loans.listLoans();
        for (int i = 0; i < list.size(); i++) {
            Loan l = (Loan) list.elementAt(i);
            t.row(new String[] {Html.link("/loan?id=" + l.getId(), l.getId()),
                Html.esc(bank.getCustomer(l.getCustomerId()).getName()),
                Html.money(Money.format(l.getPrincipal())),
                Html.money(Money.format(l.getAnnualBasisPoints())) + "%",
                String.valueOf(l.getMonths()), Html.money(Money.format(firstPayment(l))),
                Html.money(Money.format(l.outstandingPrincipal())), Loan.statusName(l.getStatus())});
        }
        return page(s, "Pr&eacute;stamos",
                "<P>Para solicitar un pr&eacute;stamo elija un cliente en "
                + Html.link("/customers", "Clientes") + " y use <I>Solicitar pr&eacute;stamo</I>.</P>\n"
                + Html.box("Cartera", t.end("No hay pr&eacute;stamos registrados.")));
    }

    private static long firstPayment(Loan l) {
        Vector ins = l.getInstallments();
        return (ins.size() == 0) ? 0L : ((Installment) ins.elementAt(0)).getPayment();
    }

    private HttpResponse loanForm(Session s, String customerId) throws BankException {
        Customer c = bank.getCustomer(customerId);
        Vector accs = bank.accountsOf(customerId);
        StringBuffer options = new StringBuffer("<SELECT NAME=\"accountNumber\">");
        int active = 0;
        for (int i = 0; i < accs.size(); i++) {
            Account a = (Account) accs.elementAt(i);
            if (a.getStatus() == Account.ACTIVE) {
                options.append("<OPTION VALUE=\"").append(a.getNumber()).append("\">")
                        .append(a.getNumber()).append(" (").append(Account.typeName(a.getType()))
                        .append(")");
                active++;
            }
        }
        options.append("</SELECT>");
        if (active == 0) {
            throw new BankException("El cliente necesita una cuenta activa");
        }
        return page(s, "Solicitar pr&eacute;stamo - " + Html.esc(c.getName()),
                "<P>Cuota fija (sistema franc&eacute;s). Queda pendiente hasta que un administrador "
                + "lo desembolse.</P>" + form("/loan/new", Html.hidden("customerId", c.getId())
                + Html.formRow("Cuenta de desembolso y cobro", options.toString())
                + Html.formRow("Capital", Html.input("principal", 12, ""))
                + Html.formRow("Tasa anual (%)", Html.input("rate", 8, "12.00"))
                + Html.formRow("Plazo (meses)", Html.input("months", 5, "12")), "Solicitar")
                + "<P>" + Html.link("/customer?id=" + c.getId(), "&lt;&lt; Volver al cliente")
                + "</P>\n");
    }

    private HttpResponse createLoan(Session s, HttpRequest req) throws BankException {
        int months;
        try {
            months = Integer.parseInt(req.param("months"));
        } catch (NumberFormatException e) {
            throw new BankException("Plazo invalido");
        }
        Loan l = loans.create(req.param("customerId"), req.param("accountNumber"),
                Money.parse(req.param("principal")), (int) Money.parse(req.param("rate")), months);
        return redirect(s, "/loan?id=" + l.getId(), "Préstamo " + l.getId() + " solicitado.");
    }

    private HttpResponse loanPage(Session s, String id) throws BankException {
        Loan l = loans.getLoan(id);
        Customer c = bank.getCustomer(l.getCustomerId());
        StringBuffer actions = new StringBuffer();
        if (l.getStatus() == Loan.PENDING && s.user.isAdmin()) {
            actions.append(button("/loan/disburse", "id", id, "", "Aprobar y desembolsar"));
        }
        if (l.getStatus() == Loan.ACTIVE) {
            Installment next = l.nextInstallment();
            actions.append(button("/loan/pay", "id", id, "", "Cobrar cuota "
                    + next.getNumber() + " (" + Html.money(Money.format(next.getPayment())) + ")"));
        }
        Tbl t = new Tbl(new String[] {"#", "Vence", "Cuota", "Capital", "Inter&eacute;s", "Saldo",
            "Pagada"}, new boolean[] {false, false, true, true, true, true, false});
        Vector ins = l.getInstallments();
        for (int i = 0; i < ins.size(); i++) {
            Installment in = (Installment) ins.elementAt(i);
            t.row(new String[] {String.valueOf(in.getNumber()), Html.day(in.getDueDate()),
                Html.money(Money.format(in.getPayment())), Html.money(Money.format(in.getPrincipal())),
                Html.money(Money.format(in.getInterest())),
                Html.money(Money.format(in.getBalanceAfter())),
                in.isPaid() ? "SI (" + Html.day(in.getPaidAt()) + ")" : "&nbsp;"});
        }
        return page(s, "Pr&eacute;stamo " + id,
                kvTable(kv("Cliente", Html.link("/customer?id=" + c.getId(), Html.esc(c.getName())))
                        + kv("Cuenta", Html.link("/account?no=" + l.getAccountNumber(),
                                l.getAccountNumber()))
                        + kv("Capital", Html.money(Money.format(l.getPrincipal())))
                        + kv("Tasa anual", Html.money(Money.format(l.getAnnualBasisPoints())) + "%")
                        + kv("Plazo", l.getMonths() + " meses")
                        + kv("Estado", "<B>" + Loan.statusName(l.getStatus()) + "</B>")
                        + kv("Capital pendiente", Html.money(Money.format(l.outstandingPrincipal()))))
                + "<P>" + actions + "</P>\n"
                + (l.getStatus() == Loan.PENDING
                        ? "<P><I>Proyecci&oacute;n del plan; las fechas se fijan al desembolsar.</I></P>\n"
                        : "")
                + Html.box("Plan de pagos", t.end("Sin cuotas."))
                + "<P>" + Html.link("/loans", "&lt;&lt; Volver a pr&eacute;stamos") + "</P>\n");
    }

    private HttpResponse disburse(Session s, HttpRequest req) throws BankException {
        if (!s.user.isAdmin()) {
            return forbidden();
        }
        loans.disburse(req.param("id"));
        return redirect(s, "/loan?id=" + req.param("id"), "Préstamo desembolsado.");
    }

    private HttpResponse payLoan(Session s, HttpRequest req) throws BankException {
        loans.payNext(req.param("id"));
        return redirect(s, "/loan?id=" + req.param("id"), "Cuota cobrada.");
    }

    // ------------------------------------------------------------------
    // Contabilidad
    // ------------------------------------------------------------------

    private HttpResponse ledger(Session s) {
        if (!s.user.isAdmin()) {
            return forbidden();
        }
        Tbl t = new Tbl(new String[] {"Cuenta", "Naturaleza", "Saldo"},
                new boolean[] {false, false, true});
        Vector all = bank.allAccounts();
        for (int i = 0; i < all.size(); i++) {
            Account a = (Account) all.elementAt(i);
            if (a.getCustomerId() != null) {
                continue;
            }
            t.row(new String[] {a.getNumber(),
                a.getType() == Account.GL_DEBIT_NORMAL ? "DEUDORA" : "ACREEDORA",
                Html.amount(Money.format(a.getBalance()))});
        }
        boolean ok = bank.isBalanced();
        return page(s, "Libro mayor",
                "<P>Estado: " + (ok ? "<FONT COLOR=\"#006600\"><B>CUADRADO</B></FONT>"
                        : "<FONT COLOR=\"#CC0000\"><B>DESCUADRE "
                        + Html.money(Money.format(bank.trialBalanceDifference())) + "</B></FONT>")
                + " &nbsp; (" + bank.getTransactionCount() + " transacciones)</P>\n"
                + Html.box("Cuentas contables internas", t.end("Sin cuentas.")));
    }
}

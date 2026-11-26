# corebank-spa-jdk11

Core bancario con **dos modulos de negocio** (Caja y Prestamos) y un front web
de epoca: todo el backend en **Java 1.1** y las pantallas en **HTML 3.2 + CSS1**
con **frames**, tablas, formularios clasicos y GIFs. Sin JavaScript, sin JSON y
sin ninguna libreria: el servidor genera cada pagina en el servidor, como un
CGI/servlet de 1997.

## Que hay del lado del front

- HTML 3.2 (maquetacion con tablas, `BGCOLOR`, `BORDER`, `CELLPADDING`, `<FONT>`),
  mas el conjunto de marcos de HTML 4.0 (`<FRAMESET>`: banner, menu y contenido).
- Una sola hoja CSS1 (`web/css/style.css`): tipografias y colores; la pagina
  sigue siendo legible sin ella.
- Formularios `POST` con `application/x-www-form-urlencoded`, patron
  POST -> redireccion 302 -> GET con un mensaje de confirmacion.
- Sesion por cookie (`sid`); sin scripts, sin AJAX, sin fuentes web.
- Una imagen GIF de 48x48 en paleta reducida (`web/images/logo.gif`).
- Salida codificada en ISO-8859-1 con entidades (`&oacute;`, `&eacute;`...).

## Arquitectura

    web/css, web/images          Hoja CSS1 y GIF
    src/com/corebank/
      Bank, Account, Entry...    Nucleo: clientes, cuentas, libro mayor de partida doble
      cash/                      Modulo CAJA: boveda, cajas de cajeros, cierre con cuadre
      loan/                      Modulo PRESTAMOS: plan frances, desembolso, cobro de cuotas
      web/                       WebServer (ServerSocket), Site (paginas), Html/Tbl/Form, User
      CoreSystem, CoreMain       Composicion, persistencia y arranque
    test/                        Pruebas sin dependencias (BankTest, ModulesTest)
    tools/check-jdk11.sh         Verifica que el fuente no use nada posterior a 1.1

Los modulos no tocan saldos directamente: todo pasa por `Bank.post(...)`, que
valida que debitos == creditos antes de aplicar. El libro siempre cuadra.

### Modulo Caja
| Operacion | Debito | Credito |
|---|---|---|
| Fondeo de boveda | GL-CASH | GL-CAPITAL |
| Apertura de caja | TILL-n | GL-CASH |
| Deposito en caja | TILL-n | cuenta del cliente |
| Retiro en caja | cuenta del cliente | TILL-n |
| Cierre de caja | GL-CASH (contado) | TILL-n (esperado); la diferencia va a GL-OVERSHORT |

Un cajero solo puede tener una caja abierta y solo opera la suya.

### Modulo Prestamos
Solicitud (pendiente) -> desembolso (solo ADMIN) -> cobro de cuotas.
- Desembolso: D GL-LOANS / C cuenta del cliente
- Cuota: D cuenta del cliente / C GL-LOANS (capital) / C GL-INTEREST-INC (interes)

Cuota fija (sistema frances) con `Math.pow`, redondeada al centavo; la ultima
cuota absorbe el resto, asi que el capital amortizado suma el principal.

## Uso

    ./build.sh                    # compila, verifica compatibilidad 1.1 y corre pruebas
    ./build.sh run                # servidor en http://localhost:8080
    ./build.sh run 9090           # otro puerto

Argumentos de `com.corebank.CoreMain`: `[puerto] [carpeta-web] [archivo-datos]`
(por defecto `8080`, `web`, `core.dat`). Si `core.dat` no existe se crea con
datos de demostracion; cada POST exitoso guarda el estado.

Con un JDK 1.1 real (sin `@archivo`):

    javac -d out/classes src/com/corebank/*.java src/com/corebank/cash/*.java \
          src/com/corebank/loan/*.java src/com/corebank/web/*.java
    java -classpath out/classes com.corebank.CoreMain 8080 web core.dat

## Usuarios de demostracion

| Usuario | Clave | Rol |
|---|---|---|
| admin | admin1234 | Administrador (fondea boveda, desembolsa, cierra cuentas, ve el libro mayor) |
| cajero1 | caja1234 | Cajero |
| cajero2 | caja5678 | Cajero |

## Rutas

    GET  /login  POST /login   GET /logout
    GET  /app (marcos)  /frame/top  /frame/nav  /home
    GET  /customers[?q=]  /customers/new  /customer?id=
    GET  /account/new?customer=  /account?no=  /transfer?from=
    POST /customers/new  /account/new  /account/action  /transfer
    GET  /cash  /cash/fund  /cash/op?till=&kind=  /cash/close?till=
    POST /cash/open  /cash/fund  /cash/op  /cash/close
    GET  /loans  /loan?id=  /loan/new?customer=
    POST /loan/new  /loan/disburse (admin)  /loan/pay
    GET  /gl (admin)

## Limitaciones (es un nucleo didactico)

- Credenciales fijas en codigo y sesiones en memoria; sin HTTPS ni limite de
  intentos. No exponer a internet.
- Un solo proceso: un candado global serializa las peticiones.
- Persistencia por serializacion Java: cambiar las clases invalida `core.dat`.
- Los navegadores modernos aun muestran frames, pero ya no los recomiendan.
- Sin multimoneda, mora, conciliacion ni auditoria de usuarios.

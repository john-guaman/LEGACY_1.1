# corebank-spa-jdk11

Core bancario con **dos modulos de negocio** y un **SPA** (front web), todo el
backend escrito en estilo **Java 1.1**: sin generics, Collections, for-each,
StringBuilder ni com.sun.net.httpserver. El servidor HTTP se hizo con
`java.net.ServerSocket` y un hilo por conexion; el JSON se lee y escribe a mano.

## Arquitectura

    web/                         SPA (HTML + CSS + JS vanilla, sin dependencias)
    src/com/corebank/
      Bank, Account, Entry...    Nucleo: clientes, cuentas, libro mayor de partida doble
      cash/                      Modulo CAJA: boveda, cajas de cajeros, cierre con cuadre
      loan/                      Modulo PRESTAMOS: plan frances, desembolso, cobro de cuotas
      web/                       Servidor HTTP, API JSON, usuarios y sesiones
      CoreSystem, CoreMain       Composicion, persistencia y arranque
    test/                        Pruebas sin dependencias (BankTest, ModulesTest)
    tools/check-jdk11.sh         Verifica que el fuente no use nada posterior a 1.1

Los modulos no tocan saldos directamente: todo pasa por `Bank.post(...)`, que
valida que debitos == creditos antes de aplicar. Asi el libro siempre cuadra
(`/api/gl` y el panel "Control contable" lo verifican).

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

Cuota fija (sistema frances) calculada con `Math.pow` y redondeada al centavo;
la ultima cuota absorbe el resto, por lo que el capital amortizado suma
exactamente el principal.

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

## API (JSON; cabecera `X-Token` tras `POST /api/login`)

    POST /api/login                       {user, pin}
    GET  /api/me | /api/dashboard
    GET|POST /api/customers               GET /api/customers/{id}
    POST /api/accounts                    {customerId, type, overdraft}
    GET  /api/accounts/{no}               POST /api/accounts/{no}/freeze|unfreeze|close
    POST /api/transfers                   {from, to, amount, reference?, description?}
    GET  /api/cash/vault                  POST /api/cash/vault/fund      (admin)
    GET|POST /api/cash/tills              POST /api/cash/tills/{id}/deposit|withdraw|close
    GET|POST /api/loans                   GET /api/loans/{id}
    POST /api/loans/{id}/disburse (admin) POST /api/loans/{id}/pay
    GET  /api/gl                          (admin)

Los montos viajan como texto decimal ("1250.75") y se manejan en centavos
(`long`) en el servidor.

## Limitaciones (es un nucleo didactico)

- Credenciales fijas en codigo y sesiones en memoria; sin HTTPS ni limite de
  intentos. No exponer a internet.
- Un solo proceso: un candado global serializa las llamadas a la API.
- Persistencia por serializacion Java: cambiar las clases invalida `core.dat`.
- Sin multimoneda, mora, conciliacion ni auditoria de usuarios.

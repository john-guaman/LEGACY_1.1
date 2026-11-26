(function () {
  'use strict';

  // ------------------------------------------------------------------
  // Utilidades
  // ------------------------------------------------------------------
  var state = { token: null, me: null };
  try { state.token = sessionStorage.getItem('cb.token'); } catch (e) { /* sin storage */ }

  function h(tag, attrs) {
    var el = document.createElement(tag);
    if (attrs) {
      Object.keys(attrs).forEach(function (k) {
        var v = attrs[k];
        if (v === null || v === undefined || v === false) return;
        if (k === 'class') el.className = v;
        else if (k.indexOf('on') === 0) el.addEventListener(k.slice(2), v);
        else el.setAttribute(k, v === true ? '' : v);
      });
    }
    for (var i = 2; i < arguments.length; i++) append(el, arguments[i]);
    return el;
  }
  function append(el, child) {
    if (child === null || child === undefined || child === false) return;
    if (Array.isArray(child)) { child.forEach(function (c) { append(el, c); }); return; }
    el.appendChild(child.nodeType ? child : document.createTextNode(String(child)));
  }

  function money(s) {
    var neg = s.charAt(0) === '-';
    var parts = (neg ? s.slice(1) : s).split('.');
    var whole = parts[0].replace(/\B(?=(\d{3})+(?!\d))/g, ',');
    return (neg ? '-' : '') + whole + '.' + parts[1];
  }
  function moneyCell(s, plain) {
    return h('td', { class: 'num' + (!plain && s.charAt(0) === '-' ? ' neg' : '') }, money(s));
  }
  function date(ms) {
    if (!ms) return '-';
    return new Date(ms).toLocaleString('es-EC', { dateStyle: 'medium', timeStyle: 'short' });
  }
  function day(ms) {
    return ms ? new Date(ms).toLocaleDateString('es-EC', { dateStyle: 'medium' }) : '-';
  }

  function toast(msg, isError) {
    var t = h('div', { class: 'toast' + (isError ? ' error' : ''), role: isError ? 'alert' : 'status' }, msg);
    document.getElementById('toasts').appendChild(t);
    setTimeout(function () { t.remove(); }, isError ? 6000 : 3200);
  }

  function api(method, path, body) {
    var headers = { 'Content-Type': 'application/json' };
    if (state.token) headers['X-Token'] = state.token;
    return fetch('/api' + path, {
      method: method,
      headers: headers,
      body: body ? JSON.stringify(body) : undefined
    }).then(function (res) {
      return res.json().catch(function () { return {}; }).then(function (data) {
        if (res.status === 401 && state.token) { logout(true); }
        if (!res.ok) throw new Error(data.error || ('Error ' + res.status));
        return data;
      });
    });
  }

  function logout(expired) {
    state.token = null; state.me = null;
    try { sessionStorage.removeItem('cb.token'); } catch (e) { /* nada */ }
    if (expired) toast('La sesion expiro, ingresa de nuevo', true);
    render();
  }

  // Formulario modal reutilizable. fields: [{name,label,type,options,placeholder,value}]
  function modal(title, fields, submitLabel, onSubmit, intro) {
    var errBox = h('div', { class: 'err', role: 'alert' });
    var inputs = {};
    var form = h('form', { novalidate: true });
    form.appendChild(h('h2', null, title));
    if (intro) form.appendChild(h('p', { class: 'muted' }, intro));
    fields.forEach(function (f) {
      var input;
      if (f.options) {
        input = h('select', { name: f.name, id: 'f_' + f.name });
        f.options.forEach(function (o) {
          input.appendChild(h('option', { value: o.value, selected: o.value === f.value }, o.label));
        });
      } else {
        input = h('input', { name: f.name, id: 'f_' + f.name, type: f.type || 'text',
          placeholder: f.placeholder || '', value: f.value || '', autocomplete: 'off',
          inputmode: f.inputmode || null });
      }
      inputs[f.name] = input;
      form.appendChild(h('label', { for: 'f_' + f.name }, f.label));
      form.appendChild(input);
    });
    form.appendChild(errBox);
    var submit = h('button', { class: 'primary', type: 'submit' }, submitLabel);
    var overlay;
    function close() { overlay.remove(); document.removeEventListener('keydown', onKey); }
    function onKey(e) { if (e.key === 'Escape') close(); }
    form.appendChild(h('div', { class: 'row' },
      h('button', { type: 'button', onclick: close }, 'Cancelar'), submit));
    form.addEventListener('submit', function (e) {
      e.preventDefault();
      var values = {};
      Object.keys(inputs).forEach(function (k) { values[k] = inputs[k].value.trim(); });
      submit.disabled = true; errBox.textContent = '';
      onSubmit(values).then(function () { close(); }).catch(function (err) {
        errBox.textContent = err.message; submit.disabled = false;
      });
    });
    overlay = h('div', { class: 'overlay', onclick: function (e) { if (e.target === overlay) close(); } },
      h('div', { class: 'modal', role: 'dialog', 'aria-modal': 'true' }, form));
    document.body.appendChild(overlay);
    document.addEventListener('keydown', onKey);
    var first = form.querySelector('input,select');
    if (first) first.focus();
  }

  function confirmBox(title, text, label, fn) {
    modal(title, [], label, function () { return fn(); }, text);
  }

  function statusChip(text) {
    var cls = '';
    if (/ACTIVA|VIGENTE|OPEN|ABIERTA/.test(text)) cls = 'ok';
    else if (/CONGELADA|PENDIENTE/.test(text)) cls = 'warn';
    else if (/CERRADA|CANCELADO|CLOSED/.test(text)) cls = '';
    return h('span', { class: 'chip ' + cls }, text);
  }

  function pageHead(title, sub, actions) {
    return h('div', { class: 'page-head' },
      h('div', null, h('h1', null, title), sub ? h('div', { class: 'sub' }, sub) : null),
      h('div', { class: 'actions' }, actions));
  }

  function table(headers, rows, emptyText) {
    if (!rows.length) return h('div', { class: 'empty' }, emptyText || 'Sin registros');
    return h('table', null,
      h('thead', null, h('tr', null, headers.map(function (x) {
        return h('th', { class: x.num ? 'num' : '' }, x.label || x);
      }))),
      h('tbody', null, rows));
  }

  function panel(title, content, headerExtra) {
    return h('section', { class: 'panel' },
      h('header', null, h('h2', null, title), headerExtra || null),
      content);
  }

  function isAdmin() { return state.me && state.me.role === 'ADMIN'; }

  // ------------------------------------------------------------------
  // Login
  // ------------------------------------------------------------------
  function loginView() {
    var errBox = h('div', { class: 'err', role: 'alert' });
    var user = h('input', { id: 'u', autocomplete: 'username', value: 'admin' });
    var pin = h('input', { id: 'p', type: 'password', autocomplete: 'current-password' });
    var btn = h('button', { class: 'primary', type: 'submit' }, 'Ingresar');
    var form = h('form', { class: 'login-form', onsubmit: function (e) {
      e.preventDefault();
      btn.disabled = true; errBox.textContent = '';
      api('POST', '/login', { user: user.value, pin: pin.value }).then(function (me) {
        state.token = me.token; state.me = me;
        try { sessionStorage.setItem('cb.token', me.token); } catch (x) { /* nada */ }
        location.hash = '#/';
        render();
      }).catch(function (err) { errBox.textContent = err.message; btn.disabled = false; });
    } },
      h('h2', null, 'Ingreso al core'),
      h('div', { class: 'muted' }, 'Usa tu usuario y clave de operador.'),
      h('label', { for: 'u' }, 'Usuario'), user,
      h('label', { for: 'p' }, 'Clave'), pin,
      errBox,
      h('div', { style: 'margin-top:14px' }, btn),
      h('div', { class: 'hint' }, 'Demo: admin / admin1234 · cajero1 / caja1234 · cajero2 / caja5678'));
    return h('div', { class: 'login-wrap' },
      h('div', { class: 'login-art' },
        h('div', { class: 'tag' }, 'JDK 1.1'),
        h('div', null,
          h('h1', null, 'Core bancario de partida doble'),
          h('p', null, 'Cuentas, caja y prestamos sobre un unico libro mayor, servido por un servidor HTTP escrito en Java 1.1.')),
        h('div', { class: 'muted mono' }, 'Modulos: Caja · Prestamos')),
      form);
  }

  // ------------------------------------------------------------------
  // Vistas
  // ------------------------------------------------------------------
  function dashboardView() {
    var root = h('div', null, pageHead('Resumen', 'Estado actual del banco'));
    return api('GET', '/dashboard').then(function (d) {
      var cards = [
        ['Depositos de clientes', money(d.deposits), true],
        ['Efectivo en boveda', money(d.vault)],
        ['Cartera de prestamos', money(d.portfolio)],
        ['Clientes', d.customers],
        ['Cuentas', d.accounts],
        ['Cajas abiertas', d.openTills],
        ['Prestamos vigentes', d.activeLoans],
        ['Transacciones', d.transactions]
      ];
      root.appendChild(h('div', { class: 'grid' }, cards.map(function (c) {
        return h('div', { class: 'stat' + (c[2] ? ' accent' : '') },
          h('div', { class: 'k' }, c[0]), h('div', { class: 'v' }, c[1]));
      })));
      root.appendChild(panel('Control contable', h('div', { class: 'body' },
        h('span', { class: 'chip ' + (d.balanced ? 'ok' : 'bad') },
          d.balanced ? 'Libro cuadrado' : 'Libro descuadrado'),
        h('span', { class: 'muted', style: 'margin-left:10px' },
          'Suma de cuentas deudoras igual a la de acreedoras.'))));
      return root;
    });
  }

  function customersView() {
    var root = h('div', null);
    var search = h('input', { class: 'search', placeholder: 'Buscar por nombre o documento', 'aria-label': 'Buscar cliente' });
    var holder = h('div');
    var all = [];
    function draw() {
      var q = search.value.toLowerCase();
      var rows = all.filter(function (c) {
        return !q || c.name.toLowerCase().indexOf(q) >= 0 || c.documentId.indexOf(q) >= 0;
      }).map(function (c) {
        return h('tr', { class: 'click', onclick: function () { location.hash = '#/customers/' + c.id; } },
          h('td', { class: 'mono' }, c.id), h('td', null, c.documentId), h('td', null, c.name),
          h('td', { class: 'num' }, c.accounts), moneyCell(c.totalBalance));
      });
      holder.replaceChildren(table(['Id', 'Documento', 'Nombre', { label: 'Cuentas', num: true },
        { label: 'Saldo total', num: true }], rows, 'No hay clientes que coincidan'));
    }
    search.addEventListener('input', draw);
    root.appendChild(pageHead('Clientes', 'Altas y consulta', [search,
      h('button', { class: 'primary', onclick: function () {
        modal('Nuevo cliente', [
          { name: 'documentId', label: 'Documento de identidad' },
          { name: 'name', label: 'Nombre completo' }
        ], 'Crear', function (v) {
          return api('POST', '/customers', v).then(function (c) {
            toast('Cliente ' + c.id + ' creado'); location.hash = '#/customers/' + c.id; route();
          });
        });
      } }, 'Nuevo cliente')]));
    root.appendChild(panel('Listado', holder));
    return api('GET', '/customers').then(function (list) { all = list; draw(); return root; });
  }

  function customerView(id) {
    return api('GET', '/customers/' + id).then(function (c) {
      var root = h('div', null, pageHead(c.name, 'Documento ' + c.documentId + ' · ' + c.id, [
        h('button', { onclick: function () {
          modal('Nueva cuenta', [
            { name: 'type', label: 'Tipo', options: [{ value: 'CHECKING', label: 'Corriente' }, { value: 'SAVINGS', label: 'Ahorro' }] },
            { name: 'overdraft', label: 'Limite de sobregiro (solo corriente)', placeholder: '0.00', inputmode: 'decimal' }
          ], 'Abrir cuenta', function (v) {
            return api('POST', '/accounts', { customerId: c.id, type: v.type, overdraft: v.overdraft }).then(function (a) {
              toast('Cuenta ' + a.number + ' abierta'); route();
            });
          });
        } }, 'Nueva cuenta'),
        h('button', { class: 'primary', onclick: function () { loanModal(c); } }, 'Solicitar prestamo')]));
      var rows = c.accountList.map(function (a) {
        return h('tr', { class: 'click', onclick: function () { location.hash = '#/accounts/' + a.number; } },
          h('td', { class: 'mono' }, a.number), h('td', null, a.typeName),
          h('td', null, statusChip(a.status)), moneyCell(a.balance));
      });
      root.appendChild(panel('Cuentas', table(['Numero', 'Tipo', 'Estado', { label: 'Saldo', num: true }], rows,
        'Este cliente aun no tiene cuentas')));
      return root;
    });
  }

  function accountView(no) {
    return api('GET', '/accounts/' + no).then(function (a) {
      var actions = [];
      if (a.status === 'ACTIVA') {
        actions.push(h('button', { class: 'primary', onclick: function () {
          modal('Transferir desde ' + a.number, [
            { name: 'to', label: 'Cuenta destino', placeholder: '0000000002' },
            { name: 'amount', label: 'Monto', placeholder: '0.00', inputmode: 'decimal' },
            { name: 'description', label: 'Concepto (opcional)' },
            { name: 'reference', label: 'Referencia unica (opcional)' }
          ], 'Transferir', function (v) {
            v.from = a.number;
            return api('POST', '/transfers', v).then(function () { toast('Transferencia realizada'); route(); });
          });
        } }, 'Transferir'));
        actions.push(h('button', { onclick: function () {
          api('POST', '/accounts/' + a.number + '/freeze').then(function () { toast('Cuenta congelada'); route(); }).catch(showErr);
        } }, 'Congelar'));
      }
      if (a.status === 'CONGELADA') {
        actions.push(h('button', { onclick: function () {
          api('POST', '/accounts/' + a.number + '/unfreeze').then(function () { toast('Cuenta activada'); route(); }).catch(showErr);
        } }, 'Descongelar'));
      }
      if (a.status !== 'CERRADA' && isAdmin()) {
        actions.push(h('button', { class: 'danger', onclick: function () {
          confirmBox('Cerrar cuenta', 'Solo se puede cerrar con saldo cero. La accion no se puede deshacer.', 'Cerrar cuenta', function () {
            return api('POST', '/accounts/' + a.number + '/close').then(function () { toast('Cuenta cerrada'); route(); });
          });
        } }, 'Cerrar cuenta'));
      }
      var root = h('div', null, pageHead('Cuenta ' + a.number,
        a.typeName + ' · ' + a.customerName, actions));
      root.appendChild(h('div', { class: 'grid' },
        h('div', { class: 'stat accent' }, h('div', { class: 'k' }, 'Saldo'), h('div', { class: 'v' }, money(a.balance))),
        h('div', { class: 'stat' }, h('div', { class: 'k' }, 'Estado'), h('div', { class: 'v' }, statusChip(a.status))),
        h('div', { class: 'stat' }, h('div', { class: 'k' }, 'Sobregiro autorizado'), h('div', { class: 'v' }, money(a.overdraft)))));
      root.appendChild(h('p', null, h('a', { href: '#/customers/' + a.customerId }, 'Ver cliente ' + a.customerId)));
      var rows = a.entries.map(function (e) {
        return h('tr', null, h('td', null, date(e.date)), h('td', { class: 'mono' }, '#' + e.tx),
          h('td', null, e.description),
          h('td', { class: 'num' }, e.side === 'D' ? money(e.amount) : ''),
          h('td', { class: 'num' }, e.side === 'C' ? money(e.amount) : ''),
          moneyCell(e.balanceAfter));
      });
      root.appendChild(panel('Movimientos (ultimos 100)', table(['Fecha', 'Tx', 'Detalle',
        { label: 'Debito', num: true }, { label: 'Credito', num: true }, { label: 'Saldo', num: true }], rows,
        'Sin movimientos')));
      return root;
    });
  }

  // ---------------- Modulo Caja ----------------
  function cashView() {
    return Promise.all([api('GET', '/cash/vault'), api('GET', '/cash/tills')]).then(function (res) {
      var vault = res[0], tills = res[1];
      var mine = tills.filter(function (t) { return t.status === 'OPEN' && t.teller === state.me.user; })[0];
      var actions = [];
      if (isAdmin()) {
        actions.push(h('button', { onclick: function () {
          modal('Fondear boveda', [{ name: 'amount', label: 'Monto', placeholder: '0.00', inputmode: 'decimal' },
            { name: 'reference', label: 'Referencia (opcional)' }], 'Fondear', function (v) {
            return api('POST', '/cash/vault/fund', v).then(function () { toast('Boveda fondeada'); route(); });
          }, 'Ingresa efectivo a la boveda (contra capital).');
        } }, 'Fondear boveda'));
      }
      if (!mine) {
        actions.push(h('button', { class: 'primary', onclick: function () {
          modal('Abrir caja', [{ name: 'openingAmount', label: 'Efectivo inicial', placeholder: '0.00', inputmode: 'decimal' }],
            'Abrir', function (v) {
              return api('POST', '/cash/tills', v).then(function () { toast('Caja abierta'); route(); });
            }, 'El efectivo inicial sale de la boveda.');
        } }, 'Abrir mi caja'));
      }
      var root = h('div', null, pageHead('Caja y boveda', 'Modulo de efectivo', actions));
      root.appendChild(h('div', { class: 'grid' },
        h('div', { class: 'stat accent' }, h('div', { class: 'k' }, 'Efectivo en boveda'), h('div', { class: 'v' }, money(vault.balance))),
        h('div', { class: 'stat' }, h('div', { class: 'k' }, 'Cajas abiertas'),
          h('div', { class: 'v' }, tills.filter(function (t) { return t.status === 'OPEN'; }).length))));

      if (mine) {
        root.appendChild(panel('Mi caja ' + mine.id, h('div', { class: 'body' },
          h('div', { class: 'two' },
            h('dl', { class: 'kv' },
              h('dt', null, 'Abierta'), h('dd', null, date(mine.openedAt)),
              h('dt', null, 'Efectivo inicial'), h('dd', { class: 'num', style: 'text-align:left' }, money(mine.openingAmount)),
              h('dt', null, 'Efectivo actual'), h('dd', { class: 'num', style: 'text-align:left;font-weight:600' }, money(mine.balance)),
              h('dt', null, 'Operaciones'), h('dd', null, mine.deposits + ' depositos, ' + mine.withdrawals + ' retiros')),
            h('div', { class: 'actions', style: 'align-content:flex-start' },
              h('button', { class: 'primary', onclick: function () { tillOp(mine, 'deposit', 'Deposito en caja'); } }, 'Deposito'),
              h('button', { onclick: function () { tillOp(mine, 'withdraw', 'Retiro en caja'); } }, 'Retiro'),
              h('button', { class: 'danger', onclick: function () {
                modal('Cerrar caja ' + mine.id, [{ name: 'counted', label: 'Efectivo contado', placeholder: '0.00', inputmode: 'decimal' }],
                  'Cerrar caja', function (v) {
                    return api('POST', '/cash/tills/' + mine.id + '/close', v).then(function (t) {
                      var d = t.difference;
                      toast(d === '0.00' ? 'Caja cuadrada' : (d.charAt(0) === '-' ? 'Faltante de ' + money(d.slice(1)) : 'Sobrante de ' + money(d)), d !== '0.00');
                      route();
                    });
                  }, 'Esperado segun libros: ' + money(mine.balance) + '. La diferencia se registra como sobrante o faltante.');
              } }, 'Cerrar caja')))), h('span', { class: 'chip ok' }, 'ABIERTA')));
      }

      var rows = tills.map(function (t) {
        return h('tr', null, h('td', { class: 'mono' }, t.id), h('td', null, t.teller),
          h('td', null, statusChip(t.status === 'OPEN' ? 'ABIERTA' : 'CERRADA')),
          h('td', null, date(t.openedAt)), moneyCell(t.openingAmount, true), moneyCell(t.balance, true),
          h('td', { class: 'num ' + (t.status === 'CLOSED' ? (t.difference.charAt(0) === '-' ? 'neg' : (t.difference === '0.00' ? '' : 'pos')) : '') },
            t.status === 'CLOSED' ? money(t.difference) : '-'));
      });
      root.appendChild(panel('Cajas', table(['Caja', 'Cajero', 'Estado', 'Apertura',
        { label: 'Inicial', num: true }, { label: 'Efectivo', num: true }, { label: 'Dif. al cierre', num: true }], rows,
        'Aun no hay cajas')));
      return root;
    });
  }

  function tillOp(till, kind, title) {
    modal(title, [
      { name: 'account', label: 'Numero de cuenta del cliente', placeholder: '0000000001' },
      { name: 'amount', label: 'Monto', placeholder: '0.00', inputmode: 'decimal' },
      { name: 'reference', label: 'Referencia unica (opcional)' }
    ], kind === 'deposit' ? 'Depositar' : 'Retirar', function (v) {
      return api('POST', '/cash/tills/' + till.id + '/' + kind, v).then(function () {
        toast(kind === 'deposit' ? 'Deposito registrado' : 'Retiro registrado'); route();
      });
    });
  }

  // ---------------- Modulo Prestamos ----------------
  function loanModal(customer) {
    api('GET', '/customers/' + customer.id).then(function (c) {
      var accs = c.accountList.filter(function (a) { return a.status === 'ACTIVA'; });
      if (!accs.length) { toast('El cliente necesita una cuenta activa', true); return; }
      modal('Solicitar prestamo para ' + c.name, [
        { name: 'accountNumber', label: 'Cuenta de desembolso y cobro', options: accs.map(function (a) {
          return { value: a.number, label: a.number + ' (' + a.typeName + ')' }; }) },
        { name: 'principal', label: 'Capital', placeholder: '5000.00', inputmode: 'decimal' },
        { name: 'rate', label: 'Tasa anual (%)', placeholder: '12.00', inputmode: 'decimal' },
        { name: 'months', label: 'Plazo en meses', placeholder: '12', inputmode: 'numeric' }
      ], 'Solicitar', function (v) {
        v.customerId = c.id;
        return api('POST', '/loans', v).then(function (l) { toast('Prestamo ' + l.id + ' solicitado'); location.hash = '#/loans/' + l.id; });
      }, 'Cuota fija (sistema frances). Queda pendiente hasta que un administrador lo desembolse.');
    }).catch(showErr);
  }

  function loansView() {
    return api('GET', '/loans').then(function (loans) {
      var root = h('div', null, pageHead('Prestamos', 'Modulo de credito', h('button', { class: 'primary', onclick: function () {
        location.hash = '#/customers'; toast('Elige un cliente y usa "Solicitar prestamo"');
      } }, 'Nuevo prestamo')));
      var rows = loans.map(function (l) {
        return h('tr', { class: 'click', onclick: function () { location.hash = '#/loans/' + l.id; } },
          h('td', { class: 'mono' }, l.id), h('td', null, l.customerName), moneyCell(l.principal, true),
          h('td', { class: 'num' }, money(l.rate) + '%'), h('td', { class: 'num' }, l.months),
          moneyCell(l.payment, true), moneyCell(l.outstanding, true), h('td', null, statusChip(l.status)));
      });
      root.appendChild(panel('Cartera', table(['Id', 'Cliente', { label: 'Capital', num: true }, { label: 'Tasa', num: true },
        { label: 'Meses', num: true }, { label: 'Cuota', num: true }, { label: 'Pendiente', num: true }, 'Estado'], rows,
        'No hay prestamos registrados')));
      return root;
    });
  }

  function loanView(id) {
    return api('GET', '/loans/' + id).then(function (l) {
      var actions = [];
      if (l.status === 'PENDIENTE' && isAdmin()) {
        actions.push(h('button', { class: 'primary', onclick: function () {
          confirmBox('Desembolsar prestamo ' + l.id, 'Se acreditaran ' + money(l.principal) + ' en la cuenta ' + l.accountNumber + '.', 'Desembolsar', function () {
            return api('POST', '/loans/' + l.id + '/disburse').then(function () { toast('Prestamo desembolsado'); route(); });
          });
        } }, 'Aprobar y desembolsar'));
      }
      if (l.status === 'VIGENTE') {
        actions.push(h('button', { class: 'primary', onclick: function () {
          confirmBox('Cobrar cuota', 'Se debitaran ' + money(l.nextPayment) + ' de la cuenta ' + l.accountNumber + '.', 'Cobrar', function () {
            return api('POST', '/loans/' + l.id + '/pay').then(function () { toast('Cuota cobrada'); route(); });
          });
        } }, 'Cobrar proxima cuota'));
      }
      var root = h('div', null, pageHead('Prestamo ' + l.id, l.customerName + ' · cuenta ' + l.accountNumber, actions));
      root.appendChild(h('div', { class: 'grid' },
        h('div', { class: 'stat accent' }, h('div', { class: 'k' }, 'Capital pendiente'), h('div', { class: 'v' }, money(l.outstanding))),
        h('div', { class: 'stat' }, h('div', { class: 'k' }, 'Cuota mensual'), h('div', { class: 'v' }, money(l.payment))),
        h('div', { class: 'stat' }, h('div', { class: 'k' }, 'Tasa / plazo'), h('div', { class: 'v' }, money(l.rate) + '% / ' + l.months + 'm')),
        h('div', { class: 'stat' }, h('div', { class: 'k' }, 'Estado'), h('div', { class: 'v' }, statusChip(l.status)))));
      if (l.status === 'PENDIENTE') {
        root.appendChild(h('p', { class: 'muted' }, 'Proyeccion del plan. Las fechas se fijan al desembolsar.'));
      }
      var rows = l.schedule.map(function (s) {
        return h('tr', { class: s.paid ? 'paid' : '' }, h('td', null, s.number),
          h('td', null, day(s.dueDate)), moneyCell(s.payment, true), moneyCell(s.principal, true),
          moneyCell(s.interest, true), moneyCell(s.balanceAfter, true),
          h('td', null, s.paid ? h('span', { class: 'chip ok' }, 'PAGADA') : ''));
      });
      root.appendChild(panel('Plan de pagos', table(['#', 'Vence', { label: 'Cuota', num: true }, { label: 'Capital', num: true },
        { label: 'Interes', num: true }, { label: 'Saldo', num: true }, ''], rows)));
      return root;
    });
  }

  // ---------------- Contabilidad ----------------
  function glView() {
    return api('GET', '/gl').then(function (g) {
      var root = h('div', null, pageHead('Libro mayor', 'Cuentas contables internas', h('span', { class: 'chip ' + (g.balanced ? 'ok' : 'bad') },
        g.balanced ? 'Cuadrado' : 'Descuadre ' + money(g.difference))));
      var rows = g.accounts.map(function (a) {
        return h('tr', null, h('td', { class: 'mono' }, a.number), h('td', null, a.nature), moneyCell(a.balance));
      });
      root.appendChild(panel('Cuentas GL (' + g.transactions + ' transacciones)', table(['Cuenta', 'Naturaleza', { label: 'Saldo', num: true }], rows)));
      return root;
    });
  }

  // ------------------------------------------------------------------
  // Router y estructura
  // ------------------------------------------------------------------
  function showErr(err) { toast(err.message, true); }

  var routes = [
    { re: /^\/$/, nav: '/', fn: dashboardView },
    { re: /^\/customers$/, nav: '/customers', fn: customersView },
    { re: /^\/customers\/([^/]+)$/, nav: '/customers', fn: customerView },
    { re: /^\/accounts\/([^/]+)$/, nav: '/customers', fn: accountView },
    { re: /^\/cash$/, nav: '/cash', fn: cashView },
    { re: /^\/loans$/, nav: '/loans', fn: loansView },
    { re: /^\/loans\/([^/]+)$/, nav: '/loans', fn: loanView },
    { re: /^\/gl$/, nav: '/gl', fn: glView }
  ];

  function shell() {
    var main = h('main', { class: 'main', id: 'main' });
    function link(href, label) { return h('a', { href: '#' + href, 'data-nav': href }, label); }
    var nav = h('nav', { class: 'nav', 'aria-label': 'Principal' },
      h('div', { class: 'group' }, 'Nucleo'), link('/', 'Resumen'), link('/customers', 'Clientes y cuentas'),
      h('div', { class: 'group' }, 'Modulo Caja'), link('/cash', 'Caja y boveda'),
      h('div', { class: 'group' }, 'Modulo Prestamos'), link('/loans', 'Prestamos'),
      isAdmin() ? [h('div', { class: 'group' }, 'Contabilidad'), link('/gl', 'Libro mayor')] : null);
    return h('div', { class: 'shell' },
      h('aside', { class: 'side' },
        h('div', { class: 'brand' }, h('strong', null, 'Core Bancario'), h('span', null, 'JDK 1.1')),
        nav,
        h('div', { class: 'who' }, h('b', null, state.me.name), h('span', { class: 'muted' }, state.me.role === 'ADMIN' ? 'Administrador' : 'Cajero'),
          h('div', null, h('button', { onclick: function () { logout(false); } }, 'Salir')))),
      main);
  }

  var routeSeq = 0;
  function route() {
    var main = document.getElementById('main');
    if (!main) return;
    var path = (location.hash || '#/').slice(1) || '/';
    var seq = ++routeSeq;
    var match = null, args = [];
    for (var i = 0; i < routes.length; i++) {
      var m = routes[i].re.exec(path);
      if (m) { match = routes[i]; args = m.slice(1); break; }
    }
    document.querySelectorAll('[data-nav]').forEach(function (a) {
      a.classList.toggle('active', !!match && a.getAttribute('data-nav') === match.nav);
    });
    if (!match) { main.replaceChildren(h('div', { class: 'empty' }, 'Pagina no encontrada')); return; }
    match.fn.apply(null, args).then(function (view) {
      if (seq !== routeSeq) return;
      main.replaceChildren(view);
      window.scrollTo(0, 0);
    }).catch(function (err) {
      if (seq !== routeSeq) return;
      main.replaceChildren(h('div', { class: 'empty' }, err.message));
    });
  }

  function render() {
    var app = document.getElementById('app');
    if (!state.token) { app.replaceChildren(loginView()); return; }
    if (!state.me) {
      api('GET', '/me').then(function (me) { state.me = me; render(); }).catch(function () { logout(false); });
      return;
    }
    app.replaceChildren(shell());
    route();
  }

  window.addEventListener('hashchange', route);
  render();
}());

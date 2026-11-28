// PRESUPUESTO web: ingresos, gastos, cuentas y previsión. Acceso con Google solo para los correos autorizados.
import * as L from './logica.js';
import { firebaseConfig } from './config.js';

const MODO_PRUEBA = !firebaseConfig || !firebaseConfig.apiKey;
const VERSION_FB = '10.12.2';
const CLAVE_LOCAL = 'presupuesto-datos';

const $ = (s, r = document) => r.querySelector(s);
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const fmtMes = new Intl.DateTimeFormat('es-ES', { month: 'long', year: 'numeric' });
const fmtDia = new Intl.DateTimeFormat('es-ES', { day: 'numeric', month: 'short' });
const fmtLargo = new Intl.DateTimeFormat('es-ES', { day: 'numeric', month: 'long', year: 'numeric' });
const aFecha = (s) => { const { y, m, d } = L.partes(s); return new Date(y, m - 1, d); };
const nombreMes = (mes) => { const t = fmtMes.format(aFecha(mes + '-01')).replace(' de ', ' '); return t[0].toUpperCase() + t.slice(1); };
const diaCorto = (s) => fmtDia.format(aFecha(s)).replace('.', '');
const fechaLarga = (s) => fmtLargo.format(aFecha(s));
const fechaCorta = (s) => { const { y, m, d } = L.partes(s); return `${String(d).padStart(2, '0')}/${String(m).padStart(2, '0')}/${y}`; };

const IC = {
  lista: '<svg class="ic" viewBox="0 0 24 24"><path d="M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z"/></svg>',
  cuentas: '<svg class="ic" viewBox="0 0 24 24"><path d="M3 5v14a2 2 0 002 2h14a2 2 0 002-2V5a2 2 0 00-2-2H5a2 2 0 00-2 2zm12 4a3 3 0 11-6 0 3 3 0 016 0zm-9 8c0-2 4-3.1 6-3.1s6 1.1 6 3.1v1H6v-1z"/></svg>',
  calendario: '<svg class="ic" viewBox="0 0 24 24"><path d="M9 11H7v2h2v-2zm4 0h-2v2h2v-2zm4 0h-2v2h2v-2zm2-7h-1V2h-2v2H8V2H6v2H5a2 2 0 00-2 2v14a2 2 0 002 2h14a2 2 0 002-2V6a2 2 0 00-2-2zm0 16H5V9h14v11z"/></svg>',
  mic: '<svg class="ic" viewBox="0 0 24 24"><path d="M12 14a3 3 0 003-3V5a3 3 0 00-6 0v6a3 3 0 003 3zm5.3-3c0 3-2.5 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.4 2.7 6.2 6 6.7V21h2v-3.3c3.3-.5 6-3.3 6-6.7h-1.7z"/></svg>',
  camara: '<svg class="ic" viewBox="0 0 24 24"><path d="M12 15.2a3.2 3.2 0 100-6.4 3.2 3.2 0 000 6.4zM9 2L7.2 4H4a2 2 0 00-2 2v12a2 2 0 002 2h16a2 2 0 002-2V6a2 2 0 00-2-2h-3.2L15 2H9zm3 15a5 5 0 110-10 5 5 0 010 10z"/></svg>',
  imagen: '<svg class="ic" viewBox="0 0 24 24"><path d="M21 19V5a2 2 0 00-2-2H5a2 2 0 00-2 2v14a2 2 0 002 2h14a2 2 0 002-2zM8.5 13.5l2.5 3 3.5-4.5 4.5 6H5l3.5-4.5z"/></svg>',
  mas: '<svg class="ic" viewBox="0 0 24 24"><path d="M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z"/></svg>',
};

// ---------- Estado ----------
const estado = {
  datos: L.asegurarCuentas({}),
  pestana: 'movimientos',
  usuario: null,       // { uid, email }
  sinAcceso: false,
  dueno: false,
  permitidos: [],
  hoy: L.hoyISO(),
  prev: { fecha: L.finDeMes(L.hoyISO()), destino: null, seleccion: new Set() },
};
let fb = null;            // módulos de Firebase cargados
let quitarEscucha = null; // onSnapshot activo
let ultimaCuenta = null;

// ---------- Avisos ----------
let temporizadorAviso;
function aviso(texto) {
  const a = $('#aviso');
  a.textContent = texto;
  a.classList.add('ver');
  clearTimeout(temporizadorAviso);
  temporizadorAviso = setTimeout(() => a.classList.remove('ver'), 3200);
}

// ---------- Guardado ----------
let temporizadorGuardar;
function cambiarDatos(nuevos, mensaje) {
  estado.datos = nuevos;
  if (mensaje) aviso(mensaje);
  render();
  if (MODO_PRUEBA) {
    try { localStorage.setItem(CLAVE_LOCAL, JSON.stringify(nuevos)); } catch { /* sin almacenamiento */ }
    return;
  }
  clearTimeout(temporizadorGuardar);
  temporizadorGuardar = setTimeout(() => {
    const { doc, setDoc, serverTimestamp } = fb.fs;
    setDoc(doc(fb.db, 'usuarios', estado.usuario.uid), { json: JSON.stringify(estado.datos), actualizado: serverTimestamp() })
      .catch(() => aviso('No se ha podido guardar. Revisa la conexión.'));
  }, 400);
}

// ---------- Pantallas ----------
function render() {
  const app = $('#app');
  if (!estado.usuario) { app.innerHTML = vistaEntrar(); return; }
  if (estado.sinAcceso) { app.innerHTML = vistaSinAcceso(); return; }
  const contenido = estado.pestana === 'cuentas' ? vistaCuentas() : estado.pestana === 'prevision' ? vistaPrevision() : vistaMovimientos();
  app.innerHTML = `<div class="contenedor">${cabeceraSuperior()}${contenido}</div>${botonesFlotantes()}${barraPestanas()}`;
}

function cabeceraSuperior() {
  return `<div class="cabecera-sup"><h1>PRESUPUESTO</h1>${MODO_PRUEBA ? '' : `<button class="boton-texto" data-accion="salir">Salir</button>`}</div>
    ${MODO_PRUEBA ? '<div class="banner"><b>Modo prueba:</b> los datos se guardan solo en este navegador. Falta conectar Firebase.</div>' : ''}`;
}

function vistaEntrar() {
  return `<div class="acceso"><div class="tarjeta-cabecera"><div class="grande">PRESUPUESTO</div><div>Ingresos, gastos, cuentas y previsión</div></div>
    <p>Entra con tu cuenta de Google. Solo pueden usar la app las personas que el propietario ha autorizado.</p>
    <button class="btn btn-google" data-accion="entrar"><svg width="20" height="20" viewBox="0 0 48 48"><path fill="#FFC107" d="M43.6 20.5H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.6 0-12-5.4-12-12s5.4-12 12-12c3 0 5.8 1.1 7.9 3l5.7-5.7C34 6.1 29.3 4 24 4 12.9 4 4 12.9 4 24s8.9 20 20 20 20-8.9 20-20c0-1.3-.1-2.4-.4-3.5z"/><path fill="#FF3D00" d="M6.3 14.7l6.6 4.8C14.7 15.1 19 12 24 12c3 0 5.8 1.1 7.9 3l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z"/><path fill="#4CAF50" d="M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2C29.2 35.1 26.7 36 24 36c-5.2 0-9.6-3.3-11.3-8l-6.5 5C9.5 39.6 16.2 44 24 44z"/><path fill="#1976D2" d="M43.6 20.5H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C41.4 35.4 44 30.1 44 24c0-1.3-.1-2.4-.4-3.5z"/></svg>Entrar con Google</button></div>`;
}

function vistaSinAcceso() {
  return `<div class="acceso"><div class="tarjeta-cabecera"><div class="grande">PRESUPUESTO</div><div>Sin acceso todavía</div></div>
    <p>Has entrado como <b>${esc(estado.usuario.email)}</b>, pero este correo aún no está autorizado.</p>
    <p>Envía tu correo al propietario de la app para que te dé acceso. Después vuelve a entrar.</p>
    <button class="btn principal" data-accion="compartir-correo">Enviar mi correo</button>
    <button class="btn borde" style="color:var(--texto)" data-accion="reintentar">Ya me han dado acceso</button>
    <button class="btn texto" data-accion="salir">Salir</button></div>`;
}

function barraPestanas() {
  const b = (id, texto, icono) => `<button data-accion="pestana" data-pestana="${id}" ${estado.pestana === id ? 'aria-current="page"' : ''}><span class="pildora">${icono}</span>${texto}</button>`;
  return `<nav class="barra">${b('movimientos', 'Movimientos', IC.lista)}${b('cuentas', 'Cuentas', IC.cuentas)}${b('prevision', 'Previsión', IC.calendario)}</nav>`;
}

function botonesFlotantes() {
  if (estado.pestana === 'movimientos') {
    return `<div class="fabs"><button class="fab secundario" data-accion="nuevo-traspaso">⇄&nbsp; Traspaso</button>
      <button class="fab principal" data-accion="nuevo">${IC.mas} Nuevo</button></div>`;
  }
  if (estado.pestana === 'cuentas') return `<div class="fabs"><button class="fab principal" data-accion="nueva-cuenta" data-tipo="BANCO">${IC.mas} Nueva cuenta</button></div>`;
  return '';
}

const cajasTipo = (porTipo) => `<div class="fila-tipos">${L.TIPOS_CUENTA.map((t) =>
  `<div class="caja-tipo"><span>${L.NOMBRE_TIPO[t]}</span><b>${L.moneda(porTipo[t])}</b></div>`).join('')}</div>`;

// ---------- Movimientos ----------
function vistaMovimientos() {
  const { cuentas, movimientos } = estado.datos;
  const hoy = estado.hoy;
  const r = L.resumen(cuentas, movimientos, hoy);
  const porTipo = L.totalesPorTipo(L.saldosCuentas(cuentas, movimientos, hoy));
  const nombre = Object.fromEntries(cuentas.map((c) => [c.id, c.nombre]));
  const origen = Object.fromEntries(movimientos.filter((m) => L.esTraspaso(m) && m.tipo === 'EGRESO').map((m) => [m.traspaso, nombre[m.cuentaId] || '']));
  const grupos = new Map();
  for (const f of L.conSaldo(movimientos, L.saldoInicial(cuentas))) {
    const mes = L.mesDe(f.mov.fecha);
    if (!grupos.has(mes)) grupos.set(mes, []);
    grupos.get(mes).push(f);
  }
  const actual = L.mesDe(hoy);
  let html = `<div class="tarjeta-cabecera"><div class="etiqueta">Total general hoy</div><div class="grande">${L.moneda(r.saldoHoy)}</div>
    <div class="peq">Previsto con lo programado: ${L.moneda(r.saldoPrevisto)}</div>${cajasTipo(porTipo)}
    <div class="peq" style="margin-top:14px">${nombreMes(actual)}</div>
    <div class="fila-mes"><div class="estadistica ingresos"><span>Ingresos</span><b>${L.moneda(r.ingresosMes)}</b></div>
    <div class="estadistica gastos"><span>Gastos</span><b>${L.moneda(r.egresosMes)}</b></div></div></div>`;
  if (!movimientos.length) {
    html += `<div class="vacio"><b>Aún no hay movimientos</b>Crea tus cuentas en «Cuentas» y pulsa «Nuevo» para escribir, dictar o escanear un ticket.</div>`;
  }
  let futuro = false, pasado = false;
  for (const mes of L.ordenMeses([...grupos.keys()], actual)) {
    if (mes > actual && !futuro) { futuro = true; html += '<div class="seccion">Próximos meses · programado</div>'; }
    if (mes < actual && !pasado) { pasado = true; html += '<div class="seccion">Meses anteriores</div>'; }
    const filas = grupos.get(mes);
    const ing = filas.filter((f) => f.mov.tipo === 'INGRESO' && !L.esTraspaso(f.mov)).reduce((a, f) => a + f.mov.importeCent, 0);
    const egr = filas.filter((f) => f.mov.tipo === 'EGRESO' && !L.esTraspaso(f.mov)).reduce((a, f) => a + f.mov.importeCent, 0);
    html += `<div class="cab-mes"><h2>${nombreMes(mes)}</h2><span class="totales"><span class="mas">+ ${L.moneda(ing)}</span> &nbsp;<span class="menos">− ${L.moneda(egr)}</span></span></div>`;
    for (const f of [...filas].reverse()) {
      const m = f.mov;
      if (L.esTraspaso(m) && m.tipo === 'EGRESO') continue; // un traspaso se ve como una sola línea
      html += filaMovimiento(f, L.esTraspaso(m) ? `${origen[m.traspaso] || ''} → ${nombre[m.cuentaId] || ''}` : (nombre[m.cuentaId] || ''));
    }
  }
  return html;
}

function filaMovimiento(f, detalle) {
  const m = f.mov;
  const tr = L.esTraspaso(m), ing = m.tipo === 'INGRESO';
  const color = tr ? 'var(--primario)' : ing ? 'var(--ingreso)' : 'var(--egreso)';
  const signo = tr ? '⇄' : ing ? '+' : '−';
  const etiqueta = tr ? 'Traspaso' : m.repeticion === 'MENSUAL' ? `Mensual ${m.indice}/${m.total}` : m.repeticion === 'CUOTAS' ? `Cuota ${m.indice}/${m.total}` : '';
  return `<button class="fila" data-accion="editar" data-id="${esc(m.id)}">
    <span class="icono-circ" style="color:${color};background:color-mix(in srgb, ${color} 14%, transparent)">${signo}</span>
    <span class="medio"><div class="titulo">${esc(m.concepto)}</div>
      <div class="sub"><span class="txt">${diaCorto(m.fecha)}${detalle ? ' · ' + esc(detalle) : ''}</span>${etiqueta ? `<span class="etiqueta-serie">${etiqueta}</span>` : ''}</div></span>
    <span class="dcha"><div class="importe" style="color:${color}">${tr ? '' : signo}${L.moneda(m.importeCent)}</div><div class="saldo">Saldo ${L.moneda(f.saldo)}</div></span></button>`;
}

// ---------- Cuentas ----------
function vistaCuentas() {
  const { cuentas, movimientos } = estado.datos;
  const saldos = L.saldosCuentas(cuentas, movimientos, estado.hoy);
  const porTipo = L.totalesPorTipo(saldos);
  const total = saldos.reduce((a, s) => a + s.saldo, 0);
  let html = `<div class="tarjeta-cabecera"><div class="etiqueta">Total general hoy</div><div class="grande">${L.moneda(total)}</div>${cajasTipo(porTipo)}</div>`;
  const vacios = { CAJA: 'Sin caja. Añade el efectivo que llevas.', BANCO: 'Sin bancos. Añade cada cuenta bancaria.', TARJETA: 'Sin tarjetas. Añade cada tarjeta.' };
  for (const t of L.TIPOS_CUENTA) {
    const deTipo = saldos.filter((s) => s.cuenta.tipo === t);
    html += `<div class="cab-tipo"><div><h2>${L.NOMBRE_TIPO[t]}</h2><small class="${porTipo[t] < 0 ? 'menos' : ''}">${L.moneda(porTipo[t])}</small></div>
      <button class="boton-texto" data-accion="nueva-cuenta" data-tipo="${t}">+ Añadir</button></div>`;
    if (!deTipo.length) html += `<p class="ayuda" style="margin:0 4px 8px">${vacios[t]}</p>`;
    for (const s of deTipo) {
      html += `<button class="fila" data-accion="editar-cuenta" data-id="${esc(s.cuenta.id)}"><span class="icono-circ inicial">${esc(s.cuenta.nombre[0]?.toUpperCase() || '?')}</span>
        <span class="medio"><div class="titulo">${esc(s.cuenta.nombre)}</div><div class="sub">Saldo inicial ${L.moneda(s.cuenta.saldoInicialCent)}</div></span>
        <span class="dcha"><div class="importe ${s.saldo < 0 ? 'menos' : ''}">${L.moneda(s.saldo)}</div></span></button>`;
    }
  }
  if (estado.dueno) html += panelPermitidos();
  return html;
}

function panelPermitidos() {
  const lista = estado.permitidos.length
    ? estado.permitidos.map((e) => `<div class="correo"><span>${esc(e)}</span><button class="boton-texto" style="color:var(--egreso)" data-accion="quitar-permiso" data-correo="${esc(e)}">Quitar</button></div>`).join('')
    : '<p class="ayuda">Todavía no has dado acceso a nadie.</p>';
  return `<div class="panel"><h3>Personas con acceso</h3>
    <p class="ayuda">Solo lo ves tú. Escribe el correo de Google de la persona; podrá entrar con él y tendrá sus propios datos.</p>
    <div style="margin-top:10px">${lista}</div>
    <input class="campo" id="nuevo-correo" type="email" placeholder="correo@gmail.com" style="margin-top:12px" autocomplete="off">
    <button class="btn principal" style="margin-top:10px" data-accion="dar-permiso">Dar acceso</button></div>`;
}

// ---------- Previsión ----------
function vistaPrevision() {
  const { cuentas, movimientos } = estado.datos;
  const hoy = estado.hoy, pv = estado.prev;
  const chips = [['Fin de mes', L.finDeMes(hoy)], ['Fin del mes que viene', L.finDeMes(L.sumarMeses(L.primeroDeMes(hoy), 1))],
    ['+3 meses', L.sumarMeses(hoy, 3)], ['+6 meses', L.sumarMeses(hoy, 6)]];
  let html = `<h2 style="margin:4px 0 10px">¿Con cuánto contaré?</h2><label class="lbl" for="fecha-prev">A fecha</label>
    <input class="campo" type="date" id="fecha-prev" value="${pv.fecha}" data-cambio="fecha-prev">
    <div class="chips">${chips.map(([t, f]) => `<button class="chip ${pv.fecha === f ? 'activo' : ''}" data-accion="fecha-prev" data-fecha="${f}">${t}</button>`).join('')}</div>`;
  if (!L.fechaValida(pv.fecha)) return html + '<p class="error">Elige una fecha válida.</p>';
  const p = L.prevision(cuentas, movimientos, hoy, pv.fecha);
  const destino = pv.destino && L.fechaValida(pv.destino) ? pv.destino : L.sumarDias(pv.fecha, 1);
  html += `<div class="tarjeta-cabecera" style="margin-top:16px"><div class="etiqueta">El ${fechaLarga(p.fecha)} tendrás</div>
    <div class="grande" style="${p.saldo < 0 ? 'color:#FFC2CC' : ''}">${L.moneda(p.saldo)}</div>
    ${p.minimo < p.saldo ? `<div class="peq">Punto más bajo: ${L.moneda(p.minimo)} el ${fechaLarga(p.fechaMinimo)}</div>` : ''}
    ${cajasTipo(L.totalesPorTipo(p.porCuenta))}</div>
    <h3 style="margin:18px 4px 8px">Por cuenta</h3>
    ${p.porCuenta.map((s) => `<div class="fila-simple"><span>${esc(s.cuenta.nombre)}</span><b class="${s.saldo < 0 ? 'menos' : ''}">${L.moneda(s.saldo)}</b></div>`).join('')}`;
  if (p.minimo >= 0) return html + '<p class="ok" style="margin:12px 4px">No te quedas en negativo en ningún momento hasta esa fecha.</p>';

  const sel = new Set([...pv.seleccion].filter((id) => p.gastosAplazables.some((m) => m.id === id)));
  html += `<div class="alerta"><h3>Te faltan ${L.moneda(-p.minimo)}</h3>
    <p class="ayuda" style="color:var(--texto)">El peor momento es el ${fechaLarga(p.fechaMinimo)}. Marca los gastos que puedes pagar más tarde y elige a qué fecha moverlos.</p>
    <label class="lbl" for="destino-prev">Moverlos al</label><input class="campo" type="date" id="destino-prev" value="${destino}" data-cambio="destino-prev">
    <div class="chips"><button class="chip" data-accion="destino-prev" data-fecha="${L.sumarDias(p.fecha, 1)}">Día siguiente</button>
    <button class="chip" data-accion="destino-prev" data-fecha="${L.primeroDeMes(L.sumarMeses(p.fecha, 1))}">Inicio del mes siguiente</button></div>
    ${destino <= p.fecha ? `<p class="error">Elige una fecha posterior al ${fechaCorta(p.fecha)}; si no, el problema sigue en la misma fecha.</p>` : ''}
    <button class="btn borde" style="color:var(--primario)" data-accion="sugerir" ${destino > p.fecha && p.gastosAplazables.length ? '' : 'disabled'}>Sugerir qué mover</button></div>`;
  if (!p.gastosAplazables.length) return html + '<p class="ayuda" style="margin:10px 4px">No hay gastos futuros que mover antes de esa fecha. Habría que añadir un ingreso o revisar los saldos iniciales.</p>';
  const nombre = Object.fromEntries(cuentas.map((c) => [c.id, c.nombre]));
  html += `<h3 style="margin:18px 4px 8px">Gastos pendientes hasta esa fecha</h3>` + p.gastosAplazables.map((m) =>
    `<label class="aplazable"><input type="checkbox" data-cambio="marcar" data-id="${esc(m.id)}" ${sel.has(m.id) ? 'checked' : ''}>
      <span style="flex:1;min-width:0"><b style="display:block;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(m.concepto)}</b>
      <span class="ayuda">${diaCorto(m.fecha)} · ${esc(nombre[m.cuentaId] || '')}${m.total > 1 ? ` · ${m.indice}/${m.total}` : ''}</span></span>
      <b class="menos">−${L.moneda(m.importeCent)}</b></label>`).join('');
  if (sel.size) {
    const s = L.prevision(cuentas, L.aplazar(movimientos, sel, destino), hoy, pv.fecha);
    html += s.minimo >= 0
      ? `<p class="ok">Con estos cambios tendrías ${L.moneda(s.saldo)} el ${fechaCorta(s.fecha)} y no te quedas en negativo.</p>`
      : `<p class="mal">Con estos cambios tendrías ${L.moneda(s.saldo)} el ${fechaCorta(s.fecha)}, pero aún faltan ${L.moneda(-s.minimo)} el ${fechaCorta(s.fechaMinimo)}.</p>`;
  }
  html += `<button class="btn principal" data-accion="mover" ${sel.size ? '' : 'disabled'}>${sel.size === 0 ? 'Marca algún gasto para moverlo'
    : `Mover ${sel.size} ${sel.size === 1 ? 'gasto' : 'gastos'} al ${fechaCorta(destino)}`}</button>`;
  estado.prev.seleccion = sel;
  return html;
}

// ---------- Hojas (formularios) ----------
function abrirHoja(html, alMontar) {
  $('#modal').innerHTML = `<div class="fondo-modal" data-accion="cerrar-fondo"><div class="hoja" role="dialog" aria-modal="true"><div class="asa"></div>${html}</div></div>`;
  alMontar?.($('#modal .hoja'));
}
const cerrarHoja = () => { $('#modal').innerHTML = ''; };

function opcionesCuentas(elegida) {
  return L.TIPOS_CUENTA.map((t) => {
    const cs = estado.datos.cuentas.filter((c) => c.tipo === t);
    return cs.length ? `<optgroup label="${L.NOMBRE_TIPO[t].toUpperCase()}">${cs.map((c) => `<option value="${esc(c.id)}" ${c.id === elegida ? 'selected' : ''}>${esc(c.nombre)}</option>`).join('')}</optgroup>` : '';
  }).join('');
}

function cuentaPorDefecto() {
  const cs = estado.datos.cuentas;
  return cs.find((c) => c.id === ultimaCuenta) || cs[0];
}

/** Elige la cuenta por el nombre dicho o impreso («Santander»), por el tipo («con tarjeta») o la última usada. */
function conCuenta(b, texto) {
  const cs = estado.datos.cuentas;
  const porNombre = cs.filter((c) => c.nombre.length >= 3 && texto.toLowerCase().includes(c.nombre.toLowerCase()))
    .sort((a, z) => z.nombre.length - a.nombre.length)[0];
  const elegida = porNombre || (b.tipoCuenta && cs.find((c) => c.tipo === b.tipoCuenta)) || cuentaPorDefecto();
  let concepto = b.concepto;
  if (porNombre) {
    concepto = concepto.replace(new RegExp(porNombre.nombre.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'ig'), '').replace(/\s+/g, ' ').trim();
    concepto = concepto ? concepto[0].toUpperCase() + concepto.slice(1) : '';
  }
  return { ...b, concepto, cuentaId: elegida?.id };
}

function abrirMovimiento(b, editando = null) {
  const nuevo = !editando;
  const serie = editando?.grupo ? estado.datos.movimientos.filter((m) => m.grupo === editando.grupo).length : 1;
  const html = `<h2>${nuevo ? 'Nuevo movimiento' : 'Editar movimiento'}</h2>
    ${nuevo ? `<span class="lbl" style="font-weight:600;color:var(--texto-2)">Cargar por</span>
      <div class="metodos"><button class="metodo" data-accion="voz">${IC.mic}Voz</button>
      <button class="metodo" data-accion="escanear">${IC.camara}Escanear</button>
      <button class="metodo" data-accion="foto">${IC.imagen}Foto</button></div>
      <p class="ayuda">Por voz di, por ejemplo: «gasto 600 euros televisor en 6 cuotas». Al escanear, la app lee la fecha, el concepto y el total.</p>` : ''}
    <div class="dos" style="margin-top:16px"><button class="tipo ingreso ${b.tipo === 'INGRESO' ? 'activo' : ''}" data-tipo-mov="INGRESO">Ingreso</button>
      <button class="tipo egreso ${b.tipo === 'EGRESO' ? 'activo' : ''}" data-tipo-mov="EGRESO">Gasto</button></div>
    <label class="lbl" for="f-cuenta" id="f-pregunta">${b.tipo === 'INGRESO' ? '¿A qué cuenta entra?' : '¿Con qué se paga?'}</label>
    <select class="campo" id="f-cuenta">${opcionesCuentas(b.cuentaId || cuentaPorDefecto()?.id)}</select>
    <label class="lbl" for="f-concepto">Concepto</label><input class="campo" id="f-concepto" value="${esc(b.concepto)}" autocomplete="off">
    <label class="lbl" for="f-importe" id="f-lbl-importe">Importe</label>
    <div class="con-sufijo"><input class="campo" id="f-importe" inputmode="decimal" value="${esc(b.importe)}" autocomplete="off"><span>€</span></div>
    <label class="lbl" for="f-fecha">Fecha</label><input class="campo" type="date" id="f-fecha" value="${b.fecha}">
    <div class="chips"><button class="chip" data-hoy="0">Hoy</button><button class="chip" data-hoy="-1">Ayer</button></div>
    ${nuevo ? `<span class="lbl">¿Se repite?</span><div class="chips" id="f-rep">
      <button class="chip" data-rep="NINGUNA">Una vez</button><button class="chip" data-rep="MENSUAL">Mensual</button><button class="chip" data-rep="CUOTAS">En cuotas</button></div>
      <div id="f-bloque-veces"><label class="lbl" for="f-veces" id="f-lbl-veces"></label><input class="campo" id="f-veces" inputmode="numeric" value="${b.veces || 12}"><div class="resumen-rep" id="f-resumen"></div></div>`
      : (serie > 1 ? `<p class="ayuda" style="margin-top:12px">Forma parte de una serie de ${serie} movimientos.</p>` : '')}
    <div class="error" id="f-error"></div>
    <button class="btn principal" id="f-guardar">Guardar</button>
    ${nuevo ? '' : `<button class="btn borde" id="f-eliminar">Eliminar este movimiento</button>${serie > 1 ? `<button class="btn texto" id="f-eliminar-serie">Eliminar toda la serie (${serie})</button>` : ''}`}`;

  abrirHoja(html, (h) => {
    let tipo = b.tipo, rep = b.repeticion || 'NINGUNA';
    const val = (id) => $('#' + id, h)?.value ?? '';
    const pintar = () => {
      h.querySelectorAll('[data-tipo-mov]').forEach((x) => x.classList.toggle('activo', x.dataset.tipoMov === tipo));
      $('#f-pregunta', h).textContent = tipo === 'INGRESO' ? '¿A qué cuenta entra?' : '¿Con qué se paga?';
      if (!nuevo) return;
      if (tipo === 'INGRESO' && rep === 'CUOTAS') rep = 'NINGUNA';
      h.querySelectorAll('[data-rep]').forEach((x) => { x.classList.toggle('activo', x.dataset.rep === rep); x.hidden = x.dataset.rep === 'CUOTAS' && tipo === 'INGRESO'; });
      $('#f-bloque-veces', h).hidden = rep === 'NINGUNA';
      $('#f-lbl-veces', h).textContent = rep === 'CUOTAS' ? 'Número de cuotas' : 'Durante cuántos meses';
      $('#f-lbl-importe', h).textContent = rep === 'CUOTAS' ? 'Importe total' : 'Importe';
      const cent = L.parseImporte(val('f-importe')), n = parseInt(val('f-veces'), 10);
      let txt = '';
      if (cent && n >= 1 && n <= 360) {
        txt = rep === 'CUOTAS' ? `${n} cuotas de ${L.formatearImporte(Math.floor(cent / n))} € (una al mes desde ${L.fechaValida(val('f-fecha')) ? fechaCorta(val('f-fecha')) : 'la fecha indicada'})`
          : `Se guardarán ${n} movimientos de ${L.formatearImporte(cent)} €, uno cada mes`;
      }
      $('#f-resumen', h).textContent = txt;
    };
    pintar();
    h.addEventListener('input', pintar);
    h.addEventListener('click', (e) => {
      const t = e.target.closest('button');
      if (!t) return;
      if (t.dataset.tipoMov) { tipo = t.dataset.tipoMov; pintar(); }
      if (t.dataset.rep) { rep = t.dataset.rep; pintar(); }
      if (t.dataset.hoy) { $('#f-fecha', h).value = L.sumarDias(L.hoyISO(), Number(t.dataset.hoy)); pintar(); }
    });
    $('#f-guardar', h).addEventListener('click', () => {
      const err = $('#f-error', h);
      const fecha = val('f-fecha'), cent = L.parseImporte(val('f-importe')), n = parseInt(val('f-veces'), 10);
      if (!L.fechaValida(fecha)) { err.textContent = 'Revisa la fecha.'; return; }
      if (!cent) { err.textContent = 'Revisa el importe, por ejemplo 12,50'; return; }
      if (nuevo && rep !== 'NINGUNA' && !(n >= 1 && n <= 360)) { err.textContent = 'Indica un número entre 1 y 360'; return; }
      const concepto = val('f-concepto').trim() || 'Sin concepto';
      const cuentaId = val('f-cuenta') || cuentaPorDefecto()?.id;
      ultimaCuenta = cuentaId;
      const d = estado.datos;
      cerrarHoja();
      if (nuevo) {
        const filas = L.generar({ tipo, fecha, concepto, repeticion: rep, veces: rep === 'NINGUNA' ? 1 : n, cuentaId }, cent);
        cambiarDatos({ ...d, movimientos: [...d.movimientos, ...filas] },
          rep === 'NINGUNA' ? 'Movimiento guardado' : rep === 'MENSUAL' ? `Guardados ${filas.length} meses` : `Guardadas ${filas.length} cuotas`);
      } else {
        cambiarDatos({ ...d, movimientos: d.movimientos.map((m) => (m.id === editando.id ? { ...m, fecha, concepto, importeCent: cent, tipo, cuentaId } : m)) }, 'Cambios guardados');
      }
    });
    $('#f-eliminar', h)?.addEventListener('click', () => {
      const d = estado.datos; cerrarHoja();
      cambiarDatos({ ...d, movimientos: d.movimientos.filter((m) => m.id !== editando.id) }, 'Movimiento eliminado');
    });
    $('#f-eliminar-serie', h)?.addEventListener('click', () => {
      if (!confirm(`¿Eliminar los ${serie} movimientos de esta serie?`)) return;
      const d = estado.datos; cerrarHoja();
      cambiarDatos({ ...d, movimientos: d.movimientos.filter((m) => m.grupo !== editando.grupo) }, 'Serie eliminada');
    });
  });
}

function abrirTraspaso(editandoId = null) {
  const cs = estado.datos.cuentas;
  if (cs.length < 2) { aviso('Necesitas al menos dos cuentas para hacer un traspaso'); return; }
  const par = editandoId ? estado.datos.movimientos.filter((m) => m.traspaso === editandoId) : [];
  const sale = par.find((m) => m.tipo === 'EGRESO'), entra = par.find((m) => m.tipo === 'INGRESO');
  const html = `<h2>${editandoId ? 'Editar traspaso' : 'Nuevo traspaso'}</h2>
    <p class="ayuda">Mueve dinero entre tus cuentas: sacar del cajero, ingresar efectivo, pagar la tarjeta… No cuenta como ingreso ni como gasto y el total general no cambia.</p>
    <label class="lbl" for="t-origen">Sale de</label><select class="campo" id="t-origen">${opcionesCuentas(sale?.cuentaId || cs[0].id)}</select>
    <label class="lbl" for="t-destino">Entra en</label><select class="campo" id="t-destino">${opcionesCuentas(entra?.cuentaId || cs[1].id)}</select>
    <label class="lbl" for="t-importe">Importe</label><div class="con-sufijo"><input class="campo" id="t-importe" inputmode="decimal" value="${sale ? L.formatearImporte(sale.importeCent) : ''}"><span>€</span></div>
    <label class="lbl" for="t-fecha">Fecha</label><input class="campo" type="date" id="t-fecha" value="${sale?.fecha || L.hoyISO()}">
    <label class="lbl" for="t-concepto">Concepto (opcional)</label><input class="campo" id="t-concepto" placeholder="Traspaso" value="${esc(sale?.concepto || '')}">
    <div class="error" id="t-error"></div>
    <button class="btn principal" id="t-guardar">Guardar traspaso</button>
    ${editandoId ? '<button class="btn borde" id="t-eliminar">Eliminar traspaso</button>' : ''}`;
  abrirHoja(html, (h) => {
    $('#t-guardar', h).addEventListener('click', () => {
      const o = $('#t-origen', h).value, de = $('#t-destino', h).value, cent = L.parseImporte($('#t-importe', h).value), f = $('#t-fecha', h).value;
      const err = $('#t-error', h);
      if (o === de) { err.textContent = 'Elige dos cuentas distintas'; return; }
      if (!cent) { err.textContent = 'Revisa el importe, por ejemplo 100,00'; return; }
      if (!L.fechaValida(f)) { err.textContent = 'Revisa la fecha.'; return; }
      const d = estado.datos;
      const nuevos = L.generarTraspaso(o, de, f, $('#t-concepto', h).value.trim() || 'Traspaso', cent);
      cerrarHoja();
      cambiarDatos({ ...d, movimientos: [...d.movimientos.filter((m) => !(editandoId && m.traspaso === editandoId)), ...nuevos] }, 'Traspaso guardado');
    });
    $('#t-eliminar', h)?.addEventListener('click', () => {
      const d = estado.datos; cerrarHoja();
      cambiarDatos({ ...d, movimientos: d.movimientos.filter((m) => m.traspaso !== editandoId) }, 'Traspaso eliminado');
    });
  });
}

function abrirCuenta(cuenta, tipoInicial) {
  const html = `<h2>${cuenta ? 'Editar cuenta' : 'Nueva cuenta'}</h2>
    <div class="chips" id="c-tipos">${L.TIPOS_CUENTA.map((t) => `<button class="chip" data-tipo-cuenta="${t}">${L.NOMBRE_TIPO_UNO[t]}</button>`).join('')}</div>
    <label class="lbl" for="c-nombre" id="c-lbl-nombre"></label><input class="campo" id="c-nombre" value="${esc(cuenta?.nombre || '')}" autocomplete="off">
    <label class="lbl" for="c-saldo">Saldo inicial</label><div class="con-sufijo"><input class="campo" id="c-saldo" value="${cuenta ? L.formatearSaldo(cuenta.saldoInicialCent) : ''}" autocomplete="off"><span>€</span></div>
    <p class="ayuda" id="c-ayuda"></p><div class="error" id="c-error"></div>
    <button class="btn principal" id="c-guardar">Guardar</button>${cuenta ? '<button class="btn borde" id="c-eliminar">Eliminar cuenta</button>' : ''}`;
  abrirHoja(html, (h) => {
    let tipo = cuenta?.tipo || tipoInicial;
    const pintar = () => {
      h.querySelectorAll('[data-tipo-cuenta]').forEach((x) => x.classList.toggle('activo', x.dataset.tipoCuenta === tipo));
      $('#c-lbl-nombre', h).textContent = { CAJA: 'Nombre (p. ej. Efectivo, Hucha)', BANCO: 'Entidad (p. ej. Santander, BBVA)', TARJETA: 'Tarjeta (p. ej. Visa BBVA)' }[tipo];
      $('#c-ayuda', h).textContent = tipo === 'TARJETA' ? 'En una tarjeta de crédito, pon lo que debes en negativo (por ejemplo -350,00). Los gastos con la tarjeta aumentan la deuda.'
        : 'Lo que hay ahora mismo en esta cuenta. Los movimientos se suman o restan a partir de aquí.';
    };
    pintar();
    h.addEventListener('click', (e) => { const t = e.target.closest('[data-tipo-cuenta]'); if (t) { tipo = t.dataset.tipoCuenta; pintar(); } });
    $('#c-guardar', h).addEventListener('click', () => {
      const err = $('#c-error', h), nombre = $('#c-nombre', h).value.trim(), cent = L.parseSaldo($('#c-saldo', h).value);
      const d = estado.datos;
      if (!nombre) { err.textContent = 'Pon un nombre, por ejemplo «Santander» o «Visa»'; return; }
      if (cent == null) { err.textContent = 'Revisa el saldo inicial, por ejemplo 250,00 o -120,00'; return; }
      if (d.cuentas.some((c) => c.nombre.toLowerCase() === nombre.toLowerCase() && c.id !== cuenta?.id)) { err.textContent = 'Ya tienes una cuenta con ese nombre'; return; }
      cerrarHoja();
      const cuentas = cuenta ? d.cuentas.map((c) => (c.id === cuenta.id ? { ...c, nombre, tipo, saldoInicialCent: cent } : c))
        : [...d.cuentas, { id: L.nuevoId(), nombre, tipo, saldoInicialCent: cent }];
      cambiarDatos({ ...d, cuentas }, cuenta ? 'Cuenta guardada' : `Cuenta «${nombre}» creada`);
    });
    $('#c-eliminar', h)?.addEventListener('click', () => {
      const d = estado.datos, err = $('#c-error', h);
      if (d.cuentas.length <= 1) { err.textContent = 'Necesitas al menos una cuenta'; return; }
      const usados = d.movimientos.filter((m) => m.cuentaId === cuenta.id).length;
      if (usados) { err.textContent = `Tiene ${usados} movimientos. Pásalos a otra cuenta o bórralos antes`; return; }
      cerrarHoja();
      cambiarDatos({ ...d, cuentas: d.cuentas.filter((c) => c.id !== cuenta.id) }, `Cuenta «${cuenta.nombre}» eliminada`);
    });
  });
}

// ---------- Voz y escaneo ----------
function dictar() {
  const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
  if (!SR) { aviso('Este navegador no permite dictar por voz. Prueba con Chrome.'); return; }
  const r = new SR();
  r.lang = 'es-ES'; r.interimResults = false; r.maxAlternatives = 1;
  r.onresult = (e) => { const t = e.results[0][0].transcript; abrirMovimiento(conCuenta(L.analizarVoz(t, L.hoyISO()), t)); };
  r.onerror = (e) => aviso(e.error === 'not-allowed' ? 'Permite el micrófono para dictar.' : 'No te he entendido. Prueba otra vez.');
  r.start();
  aviso('Te escucho… di el movimiento');
}

function cargarScript(src) {
  return new Promise((ok, mal) => {
    if (document.querySelector(`script[src="${src}"]`)) { ok(); return; }
    const s = document.createElement('script');
    s.src = src; s.onload = ok; s.onerror = mal;
    document.head.appendChild(s);
  });
}

async function leerImagen(archivo) {
  if (!archivo) return;
  const capa = document.createElement('div');
  capa.className = 'leyendo';
  capa.textContent = 'Leyendo el documento… La primera vez tarda un poco más.';
  document.body.appendChild(capa);
  try {
    await cargarScript('https://cdn.jsdelivr.net/npm/tesseract.js@5.1.1/dist/tesseract.min.js');
    const { data } = await window.Tesseract.recognize(archivo, 'spa');
    if (!data.text.trim()) { aviso('No he encontrado texto en la imagen'); return; }
    abrirMovimiento(conCuenta(L.analizarDocumento(data.text, L.hoyISO()), data.text));
  } catch {
    aviso('No se ha podido leer el documento. Revisa la conexión e inténtalo otra vez.');
  } finally {
    capa.remove();
  }
}

// ---------- Acceso (Firebase) ----------
async function cargarFirebase() {
  const base = `https://www.gstatic.com/firebasejs/${VERSION_FB}`;
  const [app, auth, fs] = await Promise.all([import(`${base}/firebase-app.js`), import(`${base}/firebase-auth.js`), import(`${base}/firebase-firestore.js`)]);
  const a = app.initializeApp(firebaseConfig);
  let db;
  try { db = fs.initializeFirestore(a, { localCache: fs.persistentLocalCache({ tabManager: fs.persistentMultipleTabManager() }) }); }
  catch { db = fs.getFirestore(a); }
  return { auth: auth.getAuth(a), authM: auth, db, fs };
}

async function alCambiarUsuario(u) {
  quitarEscucha?.(); quitarEscucha = null;
  estado.dueno = false; estado.sinAcceso = false; estado.permitidos = [];
  if (!u) { estado.usuario = null; render(); return; }
  estado.usuario = { uid: u.uid, email: (u.email || '').toLowerCase() };
  const { collection, doc, getDoc, getDocs, onSnapshot } = fb.fs;
  // El dueño es quien puede leer la lista completa de permitidos (lo decide la regla de seguridad, no esta web).
  try { await getDocs(collection(fb.db, 'permitidos')); estado.dueno = true; } catch { estado.dueno = false; }
  let permitido = estado.dueno;
  if (!permitido) {
    try { permitido = (await getDoc(doc(fb.db, 'permitidos', estado.usuario.email))).exists(); } catch { permitido = false; }
  }
  if (!permitido) { estado.sinAcceso = true; render(); return; }
  const quitarDatos = onSnapshot(doc(fb.db, 'usuarios', u.uid), (snap) => {
    if (snap.metadata.hasPendingWrites) return;
    let d = {};
    try { d = snap.exists() ? JSON.parse(snap.data().json || '{}') : {}; } catch { d = {}; }
    estado.datos = L.asegurarCuentas(d);
    if (!$('#modal').innerHTML) render();
  }, () => aviso('No se pueden leer los datos. Revisa la conexión.'));
  let quitarPermitidos = () => {};
  if (estado.dueno) {
    quitarPermitidos = onSnapshot(collection(fb.db, 'permitidos'), (s) => {
      estado.permitidos = s.docs.map((x) => x.id).sort();
      if (!$('#modal').innerHTML && estado.pestana === 'cuentas') render();
    });
  }
  quitarEscucha = () => { quitarDatos(); quitarPermitidos(); };
  render();
}

async function entrar() {
  const { GoogleAuthProvider, signInWithPopup } = fb.authM;
  try { await signInWithPopup(fb.auth, new GoogleAuthProvider()); }
  catch (e) {
    if (e?.code !== 'auth/popup-closed-by-user' && e?.code !== 'auth/cancelled-popup-request') aviso('No se ha podido entrar. Si el navegador bloquea ventanas emergentes, permítelas para esta web.');
  }
}

async function darPermiso() {
  const correo = ($('#nuevo-correo')?.value || '').trim().toLowerCase();
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(correo)) { aviso('Escribe un correo válido'); return; }
  const { doc, setDoc, serverTimestamp } = fb.fs;
  try { await setDoc(doc(fb.db, 'permitidos', correo), { desde: serverTimestamp() }); aviso(`${correo} ya puede entrar`); }
  catch { aviso('No se ha podido dar acceso'); }
}

async function quitarPermiso(correo) {
  if (!confirm(`¿Quitar el acceso a ${correo}? Sus datos no se borran, pero no podrá entrar.`)) return;
  const { doc, deleteDoc } = fb.fs;
  try { await deleteDoc(doc(fb.db, 'permitidos', correo)); aviso('Acceso quitado'); } catch { aviso('No se ha podido quitar el acceso'); }
}

// ---------- Datos de ejemplo (modo prueba con ?ejemplo) ----------
function ejemplo() {
  const hoy = L.hoyISO(), ini = L.primeroDeMes(hoy), sig = L.sumarMeses(ini, 1);
  const cuentas = [{ id: 'caja', nombre: 'Efectivo', tipo: 'CAJA', saldoInicialCent: 15000 },
    { id: 'banco', nombre: 'Santander', tipo: 'BANCO', saldoInicialCent: 240000 },
    { id: 'visa', nombre: 'Visa BBVA', tipo: 'TARJETA', saldoInicialCent: -35000 }];
  const b = (tipo, fecha, concepto, cuentaId, repeticion = 'NINGUNA', veces = 1) => ({ tipo, fecha, concepto, cuentaId, repeticion, veces });
  const movs = [
    ...L.generar(b('INGRESO', ini, 'Nómina', 'banco', 'MENSUAL', 12), 185000),
    ...L.generar(b('EGRESO', L.sumarDias(ini, 2), 'Alquiler', 'banco', 'MENSUAL', 12), 75000),
    ...L.generar(b('EGRESO', L.sumarDias(ini, 4), 'Televisor', 'visa', 'CUOTAS', 6), 60000),
    ...L.generar(b('EGRESO', L.sumarDias(hoy, -10), 'Luz', 'banco'), 6430),
    ...L.generar(b('EGRESO', L.sumarDias(hoy, -6), 'Supermercado', 'visa'), 8640),
    ...L.generar(b('EGRESO', L.sumarDias(hoy, -3), 'Gasolina', 'visa'), 5500),
    ...L.generar(b('EGRESO', L.sumarDias(hoy, -1), 'Café', 'caja'), 320),
    ...L.generar(b('EGRESO', L.sumarDias(sig, 7), 'Seguro del coche', 'banco'), 62000),
    ...L.generar(b('EGRESO', L.sumarDias(sig, 11), 'Reforma del baño', 'banco'), 450000),
    ...L.generarTraspaso('banco', 'caja', L.sumarDias(hoy, -2), 'Cajero', 10000),
  ];
  return { cuentas, movimientos: movs };
}

// ---------- Eventos ----------
document.addEventListener('click', (e) => {
  const t = e.target.closest('[data-accion]');
  if (!t) return;
  const a = t.dataset.accion;
  if (a === 'cerrar-fondo') { if (e.target === t) cerrarHoja(); return; }
  if (a === 'pestana') { estado.pestana = t.dataset.pestana; render(); window.scrollTo(0, 0); }
  else if (a === 'nuevo') abrirMovimiento({ tipo: 'EGRESO', fecha: L.hoyISO(), concepto: '', importe: '', repeticion: 'NINGUNA', veces: 12, cuentaId: cuentaPorDefecto()?.id });
  else if (a === 'editar') {
    const m = estado.datos.movimientos.find((x) => x.id === t.dataset.id);
    if (!m) return;
    if (L.esTraspaso(m)) abrirTraspaso(m.traspaso);
    else abrirMovimiento({ tipo: m.tipo, fecha: m.fecha, concepto: m.concepto, importe: L.formatearImporte(m.importeCent), repeticion: m.repeticion, cuentaId: m.cuentaId }, m);
  }
  else if (a === 'nuevo-traspaso') abrirTraspaso();
  else if (a === 'nueva-cuenta') abrirCuenta(null, t.dataset.tipo);
  else if (a === 'editar-cuenta') abrirCuenta(estado.datos.cuentas.find((c) => c.id === t.dataset.id));
  else if (a === 'voz') { cerrarHoja(); dictar(); }
  else if (a === 'escanear') $('#archivo-camara').click();
  else if (a === 'foto') $('#archivo-foto').click();
  else if (a === 'fecha-prev') { estado.prev = { fecha: t.dataset.fecha, destino: null, seleccion: new Set() }; render(); }
  else if (a === 'destino-prev') { estado.prev.destino = t.dataset.fecha; render(); }
  else if (a === 'sugerir') {
    const pv = estado.prev, destino = pv.destino || L.sumarDias(pv.fecha, 1);
    pv.seleccion = L.sugerirAplazar(estado.datos.cuentas, estado.datos.movimientos, estado.hoy, pv.fecha, destino);
    render();
  }
  else if (a === 'mover') {
    const pv = estado.prev, destino = pv.destino || L.sumarDias(pv.fecha, 1), n = pv.seleccion.size;
    const d = estado.datos;
    cambiarDatos({ ...d, movimientos: L.aplazar(d.movimientos, pv.seleccion, destino) },
      `${n} ${n === 1 ? 'gasto movido' : 'gastos movidos'} al ${fechaCorta(destino)}`);
    pv.seleccion = new Set(); render();
  }
  else if (a === 'entrar') entrar();
  else if (a === 'salir') fb?.authM.signOut(fb.auth);
  else if (a === 'reintentar') alCambiarUsuario(fb.auth.currentUser);
  else if (a === 'compartir-correo') {
    const texto = `Hola, ¿me das acceso a PRESUPUESTO? Mi correo es ${estado.usuario.email}`;
    if (navigator.share) navigator.share({ text: texto }).catch(() => {});
    else navigator.clipboard?.writeText(estado.usuario.email).then(() => aviso('Correo copiado'));
  }
  else if (a === 'dar-permiso') darPermiso();
  else if (a === 'quitar-permiso') quitarPermiso(t.dataset.correo);
});

document.addEventListener('change', (e) => {
  const t = e.target;
  if (t.dataset.cambio === 'fecha-prev') { estado.prev = { fecha: t.value, destino: null, seleccion: new Set() }; render(); }
  else if (t.dataset.cambio === 'destino-prev') { estado.prev.destino = t.value; render(); }
  else if (t.dataset.cambio === 'marcar') {
    const s = estado.prev.seleccion;
    if (t.checked) s.add(t.dataset.id); else s.delete(t.dataset.id);
    render();
  }
  else if (t.id === 'archivo-camara' || t.id === 'archivo-foto') { cerrarHoja(); leerImagen(t.files[0]); t.value = ''; }
});

document.addEventListener('keydown', (e) => { if (e.key === 'Escape' && $('#modal').innerHTML) cerrarHoja(); });

// ---------- Arranque ----------
async function iniciar() {
  if (MODO_PRUEBA) {
    let d = null;
    if (new URLSearchParams(location.search).has('ejemplo')) d = ejemplo();
    else { try { d = JSON.parse(localStorage.getItem(CLAVE_LOCAL) || 'null'); } catch { d = null; } }
    estado.datos = L.asegurarCuentas(d || {});
    estado.usuario = { uid: 'local', email: 'prueba' };
    render();
    return;
  }
  try {
    fb = await cargarFirebase();
    fb.authM.onAuthStateChanged(fb.auth, alCambiarUsuario);
  } catch {
    $('#app').innerHTML = '<div class="acceso"><p>No se ha podido conectar. Revisa la conexión y recarga la página.</p></div>';
  }
}
iniciar();

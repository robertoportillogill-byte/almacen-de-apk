// Lógica de PRESUPUESTO (misma que la app Android). Importes en céntimos, fechas 'AAAA-MM-DD'.

export const TIPOS_CUENTA = ['CAJA', 'BANCO', 'TARJETA'];
export const NOMBRE_TIPO = { CAJA: 'Caja', BANCO: 'Bancos', TARJETA: 'Tarjetas' };
export const NOMBRE_TIPO_UNO = { CAJA: 'Caja', BANCO: 'Banco', TARJETA: 'Tarjeta' };

export const nuevoId = () => (globalThis.crypto?.randomUUID ? crypto.randomUUID()
  : Date.now().toString(36) + Math.random().toString(36).slice(2));

// ---------- Fechas ----------
const dos = (n) => String(n).padStart(2, '0');
export const iso = (y, m, d) => `${y}-${dos(m)}-${dos(d)}`;
export const hoyISO = (d = new Date()) => iso(d.getFullYear(), d.getMonth() + 1, d.getDate());
export const partes = (s) => { const [y, m, d] = s.split('-').map(Number); return { y, m, d }; };
export const diasMes = (y, m) => new Date(Date.UTC(y, m, 0)).getUTCDate();
export function sumarMeses(s, n) {
  const { y, m, d } = partes(s);
  const t = y * 12 + (m - 1) + n;
  const ny = Math.floor(t / 12), nm = (t % 12 + 12) % 12 + 1;
  return iso(ny, nm, Math.min(d, diasMes(ny, nm)));
}
export function sumarDias(s, n) {
  const { y, m, d } = partes(s);
  const f = new Date(Date.UTC(y, m - 1, d + n));
  return iso(f.getUTCFullYear(), f.getUTCMonth() + 1, f.getUTCDate());
}
export const mesDe = (s) => s.slice(0, 7);
export const finDeMes = (s) => { const { y, m } = partes(s); return iso(y, m, diasMes(y, m)); };
export const primeroDeMes = (s) => s.slice(0, 8) + '01';
export function fechaValida(s) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(s || '')) return false;
  const { y, m, d } = partes(s);
  return m >= 1 && m <= 12 && d >= 1 && d <= diasMes(y, m);
}

// ---------- Importes ----------
const formato = new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR', minimumFractionDigits: 2, useGrouping: 'always' });
export const moneda = (cent) => formato.format(cent / 100);

export function parseImporte(raw) {
  let s = String(raw ?? '').replace(/€/g, '').replace(/eur/gi, '').trim().replace(/ /g, '');
  if (!s) return null;
  if (s.includes(',') && s.includes('.')) {
    const pos = Math.max(s.lastIndexOf(','), s.lastIndexOf('.'));
    s = s.slice(0, pos).replace(/[.,]/g, '') + '.' + s.slice(pos + 1);
  } else if (s.includes(',')) {
    s = (s.split(',').length === 2 && s.split(',')[1].length <= 2) ? s.replace(',', '.') : s.replace(/,/g, '');
  } else if (s.includes('.')) {
    const trozos = s.split('.');
    if (trozos.length > 2 || trozos[1].length === 3) s = s.replace(/\./g, '');
  }
  if (!/^\d+(\.\d+)?$/.test(s)) return null;
  const cent = Math.round(Number(s) * 100);
  return cent > 0 ? cent : null;
}

export function parseSaldo(raw) {
  const s = String(raw ?? '').trim();
  if (!s) return 0;
  const negativo = s.startsWith('-') || s.startsWith('−');
  const cuerpo = s.replace(/^[-−]+/, '').trim();
  if (!cuerpo) return null;
  let cent;
  if (/\d/.test(cuerpo) && cuerpo.replace(/[0,. €]/g, '') === '') cent = 0;
  else { cent = parseImporte(cuerpo); if (cent == null) return null; }
  return negativo ? -cent : cent;
}

export function formatearImporte(cent) {
  const entero = Math.floor(cent / 100), dec = cent % 100;
  return entero.toString().replace(/\B(?=(\d{3})+(?!\d))/g, '.') + ',' + dos(dec);
}
export const formatearSaldo = (cent) => (cent < 0 ? '-' + formatearImporte(-cent) : formatearImporte(cent));

// ---------- Movimientos ----------
export const firmado = (m) => (m.tipo === 'INGRESO' ? m.importeCent : -m.importeCent);
export const esTraspaso = (m) => !!m.traspaso;

/** Borrador -> filas a guardar (único, mensual o en cuotas). Las cuotas suman siempre el total exacto. */
export function generar(b, cent) {
  const fila = (fecha, c, rep, grupo, indice, total) => ({
    id: nuevoId(), fecha, concepto: b.concepto, importeCent: c, tipo: b.tipo,
    repeticion: rep, grupo, indice, total, cuentaId: b.cuentaId ?? null, traspaso: null,
  });
  if (b.repeticion === 'MENSUAL') {
    const g = nuevoId();
    return Array.from({ length: b.veces }, (_, i) => fila(sumarMeses(b.fecha, i), cent, 'MENSUAL', g, i + 1, b.veces));
  }
  if (b.repeticion === 'CUOTAS') {
    const g = nuevoId(), n = b.veces, base = Math.floor(cent / n), resto = cent % n;
    return Array.from({ length: n }, (_, i) => fila(sumarMeses(b.fecha, i), base + (i < resto ? 1 : 0), 'CUOTAS', g, i + 1, n));
  }
  return [fila(b.fecha, cent, 'NINGUNA', null, 1, 1)];
}

export function generarTraspaso(origenId, destinoId, fecha, concepto, cent, id = nuevoId()) {
  const base = { fecha, concepto, importeCent: cent, repeticion: 'NINGUNA', grupo: null, indice: 1, total: 1, traspaso: id };
  return [
    { ...base, id: nuevoId(), tipo: 'EGRESO', cuentaId: origenId },
    { ...base, id: nuevoId(), tipo: 'INGRESO', cuentaId: destinoId },
  ];
}

export function asegurarCuentas(d, id = nuevoId) {
  const cuentas = (d?.cuentas?.length ? d.cuentas : [{ id: id(), nombre: 'Efectivo', tipo: 'CAJA', saldoInicialCent: 0 }]);
  const ids = new Set(cuentas.map((c) => c.id));
  const porDefecto = cuentas[0].id;
  const movimientos = (d?.movimientos || []).map((m) => (m.cuentaId && ids.has(m.cuentaId) ? m : { ...m, cuentaId: porDefecto }));
  return { cuentas, movimientos };
}

export const saldoInicial = (cuentas) => cuentas.reduce((a, c) => a + c.saldoInicialCent, 0);

/** Orden cronológico estable y saldo corrido. */
export function conSaldo(movs, inicial = 0) {
  let acc = inicial;
  return [...movs].sort((a, b) => (a.fecha < b.fecha ? -1 : a.fecha > b.fecha ? 1 : 0))
    .map((m) => { acc += firmado(m); return { mov: m, saldo: acc }; });
}

export function resumen(cuentas, movs, hoy) {
  const ini = saldoInicial(cuentas), mes = mesDe(hoy);
  const delMes = movs.filter((m) => mesDe(m.fecha) === mes && !esTraspaso(m));
  return {
    saldoHoy: ini + movs.filter((m) => m.fecha <= hoy).reduce((a, m) => a + firmado(m), 0),
    saldoPrevisto: ini + movs.reduce((a, m) => a + firmado(m), 0),
    ingresosMes: delMes.filter((m) => m.tipo === 'INGRESO').reduce((a, m) => a + m.importeCent, 0),
    egresosMes: delMes.filter((m) => m.tipo === 'EGRESO').reduce((a, m) => a + m.importeCent, 0),
  };
}

export const saldosCuentas = (cuentas, movs, hasta) => cuentas.map((c) => ({
  cuenta: c,
  saldo: c.saldoInicialCent + movs.filter((m) => m.cuentaId === c.id && m.fecha <= hasta).reduce((a, m) => a + firmado(m), 0),
}));

export const totalesPorTipo = (saldos) => Object.fromEntries(
  TIPOS_CUENTA.map((t) => [t, saldos.filter((s) => s.cuenta.tipo === t).reduce((a, s) => a + s.saldo, 0)]));

/** Con cuánto se cuenta en una fecha y el peor momento hasta llegar a ella. */
export function prevision(cuentas, movs, hoy, fecha) {
  const ini = saldoInicial(cuentas);
  const saldo = ini + movs.filter((m) => m.fecha <= fecha).reduce((a, m) => a + firmado(m), 0);
  const corte = fecha < hoy ? fecha : hoy;
  let acc = ini + movs.filter((m) => m.fecha <= corte).reduce((a, m) => a + firmado(m), 0);
  let minimo = acc, fechaMinimo = corte;
  const porDia = new Map();
  for (const m of movs) if (m.fecha > corte && m.fecha <= fecha) porDia.set(m.fecha, (porDia.get(m.fecha) || 0) + firmado(m));
  for (const dia of [...porDia.keys()].sort()) {
    acc += porDia.get(dia);
    if (acc < minimo) { minimo = acc; fechaMinimo = dia; }
  }
  const gastosAplazables = movs.filter((m) => m.tipo === 'EGRESO' && !esTraspaso(m) && m.fecha > hoy && m.fecha <= fecha)
    .sort((a, b) => (a.fecha < b.fecha ? -1 : a.fecha > b.fecha ? 1 : 0));
  return { fecha, saldo, porCuenta: saldosCuentas(cuentas, movs, fecha), minimo, fechaMinimo, gastosAplazables };
}

export const aplazar = (movs, ids, nueva) => movs.map((m) => (ids.has(m.id) ? { ...m, fecha: nueva } : m));

/** Propone los menos gastos posibles a mover a `nueva` para no quedar en negativo hasta `fecha`. */
export function sugerirAplazar(cuentas, movs, hoy, fecha, nueva) {
  if (!(nueva > fecha)) return new Set();
  const sel = new Set();
  for (;;) {
    const p = prevision(cuentas, aplazar(movs, sel, nueva), hoy, fecha);
    if (p.minimo >= 0) return sel;
    const cand = p.gastosAplazables.filter((m) => !sel.has(m.id) && m.fecha <= p.fechaMinimo)
      .sort((a, b) => b.importeCent - a.importeCent)[0];
    if (!cand) return sel;
    sel.add(cand.id);
  }
}

/** Mes actual primero, luego los próximos (ascendente) y después los anteriores (descendente). */
export const ordenMeses = (meses, actual) => [
  ...meses.filter((m) => m === actual),
  ...meses.filter((m) => m > actual).sort(),
  ...meses.filter((m) => m < actual).sort().reverse(),
];

// ---------- Voz y escaneo ----------
const MESES = { enero: 1, febrero: 2, marzo: 3, abril: 4, mayo: 5, junio: 6, julio: 7, agosto: 8, septiembre: 9, setiembre: 9, octubre: 10, noviembre: 11, diciembre: 12 };
// En JavaScript \b no reconoce letras acentuadas: se usan límites de palabra Unicode.
const P = (alt, fl = 'giu') => new RegExp(`(?<![\\p{L}\\d])(?:${alt})(?![\\p{L}\\d])`, fl);

const reCuotas = /(?:en\s+)?(\d{1,3})\s*(?:cuotas?|plazos?)/i;
const reMensual = /(?:mensual(?:mente)?|cada\s+mes|todos\s+los\s+meses|al\s+mes)(?:\s+durante\s+(\d{1,3})\s*meses?)?/i;
const reFechaNumerica = /(?<!\d)(\d{1,2})[/\-.](\d{1,2})(?:[/\-.](\d{4}|\d{2}))?(?!\d)/;
const reFechaLarga = /(?<!\d)(\d{1,2})\s+de\s+([a-záéíóú]+)(?:\s+de\s+(\d{4}))?/i;
const reMoneda = /(\d{1,3}(?:\.\d{3})*(?:,\d{1,2})?|\d+(?:[.,]\d{1,2})?)\s*(?:€|euros?(?![\p{L}])|eur(?![\p{L}]))/iu;
const reNumero = /\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?|\d+(?:[.,]\d{1,2})?/g;
const reTipoIngreso = /ingres|cobr[eéo]|n[oó]mina|me\s+pag|me\s+han\s+pagado|transferencia\s+recibida|abono/i;
const reRuido = P('con\\s+tarjeta|tarjeta|en\\s+efectivo|efectivo|en\\s+met[aá]lico|met[aá]lico|por\\s+banco|banco|bizum|gastos?|ingres[oéa]r?|cobr[eéo]|pagu[eé]|pago|he\\s+pagado|me\\s+pagan|compra|por|hoy|ayer|anteayer|euros?|eur|el|la|los|las|de|en|para|un|una');

export function detectarTipoCuenta(t) {
  if (/tarjeta|visa|mastercard|cr[eé]dito|d[eé]bito/i.test(t)) return 'TARJETA';
  if (/efectivo|met[aá]lico|en\s+mano/i.test(t) || P('caja', 'iu').test(t)) return 'CAJA';
  if (P('banco', 'iu').test(t) || /transferencia|domiciliaci|bizum|recibo/i.test(t)) return 'BANCO';
  return null;
}

function fechaDeTexto(texto, hoy) {
  const { y: anioHoy } = partes(hoy);
  let m = reFechaNumerica.exec(texto);
  if (m) {
    const anio = !m[3] ? anioHoy : m[3].length === 2 ? 2000 + Number(m[3]) : Number(m[3]);
    const f = iso(anio, Number(m[2]), Number(m[1]));
    return fechaValida(f) ? { fecha: f, inicio: m.index, fin: m.index + m[0].length } : null;
  }
  m = reFechaLarga.exec(texto);
  if (m) {
    const mes = MESES[m[2].toLowerCase()];
    if (!mes) return null;
    const f = iso(m[3] ? Number(m[3]) : anioHoy, mes, Number(m[1]));
    return fechaValida(f) ? { fecha: f, inicio: m.index, fin: m.index + m[0].length } : null;
  }
  return null;
}

const quitar = (s, ini, fin) => s.slice(0, ini) + ' ' + s.slice(fin);

function limpiarConcepto(t) {
  let s = t.replace(reRuido, ' ').replace(/\s+/g, ' ').trim().replace(/^[\s,.;:-]+|[\s,.;:-]+$/g, '');
  if (!s) return '';
  return (s[0].toUpperCase() + s.slice(1)).slice(0, 60);
}

export function analizarVoz(texto, hoy = hoyISO()) {
  let resto = texto.replace(/\s+/g, ' ').trim();
  const tipo = reTipoIngreso.test(resto) ? 'INGRESO' : 'EGRESO';
  const tipoCuenta = detectarTipoCuenta(resto);
  let repeticion = 'NINGUNA', veces = 12, m;
  if ((m = reCuotas.exec(resto))) {
    repeticion = 'CUOTAS'; veces = Math.max(1, Number(m[1])); resto = quitar(resto, m.index, m.index + m[0].length);
  } else if ((m = reMensual.exec(resto))) {
    repeticion = 'MENSUAL'; veces = m[1] ? Math.max(1, Number(m[1])) : 12; resto = quitar(resto, m.index, m.index + m[0].length);
  }
  let fecha = hoy;
  if (P('anteayer', 'iu').test(resto)) fecha = sumarDias(hoy, -2);
  else if (P('ayer', 'iu').test(resto)) fecha = sumarDias(hoy, -1);
  const f = fechaDeTexto(resto, hoy);
  if (f) { fecha = f.fecha; resto = quitar(resto, f.inicio, f.fin); }

  let importe = '';
  if ((m = reMoneda.exec(resto)) && parseImporte(m[1]) != null) {
    importe = formatearImporte(parseImporte(m[1])); resto = quitar(resto, m.index, m.index + m[0].length);
  } else {
    reNumero.lastIndex = 0;
    let n;
    while ((n = reNumero.exec(resto))) {
      const c = parseImporte(n[0]);
      if (c != null) { importe = formatearImporte(c); resto = quitar(resto, n.index, n.index + n[0].length); break; }
    }
  }
  return {
    tipo, fecha, concepto: limpiarConcepto(resto), importe,
    repeticion: tipo === 'INGRESO' && repeticion === 'CUOTAS' ? 'NINGUNA' : repeticion, veces, tipoCuenta, cuentaId: null,
  };
}

const importesEn = (linea) => (linea.match(/\d{1,3}(?:\.\d{3})*,\d{2}(?!\d)|\d+\.\d{2}(?!\d)|\d+,\d{2}(?!\d)/g) || [])
  .map(parseImporte).filter((c) => c != null);

export function analizarDocumento(texto, hoy = hoyISO()) {
  const lineas = texto.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  const fecha = fechaDeTexto(texto, hoy)?.fecha ?? hoy;
  const reTotal = /total|importe|a\s+pagar/i;
  const deTotales = lineas.filter((l) => reTotal.test(l)).flatMap(importesEn);
  const todos = lineas.flatMap(importesEn);
  const importe = deTotales.length ? deTotales[deTotales.length - 1] : (todos.length ? Math.max(...todos) : null);
  const ruido = /factura|ticket|albar[aá]n|n\.?\s*i\.?\s*f|cif|nif|tel|www|@|fecha|total|iva|cambio|efectivo|tarjeta|visa|mastercard|gracias/i;
  const concepto = (lineas.find((l) => (l.match(/\p{L}/gu) || []).length >= 3 && !ruido.test(l)
    && !reFechaNumerica.test(l) && importesEn(l).length === 0) || '').slice(0, 60);
  return {
    tipo: /ingreso|transferencia\s+recibida|abono|n[oó]mina/i.test(texto) ? 'INGRESO' : 'EGRESO',
    fecha, concepto, importe: importe != null ? formatearImporte(importe) : '', repeticion: 'NINGUNA', veces: 12,
    tipoCuenta: detectarTipoCuenta(texto), cuentaId: null,
  };
}

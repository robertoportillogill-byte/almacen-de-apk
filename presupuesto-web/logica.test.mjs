// Las mismas comprobaciones que LogicaPresupuestoTest.kt de la app Android.  Ejecutar: node --test presupuesto-web/
import test from 'node:test';
import assert from 'node:assert/strict';
import * as L from '../docs/js/logica.js';

const hoy = '2026-11-25';
const caja = { id: 'caja', nombre: 'Efectivo', tipo: 'CAJA', saldoInicialCent: 10000 };
const banco = { id: 'banco', nombre: 'Santander', tipo: 'BANCO', saldoInicialCent: 100000 };
const visa = { id: 'visa', nombre: 'Visa', tipo: 'TARJETA', saldoInicialCent: -30000 };
const cuentas = [caja, banco, visa];
const mov = (id, fecha, concepto, importeCent, tipo, cuentaId = null) => ({ id, fecha, concepto, importeCent, tipo, repeticion: 'NINGUNA', grupo: null, indice: 1, total: 1, cuentaId, traspaso: null });

test('importes en formato español e inglés', () => {
  assert.equal(L.parseImporte('1.234,50'), 123450);
  assert.equal(L.parseImporte('1,234.50'), 123450);
  assert.equal(L.parseImporte('12,50 €'), 1250);
  assert.equal(L.parseImporte('12.5'), 1250);
  assert.equal(L.parseImporte('1.500'), 150000);
  assert.equal(L.parseImporte('1500'), 150000);
  assert.equal(L.parseImporte(''), null);
  assert.equal(L.parseImporte('abc'), null);
  assert.equal(L.parseImporte('0'), null);
  assert.equal(L.formatearImporte(123450), '1.234,50');
  assert.equal(L.formatearImporte(5), '0,05');
});

test('saldo inicial con cero y negativos', () => {
  assert.equal(L.parseSaldo(''), 0);
  assert.equal(L.parseSaldo('0,00'), 0);
  assert.equal(L.parseSaldo('-350,00'), -35000);
  assert.equal(L.parseSaldo('abc'), null);
  assert.equal(L.formatearSaldo(-35000), '-350,00');
});

test('voz: gasto en cuotas', () => {
  const b = L.analizarVoz('gasto 600 euros televisor en 6 cuotas', hoy);
  assert.deepEqual([b.tipo, b.importe, b.repeticion, b.veces, b.concepto], ['EGRESO', '600,00', 'CUOTAS', 6, 'Televisor']);
});

test('voz: ingreso mensual con meses', () => {
  const b = L.analizarVoz('ingreso 1.500 nómina mensual durante 3 meses', hoy);
  assert.deepEqual([b.tipo, b.importe, b.repeticion, b.veces, b.concepto], ['INGRESO', '1.500,00', 'MENSUAL', 3, 'Nómina']);
});

test('voz: fecha explícita, ayer y cuenta', () => {
  const b = L.analizarVoz('gasto 20 luz el 3 de marzo de 2026', hoy);
  assert.deepEqual([b.fecha, b.importe, b.concepto], ['2026-03-03', '20,00', 'Luz']);
  assert.equal(L.analizarVoz('gasto 5 euros café ayer', hoy).fecha, '2026-11-24');
  assert.equal(L.analizarVoz('gasto 40 euros gasolina con tarjeta', hoy).tipoCuenta, 'TARJETA');
  const e = L.analizarVoz('gasto 3 euros pan en efectivo', hoy);
  assert.deepEqual([e.tipoCuenta, e.concepto], ['CAJA', 'Pan']);
  assert.equal(L.analizarVoz('gasto 3 euros pan', hoy).tipoCuenta, null);
  assert.equal(L.analizarVoz('pagué 12 euros taxi', hoy).concepto, 'Taxi');
});

test('documento: total, fecha y comercio', () => {
  const t = 'SUPERMERCADO EJEMPLO\nFactura simplificada\n25/11/2026\nPan 1,20\nLeche 0,95\nTOTAL 2,15';
  const b = L.analizarDocumento(t, hoy);
  assert.deepEqual([b.tipo, b.fecha, b.importe, b.concepto], ['EGRESO', '2026-11-25', '2,15', 'SUPERMERCADO EJEMPLO']);
});

test('cuotas suman exactamente el total', () => {
  const f = L.generar({ tipo: 'EGRESO', fecha: hoy, concepto: 'Sofá', repeticion: 'CUOTAS', veces: 3, cuentaId: 'visa' }, 10000);
  assert.deepEqual(f.map((m) => m.importeCent), [3334, 3333, 3333]);
  assert.equal(f[2].fecha, '2027-01-25');
  assert.equal(new Set(f.map((m) => m.grupo)).size, 1);
  assert.ok(f.every((m) => m.cuentaId === 'visa'));
});

test('mensual y fin de mes', () => {
  const f = L.generar({ tipo: 'INGRESO', fecha: hoy, concepto: 'Alquiler', repeticion: 'MENSUAL', veces: 12 }, 80000);
  assert.equal(f.length, 12);
  assert.equal(f[1].fecha, '2026-12-25');
  assert.equal(L.sumarMeses('2026-01-31', 1), '2026-02-28');
});

test('saldo corrido y resumen', () => {
  const movs = [mov('b', '2026-11-10', 'Gasto', 5000, 'EGRESO'), mov('a', '2026-11-01', 'Nómina', 200000, 'INGRESO'), mov('c', '2026-12-01', 'Alquiler', 80000, 'EGRESO')];
  assert.deepEqual(L.conSaldo(movs).map((f) => f.saldo), [200000, 195000, 115000]);
  const r = L.resumen([], movs, hoy);
  assert.deepEqual([r.saldoHoy, r.saldoPrevisto, r.ingresosMes, r.egresosMes], [195000, 115000, 200000, 5000]);
});

test('saldos por cuenta y total general', () => {
  const movs = [mov('1', '2026-11-02', 'Nómina', 150000, 'INGRESO', 'banco'), mov('2', '2026-11-03', 'Café', 250, 'EGRESO', 'caja'),
    mov('3', '2026-11-04', 'Gasolina', 6000, 'EGRESO', 'visa'), mov('4', '2026-12-01', 'Alquiler', 70000, 'EGRESO', 'banco')];
  const s = Object.fromEntries(L.saldosCuentas(cuentas, movs, hoy).map((x) => [x.cuenta.id, x.saldo]));
  assert.deepEqual(s, { caja: 9750, banco: 250000, visa: -36000 });
  const r = L.resumen(cuentas, movs, hoy);
  assert.equal(r.saldoHoy, 9750 + 250000 - 36000);
});

test('migración: datos sin cuentas pasan a Efectivo', () => {
  const d = L.asegurarCuentas({ movimientos: [mov('1', '2026-11-01', 'Pan', 120, 'EGRESO')] }, () => 'nueva');
  assert.equal(d.cuentas[0].nombre, 'Efectivo');
  assert.equal(d.movimientos[0].cuentaId, 'nueva');
});

test('previsión: punto más bajo', () => {
  const c = [{ id: 'b', nombre: 'Banco', tipo: 'BANCO', saldoInicialCent: 80000 }];
  const movs = [mov('alq', '2026-12-01', 'Alquiler', 100000, 'EGRESO', 'b'), mov('nom', '2026-12-05', 'Nómina', 150000, 'INGRESO', 'b')];
  const p = L.prevision(c, movs, hoy, '2026-12-31');
  assert.deepEqual([p.saldo, p.minimo, p.fechaMinimo], [130000, -20000, '2026-12-01']);
  assert.deepEqual(p.gastosAplazables.map((m) => m.id), ['alq']);
});

test('sugerir mueve los menos gastos posibles', () => {
  const c = [{ id: 'b', nombre: 'Banco', tipo: 'BANCO', saldoInicialCent: 10000 }];
  const movs = [mov('g30', '2026-12-02', 'Luz', 3000, 'EGRESO', 'b'), mov('g90', '2026-12-05', 'Seguro', 9000, 'EGRESO', 'b'), mov('g20', '2026-12-10', 'Teléfono', 2000, 'EGRESO', 'b')];
  const sel = L.sugerirAplazar(c, movs, hoy, '2026-12-15', '2027-01-01');
  assert.deepEqual([...sel], ['g90']);
  assert.ok(L.prevision(c, L.aplazar(movs, sel, '2027-01-01'), hoy, '2026-12-15').minimo >= 0);
  assert.equal(L.sugerirAplazar(c, movs, hoy, '2026-12-15', '2026-12-15').size, 0);
});

test('traspasos: total intacto, fuera del mes y de aplazables', () => {
  const par = L.generarTraspaso('banco', 'caja', hoy, 'Cajero', 20000);
  const s = Object.fromEntries(L.saldosCuentas(cuentas, par, hoy).map((x) => [x.cuenta.id, x.saldo]));
  assert.deepEqual([s.caja, s.banco], [30000, 80000]);
  assert.equal(L.resumen(cuentas, par, hoy).saldoHoy, L.saldoInicial(cuentas));
  assert.equal(L.resumen(cuentas, par, hoy).ingresosMes, 0);
  const fut = L.generarTraspaso('banco', 'caja', '2026-12-02', 'Cajero', 5000);
  assert.equal(L.prevision(cuentas, fut, hoy, '2026-12-31').gastosAplazables.length, 0);
});

test('orden de meses', () => {
  assert.deepEqual(L.ordenMeses(['2026-09', '2027-02', '2026-11', '2026-10', '2026-12'], '2026-11'),
    ['2026-11', '2026-12', '2027-02', '2026-10', '2026-09']);
});

test('moneda en formato español', () => {
  assert.equal(L.moneda(123456).replace(/\s/g, ' '), '1.234,56 €');
  assert.equal(L.moneda(-35000).replace(/\s/g, ' '), '-350,00 €');
});

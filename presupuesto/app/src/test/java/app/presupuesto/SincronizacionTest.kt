package app.presupuesto

import app.presupuesto.logica.Presupuesto
import app.presupuesto.logica.ResultadoSync
import app.presupuesto.logica.Sincronizacion
import app.presupuesto.model.Cuenta
import app.presupuesto.model.Datos
import app.presupuesto.model.Movimiento
import app.presupuesto.model.Tipo
import app.presupuesto.model.TipoCuenta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SincronizacionTest {

    private val hoy = LocalDate.of(2026, 11, 28)
    private val banco = Cuenta("banco", "Santander", TipoCuenta.BANCO, 100000)
    private val caja = Cuenta("caja", "Efectivo", TipoCuenta.CAJA, 0)
    private fun mov(id: String, concepto: String, cent: Long, cuenta: String = "banco", tipo: Tipo = Tipo.EGRESO) =
        Movimiento(id, "2026-11-10", concepto, cent, tipo, cuentaId = cuenta)

    private val manual = mov("m-manual", "Apuntado a mano", 300)
    private val luz = mov("m-luz", "Luz", 6000)
    private val local = Datos(listOf(banco, caja), listOf(manual, luz))

    private fun json(m: Movimiento) =
        """{"id":"${m.id}","fecha":"${m.fecha}","concepto":"${m.concepto}","importeCent":${m.importeCent},"tipo":"${m.tipo}","cuentaId":"${m.cuentaId}"}"""

    private fun ok(texto: String) = Sincronizacion.combinar(local, texto) as ResultadoSync.Valido
    private fun motivo(texto: String) = (Sincronizacion.combinar(local, texto) as? ResultadoSync.Invalido)?.motivo ?: "VÁLIDO"

    @Test
    fun añade_actualiza_y_no_toca_lo_que_solo_esta_en_el_movil() {
        val luzNueva = luz.copy(concepto = "Luz noviembre", importeCent = 6500)
        val nuevo = mov("m-nuevo", "Seguro", 20000)
        val r = ok("""{"movimientos":[${json(luzNueva)},${json(nuevo)}]}""")
        assertEquals(1, r.nuevos)
        assertEquals(1, r.actualizados)
        assertEquals(0, r.borrados)
        assertEquals(listOf(manual, luzNueva, nuevo), r.datos.movimientos)  // el manual sigue, en su sitio
        assertEquals(local.cuentas, r.datos.cuentas)
    }

    @Test
    fun lo_identico_no_cuenta_como_actualizado() {
        val r = ok("""{"cuentas":[{"id":"banco","nombre":"Santander","tipo":"BANCO","saldoInicialCent":100000}],"movimientos":[${json(luz)}]}""")
        assertEquals(0, r.nuevos)
        assertEquals(0, r.actualizados)
        assertEquals(local, r.datos)
    }

    @Test
    fun borrado_true_elimina_ese_id_con_solo_el_id() {
        val r = ok("""{"movimientos":[{"id":"m-luz","borrado":true},{"id":"no-existe","borrado":true}]}""")
        assertEquals(1, r.borrados)
        assertEquals(listOf(manual), r.datos.movimientos)
    }

    @Test
    fun borrado_false_se_trata_como_normal() {
        val r = ok("""{"movimientos":[${json(mov("m-x", "X", 100)).dropLast(1)},"borrado":false}]}""")
        assertEquals(1, r.nuevos)
    }

    @Test
    fun cuenta_nueva_de_drive_con_su_movimiento() {
        val r = ok("""{"cuentas":[{"id":"visa","nombre":"Visa","tipo":"TARJETA","saldoInicialCent":-5000}],
            "movimientos":[${json(mov("m-v", "Gasolina", 4000, "visa"))}]}""")
        assertEquals(2, r.nuevos)
        assertTrue(r.datos.cuentas.any { it.id == "visa" })
    }

    @Test
    fun borrar_una_cuenta_vacia_si_y_con_movimientos_no() {
        assertEquals(1, ok("""{"cuentas":[{"id":"caja","borrado":true}]}""").borrados)
        assertTrue(motivo("""{"cuentas":[{"id":"banco","borrado":true}]}""").contains("aún tiene movimientos"))
    }

    @Test
    fun traspasos_se_actualizan_y_no_pueden_quedar_a_medias() {
        val par = Presupuesto.generarTraspaso("banco", "caja", hoy, "Cajero", 1000)
        val conTraspaso = Datos(local.cuentas, local.movimientos + par)
        val medio = """{"movimientos":[{"id":"${par[0].id}","borrado":true}]}"""
        assertTrue((Sincronizacion.combinar(conTraspaso, medio) as ResultadoSync.Invalido).motivo.contains("incompleto"))
        val ambos = """{"movimientos":[{"id":"${par[0].id}","borrado":true},{"id":"${par[1].id}","borrado":true}]}"""
        assertEquals(2, (Sincronizacion.combinar(conTraspaso, ambos) as ResultadoSync.Valido).borrados)
    }

    @Test
    fun si_algo_falla_no_se_aplica_nada() {
        assertEquals("el archivo está vacío", motivo("  "))
        motivo("hola").let { assertTrue(it, it.startsWith("no es un JSON válido") || it.startsWith("no tiene el formato")) }
        assertTrue(motivo("{ roto").startsWith("no es un JSON válido"))
        assertTrue(motivo("[1,2]").startsWith("no tiene el formato"))
        assertTrue(motivo("""{"otra":1}""").contains("ni «movimientos»"))
        assertTrue(motivo("""{"movimientos":{}}""").contains("debe ser una lista"))
        assertTrue(motivo("""{"movimientos":[{"concepto":"sin id"}]}""").contains("no tiene id"))
        assertTrue(motivo("""{"movimientos":[${json(luz)},${json(luz)}]}""").contains("repite el id"))
        assertTrue(motivo("""{"movimientos":[${json(mov("m-y", "Y", 100, "zzz"))}]}""").contains("que no existe"))
        assertTrue(motivo("""{"movimientos":[${json(mov("m-z", "Z", 100)).replace("2026-11-10", "2026-02-30")}]}""").contains("fecha no válida"))
        assertTrue(motivo("""{"movimientos":[{"id":"m-t","fecha":"2026-11-10","concepto":"T","importeCent":100,"tipo":"GASTO","cuentaId":"banco"}]}""").contains("formato correcto"))
        assertTrue(motivo("""{"cuentas":[{"id":"banco","borrado":true},{"id":"caja","borrado":true}],"movimientos":[{"id":"m-manual","borrado":true},{"id":"m-luz","borrado":true}]}""").contains("ninguna cuenta"))
    }
}

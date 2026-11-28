package app.presupuesto

import app.presupuesto.logica.Almacen
import app.presupuesto.logica.Importacion
import app.presupuesto.logica.Presupuesto
import app.presupuesto.logica.ResultadoImportacion
import app.presupuesto.model.Borrador
import app.presupuesto.model.Cuenta
import app.presupuesto.model.Datos
import app.presupuesto.model.Repeticion
import app.presupuesto.model.Tipo
import app.presupuesto.model.TipoCuenta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class ImportacionTest {

    private val hoy = LocalDate.of(2026, 11, 28)

    private fun ejemplo(): Datos {
        val cuentas = listOf(
            Cuenta("caja", "Efectivo", TipoCuenta.CAJA, 15000),
            Cuenta("banco", "Santander", TipoCuenta.BANCO, 240000),
            Cuenta("visa", "Visa", TipoCuenta.TARJETA, -35000)
        )
        val movs = Presupuesto.generar(
            Borrador(tipo = Tipo.EGRESO, fecha = hoy, concepto = "Tele", repeticion = Repeticion.CUOTAS, veces = 3, cuentaId = "visa"), 60000
        ) + Presupuesto.generarTraspaso("banco", "caja", hoy, "Cajero", 10000)
        return Datos(cuentas, movs)
    }

    private fun motivo(texto: String): String =
        (Importacion.validar(texto) as? ResultadoImportacion.Invalido)?.motivo ?: "VÁLIDO"

    private val cuentaOk = """{"id":"b","nombre":"Banco","tipo":"BANCO","saldoInicialCent":0}"""
    private fun conMov(mov: String, cuentas: String = cuentaOk) = """{"cuentas":[$cuentas],"movimientos":[$mov]}"""

    @Test
    fun una_copia_exportada_se_importa_igual() {
        val d = ejemplo()
        val r = Importacion.validar(Almacen.aTexto(d))
        assertTrue(r is ResultadoImportacion.Valido)
        assertEquals(d, (r as ResultadoImportacion.Valido).datos)
    }

    @Test
    fun exportar_produce_el_mismo_texto_que_presupuesto_json() {
        val f = File.createTempFile("presupuesto", ".json")
        val d = ejemplo()
        Almacen(f).guardar(d)
        assertEquals(f.readText(), Almacen.aTexto(d))
        f.delete()
    }

    @Test
    fun acepta_el_formato_minimo_con_campos_opcionales_ausentes_y_campos_extra() {
        val texto = conMov("""{"id":"m1","fecha":"2026-11-01","concepto":"Nómina","importeCent":185000,"tipo":"INGRESO","cuentaId":"b","otro":1}""")
        val r = Importacion.validar("﻿" + texto)
        assertTrue(r is ResultadoImportacion.Valido)
        val m = (r as ResultadoImportacion.Valido).datos.movimientos.single()
        assertEquals(Repeticion.NINGUNA, m.repeticion)
        assertEquals(1, m.total)
    }

    @Test
    fun rechaza_archivos_que_no_son_de_presupuesto() {
        assertEquals("el archivo está vacío", motivo("   "))
        assertTrue(motivo("esto no es json").startsWith("no tiene el formato"))
        assertTrue(motivo("[1,2,3]").startsWith("no tiene el formato"))
        assertEquals("no tiene ninguna cuenta", motivo("""{"cuentas":[],"movimientos":[]}"""))
    }

    @Test
    fun rechaza_valores_imposibles() {
        val base = """"id":"m1","concepto":"Luz","cuentaId":"b""""
        assertTrue(motivo(conMov("""{$base,"fecha":"2026-11-01","importeCent":100,"tipo":"GASTO"}""")).startsWith("no tiene el formato"))
        assertTrue(motivo(conMov("""{$base,"fecha":"2026-13-01","importeCent":100,"tipo":"EGRESO"}""")).contains("fecha no válida"))
        assertTrue(motivo(conMov("""{$base,"fecha":"01/11/2026","importeCent":100,"tipo":"EGRESO"}""")).contains("fecha no válida"))
        assertTrue(motivo(conMov("""{$base,"fecha":"2026-11-01","importeCent":0,"tipo":"EGRESO"}""")).contains("no es positivo"))
        assertTrue(motivo(conMov("""{$base,"fecha":"2026-11-01","importeCent":-50,"tipo":"EGRESO"}""")).contains("no es positivo"))
        assertTrue(motivo(conMov("""{$base,"fecha":"2026-11-01","importeCent":12.5,"tipo":"EGRESO"}""")).startsWith("no tiene el formato"))
        assertTrue(motivo(conMov("""{$base,"fecha":"2026-11-01","importeCent":100,"tipo":"EGRESO","indice":4,"total":3}""")).contains("imposible"))
    }

    @Test
    fun rechaza_referencias_rotas_y_duplicados() {
        val mov = """{"id":"m1","fecha":"2026-11-01","concepto":"Luz","importeCent":100,"tipo":"EGRESO""""
        assertTrue(motivo(conMov("$mov}")).contains("no indica la cuenta"))
        assertTrue(motivo(conMov("""$mov,"cuentaId":"zzz"}""")).contains("que no existe"))
        assertTrue(motivo(conMov("""$mov,"cuentaId":"b"},$mov,"cuentaId":"b"}""")).contains("repite el id"))
        assertTrue(motivo("""{"cuentas":[$cuentaOk,$cuentaOk],"movimientos":[]}""").contains("mismo id"))
    }

    @Test
    fun rechaza_traspasos_incompletos() {
        val mitad = """{"id":"t1","fecha":"2026-11-01","concepto":"Cajero","importeCent":100,"tipo":"EGRESO","cuentaId":"b","traspaso":"X"}"""
        assertTrue(motivo(conMov(mitad)).contains("traspaso «X» está incompleto"))
    }

    @Test
    fun singular_y_plural() {
        assertEquals("1 cuenta", Importacion.contar(1, "cuenta", "cuentas"))
        assertEquals("3 movimientos", Importacion.contar(3, "movimiento", "movimientos"))
    }
}

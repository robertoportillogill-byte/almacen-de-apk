package app.presupuesto

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import app.presupuesto.logica.Activacion
import app.presupuesto.logica.Almacen
import app.presupuesto.logica.Presupuesto
import app.presupuesto.model.Borrador
import app.presupuesto.model.Cuenta
import app.presupuesto.model.Datos
import app.presupuesto.model.Movimiento
import app.presupuesto.model.Repeticion
import app.presupuesto.model.Tipo
import app.presupuesto.model.TipoCuenta
import app.presupuesto.ui.DatosPropietario
import app.presupuesto.ui.PantallaActivacion
import app.presupuesto.ui.PantallaPrincipal
import app.presupuesto.ui.PresupuestoTema
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.geometry.Rect
import java.io.File
import java.time.LocalDate

/**
 * Genera las capturas de pantalla del vídeo tutorial con la interfaz real de la app y datos de ejemplo.
 * No se ejecuta en las pruebas normales: solo con  ./gradlew testDebugUnitTest -Pcapturas --tests '*TutorialCapturas*'
 * Deja las imágenes y la posición de los botones resaltados (marcas.jsonl) en tutorial/capturas/.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class TutorialCapturas {

    @get:Rule
    val compose = createComposeRule()

    private val dir = File(System.getProperty("capturas.dir") ?: "build/capturas")
    private val hoy = LocalDate.now()
    private val codigoMovilAmigo = "7K3M-Q9XA"

    @Before
    fun soloSiSePide() {
        assumeTrue(System.getProperty("capturas") == "true")
        dir.mkdirs()
    }

    // ---------- Datos de ejemplo ----------

    private fun ejemplo(): Datos {
        val cuentas = listOf(
            Cuenta("caja", "Efectivo", TipoCuenta.CAJA, 15000),
            Cuenta("banco", "Santander", TipoCuenta.BANCO, 240000),
            Cuenta("visa", "Visa BBVA", TipoCuenta.TARJETA, -35000)
        )
        val ini = hoy.withDayOfMonth(1)
        val sig = ini.plusMonths(1)
        fun b(tipo: Tipo, f: LocalDate, c: String, cuenta: String, rep: Repeticion = Repeticion.NINGUNA, veces: Int = 1) =
            Borrador(tipo = tipo, fecha = f, concepto = c, repeticion = rep, veces = veces, cuentaId = cuenta)
        fun uno(id: String, f: LocalDate, c: String, cent: Long, cuenta: String) =
            Movimiento(id, f.toString(), c, cent, Tipo.EGRESO, cuentaId = cuenta)

        val movs = Presupuesto.generar(b(Tipo.INGRESO, ini, "Nómina", "banco", Repeticion.MENSUAL, 12), 185000) +
            Presupuesto.generar(b(Tipo.EGRESO, ini.plusDays(2), "Alquiler", "banco", Repeticion.MENSUAL, 12), 75000) +
            Presupuesto.generar(b(Tipo.EGRESO, ini.plusDays(4), "Televisor", "visa", Repeticion.CUOTAS, 6), 60000) +
            listOf(
                uno("luz", hoy.minusDays(10), "Luz", 6430, "banco"),
                uno("super", hoy.minusDays(6), "Supermercado", 8640, "visa"),
                uno("gasolina", hoy.minusDays(3), "Gasolina", 5500, "visa"),
                uno("cafe", hoy.minusDays(1), "Café", 320, "caja"),
                uno("seguro", sig.plusDays(7), "Seguro del coche", 62000, "banco"),
                uno("reforma", sig.plusDays(11), "Reforma del baño", 450000, "banco")
            ) +
            Presupuesto.generarTraspaso("banco", "caja", hoy.minusDays(2), "Cajero", 10000)
        return Datos(cuentas, movs.sortedBy { it.fecha })
    }

    private fun abrirApp(): PresupuestoViewModel {
        val app = RuntimeEnvironment.getApplication()
        Almacen(File(app.filesDir, "presupuesto.json")).guardar(ejemplo())
        val vm = PresupuestoViewModel(app)
        val clave = "00".repeat(32)
        compose.setContent {
            PresupuestoTema {
                PantallaPrincipal(vm, DatosPropietario("4HQ8-ZP2M") { Activacion.codigoActivacion(clave, it) })
            }
        }
        compose.waitUntil(10_000) { vm.datos.value.movimientos.isNotEmpty() }
        compose.waitForIdle()
        return vm
    }

    // ---------- Capturas y marcas ----------

    private fun captura(nombre: String, vararg marcas: SemanticsNodeInteraction) {
        compose.waitForIdle()
        capturaConRecuadros(nombre, marcas.map { it.fetchSemanticsNode().boundsInWindow })
    }

    private fun capturaConRecuadros(nombre: String, recuadros: List<Rect>) {
        compose.waitForIdle()
        captureScreenRoboImage(File(dir, "$nombre.png").absolutePath)
        val lineas = recuadros.joinToString("\n") { r ->
            """{"img":"$nombre","x":${r.left},"y":${r.top},"w":${r.width},"h":${r.height}}"""
        }
        // Sustituye las marcas anteriores de esta captura (por si se repite una sola escena).
        val f = File(dir, "marcas.jsonl")
        val previas = if (f.exists()) f.readLines().filterNot { it.contains("\"img\":\"$nombre\"") } else emptyList()
        val nuevas = if (lineas.isEmpty()) """{"img":"$nombre"}""" else lineas
        f.writeText((previas + nuevas).joinToString("\n") + "\n")
    }

    private fun texto(t: String, i: Int = 0, parcial: Boolean = false) =
        compose.onAllNodesWithText(t, substring = parcial)[i]

    /** Desplaza la lista hasta el elemento y un poco más, para que no quede tapado por la barra de abajo. */
    private fun irA(m: SemanticsMatcher, extra: Float = 650f) {
        val lista = compose.onNode(hasScrollToIndexAction())
        lista.performScrollToNode(m)
        compose.waitForIdle()
        lista.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, extra) }
        compose.waitForIdle()
    }

    /** Pulsa por la acción de clic, sin simular el dedo (así no lo tapan la barra ni los botones flotantes). */
    private fun SemanticsNodeInteraction.pulsar() = performSemanticsAction(SemanticsActions.OnClick)

    private val botonMover = SemanticsMatcher("botón Mover N gastos") { n ->
        n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.matches(Regex("Mover \\d+ gastos? al.*")) } == true
    }

    private fun campo(etiqueta: String) = compose.onNode(hasSetTextAction() and hasText(etiqueta, substring = true))

    // ---------- Escenas ----------

    @Test
    fun e01_activacion() {
        compose.setContent { PresupuestoTema { PantallaActivacion(codigoMovilAmigo) { false } } }
        captura("01_activacion", texto(codigoMovilAmigo))
        campo("Código de activación").performTextInput("6FGCA-STDT5")
        captura("02_activar", texto("Activar"))
    }

    @Test
    fun e02_movimientos() {
        abrirApp()
        captura("03_movimientos", texto("Total general hoy"))
    }

    @Test
    fun e03_nuevo_en_cuotas() {
        val vm = abrirApp()
        compose.runOnIdle { vm.nuevo() }
        compose.waitForIdle()
        captura("04_nuevo", texto("Escanear"), texto("Voz"), texto("Foto"))
        campo("Concepto").performTextInput("Lavadora")
        campo("Importe").performTextInput("480")
        texto("En cuotas").performScrollTo().performClick()
        campo("Número de cuotas").performScrollTo().performTextReplacement("4")
        val resumen = texto("cuotas de", parcial = true)
        resumen.performScrollTo()
        captura("05_cuotas", texto("En cuotas"), resumen)
    }

    @Test
    fun e04_elegir_cuenta() {
        val vm = abrirApp()
        compose.runOnIdle { vm.nuevo() }
        compose.waitForIdle()
        val desplegable = compose.onNode(hasText("Efectivo") and androidx.compose.ui.test.hasClickAction())
        desplegable.performScrollTo()
        // Se mide antes de abrirlo: con la lista abierta, la opción «Efectivo» del menú también coincidiría.
        val recuadro = desplegable.fetchSemanticsNode().boundsInWindow
        desplegable.performClick()
        capturaConRecuadros("06_cuenta", listOf(recuadro))
    }

    @Test
    fun e05_cuentas() {
        abrirApp()
        texto("Cuentas").performClick()
        captura("07_cuentas", texto("Total general hoy"))
        texto("+ Añadir", 1).performClick()
        campo("Entidad").performTextInput("BBVA")
        campo("Saldo inicial").performTextInput("500")
        captura("08_nueva_cuenta", texto("Guardar"))
    }

    @Test
    fun e06_traspaso() {
        val vm = abrirApp()
        compose.runOnIdle { vm.nuevoTraspaso() }
        compose.waitForIdle()
        texto("Santander · Banco", 0).performClick()
        texto("Efectivo · Caja", 1).performClick()
        campo("Importe").performTextInput("100")
        campo("Concepto").performTextInput("Cajero")
        captura("09_traspaso", texto("Guardar traspaso"))
    }

    @Test
    fun e07_prevision() {
        abrirApp()
        texto("Previsión").performClick()
        texto("Fin del mes que viene").performClick()
        captura("10_prevision", texto("tendrás", parcial = true))
        irA(hasText("Te faltan", substring = true))
        captura("11_faltan", texto("Te faltan", parcial = true))
        irA(hasText("Sugerir qué mover"))
        texto("Sugerir qué mover").pulsar()
        compose.waitForIdle()
        irA(botonMover)
        captura("12_mover", compose.onNode(botonMover), texto("Con estos cambios", parcial = true))
    }

    @Test
    fun e08_amigo() {
        abrirApp()
        texto("Cuentas").performClick()
        irA(hasText("Enviar la app por WhatsApp"))
        captura("13_amigo", texto("Enviar la app por WhatsApp"))
        campo("Código del otro móvil").performTextInput(codigoMovilAmigo)
        texto("Generar código de activación").pulsar()
        compose.waitForIdle()
        irA(hasText("Código de tu móvil", substring = true), extra = 300f)
        captura("14_codigo", texto("Código de activación"))
    }

    @Test
    fun e09_voz() {
        val vm = abrirApp()
        compose.runOnIdle { vm.desdeVoz("gasto 40 euros gasolina con tarjeta") }
        captura("15_voz", campo("Concepto"), campo("Importe"))
    }

    @Test
    fun e10_escaneo() {
        val vm = abrirApp()
        val fecha = hoy.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
        val ticket = "MERCADONA S.A.\nFactura simplificada\n$fecha 18:42\nPan barra 1,20\nLeche entera 6x 5,70\n" +
            "Fruta 4,35\nAceite oliva 12,20\nTOTAL 23,45\nPago con tarjeta VISA"
        compose.runOnIdle { vm.desdeDocumento(ticket) }
        captura("16_escaneo", campo("Concepto"), campo("Importe"))
    }

    @Test
    fun e11_mensual() {
        val vm = abrirApp()
        compose.runOnIdle { vm.nuevo() }
        compose.waitForIdle()
        texto("Ingreso").performClick()
        campo("Concepto").performTextInput("Pensión")
        campo("Importe").performTextInput("900")
        texto("Mensual").performScrollTo().performClick()
        val resumen = texto("Se guardarán", parcial = true)
        resumen.performScrollTo()
        captura("17_mensual", texto("Mensual"), resumen)
    }

    @Test
    fun e12_editar_serie() {
        val vm = abrirApp()
        val mes = java.time.YearMonth.from(hoy)
        val alquiler = vm.datos.value.movimientos.first { it.concepto == "Alquiler" && java.time.YearMonth.from(it.fechaLocal) == mes }
        compose.runOnIdle { vm.editar(alquiler) }
        compose.waitForIdle()
        val serie = texto("Eliminar toda la serie", parcial = true)
        serie.performScrollTo()
        captura("18_editar", texto("Eliminar este movimiento"), serie)
    }

    @Test
    fun e13_proximos_meses() {
        abrirApp()
        compose.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(hasText("Próximos meses", substring = true, ignoreCase = true))
        captura("19_proximos", texto("PRÓXIMOS MESES", parcial = true))
    }

    @Test
    fun e14_saldo_por_cuenta() {
        abrirApp()
        texto("Previsión").performClick()
        texto("Fin del mes que viene").performClick()
        irA(hasText("Por cuenta"))
        captura("20_por_cuenta", texto("Por cuenta"))
    }

    @Test
    fun e15_copia_de_seguridad() {
        val vm = abrirApp()
        val app = RuntimeEnvironment.getApplication()
        val archivo = File(app.filesDir, "presupuesto.json")
        texto("Cuentas").performClick()
        irA(hasText("Copia de seguridad"))
        captura("21_copia", texto("Exportar"), texto("Importar"))

        // Archivo malo: aviso y nada cambia.
        val antes = vm.datos.value
        compose.runOnIdle { vm.prepararImportacion("""{"cuentas":[],"movimientos":[]}""") }
        compose.waitForIdle()
        org.junit.Assert.assertEquals(antes, vm.datos.value)
        org.junit.Assert.assertNull(vm.importacion.value)

        // Archivo bueno: pregunta y, al aceptar, se reemplaza y se guarda en presupuesto.json.
        val nuevos = Datos(
            listOf(Cuenta("b", "Banco importado", TipoCuenta.BANCO, 50000)),
            listOf(Movimiento("m1", hoy.toString(), "Nómina importada", 120000, Tipo.INGRESO, cuentaId = "b"))
        )
        compose.runOnIdle { vm.prepararImportacion(Almacen.aTexto(nuevos)) }
        captura("22_importar", texto("Reemplazar"))
        texto("Reemplazar").performClick()
        compose.waitForIdle()
        org.junit.Assert.assertEquals(nuevos, vm.datos.value)
        compose.waitUntil(5_000) { archivo.readText() == Almacen.aTexto(nuevos) }
        texto("Movimientos").performClick()
        captura("23_importado", texto("Nómina importada"))
    }

    @Test
    fun e16_sincronizar_con_drive() {
        val vm = abrirApp()
        val app = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("sincronizacion", android.content.Context.MODE_PRIVATE)
        texto("Cuentas").performClick()
        irA(hasText("Sincronizar con Drive"))
        campo("Enlace de sincronización").performTextInput("https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUv/view?usp=sharing")
        compose.waitForIdle()
        org.junit.Assert.assertEquals(
            "https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQrStUv/view?usp=sharing", prefs.getString("enlace", null)
        )

        // Respuesta HTML (archivo no compartido) y JSON malo: nada cambia.
        val antes = vm.datos.value
        compose.runOnIdle { vm.aplicarSincronizacion("<!DOCTYPE html><html>Iniciar sesión</html>") }
        compose.runOnIdle { vm.aplicarSincronizacion("""{"movimientos":[{"id":"x","fecha":"2026-02-30","concepto":"x","importeCent":1,"tipo":"EGRESO","cuentaId":"banco"}]}""") }
        compose.waitForIdle()
        org.junit.Assert.assertEquals(antes, vm.datos.value)
        org.junit.Assert.assertNull(vm.ultimaSync.value)

        // Archivo válido: añade uno, actualiza otro, borra otro y no toca lo que solo está en el móvil.
        val cafe = antes.movimientos.first { it.concepto == "Café" }
        val luz = antes.movimientos.first { it.concepto == "Luz" }
        val drive = """{"movimientos":[
            {"id":"nuevo-1","fecha":"${hoy}","concepto":"Desde Drive","importeCent":2500,"tipo":"EGRESO","cuentaId":"banco"},
            {"id":"${luz.id}","fecha":"${luz.fecha}","concepto":"Luz (corregida)","importeCent":7000,"tipo":"EGRESO","cuentaId":"banco"},
            {"id":"${cafe.id}","borrado":true}
        ]}"""
        compose.runOnIdle { vm.aplicarSincronizacion(drive) }
        compose.waitForIdle()
        val d = vm.datos.value
        org.junit.Assert.assertEquals("Sincronizado: 1 nuevo, 1 actualizado, 1 borrado", vm.mensaje.value)
        org.junit.Assert.assertEquals(antes.movimientos.size, d.movimientos.size)          // +1 -1
        org.junit.Assert.assertTrue(d.movimientos.any { it.concepto == "Desde Drive" })
        org.junit.Assert.assertEquals(7000L, d.movimientos.first { it.id == luz.id }.importeCent)
        org.junit.Assert.assertTrue(d.movimientos.none { it.id == cafe.id })
        org.junit.Assert.assertTrue(d.movimientos.any { it.concepto == "Gasolina" })      // solo en el móvil: sigue
        org.junit.Assert.assertNull(vm.importacion.value)                                  // sin diálogo
        org.junit.Assert.assertTrue(prefs.getLong("ultima", 0L) > 0)

        // Repetir la misma sincronización no cambia nada.
        compose.runOnIdle { vm.aplicarSincronizacion(drive) }
        compose.waitForIdle()
        org.junit.Assert.assertEquals("Sincronizado: 0 nuevos, 0 actualizados", vm.mensaje.value)
        irA(hasText("Sincronizar con Drive"))
        captura("24_sincronizar", campo("Enlace de sincronización"), texto("Última sincronización", parcial = true))
    }
}

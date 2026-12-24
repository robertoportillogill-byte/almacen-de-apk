package app.presupuesto

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.presupuesto.logica.Almacen
import app.presupuesto.logica.AnalizadorTexto
import app.presupuesto.logica.EnlaceDrive
import app.presupuesto.logica.Importacion
import app.presupuesto.logica.ResultadoImportacion
import app.presupuesto.logica.ResultadoSync
import app.presupuesto.logica.Sincronizacion
import app.presupuesto.logica.Presupuesto
import app.presupuesto.logica.formatearImporte
import app.presupuesto.logica.parseImporte
import app.presupuesto.logica.parseSaldo
import app.presupuesto.model.Borrador
import app.presupuesto.model.Cuenta
import app.presupuesto.model.Datos
import app.presupuesto.model.Movimiento
import app.presupuesto.model.Repeticion
import app.presupuesto.model.Tipo
import app.presupuesto.model.TipoCuenta
import app.presupuesto.ocr.LectorDocumento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Formulario de movimiento abierto. [editandoId] es null cuando se crea uno nuevo. */
data class Edicion(
    val borrador: Borrador,
    val editandoId: String?,
    val serie: Int,          // nº de filas de la serie del movimiento editado (1 si no es serie)
    val sesion: Int          // cambia cada vez que se rellena desde voz o escaneo, para reiniciar los campos
)

/** Formulario de cuenta abierto. [cuenta] es null cuando se crea una nueva. */
data class EdicionCuenta(
    val cuenta: Cuenta?,
    val tipoInicial: TipoCuenta,
    val sesion: Int
)

/** Formulario de traspaso abierto. [traspasoId] es null cuando se crea uno nuevo. */
data class EdicionTraspaso(
    val traspasoId: String?,
    val origenId: String,
    val destinoId: String,
    val importe: String,
    val fecha: LocalDate,
    val concepto: String,
    val sesion: Int
)

class PresupuestoViewModel(app: Application) : AndroidViewModel(app) {

    private val almacen = Almacen(File(app.filesDir, "presupuesto.json"))

    private val _datos = MutableStateFlow(Datos())
    val datos: StateFlow<Datos> = _datos.asStateFlow()

    private val _cargado = MutableStateFlow(false)
    val cargado: StateFlow<Boolean> = _cargado.asStateFlow()

    private val _edicion = MutableStateFlow<Edicion?>(null)
    val edicion: StateFlow<Edicion?> = _edicion.asStateFlow()

    private val _edicionCuenta = MutableStateFlow<EdicionCuenta?>(null)
    val edicionCuenta: StateFlow<EdicionCuenta?> = _edicionCuenta.asStateFlow()

    private val _edicionTraspaso = MutableStateFlow<EdicionTraspaso?>(null)
    val edicionTraspaso: StateFlow<EdicionTraspaso?> = _edicionTraspaso.asStateFlow()

    /** Datos leídos de un archivo, pendientes de que el usuario confirme que quiere reemplazar los actuales. */
    private val _importacion = MutableStateFlow<Datos?>(null)
    val importacion: StateFlow<Datos?> = _importacion.asStateFlow()

    // Sincronización con Drive: enlace y fecha de la última sincronización se guardan en el móvil.
    private val prefsSync = app.getSharedPreferences("sincronizacion", android.content.Context.MODE_PRIVATE)

    private val _enlaceSync = MutableStateFlow(prefsSync.getString(CLAVE_ENLACE, "").orEmpty())
    val enlaceSync: StateFlow<String> = _enlaceSync.asStateFlow()

    private val _sincronizando = MutableStateFlow(false)
    val sincronizando: StateFlow<Boolean> = _sincronizando.asStateFlow()

    private val _ultimaSync = MutableStateFlow(prefsSync.getLong(CLAVE_ULTIMA, 0L).takeIf { it > 0 })
    val ultimaSync: StateFlow<Long?> = _ultimaSync.asStateFlow()

    private val _mensaje = MutableStateFlow<String?>(null)
    val mensaje: StateFlow<String?> = _mensaje.asStateFlow()

    private val _leyendo = MutableStateFlow(false)
    val leyendo: StateFlow<Boolean> = _leyendo.asStateFlow()

    private var sesion = 0
    private var ultimaCuenta: String? = null

    init {
        viewModelScope.launch {
            val cargados = withContext(Dispatchers.IO) { almacen.cargar() }
            val listos = Presupuesto.asegurarCuentas(cargados)
            _datos.value = listos
            _cargado.value = true
            if (listos != cargados) persistir()
            if (_enlaceSync.value.isNotBlank()) sincronizar(automatica = true)
        }
    }

    // ---------- Movimientos ----------

    fun nuevo() {
        abrirConBorrador(Borrador(cuentaId = cuentaPorDefecto()?.id))
    }

    fun editar(m: Movimiento) {
        if (m.esTraspaso) {
            editarTraspaso(m)
            return
        }
        val serie = if (m.grupo == null) 1 else _datos.value.movimientos.count { it.grupo == m.grupo }
        _edicion.value = Edicion(
            borrador = Borrador(
                tipo = m.tipo,
                fecha = m.fechaLocal,
                concepto = m.concepto,
                importe = formatearImporte(m.importeCent),
                repeticion = m.repeticion,
                cuentaId = m.cuentaId
            ),
            editandoId = m.id,
            serie = serie,
            sesion = ++sesion
        )
    }

    fun cerrar() {
        _edicion.value = null
    }

    /** Guarda el formulario. Devuelve false si hay un dato no válido (el mensaje lo explica). */
    fun guardar(b: Borrador): Boolean {
        val cent = parseImporte(b.importe)
        if (cent == null) {
            _mensaje.value = "Escribe un importe válido, por ejemplo 12,50"
            return false
        }
        val d = _datos.value
        val cuentaId = b.cuentaId?.takeIf { id -> d.cuentas.any { it.id == id } } ?: cuentaPorDefecto()?.id
        val concepto = b.concepto.trim().ifEmpty { "Sin concepto" }
        val editandoId = _edicion.value?.editandoId
        ultimaCuenta = cuentaId

        if (editandoId == null) {
            val nuevos = Presupuesto.generar(b.copy(concepto = concepto, cuentaId = cuentaId), cent)
            _datos.value = d.copy(movimientos = d.movimientos + nuevos)
            _mensaje.value = when (b.repeticion) {
                Repeticion.NINGUNA -> "Movimiento guardado"
                Repeticion.MENSUAL -> "Guardados ${nuevos.size} meses"
                Repeticion.CUOTAS -> "Guardadas ${nuevos.size} cuotas"
            }
        } else {
            // Editar una fila: se conservan su id, su serie y su posición dentro de ella.
            _datos.value = d.copy(movimientos = d.movimientos.map { m ->
                if (m.id == editandoId) m.copy(
                    fecha = b.fecha.toString(),
                    concepto = concepto,
                    importeCent = cent,
                    tipo = b.tipo,
                    cuentaId = cuentaId
                ) else m
            })
            _mensaje.value = "Cambios guardados"
        }
        persistir()
        _edicion.value = null
        return true
    }

    /** Borra una fila, o toda su serie si [serie] es true. */
    fun eliminar(serie: Boolean) {
        val id = _edicion.value?.editandoId ?: return
        val d = _datos.value
        val mov = d.movimientos.firstOrNull { it.id == id } ?: return
        val porSerie = serie && mov.grupo != null
        _datos.value = d.copy(movimientos = d.movimientos.filterNot {
            if (porSerie) it.grupo == mov.grupo else it.id == id
        })
        _mensaje.value = if (porSerie) "Serie eliminada" else "Movimiento eliminado"
        persistir()
        _edicion.value = null
    }

    /** Pasa los gastos indicados a otra fecha (desde la pantalla de previsión). */
    fun moverGastos(ids: Set<String>, nuevaFecha: LocalDate) {
        if (ids.isEmpty()) return
        val d = _datos.value
        _datos.value = d.copy(movimientos = Presupuesto.aplazar(d.movimientos, ids, nuevaFecha))
        val fecha = nuevaFecha.format(DateTimeFormatter.ofPattern("dd/MM/uuuu"))
        _mensaje.value = if (ids.size == 1) "1 gasto movido al $fecha" else "${ids.size} gastos movidos al $fecha"
        persistir()
    }

    // ---------- Voz y escaneo ----------

    fun desdeVoz(texto: String) {
        if (texto.isBlank()) return
        abrirConBorrador(conCuenta(AnalizadorTexto.analizarVoz(texto), texto))
    }

    fun desdeDocumento(texto: String?) {
        if (texto.isNullOrBlank()) {
            _mensaje.value = "No he encontrado texto en la imagen"
            return
        }
        abrirConBorrador(conCuenta(AnalizadorTexto.analizarDocumento(texto), texto))
    }

    fun leerImagen(uri: Uri) {
        _leyendo.value = true
        LectorDocumento.leer(getApplication(), uri) { resultado ->
            _leyendo.value = false
            resultado
                .onSuccess { desdeDocumento(it) }
                .onFailure {
                    _mensaje.value = "No se ha podido leer el documento. La primera vez el móvil necesita " +
                        "internet para descargar el lector de texto; inténtalo de nuevo en un momento."
                }
        }
    }

    /**
     * Elige la cuenta: primero por nombre dicho o impreso («Santander»), luego por tipo
     * («con tarjeta», «en efectivo»), y si no, la última usada.
     */
    private fun conCuenta(b: Borrador, texto: String): Borrador {
        val cuentas = _datos.value.cuentas
        val porNombre = cuentas
            .filter { it.nombre.length >= 3 && texto.contains(it.nombre, ignoreCase = true) }
            .maxByOrNull { it.nombre.length }
        val elegida = porNombre
            ?: b.tipoCuenta?.let { t -> cuentas.firstOrNull { it.tipo == t } }
            ?: cuentaPorDefecto()
        val concepto = porNombre?.let {
            b.concepto.replace(it.nombre, "", ignoreCase = true).replace(Regex("\\s+"), " ").trim()
                .replaceFirstChar { c -> c.uppercase() }
        } ?: b.concepto
        return b.copy(cuentaId = elegida?.id, concepto = concepto)
    }

    // ---------- Traspasos ----------

    fun nuevoTraspaso() {
        val cuentas = _datos.value.cuentas
        if (cuentas.size < 2) {
            _mensaje.value = "Necesitas al menos dos cuentas para hacer un traspaso"
            return
        }
        _edicionTraspaso.value = EdicionTraspaso(null, cuentas[0].id, cuentas[1].id, "", LocalDate.now(), "", ++sesion)
    }

    private fun editarTraspaso(m: Movimiento) {
        val par = _datos.value.movimientos.filter { it.traspaso == m.traspaso }
        val sale = par.firstOrNull { it.tipo == Tipo.EGRESO } ?: return
        val entra = par.firstOrNull { it.tipo == Tipo.INGRESO } ?: return
        _edicionTraspaso.value = EdicionTraspaso(
            traspasoId = m.traspaso,
            origenId = sale.cuentaId.orEmpty(),
            destinoId = entra.cuentaId.orEmpty(),
            importe = formatearImporte(m.importeCent),
            fecha = m.fechaLocal,
            concepto = m.concepto,
            sesion = ++sesion
        )
    }

    fun cerrarTraspaso() {
        _edicionTraspaso.value = null
    }

    /** Devuelve un texto de error, o null si se ha guardado. */
    fun guardarTraspaso(origen: String, destino: String, importe: String, fecha: LocalDate, concepto: String): String? {
        val cent = parseImporte(importe) ?: return "Revisa el importe, por ejemplo 100,00"
        val d = _datos.value
        if (d.cuentas.none { it.id == origen } || d.cuentas.none { it.id == destino }) return "Elige las dos cuentas"
        if (origen == destino) return "Elige dos cuentas distintas"
        val editando = _edicionTraspaso.value?.traspasoId
        val nuevos = Presupuesto.generarTraspaso(origen, destino, fecha, concepto.trim().ifEmpty { "Traspaso" }, cent)
        _datos.value = d.copy(movimientos = d.movimientos.filterNot { editando != null && it.traspaso == editando } + nuevos)
        _mensaje.value = "Traspaso guardado"
        persistir()
        _edicionTraspaso.value = null
        return null
    }

    fun eliminarTraspaso() {
        val id = _edicionTraspaso.value?.traspasoId ?: return
        val d = _datos.value
        _datos.value = d.copy(movimientos = d.movimientos.filterNot { it.traspaso == id })
        _mensaje.value = "Traspaso eliminado"
        persistir()
        _edicionTraspaso.value = null
    }

    // ---------- Cuentas ----------

    fun nuevaCuenta(tipo: TipoCuenta) {
        _edicionCuenta.value = EdicionCuenta(null, tipo, ++sesion)
    }

    fun editarCuenta(c: Cuenta) {
        _edicionCuenta.value = EdicionCuenta(c, c.tipo, ++sesion)
    }

    fun cerrarCuenta() {
        _edicionCuenta.value = null
    }

    /** Devuelve un texto de error, o null si se ha guardado. */
    fun guardarCuenta(nombre: String, tipo: TipoCuenta, saldoInicial: String): String? {
        val limpio = nombre.trim()
        if (limpio.isEmpty()) return "Pon un nombre, por ejemplo «Santander» o «Visa»"
        val cent = parseSaldo(saldoInicial) ?: return "Revisa el saldo inicial, por ejemplo 250,00 o -120,00"
        val d = _datos.value
        val editando = _edicionCuenta.value?.cuenta
        if (d.cuentas.any { it.nombre.equals(limpio, ignoreCase = true) && it.id != editando?.id }) {
            return "Ya tienes una cuenta con ese nombre"
        }
        _datos.value = if (editando == null) {
            d.copy(cuentas = d.cuentas + Cuenta(UUID.randomUUID().toString(), limpio, tipo, cent))
        } else {
            d.copy(cuentas = d.cuentas.map {
                if (it.id == editando.id) it.copy(nombre = limpio, tipo = tipo, saldoInicialCent = cent) else it
            })
        }
        _mensaje.value = if (editando == null) "Cuenta «$limpio» creada" else "Cuenta guardada"
        persistir()
        _edicionCuenta.value = null
        return null
    }

    /** Devuelve un texto de error, o null si se ha eliminado. */
    fun eliminarCuenta(): String? {
        val c = _edicionCuenta.value?.cuenta ?: return null
        val d = _datos.value
        if (d.cuentas.size <= 1) return "Necesitas al menos una cuenta"
        val usados = d.movimientos.count { it.cuentaId == c.id }
        if (usados > 0) return "Tiene $usados movimientos. Pásalos a otra cuenta o bórralos antes"
        _datos.value = d.copy(cuentas = d.cuentas.filterNot { it.id == c.id })
        if (ultimaCuenta == c.id) ultimaCuenta = null
        _mensaje.value = "Cuenta «${c.nombre}» eliminada"
        persistir()
        _edicionCuenta.value = null
        return null
    }

    // ---------- Copia de seguridad ----------

    /** Guarda una copia de presupuesto.json en el archivo que el usuario ha elegido. */
    fun exportar(uri: Uri) {
        val texto = Almacen.aTexto(_datos.value)
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val salida = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
                        ?: resolver.openOutputStream(uri, "w")
                    checkNotNull(salida).use { it.write(texto.toByteArray(Charsets.UTF_8)) }
                }.isSuccess
            }
            _mensaje.value = if (ok) "Copia de seguridad guardada" else "No se ha podido guardar la copia"
        }
    }

    /** Lee el archivo elegido y, si es válido, pide confirmación. Si no, avisa y no toca nada. */
    fun leerImportacion(uri: Uri) {
        viewModelScope.launch {
            val texto = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { leerConLimite(it) }
                }.getOrNull()
            }
            if (texto == null) {
                _mensaje.value = "No se ha podido leer el archivo. No se ha cambiado nada."
                return@launch
            }
            prepararImportacion(texto)
        }
    }

    /** Valida el texto de una copia (separado de la lectura para poder probarlo). */
    fun prepararImportacion(texto: String) {
        when (val r = Importacion.validar(texto)) {
            is ResultadoImportacion.Invalido -> _mensaje.value = "No se ha importado nada: ${r.motivo}."
            is ResultadoImportacion.Valido -> _importacion.value = r.datos
        }
    }

    fun confirmarImportacion() {
        val nuevos = _importacion.value ?: return
        _importacion.value = null
        reemplazarDatos(nuevos)
        _mensaje.value = "Datos importados: " + resumenDatos(nuevos)
    }

    private fun reemplazarDatos(nuevos: Datos) {
        _edicion.value = null
        _edicionCuenta.value = null
        _edicionTraspaso.value = null
        ultimaCuenta = null
        _datos.value = nuevos
        persistir()
    }

    private fun resumenDatos(d: Datos): String {
        val movs = d.movimientos.count { !it.esTraspaso } + d.movimientos.count { it.esTraspaso } / 2
        return Importacion.contar(d.cuentas.size, "cuenta", "cuentas") + " y " +
            Importacion.contar(movs, "movimiento", "movimientos")
    }

    // ---------- Sincronizar con Drive ----------

    /** Guarda el enlace pegado. Vacío = sin sincronización automática. Solo se guarda si es un enlace de Drive. */
    fun cambiarEnlaceSync(texto: String) {
        _enlaceSync.value = texto
        val t = texto.trim()
        when {
            t.isEmpty() -> prefsSync.edit().remove(CLAVE_ENLACE).apply()
            EnlaceDrive.id(t) != null -> prefsSync.edit().putString(CLAVE_ENLACE, t).apply()
        }
    }

    /**
     * Descarga el JSON del enlace de Drive y lo combina con los datos del móvil por id (ver [Sincronizacion]).
     * Al abrir la app ([automatica]) un fallo de conexión no se avisa: simplemente no cambia nada.
     */
    fun sincronizar(automatica: Boolean = false) {
        if (_sincronizando.value) return
        val id = EnlaceDrive.id(_enlaceSync.value)
        if (id == null) {
            if (!automatica) _mensaje.value = "El enlace de Drive no es válido"
            return
        }
        _sincronizando.value = true
        viewModelScope.launch {
            val resultado = withContext(Dispatchers.IO) { runCatching { descargar(EnlaceDrive.descargaDirecta(id)) } }
            _sincronizando.value = false
            resultado
                .onSuccess { aplicarSincronizacion(it) }
                .onFailure { e ->
                    when {
                        e is ErrorDrive -> _mensaje.value = "No se ha podido sincronizar: Drive no encuentra el archivo o no " +
                            "está compartido como «Cualquier persona con el enlace». No se ha cambiado nada."
                        !automatica -> _mensaje.value = "No se ha podido sincronizar: sin conexión o Drive no responde. " +
                            "No se ha cambiado nada."
                    }
                }
        }
    }

    /** Combina el JSON descargado con los datos del móvil y lo guarda (separado de la descarga para poder probarlo). */
    fun aplicarSincronizacion(texto: String) {
        if (texto.trimStart().startsWith("<")) {
            _mensaje.value = "No se ha podido sincronizar: Drive no ha entregado el archivo. Compártelo como " +
                "«Cualquier persona con el enlace». No se ha cambiado nada."
            return
        }
        when (val r = Sincronizacion.combinar(_datos.value, texto)) {
            is ResultadoSync.Invalido ->
                _mensaje.value = "No se ha podido sincronizar: ${r.motivo}. No se ha cambiado nada."
            is ResultadoSync.Valido -> {
                if (r.datos != _datos.value) reemplazarDatos(r.datos)
                val ahora = System.currentTimeMillis()
                prefsSync.edit().putLong(CLAVE_ULTIMA, ahora).apply()
                _ultimaSync.value = ahora
                _mensaje.value = "Sincronizado: " + Importacion.contar(r.nuevos, "nuevo", "nuevos") + ", " +
                    Importacion.contar(r.actualizados, "actualizado", "actualizados") +
                    (if (r.borrados > 0) ", " + Importacion.contar(r.borrados, "borrado", "borrados") else "")
            }
        }
    }

    private class ErrorDrive(codigo: Int) : java.io.IOException("Drive respondió $codigo")

    private fun descargar(url: String): String {
        val conexion = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        try {
            conexion.connectTimeout = 15_000
            conexion.readTimeout = 20_000
            conexion.instanceFollowRedirects = true
            val codigo = conexion.responseCode
            if (codigo == 403 || codigo == 404) throw ErrorDrive(codigo)
            if (codigo !in 200..299) throw java.io.IOException("Drive respondió $codigo")
            return conexion.inputStream.use { leerConLimite(it) }
        } finally {
            conexion.disconnect()
        }
    }

    fun cancelarImportacion() {
        _importacion.value = null
    }

    private fun leerConLimite(entrada: java.io.InputStream, maximo: Int = 20 * 1024 * 1024): String {
        val salida = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val n = entrada.read(buffer)
            if (n < 0) break
            total += n
            require(total <= maximo) { "archivo demasiado grande" }
            salida.write(buffer, 0, n)
        }
        return salida.toString(Charsets.UTF_8.name())
    }

    // ---------- Avisos ----------

    fun avisoMostrado() {
        _mensaje.value = null
    }

    fun avisar(texto: String) {
        _mensaje.value = texto
    }

    private fun cuentaPorDefecto(): Cuenta? {
        val cuentas = _datos.value.cuentas
        return cuentas.firstOrNull { it.id == ultimaCuenta } ?: cuentas.firstOrNull()
    }

    private fun abrirConBorrador(b: Borrador) {
        _edicion.value = Edicion(b, null, 1, ++sesion)
    }

    private val cerrojo = Any()

    /** Cada escritura guarda el estado más reciente, así el último guardado nunca lo pisa uno anterior. */
    private fun persistir() {
        viewModelScope.launch(Dispatchers.IO) {
            synchronized(cerrojo) { almacen.guardar(_datos.value) }
        }
    }

    private companion object {
        const val CLAVE_ENLACE = "enlace"
        const val CLAVE_ULTIMA = "ultima"
    }
}

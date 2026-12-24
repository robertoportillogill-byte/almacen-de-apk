package app.presupuesto

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import app.presupuesto.logica.Activacion
import java.io.File

/**
 * Guarda en el móvil si esta copia está activada, y para qué móvil.
 * Si se restaura una copia de seguridad en otro teléfono, el código del móvil no coincide y se vuelve a pedir.
 */
class Activador(private val contexto: Context) {

    private val prefs = contexto.getSharedPreferences("activacion", Context.MODE_PRIVATE)

    @SuppressLint("HardwareIds")
    val codigoMovil: String = Activacion.codigoMovil(
        Settings.Secure.getString(contexto.contentResolver, Settings.Secure.ANDROID_ID) ?: "sin-id"
    )

    private val enLista: Boolean get() = Activacion.esPropietario(codigoMovil, BuildConfig.PROPIETARIOS)

    /** El propietario puede generar códigos para otros móviles. */
    val esPropietario: Boolean get() = enLista || prefs.getString(PROPIETARIO, null) == codigoMovil

    fun estaActivada(): Boolean {
        if (prefs.getString(ACTIVADO, null) == codigoMovil) return true
        if (enLista) {
            prefs.edit().putString(ACTIVADO, codigoMovil).apply()
            return true
        }
        // Móvil que ya usaba una versión anterior (tiene datos y nunca se activó): es el del propietario.
        if (!prefs.contains(ACTIVADO) && File(contexto.filesDir, "presupuesto.json").exists()) {
            prefs.edit().putString(ACTIVADO, codigoMovil).putString(PROPIETARIO, codigoMovil).apply()
            return true
        }
        return false
    }

    fun activar(codigo: String): Boolean {
        if (!Activacion.esValido(BuildConfig.CLAVE_ACTIVACION, codigoMovil, codigo)) return false
        prefs.edit().putString(ACTIVADO, codigoMovil).apply()
        return true
    }

    /** Código de activación para otro móvil, o null si el código del móvil no es válido. */
    fun codigoPara(otroMovil: String): String? =
        if (Activacion.esCodigoMovilValido(otroMovil)) Activacion.codigoActivacion(BuildConfig.CLAVE_ACTIVACION, otroMovil)
        else null

    private companion object {
        const val ACTIVADO = "activado_para"
        const val PROPIETARIO = "propietario_para"
    }
}

package app.presupuesto.logica

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Códigos para que cada copia de la app funcione en un solo móvil.
 *
 * - Código del móvil: 8 caracteres sacados del identificador del teléfono (ANDROID_ID), p. ej. «G110-7Q66».
 * - Código de activación: 10 caracteres = HMAC-SHA256(clave, código del móvil), p. ej. «6FGCA-STDT5».
 *
 * Se usa el alfabeto Crockford (sin I, L, O ni U) para que no se confundan letras y números al escribirlos.
 * Ojo: la clave va dentro del APK. Esto frena a quien copia la app sin conocimientos técnicos, pero quien
 * sepa descompilar un APK podría sacarla.
 */
object Activacion {

    private const val ALFABETO = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    fun codigoMovil(androidId: String): String =
        agrupar(base32(sha256("presupuesto-movil:$androidId"), 8), 4)

    fun codigoActivacion(claveHex: String, codigoMovil: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(hexABytes(claveHex), "HmacSHA256"))
        return agrupar(base32(mac.doFinal(normalizar(codigoMovil).toByteArray()), 10), 5)
    }

    fun esValido(claveHex: String, codigoMovil: String, introducido: String): Boolean {
        val n = normalizar(introducido)
        if (n.length != 10) return false
        val esperado = normalizar(codigoActivacion(claveHex, codigoMovil))
        return MessageDigest.isEqual(esperado.toByteArray(), n.toByteArray())
    }

    /** Mayúsculas, sin guiones ni espacios, y O→0, I/L→1 para perdonar errores al teclear. */
    fun normalizar(s: String): String =
        s.uppercase().replace('O', '0').replace('I', '1').replace('L', '1').filter { it in ALFABETO }

    /** ¿Está este móvil en la lista de móviles del propietario (separados por comas o saltos de línea)? */
    fun esPropietario(codigoMovil: String, lista: String): Boolean {
        val propio = normalizar(codigoMovil)
        return propio.isNotEmpty() && lista.split(',', ';', '\n', ' ').map { normalizar(it) }.any { it == propio }
    }

    fun esCodigoMovilValido(s: String): Boolean = normalizar(s).length == 8

    private fun sha256(s: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())

    private fun base32(bytes: ByteArray, n: Int): String {
        val sb = StringBuilder()
        var buffer = 0
        var bits = 0
        var i = 0
        while (sb.length < n) {
            if (bits < 5) {
                buffer = (buffer shl 8) or (bytes[i++].toInt() and 0xFF)
                bits += 8
            }
            bits -= 5
            sb.append(ALFABETO[(buffer shr bits) and 31])
            buffer = buffer and ((1 shl bits) - 1)
        }
        return sb.toString()
    }

    private fun agrupar(s: String, n: Int): String = s.chunked(n).joinToString("-")

    private fun hexABytes(hex: String): ByteArray =
        hex.trim().chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}

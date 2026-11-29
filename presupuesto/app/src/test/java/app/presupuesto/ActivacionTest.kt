package app.presupuesto

import app.presupuesto.logica.Activacion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivacionTest {

    // Valores de referencia calculados aparte con Python (hashlib/hmac), para comprobar el algoritmo.
    private val clave = "000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f"

    @Test
    fun codigo_del_movil_coincide_con_la_referencia() {
        assertEquals("G110-7Q66", Activacion.codigoMovil("prueba123"))
    }

    @Test
    fun codigo_de_activacion_coincide_con_la_referencia() {
        assertEquals("6FGCA-STDT5", Activacion.codigoActivacion(clave, "ABCD-EFGH"))
        // Da igual cómo se escriba el código del móvil.
        assertEquals("6FGCA-STDT5", Activacion.codigoActivacion(clave, "abcdefgh"))
    }

    @Test
    fun acepta_el_codigo_escrito_de_cualquier_forma() {
        assertTrue(Activacion.esValido(clave, "ABCD-EFGH", "6FGCA-STDT5"))
        assertTrue(Activacion.esValido(clave, "ABCD-EFGH", "6fgca stdt5"))
        assertTrue(Activacion.esValido(clave, "ABCD-EFGH", "6FGCASTDT5"))
    }

    @Test
    fun rechaza_codigos_de_otro_movil_o_erroneos() {
        assertFalse(Activacion.esValido(clave, "ABCD-EFGJ", "6FGCA-STDT5"))  // otro móvil
        assertFalse(Activacion.esValido(clave, "ABCD-EFGH", "6FGCA-STDT6"))  // un carácter mal
        assertFalse(Activacion.esValido(clave, "ABCD-EFGH", "6FGCA"))        // incompleto
        assertFalse(Activacion.esValido(clave, "ABCD-EFGH", ""))
        val otraClave = "ff" + clave.drop(2)
        assertFalse(Activacion.esValido(otraClave, "ABCD-EFGH", "6FGCA-STDT5")) // otra compilación
    }

    @Test
    fun cada_movil_tiene_su_codigo() {
        assertNotEquals(Activacion.codigoMovil("movil-a"), Activacion.codigoMovil("movil-b"))
        assertTrue(Activacion.codigoMovil("x").matches(Regex("[0-9A-Z]{4}-[0-9A-Z]{4}")))
    }

    @Test
    fun perdona_confundir_letras_y_numeros() {
        assertEquals("0110", Activacion.normalizar("OIL0"))
    }

    @Test
    fun lista_de_propietarios() {
        assertTrue(Activacion.esPropietario("G110-7Q66", "AAAA-BBBB,g1107q66"))
        assertFalse(Activacion.esPropietario("G110-7Q66", "AAAA-BBBB"))
        assertFalse(Activacion.esPropietario("G110-7Q66", ""))
    }
}

class PropietarioRegistradoTest {

    @Test
    fun mi_movil_esta_en_la_lista_de_propietarios_de_la_compilacion() {
        // «K90N-DNG7» es el código que enseña la tarjeta del propietario; propietarios.txt llega a BuildConfig.
        assertTrue(BuildConfig.PROPIETARIOS, Activacion.esPropietario("K90N-DNG7", BuildConfig.PROPIETARIOS))
        assertTrue(Activacion.esPropietario("k90n dng7", BuildConfig.PROPIETARIOS))
    }

    @Test
    fun otro_movil_no_es_propietario() {
        assertFalse(Activacion.esPropietario("7K3M-Q9XA", BuildConfig.PROPIETARIOS))
        assertFalse(Activacion.esPropietario("", BuildConfig.PROPIETARIOS))
    }
}

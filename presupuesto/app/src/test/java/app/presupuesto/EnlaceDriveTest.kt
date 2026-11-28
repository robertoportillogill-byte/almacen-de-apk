package app.presupuesto

import app.presupuesto.logica.EnlaceDrive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EnlaceDriveTest {

    private val id = "1JyHwD40gIFSC-lrltbJjrTD3uvqRpOML"

    @Test
    fun saca_el_id_del_enlace_de_compartir() {
        assertEquals(id, EnlaceDrive.id("https://drive.google.com/file/d/$id/view"))
        assertEquals(id, EnlaceDrive.id("https://drive.google.com/file/d/$id/view?usp=sharing"))
        assertEquals(id, EnlaceDrive.id("  https://drive.google.com/file/d/$id/view?usp=drivesdk  "))
        assertEquals(id, EnlaceDrive.id("https://drive.google.com/open?id=$id"))
        assertEquals(id, EnlaceDrive.id("https://drive.google.com/uc?export=download&id=$id"))
    }

    @Test
    fun rechaza_enlaces_que_no_son_de_drive() {
        assertNull(EnlaceDrive.id(""))
        assertNull(EnlaceDrive.id("hola"))
        assertNull(EnlaceDrive.id("https://ejemplo.com/file/d/$id/view"))
        assertNull(EnlaceDrive.id("https://drive.google.com/drive/my-drive"))
    }

    @Test
    fun convierte_a_descarga_directa() {
        assertEquals("https://drive.google.com/uc?export=download&id=$id", EnlaceDrive.descargaDirecta(id))
    }
}

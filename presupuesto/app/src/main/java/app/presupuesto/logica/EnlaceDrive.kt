package app.presupuesto.logica

/** Enlaces de Google Drive para sincronizar: de «compartir» a descarga directa. */
object EnlaceDrive {

    private val reArchivo = Regex("""/file/d/([A-Za-z0-9_-]{10,})""")
    private val reParametro = Regex("""[?&]id=([A-Za-z0-9_-]{10,})""")

    /** ID del archivo en un enlace de Drive (https://drive.google.com/file/d/ID/view…), o null si no se reconoce. */
    fun id(enlace: String): String? {
        val t = enlace.trim()
        if (!t.contains("drive.google.com") && !t.contains("docs.google.com")) return null
        return reArchivo.find(t)?.groupValues?.get(1) ?: reParametro.find(t)?.groupValues?.get(1)
    }

    fun descargaDirecta(id: String): String = "https://drive.google.com/uc?export=download&id=$id"
}

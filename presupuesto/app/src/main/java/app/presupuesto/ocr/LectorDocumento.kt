package app.presupuesto.ocr

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/**
 * Reconocimiento de texto de una foto o escaneo, con el lector de los servicios de Google Play.
 * La primera vez el móvil descarga el modelo; después funciona sin conexión.
 */
object LectorDocumento {

    fun leer(contexto: Context, uri: Uri, alTerminar: (Result<String>) -> Unit) {
        val reconocedor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val imagen = InputImage.fromFilePath(contexto, uri)
            reconocedor.process(imagen)
                .addOnSuccessListener { alTerminar(Result.success(it.text)) }
                .addOnFailureListener { alTerminar(Result.failure(it)) }
        } catch (e: Exception) {
            alTerminar(Result.failure(e))
        }
    }
}

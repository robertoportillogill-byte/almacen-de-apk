package app.presupuesto.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** Exportar e importar todos los datos (mismo formato que presupuesto.json). */
@Composable
fun TarjetaCopia(onExportar: (Uri) -> Unit, onImportar: (Uri) -> Unit, onSinSelector: () -> Unit) {
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(onExportar)
    }
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onImportar)
    }
    Card(
        shape = FormaTarjeta,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Copia de seguridad", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Exporta todas tus cuentas y movimientos a un archivo (en Descargas, Drive…) e impórtalos " +
                    "cuando los necesites, en este u otro móvil. Importar reemplaza los datos actuales.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        try { exportar.launch("presupuesto-${LocalDate.now()}.json") }
                        catch (e: ActivityNotFoundException) { onSinSelector() }
                    },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(16.dp)
                ) { Text("Exportar", fontWeight = FontWeight.SemiBold) }
                Button(
                    onClick = {
                        // Algunas apps de archivos marcan los .json como texto o binario: se admiten también para poder elegirlos.
                        try { importar.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
                        catch (e: ActivityNotFoundException) { onSinSelector() }
                    },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(16.dp)
                ) { Text("Importar", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

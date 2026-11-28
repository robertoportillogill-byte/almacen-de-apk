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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import app.presupuesto.logica.EnlaceDrive

/** Exportar e importar todos los datos (mismo formato que presupuesto.json). */
@Composable
fun TarjetaCopia(
    onExportar: (Uri) -> Unit,
    onImportar: (Uri) -> Unit,
    onSinSelector: () -> Unit,
    enlace: String = "",
    onEnlace: (String) -> Unit = {},
    sincronizando: Boolean = false,
    ultimaSync: Long? = null,
    onSincronizar: () -> Unit = {}
) {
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

            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            Text("Sincronizar con Drive", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                "Pega el enlace de un archivo de copia guardado en Google Drive y compartido como «Cualquier persona " +
                    "con el enlace». Al sincronizar (y cada vez que abras la app) se añade lo nuevo del archivo y se actualiza lo que " +
                    "tenga el mismo id. Lo que apuntes solo en el móvil no se borra.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            val enlaceValido = EnlaceDrive.id(enlace) != null
            OutlinedTextField(
                value = enlace,
                onValueChange = onEnlace,
                label = { Text("Enlace de sincronización") },
                placeholder = { Text("https://drive.google.com/file/d/…/view") },
                singleLine = true,
                isError = enlace.isNotBlank() && !enlaceValido,
                supportingText = if (enlace.isNotBlank() && !enlaceValido) {
                    { Text("No es un enlace de archivo de Google Drive") }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                shape = RoundedCornerShape(16.dp)
            )
            Button(
                onClick = onSincronizar,
                enabled = enlaceValido && !sincronizando,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) { Text(if (sincronizando) "Sincronizando…" else "Sincronizar", fontWeight = FontWeight.SemiBold) }
            Text(
                if (ultimaSync == null) "Aún no se ha sincronizado"
                else "Última sincronización: " + FormatoSync.format(Instant.ofEpochMilli(ultimaSync).atZone(ZoneId.systemDefault())),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

private val FormatoSync: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")

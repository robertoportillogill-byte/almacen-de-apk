package app.presupuesto.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Lo que necesita la tarjeta «Activar otro móvil» (solo se muestra en el móvil del propietario). */
class DatosPropietario(val codigoMovil: String, val generar: (String) -> String?)

fun compartirTexto(contexto: Context, texto: String) {
    val envio = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto)
    contexto.startActivity(Intent.createChooser(envio, null))
}

/** Pantalla que sale una sola vez, al abrir la app recién instalada en un móvil nuevo. */
@Composable
fun PantallaActivacion(codigoMovil: String, onActivar: (String) -> Boolean) {
    val contexto = LocalContext.current
    var codigo by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(FormaTarjeta)
                .background(fondoCabecera())
                .padding(24.dp)
        ) {
            Text("PRESUPUESTO", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(
                "Activa la app en este móvil",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.9f)
            )
        }

        Spacer(Modifier.height(20.dp))
        Text(
            "Esta copia funciona en un solo móvil. Envía el código de este móvil a quien te pasó la app " +
                "y escribe abajo el código de activación que te dé. Solo se pide una vez.",
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(Modifier.height(16.dp))
        TarjetaCodigo("Código de este móvil", codigoMovil) {
            compartirTexto(contexto, "Código de mi móvil para PRESUPUESTO: $codigoMovil")
        }

        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = codigo,
            onValueChange = { codigo = it; error = null },
            label = { Text("Código de activación", fontWeight = FontWeight.Bold) },
            placeholder = { Text("XXXXX-XXXXX") },
            singleLine = true,
            isError = error != null,
            textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp)) }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { if (!onActivar(codigo)) error = "Código incorrecto. Revisa que sea el de este móvil." },
            enabled = codigo.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Text("Activar", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Tarjeta del propietario en la pestaña Cuentas: genera el código de activación para otro móvil. */
@Composable
fun TarjetaPropietario(p: DatosPropietario) {
    val contexto = LocalContext.current
    var otro by remember { mutableStateOf("") }
    var resultado by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Card(
        shape = FormaTarjeta,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Activar otro móvil", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Solo lo ves tú. Escribe el código que le sale a la otra persona al instalar la app y envíale el código de activación.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = otro,
                onValueChange = { otro = it; resultado = null; error = null },
                label = { Text("Código del otro móvil", fontWeight = FontWeight.Bold) },
                placeholder = { Text("XXXX-XXXX") },
                singleLine = true,
                isError = error != null,
                textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    val c = p.generar(otro)
                    if (c == null) error = "El código del móvil tiene 8 caracteres, por ejemplo G110-7Q66" else resultado = c
                },
                enabled = otro.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Generar código de activación", fontWeight = FontWeight.SemiBold)
            }
            resultado?.let { c ->
                Spacer(Modifier.height(12.dp))
                TarjetaCodigo("Código de activación", c) {
                    compartirTexto(contexto, "Código de activación de PRESUPUESTO: $c")
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Código de tu móvil: ${p.codigoMovil}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TarjetaCodigo(titulo: String, codigo: String, onCompartir: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(titulo, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(
            codigo,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 6.dp)
        )
        Row(horizontalArrangement = Arrangement.Center) {
            OutlinedButton(onClick = onCompartir, shape = RoundedCornerShape(14.dp)) {
                Text("Compartir", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

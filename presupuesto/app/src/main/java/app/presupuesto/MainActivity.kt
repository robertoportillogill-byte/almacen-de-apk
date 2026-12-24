package app.presupuesto

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.presupuesto.ui.DatosPropietario
import app.presupuesto.ui.PantallaActivacion
import app.presupuesto.ui.PantallaPrincipal
import app.presupuesto.ui.PresupuestoTema

class MainActivity : ComponentActivity() {

    // Se crea al primer uso, ya activada la app: así un móvil sin activar nunca llega a guardar datos.
    private val vm: PresupuestoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val activador = Activador(applicationContext)
        setContent {
            PresupuestoTema {
                var activada by remember { mutableStateOf(activador.estaActivada()) }
                if (activada) {
                    val propietario = if (activador.esPropietario) {
                        DatosPropietario(activador.codigoMovil) { activador.codigoPara(it) }
                    } else null
                    PantallaPrincipal(vm, propietario)
                } else {
                    PantallaActivacion(activador.codigoMovil) { codigo ->
                        activador.activar(codigo).also { if (it) activada = true }
                    }
                }
            }
        }
    }
}

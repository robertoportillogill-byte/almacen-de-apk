package app.presupuesto.logica

import app.presupuesto.model.Datos
import app.presupuesto.model.Tipo
import kotlinx.serialization.SerializationException
import java.time.LocalDate

sealed class ResultadoImportacion {
    data class Valido(val datos: Datos) : ResultadoImportacion()
    data class Invalido(val motivo: String) : ResultadoImportacion()
}

/**
 * Comprueba un archivo de copia (mismo formato que presupuesto.json) antes de sustituir nada.
 * Si algo no cuadra, devuelve el motivo y no se toca ningún dato.
 */
object Importacion {

    private val reFecha = Regex("""\d{4}-\d{2}-\d{2}""")

    fun validar(texto: String): ResultadoImportacion {
        val limpio = texto.removePrefix("﻿").trim()
        if (limpio.isEmpty()) return ResultadoImportacion.Invalido("el archivo está vacío")

        val datos = try {
            Almacen.json.decodeFromString<Datos>(limpio)
        } catch (e: SerializationException) {
            return ResultadoImportacion.Invalido("no tiene el formato de PRESUPUESTO (${resumir(e.message)})")
        } catch (e: IllegalArgumentException) {
            return ResultadoImportacion.Invalido("no tiene el formato de PRESUPUESTO (${resumir(e.message)})")
        }

        if (datos.cuentas.isEmpty()) return ResultadoImportacion.Invalido("no tiene ninguna cuenta")
        val idsCuentas = mutableSetOf<String>()
        for (c in datos.cuentas) {
            if (c.id.isBlank()) return ResultadoImportacion.Invalido("hay una cuenta sin id")
            if (!idsCuentas.add(c.id)) return ResultadoImportacion.Invalido("hay dos cuentas con el mismo id «${c.id}»")
            if (c.nombre.isBlank()) return ResultadoImportacion.Invalido("la cuenta «${c.id}» no tiene nombre")
        }

        val idsMovs = mutableSetOf<String>()
        datos.movimientos.forEachIndexed { i, m ->
            val quien = "el movimiento ${i + 1} («${m.concepto.take(30)}»)"
            if (m.id.isBlank()) return ResultadoImportacion.Invalido("$quien no tiene id")
            if (!idsMovs.add(m.id)) return ResultadoImportacion.Invalido("$quien repite el id «${m.id}»")
            if (!reFecha.matches(m.fecha) || runCatching { LocalDate.parse(m.fecha) }.isFailure) {
                return ResultadoImportacion.Invalido("$quien tiene una fecha no válida: «${m.fecha}» (debe ser AAAA-MM-DD)")
            }
            if (m.importeCent <= 0) {
                return ResultadoImportacion.Invalido("$quien tiene un importe que no es positivo: ${m.importeCent}")
            }
            val cuenta = m.cuentaId ?: return ResultadoImportacion.Invalido("$quien no indica la cuenta (cuentaId)")
            if (cuenta !in idsCuentas) return ResultadoImportacion.Invalido("$quien usa la cuenta «$cuenta», que no existe")
            if (m.total < 1 || m.indice !in 1..m.total) {
                return ResultadoImportacion.Invalido("$quien tiene una cuota o mes imposible: ${m.indice} de ${m.total}")
            }
        }

        // Cada traspaso son exactamente dos filas: una que sale y otra que entra.
        datos.movimientos.filter { it.traspaso != null }.groupBy { it.traspaso }.forEach { (id, filas) ->
            val bien = filas.size == 2 &&
                filas.count { it.tipo == Tipo.EGRESO } == 1 && filas.count { it.tipo == Tipo.INGRESO } == 1
            if (!bien) return ResultadoImportacion.Invalido("el traspaso «$id» está incompleto (necesita una salida y una entrada)")
        }

        return ResultadoImportacion.Valido(datos)
    }

    /** «1 cuenta», «3 cuentas». */
    fun contar(n: Int, uno: String, varios: String): String = "$n ${if (n == 1) uno else varios}"

    private fun resumir(mensaje: String?): String =
        mensaje?.lineSequence()?.firstOrNull()?.take(140) ?: "error de lectura"
}

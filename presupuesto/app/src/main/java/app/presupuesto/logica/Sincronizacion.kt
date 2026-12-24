package app.presupuesto.logica

import app.presupuesto.model.Cuenta
import app.presupuesto.model.Datos
import app.presupuesto.model.Movimiento
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement

sealed class ResultadoSync {
    data class Valido(val datos: Datos, val nuevos: Int, val actualizados: Int, val borrados: Int) : ResultadoSync()
    data class Invalido(val motivo: String) : ResultadoSync()
}

/**
 * Combina el archivo de Drive con los datos del móvil, por «id»:
 * - lo que no existe en el móvil se añade;
 * - lo que existe con el mismo id se actualiza con la versión de Drive;
 * - lo que solo está en el móvil no se toca;
 * - una entrada con "borrado": true elimina ese id del móvil (basta con {"id": "...", "borrado": true}).
 * El resultado se comprueba con las mismas reglas que «Importar»; si algo falla no se cambia nada.
 */
object Sincronizacion {

    private class Fallo(mensaje: String) : Exception(mensaje)

    private class Cambios {
        var nuevos = 0
        var actualizados = 0
        var borrados = 0
    }

    fun combinar(local: Datos, texto: String): ResultadoSync {
        val limpio = texto.removePrefix("﻿").trim()
        if (limpio.isEmpty()) return ResultadoSync.Invalido("el archivo está vacío")
        return try {
            val raiz = try {
                Almacen.json.parseToJsonElement(limpio)
            } catch (e: SerializationException) {
                throw Fallo("no es un JSON válido (${Importacion.resumir(e.message)})")
            }
            val obj = raiz as? JsonObject ?: throw Fallo("no tiene el formato de PRESUPUESTO (debe ser { \"cuentas\": [...], \"movimientos\": [...] })")
            if ("cuentas" !in obj && "movimientos" !in obj) throw Fallo("no tiene «cuentas» ni «movimientos»")
            val cuentasDrive = leer<Cuenta>(lista(obj, "cuentas"), "la cuenta")
            val movsDrive = leer<Movimiento>(lista(obj, "movimientos"), "el movimiento")

            val c = Cambios()
            val cuentas = mezclar(local.cuentas, cuentasDrive, { it.id }, c)
            val movimientos = mezclar(local.movimientos, movsDrive, { it.id }, c)

            cuentasDrive.filter { it.second == null }.map { it.first }
                .firstOrNull { id -> movimientos.any { it.cuentaId == id } }
                ?.let { throw Fallo("no se puede borrar la cuenta «$it»: aún tiene movimientos") }

            val datos = Datos(cuentas, movimientos)
            Importacion.comprobar(datos)?.let { throw Fallo("al combinar, $it") }
            ResultadoSync.Valido(datos, c.nuevos, c.actualizados, c.borrados)
        } catch (f: Fallo) {
            ResultadoSync.Invalido(f.message ?: "error de lectura")
        }
    }

    private fun lista(obj: JsonObject, clave: String): JsonArray =
        when (val v = obj[clave]) {
            null -> JsonArray(emptyList())
            is JsonArray -> v
            else -> throw Fallo("«$clave» debe ser una lista")
        }

    /** Lee cada entrada: (id, valor) o (id, null) si viene con "borrado": true. */
    private inline fun <reified T> leer(lista: JsonArray, que: String): List<Pair<String, T?>> {
        val vistos = mutableSetOf<String>()
        return lista.mapIndexed { i, el ->
            val o = el as? JsonObject ?: throw Fallo("$que ${i + 1} no es un objeto")
            val id = (o["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
                ?: throw Fallo("$que ${i + 1} no tiene id")
            if (!vistos.add(id)) throw Fallo("$que ${i + 1} repite el id «$id»")
            if ((o["borrado"] as? JsonPrimitive)?.booleanOrNull == true) {
                id to null
            } else {
                val valor = try {
                    Almacen.json.decodeFromJsonElement<T>(o)
                } catch (e: SerializationException) {
                    throw Fallo("$que «$id» no tiene el formato correcto (${Importacion.resumir(e.message)})")
                } catch (e: IllegalArgumentException) {
                    throw Fallo("$que «$id» no tiene el formato correcto (${Importacion.resumir(e.message)})")
                }
                id to valor
            }
        }
    }

    private fun <T> mezclar(locales: List<T>, entradas: List<Pair<String, T?>>, idDe: (T) -> String, c: Cambios): List<T> {
        val resultado = locales.toMutableList()
        val posicion = HashMap<String, Int>()
        resultado.forEachIndexed { i, x -> posicion[idDe(x)] = i }
        val borrar = mutableSetOf<String>()
        for ((id, valor) in entradas) {
            val i = posicion[id]
            when {
                valor == null -> if (i != null && borrar.add(id)) c.borrados++
                i == null -> {
                    posicion[id] = resultado.size
                    resultado += valor
                    c.nuevos++
                }
                resultado[i] != valor -> {
                    resultado[i] = valor
                    c.actualizados++
                }
            }
        }
        return if (borrar.isEmpty()) resultado else resultado.filterNot { idDe(it) in borrar }
    }
}

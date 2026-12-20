package com.example.myapplication

import org.json.JSONObject
import retrofit2.Response

object ApiErrores {

    /**
     * Mensaje de error de una respuesta fallida. El backend Laravel responde
     * { "success": false, "message": "..." } o, si falla la validación, { "errors": {...} }.
     */
    fun mensaje(response: Response<*>, porDefecto: String): String {
        return try {
            val cuerpo = response.errorBody()?.string().orEmpty()
            val json = JSONObject(cuerpo)
            when {
                json.has("message") -> json.getString("message")
                json.has("errors") -> {
                    val errores = json.getJSONObject("errors")
                    val primero = errores.keys().asSequence().firstOrNull()
                    primero?.let { errores.getJSONArray(it).optString(0) } ?: porDefecto
                }
                else -> porDefecto
            }
        } catch (e: Exception) {
            "$porDefecto (${response.code()})"
        }
    }
}

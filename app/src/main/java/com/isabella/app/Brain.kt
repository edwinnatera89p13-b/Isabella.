package com.isabella.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Brain {
    fun ask(ctx: Context, q: String, hist: List<Pair<String, String>>, web: Boolean = true): String {
        val p = ctx.getSharedPreferences("isabella", Context.MODE_PRIVATE)
        val key = p.getString("key", "").orEmpty()
        if (key.isBlank()) return "Falta tu clave de API. Escríbela en la aplicación."
        val rules = p.getString("rules", "").orEmpty()
        val system = "Eres Isabella, la asistente de voz personal de tu usuario. " +
            "Responde siempre en español con frases cortas y naturales, porque se leen en voz alta: " +
            "sin listas, sin markdown y sin emojis, y como mucho tres frases salvo que te pidan más. " +
            "Si necesitas datos actuales, busca en la web." +
            (if (rules.isNotBlank()) "\nReglas del usuario que debes cumplir siempre:\n$rules" else "")

        val msgs = JSONArray()
        for ((u, a) in hist) {
            msgs.put(JSONObject().put("role", "user").put("content", u))
            msgs.put(JSONObject().put("role", "assistant").put("content", a))
        }
        msgs.put(JSONObject().put("role", "user").put("content", q))

        var last = "No pude conectarme. Revisa tu clave y tu internet."
        for (tools in if (web) listOf(true, false) else listOf(false)) {
            val body = JSONObject()
                .put("model", p.getString("model", "claude-sonnet-5-5"))
                .put("max_tokens", 700)
                .put("system", system)
                .put("messages", msgs)
            if (tools) {
                body.put(
                    "tools",
                    JSONArray().put(
                        JSONObject().put("type", "web_search_20250305").put("name", "web_search").put("max_uses", 3)
                    )
                )
            }
            val c = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 15000
                c.readTimeout = 60000
                c.doOutput = true
                c.setRequestProperty("x-api-key", key)
                c.setRequestProperty("anthropic-version", "2023-06-01")
                c.setRequestProperty("content-type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = c.responseCode
                if (code in 200..299) {
                    val arr = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).getJSONArray("content")
                    val sb = StringBuilder()
                    for (i in 0 until arr.length()) {
                        val block = arr.getJSONObject(i)
                        if (block.optString("type") == "text") sb.append(block.optString("text"))
                    }
                    return sb.toString().trim().ifEmpty { "No tengo respuesta para eso." }
                }
                last = if (code == 401) "Tu clave de API no es válida." else "La API devolvió el error $code."
                if (code == 401 || code == 429) return last
            } finally {
                c.disconnect()
            }
        }
        return last
    }
}

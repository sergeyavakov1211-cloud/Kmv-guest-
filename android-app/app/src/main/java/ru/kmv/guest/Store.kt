package ru.kmv.guest

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Review(val rating: Int, val text: String)

data class Req(
    val id: String,
    val title: String,
    val type: String,
    val date: String,
    val people: String,
    val name: String,
    val phone: String,
    val comment: String,
    val status: String = "new",
    val createdAt: Long = System.currentTimeMillis(),
    val local: Boolean = false
)

data class ChatMessage(val role: String, val content: String)

const val DEFAULT_API = "http://127.0.0.1:8000"

/** Всё, что гость сохраняет на телефоне: город, избранное, посещённые места, отзывы, заявки. */
class AppState(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("kmv_guest", Context.MODE_PRIVATE)

    var city by mutableStateOf<String?>(prefs.getString("city", null))
        private set
    var apiBase by mutableStateOf(prefs.getString("api", DEFAULT_API) ?: DEFAULT_API)
        private set

    val favs = mutableStateListOf<String>()
    val visited = mutableStateListOf<String>()
    val reviews = mutableStateMapOf<String, Review>()
    val requests = mutableStateListOf<Req>()

    init {
        favs.addAll(prefs.getStringSet("favs", emptySet()) ?: emptySet())
        visited.addAll(prefs.getStringSet("visited", emptySet()) ?: emptySet())
        try {
            val o = JSONObject(prefs.getString("reviews", "{}") ?: "{}")
            for (k in o.keys()) {
                val r = o.getJSONObject(k)
                reviews[k] = Review(r.optInt("r"), r.optString("t"))
            }
            val a = JSONArray(prefs.getString("requests", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val r = a.getJSONObject(i)
                requests.add(
                    Req(
                        r.optString("id"), r.optString("title"), r.optString("type"), r.optString("date"),
                        r.optString("people"), r.optString("name"), r.optString("phone"), r.optString("comment"),
                        r.optString("status", "new"), r.optLong("createdAt"), r.optBoolean("local")
                    )
                )
            }
        } catch (_: Exception) {
        }
        ApiClient.base = apiBase
    }

    fun chooseCity(id: String) {
        city = id
        prefs.edit().putString("city", id).apply()
    }

    fun setApi(url: String) {
        val clean = url.trim().trimEnd('/').ifEmpty { DEFAULT_API }
        apiBase = clean
        ApiClient.base = clean
        prefs.edit().putString("api", clean).apply()
    }

    fun toggleFav(id: String) {
        if (!favs.remove(id)) favs.add(id)
        prefs.edit().putStringSet("favs", favs.toSet()).apply()
    }

    fun toggleVisited(id: String) {
        if (!visited.remove(id)) visited.add(id)
        prefs.edit().putStringSet("visited", visited.toSet()).apply()
    }

    fun saveReview(id: String, rating: Int, text: String) {
        reviews[id] = Review(rating, text)
        if (!visited.contains(id)) {
            visited.add(id)
            prefs.edit().putStringSet("visited", visited.toSet()).apply()
        }
        val o = JSONObject()
        for ((k, v) in reviews) o.put(k, JSONObject().put("r", v.rating).put("t", v.text))
        prefs.edit().putString("reviews", o.toString()).apply()
    }

    fun addRequest(r: Req) {
        requests.add(0, r)
        val a = JSONArray()
        for (x in requests) {
            a.put(
                JSONObject().put("id", x.id).put("title", x.title).put("type", x.type).put("date", x.date)
                    .put("people", x.people).put("name", x.name).put("phone", x.phone).put("comment", x.comment)
                    .put("status", x.status).put("createdAt", x.createdAt).put("local", x.local)
            )
        }
        prefs.edit().putString("requests", a.toString()).apply()
    }
}

fun openUrl(ctx: Context, url: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}

/** Связь с сервером КМВ Гость (FastAPI). Нужна для ИИ-помощника и отправки заявок. */
object ApiClient {
    @Volatile
    var base: String = DEFAULT_API

    private fun call(path: String, body: JSONObject): String {
        val c = URL(base + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10000
            c.readTimeout = 60000
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.doOutput = true
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val detail = try {
                    JSONObject(text).optString("detail", text)
                } catch (_: Exception) {
                    text
                }
                throw Exception("Ошибка сервера ($code): $detail")
            }
            return text
        } finally {
            c.disconnect()
        }
    }

    fun chat(message: String, conversationId: Int?, context: String): Pair<Int, String> {
        val body = JSONObject().put("message", message).put("context", context)
        if (conversationId != null) body.put("conversation_id", conversationId)
        val r = JSONObject(call("/api/chat", body))
        return Pair(r.getInt("conversation_id"), r.optString("answer", "Ответ не получен"))
    }

    fun sendRequest(r: Req, city: String) {
        val body = JSONObject()
            .put("title", r.title).put("type", r.type).put("date", r.date).put("people", r.people)
            .put("name", r.name).put("phone", r.phone).put("comment", r.comment)
            .put("city", city).put("hotel", Hotel.NAME)
        call("/api/requests", body)
    }
}

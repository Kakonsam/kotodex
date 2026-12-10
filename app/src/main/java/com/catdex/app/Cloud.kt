package com.catdex.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class Post(
    val id: String,
    val playerId: String,
    val playerName: String,
    val catName: String,
    val imageUrl: String,
    val createdAt: String,
)

/** Общая галерея и подарки баллов через Supabase (REST, без SDK). */
class Cloud(rawUrl: String, private val key: String) {
    private val url = rawUrl.trim().trimEnd('/')
    val configured: Boolean get() = url.startsWith("http") && key.isNotBlank()

    private suspend fun request(
        method: String,
        path: String,
        body: ByteArray? = null,
        contentType: String = "application/json",
        headers: Map<String, String> = emptyMap(),
    ): String = withContext(Dispatchers.IO) {
        val conn = URL(url + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.setRequestProperty("apikey", key)
            if (!key.startsWith("sb_")) conn.setRequestProperty("Authorization", "Bearer $key")
            for ((k, v) in headers) conn.setRequestProperty(k, v)
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", contentType)
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) throw IOException("Сервер ответил $code: ${text.take(200)}")
            text
        } finally {
            conn.disconnect()
        }
    }

    private fun json(o: JSONObject) = o.toString().toByteArray(Charsets.UTF_8)

    suspend fun upsertPlayer(id: String, name: String) {
        val o = JSONObject()
        o.put("id", id)
        o.put("name", name)
        request(
            "POST", "/rest/v1/players", json(o),
            headers = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"),
        )
    }

    suspend fun posts(): List<Post> {
        val arr = JSONArray(request("GET", "/rest/v1/posts?select=*&order=created_at.desc&limit=200"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Post(
                id = o.getString("id"),
                playerId = o.getString("player_id"),
                playerName = o.optString("player_name", "?"),
                catName = o.optString("cat_name", ""),
                imageUrl = o.getString("image_url"),
                createdAt = o.optString("created_at", ""),
            )
        }
    }

    suspend fun publish(playerId: String, playerName: String, catName: String, png: ByteArray) {
        val path = "$playerId/${UUID.randomUUID()}.png"
        request("POST", "/storage/v1/object/cats/$path", png, "image/png", mapOf("x-upsert" to "true"))
        val o = JSONObject()
        o.put("player_id", playerId)
        o.put("player_name", playerName)
        o.put("cat_name", catName)
        o.put("image_url", "$url/storage/v1/object/public/cats/$path")
        request("POST", "/rest/v1/posts", json(o), headers = mapOf("Prefer" to "return=minimal"))
    }

    suspend fun deletePost(id: String) {
        request("DELETE", "/rest/v1/posts?id=eq.$id")
    }

    suspend fun donate(fromId: String, fromName: String, toId: String, amount: Int) {
        val o = JSONObject()
        o.put("from_id", fromId)
        o.put("from_name", fromName)
        o.put("to_id", toId)
        o.put("amount", amount)
        request("POST", "/rest/v1/donations", json(o), headers = mapOf("Prefer" to "return=minimal"))
    }

    /** Забирает подарки для игрока. Возвращает пары (от кого, сколько). */
    suspend fun claimDonations(playerId: String): List<Pair<String, Int>> {
        val arr = JSONArray(request("GET", "/rest/v1/donations?select=id,amount,from_name&to_id=eq.$playerId"))
        if (arr.length() == 0) return emptyList()
        val ids = ArrayList<String>()
        val gifts = ArrayList<Pair<String, Int>>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            ids.add(o.get("id").toString())
            gifts.add(o.optString("from_name", "?") to o.optInt("amount", 0))
        }
        request("DELETE", "/rest/v1/donations?id=in.(${ids.joinToString(",")})")
        return gifts
    }
}

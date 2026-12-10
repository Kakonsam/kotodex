package com.catdex.app

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import java.util.UUID

data class Frame(val id: String, val title: String, val price: Int, val color: Long)

val FRAMES = listOf(
    Frame("", "Без рамки", 0, 0xFF000000),
    Frame("bronze", "Бронза", 30, 0xFFB0804A),
    Frame("silver", "Серебро", 60, 0xFF9EA7B0),
    Frame("gold", "Золото", 120, 0xFFD4A017),
    Frame("ruby", "Рубин", 200, 0xFFC0392B),
)

fun frameColor(id: String): Color? {
    if (id.isEmpty()) return null
    val f = FRAMES.find { it.id == id } ?: return null
    return Color(f.color)
}

fun pointsWord(n: Int): String {
    val m10 = n % 10
    val m100 = n % 100
    return when {
        m10 == 1 && m100 != 11 -> "балл"
        m10 in 2..4 && m100 !in 12..14 -> "балла"
        else -> "баллов"
    }
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("matkiz", Context.MODE_PRIVATE)

    val playerId: String = sp.getString("player_id", null)
        ?: UUID.randomUUID().toString().also { sp.edit().putString("player_id", it).apply() }

    var nickname: String
        get() = sp.getString("nickname", "") ?: ""
        set(v) { sp.edit().putString("nickname", v).apply() }
    var points: Int
        get() = sp.getInt("points", 0)
        set(v) { sp.edit().putInt("points", v).apply() }
    var ownedFrames: Set<String>
        get() = sp.getStringSet("frames", emptySet())?.toSet() ?: emptySet()
        set(v) { sp.edit().putStringSet("frames", v).apply() }
    var checkReal: Boolean
        get() = sp.getBoolean("check_real", true)
        set(v) { sp.edit().putBoolean("check_real", v).apply() }
    var requireCat: Boolean
        get() = sp.getBoolean("require_cat", true)
        set(v) { sp.edit().putBoolean("require_cat", v).apply() }
    var pointsPerCat: Int
        get() = sp.getInt("points_per_cat", 10)
        set(v) { sp.edit().putInt("points_per_cat", v).apply() }
    var serverUrl: String
        get() = sp.getString("server_url", null) ?: Config.SUPABASE_URL
        set(v) { sp.edit().putString("server_url", v).apply() }
    var serverKey: String
        get() = sp.getString("server_key", null) ?: Config.SUPABASE_KEY
        set(v) { sp.edit().putString("server_key", v).apply() }
}

/** Всё состояние приложения в одном месте. */
class AppState(context: Context) {
    val prefs = Prefs(context)
    val repo = CatRepository(context)
    val processor = CatProcessor()

    var cats by mutableStateOf<List<CatEntry>>(emptyList())
    var loaded by mutableStateOf(false)
    var points by mutableStateOf(prefs.points)
    var nickname by mutableStateOf(prefs.nickname)
    var ownedFrames by mutableStateOf(prefs.ownedFrames)
    var checkReal by mutableStateOf(prefs.checkReal)
    var requireCat by mutableStateOf(prefs.requireCat)
    var pointsPerCat by mutableStateOf(prefs.pointsPerCat)
    var serverUrl by mutableStateOf(prefs.serverUrl)
    var serverKey by mutableStateOf(prefs.serverKey)
    var isAdmin by mutableStateOf(false)
    var lastLabels by mutableStateOf<List<Pair<String, Float>>>(emptyList())

    val cloud: Cloud get() = Cloud(serverUrl, serverKey)

    suspend fun load() {
        cats = repo.load()
        loaded = true
    }

    fun addPoints(n: Int) {
        points = (points + n).coerceAtLeast(0)
        prefs.points = points
    }

    fun saveNickname(n: String) {
        nickname = n.trim().take(24)
        prefs.nickname = nickname
    }

    fun buyFrame(f: Frame): Boolean {
        if (f.id in ownedFrames) return true
        if (points < f.price) return false
        addPoints(-f.price)
        ownedFrames = ownedFrames + f.id
        prefs.ownedFrames = ownedFrames
        return true
    }

    fun updateCheckReal(v: Boolean) { checkReal = v; prefs.checkReal = v }
    fun updateRequireCat(v: Boolean) { requireCat = v; prefs.requireCat = v }
    fun updatePointsPerCat(v: Int) { pointsPerCat = v; prefs.pointsPerCat = v }

    fun saveServer(url: String, key: String) {
        serverUrl = url.trim()
        serverKey = key.trim()
        prefs.serverUrl = serverUrl
        prefs.serverKey = serverKey
    }

    suspend fun addCat(image: Bitmap, name: String, cutout: Boolean, award: Int, fromCamera: Boolean, hash: Long): String {
        cats = repo.add(cats, image, name, cutout, award, fromCamera, hash)
        addPoints(award)
        return cats.first().id
    }

    suspend fun renameCat(id: String, name: String) {
        cats = repo.update(cats, id) { it.copy(name = name.trim().ifEmpty { it.name }) }
    }

    suspend fun setFrame(id: String, frame: String) {
        cats = repo.update(cats, id) { it.copy(frame = frame) }
    }

    suspend fun markPublished(id: String) {
        cats = repo.update(cats, id) { it.copy(published = true) }
    }

    suspend fun deleteCat(id: String) {
        cats = repo.delete(cats, id)
    }

    suspend fun clearCollection() {
        cats = repo.clear(cats)
    }

    /** Регистрирует игрока на сервере и забирает подарки. Возвращает текст для уведомления. */
    suspend fun syncWithServer(): String? {
        val c = cloud
        if (!c.configured) return null
        return try {
            if (nickname.isNotBlank()) c.upsertPlayer(prefs.playerId, nickname)
            val gifts = c.claimDonations(prefs.playerId)
            if (gifts.isEmpty()) {
                null
            } else {
                val total = gifts.sumOf { it.second }
                addPoints(total)
                val from = gifts.map { it.first }.distinct().joinToString(", ")
                "Вам подарили $total ${pointsWord(total)}: $from"
            }
        } catch (e: Exception) {
            null
        }
    }
}

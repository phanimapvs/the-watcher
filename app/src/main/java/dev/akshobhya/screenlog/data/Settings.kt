package dev.akshobhya.screenlog.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import dev.akshobhya.screenlog.ui.ThemeName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)
    private val secret = context.getSharedPreferences("secret", Context.MODE_PRIVATE) // left out of backups

    private val _theme = MutableStateFlow(ThemeName.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeName.Teal)
    val theme: StateFlow<ThemeName> = _theme
    fun setTheme(t: ThemeName) { _theme.value = t; prefs.edit { putString("theme", t.name) } }

    /** Hides plots and notes marked as spoilers until you've finished the title or ask to see them. */
    private val _careful = MutableStateFlow(prefs.getBoolean("careful", true))
    val careful: StateFlow<Boolean> = _careful
    fun setCareful(on: Boolean) { _careful.value = on; prefs.edit { putBoolean("careful", on) } }

    /** Streaming services you have, by the name TMDB gives them. */
    private val _services = MutableStateFlow(prefs.getStringSet("services", null).orEmpty().toSet())
    val services: StateFlow<Set<String>> = _services
    fun setServices(s: Set<String>) { _services.value = s; prefs.edit { putStringSet("services", s) } }

    /** Episodes a day, for working out when you'd finish a long series. */
    private val _pace = MutableStateFlow(prefs.getInt("pace", 3))
    val pace: StateFlow<Int> = _pace
    fun setPace(n: Int) { _pace.value = n.coerceIn(1, 50); prefs.edit { putInt("pace", _pace.value) } }

    /** The minutes you have for an evening, as last set on Home. */
    private val _evening = MutableStateFlow(prefs.getInt("evening", 120))
    val evening: StateFlow<Int> = _evening
    fun setEvening(minutes: Int) { _evening.value = minutes; prefs.edit { putInt("evening", minutes) } }

    /** Which pick from your list the widget shows. */
    private val _dice = MutableStateFlow(prefs.getInt("dice", 0))
    val dice: StateFlow<Int> = _dice
    fun setDice(n: Int) { _dice.value = n; prefs.edit { putInt("dice", n) } }

    /** Whether new projects of people you follow may notify you at all. */
    private val _news = MutableStateFlow(prefs.getBoolean("news", true))
    val news: StateFlow<Boolean> = _news
    fun setNews(on: Boolean) { _news.value = on; prefs.edit { putBoolean("news", on) } }

    /** A newer version the weekly check found and you haven't been told about. */
    private val _update = MutableStateFlow(runCatching { Json.decodeFromString<Update>(prefs.getString("update", null)!!) }.getOrNull())
    val update: StateFlow<Update?> = _update
    fun setUpdate(u: Update?) { _update.value = u; prefs.edit { putString("update", u?.let { Json.encodeToString(it) }) } }

    /** When GitHub last answered the weekly check. */
    var checked: Long
        get() = prefs.getLong("checked", 0)
        set(v) = prefs.edit { putLong("checked", v) }

    /** The version of the built-in universes that is in the library. */
    var seeded: Int
        get() = prefs.getInt("seeded", 0)
        set(v) = prefs.edit { putInt("seeded", v) }

    /** Up to when reminders have been shown. */
    var reminded: Long?
        get() = prefs.getLong("reminded", 0).takeIf { it > 0 }
        set(v) = prefs.edit { putLong("reminded", v ?: 0) }

    /** When you last saved a full copy. */
    var copied: Long
        get() = prefs.getLong("copied", 0)
        set(v) = prefs.edit { putLong("copied", v) }

    val choices get() = Choices(theme.value.name, careful.value, services.value, pace.value, evening.value)
    fun use(c: Choices) { ThemeName.entries.firstOrNull { it.name == c.theme }?.let(::setTheme); setCareful(c.careful); setServices(c.services); setPace(c.pace); setEvening(c.evening.coerceIn(15, 180)) }

    private val _hasKey = MutableStateFlow(secret.contains("key"))
    val hasKey: StateFlow<Boolean> = _hasKey
    @Volatile private var cached: String? = null

    /** Null when no key is saved, or when Android can no longer unlock it (the person then pastes it again). */
    fun key(): String? = cached ?: unlock("key")?.also { cached = it }
    private fun unlock(name: String): String? = runCatching {
        val (iv, data) = secret.getString(name, null)!!.split(':').map { Base64.decode(it, Base64.NO_WRAP) }
        String(Cipher.getInstance(MODE).apply { init(Cipher.DECRYPT_MODE, master(), GCMParameterSpec(128, iv)) }.doFinal(data))
    }.getOrNull()

    fun setKey(value: String?) {
        lock("key", value); cached = value; _hasKey.value = value != null
    }
    private fun lock(name: String, value: String?) {
        if (value == null) secret.edit { remove(name) } else {
            val c = Cipher.getInstance(MODE).apply { init(Cipher.ENCRYPT_MODE, master()) }
            secret.edit { putString(name, listOf(c.iv, c.doFinal(value.toByteArray())).joinToString(":") { Base64.encodeToString(it, Base64.NO_WRAP) }) }
        }
    }

    /** The optional AI. Off until you turn it on with a key of your own; each service keeps its own key, locked like TMDB's. */
    private val _ai = MutableStateFlow(runCatching { Json.decodeFromString<AiChoice>(prefs.getString("ai", null)!!) }.getOrDefault(AiChoice()))
    val ai: StateFlow<AiChoice> = _ai
    fun setAi(c: AiChoice) { _ai.value = c; prefs.edit { putString("ai", Json.encodeToString(c)) } }
    fun aiKey(p: Provider) = unlock("ai_${p.name}")
    fun setAiKey(p: Provider, value: String?) = lock("ai_${p.name}", value)

    private fun master(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("tmdb", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("tmdb", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    private companion object { const val MODE = "AES/GCM/NoPadding" }
}

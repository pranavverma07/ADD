package com.example.add1.data

import android.content.Context
import com.example.add1.shared.Session
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Remembers who is signed in and where the server is, also after the app is closed. */
class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("add", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(
        prefs.getString("session", null)?.let { runCatching { Json.decodeFromString<Session>(it) }.getOrNull() },
    )

    val session: StateFlow<Session?> = current

    var serverUrl: String
        get() = prefs.getString("server", null) ?: DEFAULT_SERVER
        set(value) = prefs.edit().putString("server", value).apply()

    /** The newest notification already shown on this phone, so that none is shown twice. */
    var lastNotified: Int
        get() = prefs.getInt("last_notified", 0)
        set(value) = prefs.edit().putInt("last_notified", value).apply()

    fun signIn(session: Session) {
        prefs.edit().putString("session", Json.encodeToString(session)).putInt("last_notified", 0).apply()
        current.value = session
    }

    fun signOut() {
        prefs.edit().remove("session").remove("last_notified").apply()
        current.value = null
    }

    companion object {
        /** How an Android emulator reaches the computer it runs on. */
        const val DEFAULT_SERVER = "http://10.0.2.2:7000"
    }
}

/** Turns what people type ("192.168.1.5") into a full address ("http://192.168.1.5:7000"). */
fun serverAddress(typed: String): String {
    val text = typed.trim().trimEnd('/')
    if (text.startsWith("https://")) return text
    val host = text.removePrefix("http://")
    return if (":" in host) "http://$host" else "http://$host:7000"
}

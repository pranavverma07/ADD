package com.example.add1.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.add1.AddApp
import com.example.add1.data.ApiException
import com.example.add1.shared.Notification
import com.example.add1.shared.Profile
import kotlinx.coroutines.launch

/** What the patient and doctor sides have in common: loading, notifications, and running actions. */
abstract class AccountViewModel(protected val app: AddApp, val profile: Profile) : ViewModel() {
    protected val api get() = app.api

    var notifications by mutableStateOf(emptyList<Notification>())
        private set
    val unread: Int get() = notifications.count { !it.read }

    /** Why the last [refresh] failed, or null if it worked. */
    var loadError by mutableStateOf<String?>(null)
        private set

    /** A short message for the bottom of the screen. */
    var message by mutableStateOf<String?>(null)

    /** True while an action runs, so that buttons cannot be pressed twice. */
    var busy by mutableStateOf(false)
        private set

    protected abstract suspend fun load()

    fun refresh() {
        viewModelScope.launch {
            try {
                notifications = app.notifier.sync()
                load()
                loadError = null
            } catch (e: ApiException) {
                loadError = e.message
            }
        }
    }

    /** A cheap check for news. Everything else is only loaded again when there is some. */
    suspend fun poll() {
        try {
            val newest = notifications.firstOrNull()?.id
            notifications = app.notifier.sync()
            if (loadError != null || notifications.firstOrNull()?.id != newest) load()
            loadError = null
        } catch (e: ApiException) {
            loadError = e.message
        }
    }

    fun markAllRead() {
        val newest = notifications.firstOrNull { !it.read }?.id ?: return
        viewModelScope.launch {
            try {
                notifications = api.markRead(newest)
            } catch (_: ApiException) {
                // They stay unread and are marked the next time this screen opens.
            }
        }
    }

    /** Runs one user action at a time. If it fails, the reason is shown and [action] stops there. */
    protected fun act(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                action()
            } catch (e: ApiException) {
                message = e.message
            } finally {
                busy = false
            }
        }
    }

    /** Loads fresh data after an action that worked. A failure here must not look like the action failed. */
    protected fun reload() {
        viewModelScope.launch {
            try {
                load()
            } catch (e: ApiException) {
                loadError = e.message
            }
        }
    }

    fun signOut() = app.signOut()
}

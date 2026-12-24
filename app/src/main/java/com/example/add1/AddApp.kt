package com.example.add1

import android.app.Application
import com.example.add1.data.Api
import com.example.add1.data.ApiException
import com.example.add1.data.Notifier
import com.example.add1.data.SessionStore
import com.example.add1.shared.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Creates the objects that the whole app shares. */
class AddApp : Application() {
    val store by lazy { SessionStore(this) }
    val api by lazy { Api(store) }
    val notifier by lazy { Notifier(this, api, store) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun signedIn(session: Session) {
        store.signIn(session)
        notifier.schedule()
    }

    /** Signs out on this phone straight away, then tells the server if it can be reached. */
    fun signOut() {
        val token = store.session.value?.token ?: return
        notifier.stop()
        store.signOut()
        scope.launch {
            try {
                api.signOut(token)
            } catch (_: ApiException) {
                // The session expires on the server by itself.
            }
        }
    }
}

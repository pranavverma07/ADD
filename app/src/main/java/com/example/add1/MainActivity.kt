package com.example.add1

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.add1.doctor.DoctorApp
import com.example.add1.doctor.DoctorViewModel
import com.example.add1.patient.PatientApp
import com.example.add1.patient.PatientViewModel
import com.example.add1.shared.Role
import com.example.add1.theme.AddTheme
import com.example.add1.ui.WelcomeApp

class MainActivity : ComponentActivity() {
    /** Set when a phone notification was tapped. */
    private var link by mutableStateOf<String?>(null)
    private val app get() = application as AddApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // After a rotation the intent is still the old one, and has already been handled.
        if (savedInstanceState == null) link = intent.getStringExtra(LINK)
        setContent { AddTheme { Root(app, link, onLinkOpened = { link = null }) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        link = intent.getStringExtra(LINK)
    }

    override fun onStart() {
        super.onStart()
        app.notifier.stopWatching()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) app.notifier.watch()
    }

    companion object {
        const val LINK = "link"
    }
}

/** Shows the sign-in screens, the patient app or the doctor app, depending on who is signed in. */
@Composable
private fun Root(app: AddApp, link: String?, onLinkOpened: () -> Unit) {
    val session = app.store.session.collectAsStateWithLifecycle().value
    // A new key per session, so that nothing of one person is ever shown to the next.
    key(session?.token) {
        when {
            session == null -> WelcomeApp(app)
            session.profile.role == Role.PATIENT -> PatientApp(
                viewModel(key = session.token, factory = viewModelFactory { initializer { PatientViewModel(app, session.profile) } }),
                link, onLinkOpened,
            )
            else -> DoctorApp(
                viewModel(key = session.token, factory = viewModelFactory { initializer { DoctorViewModel(app, session.profile) } }),
                link, onLinkOpened,
            )
        }
    }
}

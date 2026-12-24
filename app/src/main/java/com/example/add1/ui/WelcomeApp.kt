package com.example.add1.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.add1.AddApp
import com.example.add1.R
import com.example.add1.data.ApiException
import com.example.add1.data.serverAddress
import com.example.add1.shared.DoctorSignup
import com.example.add1.shared.Login
import com.example.add1.shared.PatientSignup
import com.example.add1.shared.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun WelcomeApp(app: AddApp) {
    val nav = rememberNavController()
    NavHost(nav, startDestination = "welcome") {
        composable("welcome") {
            WelcomeScreen(
                onRole = { nav.navigate("account/$it") { launchSingleTop = true } },
                onServer = { nav.navigate("server") { launchSingleTop = true } },
            )
        }
        composable("server") { ServerScreen(app) { nav.popBackStack() } }
        composable("account/{role}") { entry ->
            AccountScreen(app, Role.valueOf(entry.arguments!!.getString("role")!!), onBack = { nav.popBackStack() })
        }
    }
}

@Composable
private fun WelcomeScreen(onRole: (Role) -> Unit, onServer: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxSize()) {
        Column {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(28.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Image(painterResource(R.drawable.ic_capsule), contentDescription = null, Modifier.size(140.dp).offset(x = (-43).dp))
                Text("ADD", style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
                Gap()
                Text("See a doctor, get your prescription on your phone, and collect your medicines from a kiosk.")
            }
            Surface(color = MaterialTheme.colorScheme.background, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.padding(12.dp)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MainButton("I'm a patient") { onRole(Role.PATIENT) }
                    SecondButton("I'm a doctor", Modifier.fillMaxWidth()) { onRole(Role.DOCTOR) }
                    TextButton(onClick = onServer, Modifier.align(Alignment.CenterHorizontally)) { Text("Server address") }
                }
            }
        }
    }
}

@Composable
private fun ServerScreen(app: AddApp, onClose: () -> Unit) {
    var address by rememberSaveable { mutableStateOf(app.store.serverUrl) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun save() {
        if (checking || address.isBlank()) return
        checking = true
        error = null
        scope.launch(Dispatchers.Main.immediate) {
            try {
                val url = serverAddress(address)
                app.api.checkServer(url)
                app.store.serverUrl = url
                onClose()
            } catch (e: ApiException) {
                error = e.message
            } finally {
                checking = false
            }
        }
    }

    Screen("Server address", onBack = onClose) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("The ADD server prints its address when it starts. This phone must be on the same Wi-Fi.")
            Field("Address", address, { address = it }, keyboard = KeyboardType.Uri, imeAction = ImeAction.Done, onDone = ::save)
            error?.let { ErrorText(it) }
            MainButton("Save", enabled = address.isNotBlank(), busy = checking, onClick = ::save)
        }
    }
}

@Composable
private fun ErrorText(text: String) {
    Text(
        text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Sign in, or create an account. */
@Composable
private fun AccountScreen(app: AddApp, role: Role, onBack: () -> Unit) {
    val patient = role == Role.PATIENT
    var creating by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var registration by rememberSaveable { mutableStateOf("") }
    var specialization by rememberSaveable { mutableStateOf("") }
    var clinicCode by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (busy) return
        error = when {
            password.isEmpty() -> "Enter your password."
            creating && password != again -> "The two passwords are not the same."
            else -> null
        }
        if (error != null) return
        busy = true
        scope.launch(Dispatchers.Main.immediate) {
            try {
                val session = when {
                    !creating -> app.api.signIn(role, Login(if (patient) phone else registration, password))
                    patient -> app.api.signUp(PatientSignup(name, phone, password))
                    else -> app.api.signUp(DoctorSignup(name, registration, specialization, clinicCode, password))
                }
                app.signedIn(session)
            } catch (e: ApiException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }

    Screen(if (creating) "Create account" else "Sign in", if (patient) "Patient" else "Doctor", onBack) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (creating) Field("Full name", name, { name = it })
            if (patient) {
                if (creating) {
                    Field("Mobile number", phone, { phone = it }, keyboard = KeyboardType.Phone)
                } else {
                    Field("Mobile number or patient ID", phone, { phone = it }, keyboard = KeyboardType.Phone)
                }
            } else {
                Field("Registration number", registration, { registration = it })
                if (creating) {
                    Field("Specialisation", specialization, { specialization = it })
                    Field("Clinic code", clinicCode, { clinicCode = it }, hint = "Your clinic gives you this, so only real doctors can prescribe.")
                }
            }
            Field(
                "Password", password, { password = it }, secret = true, hint = if (creating) "At least 8 characters" else null,
                imeAction = if (creating) ImeAction.Next else ImeAction.Done, onDone = ::submit,
            )
            if (creating) {
                Field("Repeat password", again, { again = it }, secret = true, imeAction = ImeAction.Done, onDone = ::submit)
            }
            error?.let { ErrorText(it) }
            Gap()
            MainButton(if (creating) "Create account" else "Sign in", busy = busy, onClick = ::submit)
            Row(Modifier.align(Alignment.CenterHorizontally)) {
                TextButton(onClick = { creating = !creating; error = null }) {
                    Text(if (creating) "I already have an account" else "Create a new account")
                }
            }
        }
    }
}

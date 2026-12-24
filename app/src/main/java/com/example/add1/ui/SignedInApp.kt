package com.example.add1.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.add1.AddApp
import com.example.add1.R
import com.example.add1.shared.Role
import com.example.add1.theme.Coral
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

class Tab(val route: String, val label: String, val icon: @Composable () -> Painter)

/**
 * The frame around both sides of the app: bottom tabs, messages, notifications and profile.
 * [link] is what a tapped phone notification wants to open, for example "prescription/3".
 */
@Composable
fun SignedInApp(
    viewModel: AccountViewModel,
    tabs: List<Tab>,
    link: String?,
    onLinkOpened: () -> Unit,
    screens: NavGraphBuilder.(NavController) -> Unit,
) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val lifecycle = LocalLifecycleOwner.current

    LaunchedEffect(viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.refresh()
            while (true) {
                delay(5_000)
                viewModel.poll()
            }
        }
    }
    LaunchedEffect(viewModel.message) {
        viewModel.message?.let {
            snackbar.showSnackbar(it, withDismissAction = true)
            viewModel.message = null
        }
    }
    LaunchedEffect(link) {
        if (link != null) {
            // When a notification starts the app, the first screen has to exist before another can open.
            nav.currentBackStackEntryFlow.first()
            nav.open(link)
            onLinkOpened()
        }
    }
    AskForNotifications()

    val current = nav.currentBackStackEntryAsState().value?.destination?.route
    Scaffold(
        bottomBar = {
            if (tabs.any { it.route == current }) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = tab.route == current,
                            onClick = { nav.openTab(tab.route) },
                            icon = { Icon(tab.icon(), contentDescription = null) },
                            label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            NavHost(nav, startDestination = tabs.first().route) {
                screens(nav)
                composable("notifications") { NotificationsScreen(viewModel, nav) }
                composable("profile") { ProfileScreen(viewModel, onBack = { nav.popBackStack() }) }
            }
            // Above the main button of a screen, which must stay visible.
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp))
        }
    }
}

/** Back from any tab leads to the first tab, and back from there leaves the app. */
fun NavController.openTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id)
    launchSingleTop = true
}

/** Opens the screen behind a notification. */
private fun NavController.open(link: String) {
    if (link == "visits" || link == "appointments") openTab("visits") else navigate(link) { launchSingleTop = true }
}

/** Android 13 and newer only show notifications after the user says yes. */
@Composable
private fun AskForNotifications() {
    if (Build.VERSION.SDK_INT < 33) return
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!asked) {
            asked = true
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

/** The bell and the person in the header of the first tab. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeaderActions(viewModel: AccountViewModel, nav: NavController) {
    Box {
        IconButton(onClick = { nav.navigate("notifications") }) {
            Icon(Icons.Filled.Notifications, contentDescription = "Notifications, ${viewModel.unread} unread")
        }
        if (viewModel.unread > 0) {
            Badge(
                Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp).clearAndSetSemantics {},
                containerColor = Coral, contentColor = MaterialTheme.colorScheme.onSurface,
            ) { Text("${viewModel.unread}") }
        }
    }
    IconButton(onClick = { nav.navigate("profile") }) { Icon(Icons.Filled.Person, contentDescription = "Profile") }
}

@Composable
private fun NotificationsScreen(viewModel: AccountViewModel, nav: NavController) {
    // Remember what was new when the screen opened, because opening it marks everything as read.
    val newOnes = remember { viewModel.notifications.filter { !it.read }.map { it.id }.toSet() }
    LaunchedEffect(viewModel.unread) { viewModel.markAllRead() }

    Screen("Notifications", onBack = { nav.popBackStack() }) {
        ScreenList {
            if (viewModel.notifications.isEmpty()) {
                item { Empty(R.drawable.ic_visit, "Nothing yet", "Appointments, prescriptions and pickups show up here.") }
            }
            items(viewModel.notifications, key = { it.id }) { notification ->
                val icon = when (notification.link.substringBefore("/")) {
                    "prescription" -> R.drawable.ic_prescription
                    "order" -> R.drawable.ic_bag
                    else -> R.drawable.ic_visit
                }
                Card(onClick = { nav.open(notification.link) }, picture = { Symbol(icon) }) {
                    if (notification.id in newOnes) StatusTag("New", Tone.ATTENTION)
                    Text(notification.title, style = MaterialTheme.typography.titleMedium)
                    Text(notification.body, style = MaterialTheme.typography.bodyMedium)
                    Note(dayAndTime(notification.createdAt))
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(viewModel: AccountViewModel, onBack: () -> Unit) {
    val profile = viewModel.profile
    val app = LocalContext.current.applicationContext as AddApp
    var leaving by remember { mutableStateOf(false) }
    Screen("Profile", onBack = onBack) {
        ScreenList {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Avatar(profile.name, 88.dp)
                    Text(profile.name, style = MaterialTheme.typography.headlineSmall)
                }
            }
            item {
                Card {
                    if (profile.role == Role.PATIENT) {
                        Line("Patient ID", profile.code)
                        Line("Phone", profile.phone)
                    } else {
                        Line("Registration", profile.code)
                        Line("Specialisation", profile.specialization)
                    }
                }
            }
            if (profile.role == Role.PATIENT) {
                item { Note("You can sign in with your patient ID or your phone number. A clinic may ask for your ID when you walk in.") }
            }
            item { Note("Connected to ${app.store.serverUrl}") }
            item { SecondButton("Sign out", Modifier.fillMaxWidth()) { leaving = true } }
        }
    }
    if (leaving) {
        ConfirmDialog(
            "Sign out?", "This phone will stop getting your notifications.", "Sign out", "Stay",
            onDismiss = { leaving = false }, onConfirm = viewModel::signOut,
        )
    }
}

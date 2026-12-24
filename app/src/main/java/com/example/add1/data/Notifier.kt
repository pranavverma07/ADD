package com.example.add1.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.add1.AddApp
import com.example.add1.MainActivity
import com.example.add1.R
import com.example.add1.shared.Notification
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

/**
 * Fetches notifications from the server and shows new ones on the phone.
 *
 * There is no Firebase project behind the app, so the server cannot push. Instead the app asks:
 *  - every 5 seconds while it is open (see SignedInApp)
 *  - every 10 seconds for the first 9 minutes after it is closed ([watch])
 *  - about every 15 minutes after that ([schedule]), the most often Android allows
 */
class Notifier(private val context: Context, private val api: Api, private val store: SessionStore) {
    private val oneAtATime = Mutex()
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    suspend fun sync(): List<Notification> = oneAtATime.withLock {
        val session = store.session.value ?: return emptyList()
        val all = api.notifications()
        // Somebody may have signed out or switched account while we were waiting for the answer.
        if (store.session.value?.token != session.token) return emptyList()
        all.filter { !it.read && it.id > store.lastNotified }.sortedBy { it.id }.forEach(::show)
        all.maxOfOrNull { it.id }?.let { store.lastNotified = maxOf(it, store.lastNotified) }
        all
    }

    private fun show(notification: Notification) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Appointments and medicines", NotificationManager.IMPORTANCE_HIGH),
        )
        val allowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!allowed) return
        val open = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.LINK, notification.link)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        manager.notify(
            notification.id,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_medicines)
                .setColor(context.getColor(R.color.teal))
                .setContentTitle(notification.title)
                .setContentText(notification.body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(notification.body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                // Health information: a locked phone only says that there is a notification.
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setContentIntent(
                    PendingIntent.getActivity(
                        context, notification.id, open,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
                .build(),
        )
    }

    fun schedule() {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "sync", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<NotificationWorker>(15, TimeUnit.MINUTES).setConstraints(online).build(),
        )
    }

    fun watch() {
        if (store.session.value == null) return
        WorkManager.getInstance(context).enqueueUniqueWork(
            "watch", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<NotificationWorker>()
                .setInputData(workDataOf(NotificationWorker.WATCH to true))
                .setConstraints(online)
                .build(),
        )
    }

    fun stopWatching() {
        WorkManager.getInstance(context).cancelUniqueWork("watch")
    }

    fun stop() {
        stopWatching()
        WorkManager.getInstance(context).cancelUniqueWork("sync")
        NotificationManagerCompat.from(context).cancelAll()
    }

    private companion object {
        const val CHANNEL = "updates"
    }
}

class NotificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as AddApp
        // Android stops a worker after 10 minutes, so watching ends just before that.
        val rounds = if (inputData.getBoolean(WATCH, false)) 54 else 1
        repeat(rounds) { round ->
            if (round > 0) delay(10_000)
            if (app.store.session.value == null) return Result.success()
            try {
                app.notifier.sync()
            } catch (_: ApiException) {
                // The server is away for a moment. The next round tries again.
            }
        }
        return Result.success()
    }

    companion object {
        const val WATCH = "watch"
    }
}

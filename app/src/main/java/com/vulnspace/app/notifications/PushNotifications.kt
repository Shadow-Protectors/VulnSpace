package com.vulnspace.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.vulnspace.app.data.supabase.SupabaseApi
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.*

object PushNotifications {
    data class Target(val notificationId: String, val contentId: String?, val userId: String)
    val pending = kotlinx.coroutines.flow.MutableStateFlow<Target?>(null)
    fun open(intent: android.content.Intent?) {
        val id = intent?.getStringExtra("notification_id") ?: return
        val user = intent.getStringExtra("recipient_user_id") ?: return
        val content = intent.getStringExtra("content_id")?.takeIf { runCatching { java.util.UUID.fromString(it) }.isSuccess }
        if (runCatching { java.util.UUID.fromString(id) }.isSuccess) pending.value = Target(id, content, user)
    }
    const val CHANNEL = "community_alerts"
    fun prefs(context: Context) = context.getSharedPreferences("push_session", Context.MODE_PRIVATE)
    fun configured(context: Context) = FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
    fun channel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val chan = NotificationChannel(CHANNEL, "Community alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Community event reminders, deadlines, and updates"
                enableLights(true)
                enableVibration(true)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(chan)
        }
    }
    fun bind(context: Context, userId: String) {
        prefs(context).edit().putString("user_id", userId).apply()
        channel(context)
        if (configured(context)) WorkManager.getInstance(context).enqueueUniqueWork("register-push", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<PushRegistrationWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }
    suspend fun unbind(context: Context) {
        pending.value = null
        prefs(context).edit().remove("user_id").apply()
        WorkManager.getInstance(context).cancelUniqueWork("register-push")
        NotificationManagerCompat.from(context).cancelAll()
        val token = prefs(context).getString("token", null) ?: return
        try { SupabaseApi.client.postgrest["device_tokens"].delete { filter { eq("fcm_token", token) } } } catch (_: Exception) { }
    }
}

class PushRegistrationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            SupabaseApi.client.auth.awaitInitialization()
            val user = SupabaseApi.client.auth.currentUserOrNull()?.id ?: return Result.success()
            val prefs = PushNotifications.prefs(applicationContext)
            if (prefs.getString("user_id", null) != user || !PushNotifications.configured(applicationContext)) return Result.success()
            val token = FirebaseMessaging.getInstance().token.await()
            if (prefs.getString("user_id", null) != user) return Result.success()
            val previous = prefs.getString("token", null)
            SupabaseApi.client.postgrest.rpc("register_device_token", buildJsonObject { put("p_token", token) })
            if (previous != null && previous != token) SupabaseApi.client.postgrest["device_tokens"].delete { filter { eq("fcm_token", previous) } }
            prefs.edit().putString("token", token).apply()
            Result.success()
        } catch (_: Exception) { if (runAttemptCount < 8) Result.retry() else Result.failure() }
    }
}

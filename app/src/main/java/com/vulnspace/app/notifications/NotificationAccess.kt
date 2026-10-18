package com.vulnspace.app.notifications

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vulnspace.app.data.supabase.SupabaseApi
import io.github.jan.supabase.gotrue.auth

@Composable
fun NotificationAccess() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    val owner = LocalLifecycleOwner.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        enabled = it
        SupabaseApi.client.auth.currentUserOrNull()?.id?.let { uid -> PushNotifications.bind(context, uid) }
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) enabled = NotificationManagerCompat.from(context).areNotificationsEnabled() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    if (!PushNotifications.configured(context)) {
        Text("Phone notifications are not available yet. Reminders appear in Alerts.", style = MaterialTheme.typography.bodySmall)
    } else {
        TextButton(onClick = {
            if (Build.VERSION.SDK_INT >= 33 && !enabled && !PushNotifications.prefs(context).getBoolean("permission_requested", false)) {
                PushNotifications.prefs(context).edit().putBoolean("permission_requested", true).apply()
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else if (Build.VERSION.SDK_INT >= 26) context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            else context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")))
        }) { Text(if (enabled) "Phone notification settings" else "Enable phone notifications") }
    }
}

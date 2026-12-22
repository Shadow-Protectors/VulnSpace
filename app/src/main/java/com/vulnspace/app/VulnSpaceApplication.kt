package com.vulnspace.app

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.OnDeviceModelStatus
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class VulnSpaceApplication : Application() {
    @OptIn(PublicPreviewAPI::class)
    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.initializeApp(this) == null) return
        installAppCheck()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val extension = Firebase.ai(backend = GenerativeBackend.googleAI())
                    .generativeModel(
                        modelName = BuildConfig.AI_CLOUD_MODEL,
                        onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE)
                    )
                    .onDeviceExtension
                if (extension?.checkStatus() == OnDeviceModelStatus.DOWNLOADABLE) {
                    extension.download().collect {}
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Local model preparation is optional. The SDK can still use cloud inference.
            }
        }
    }
}

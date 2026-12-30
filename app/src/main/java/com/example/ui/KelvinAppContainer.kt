package com.example.ui

import android.content.Context
import com.example.data.device.DeviceTelemetryMonitor
import com.example.data.local.KelvinDatabase
import com.example.data.local.KelvinPreferences
import com.example.data.remote.InferenceRouter
import com.example.data.remote.ModelDownloadManager
import com.example.data.security.SecureKeyVault
import com.example.data.sync.CloudSyncRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class KelvinAppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: KelvinDatabase = KelvinDatabase.getInstance(appContext)
    val dao = database.dao()
    val preferences = KelvinPreferences(appContext)
    val keyVault = SecureKeyVault(appContext)
    val telemetryMonitor = DeviceTelemetryMonitor(appContext)
    val inferenceRouter = InferenceRouter(keyVault)
    val downloadManager = ModelDownloadManager(dao, keyVault, telemetryMonitor, appScope)
    val cloudSyncRepository = CloudSyncRepository(appContext, dao)
    val sandboxEngine = com.example.data.sandbox.SandboxEngine(appContext)
}

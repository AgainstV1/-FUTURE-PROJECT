package com.example.data.sync

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Guards optional Firebase/Cloud Sync access so Kelvin runs cleanly in local-only builds
 * where google-services.json is absent and the default FirebaseApp is not initialized.
 */
fun isFirebaseInitialized(context: Context? = null): Boolean = runCatching {
    if (context != null) {
        FirebaseApp.getApps(context.applicationContext).isNotEmpty()
    } else {
        FirebaseApp.getInstance()
        true
    }
}.getOrDefault(false)

fun firebaseAuthOrNull(context: Context? = null): FirebaseAuth? {
    if (!isFirebaseInitialized(context)) return null
    return runCatching { Firebase.auth }.getOrNull()
}

fun currentFirebaseUserOrNull(context: Context? = null): FirebaseUser? =
    firebaseAuthOrNull(context)?.currentUser

fun currentFirebaseEmailOrNull(context: Context? = null): String? =
    currentFirebaseUserOrNull(context)?.email

fun firebaseFirestoreOrNull(context: Context): FirebaseFirestore? {
    val appContext = context.applicationContext
    if (!isFirebaseInitialized(appContext)) return null
    return runCatching {
        val databaseId = appContext.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(databaseId)
    }.getOrNull()
}

package com.example.auth

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val TAG = "FirebaseAvailability"

/**
 * Safely checks whether Firebase has been initialized (or can be initialized from
 * generated google-services.json resources). Never throws when CI or local builds
 * omit google-services.json.
 */
fun isFirebaseAvailable(context: Context): Boolean {
    val appContext = context.applicationContext ?: context
    return try {
        if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            true
        } else {
            FirebaseApp.initializeApp(appContext) != null
        }
    } catch (e: Exception) {
        Log.w(TAG, "Firebase is not configured in this build: ${e.message}")
        false
    }
}

/**
 * Returns the default [FirebaseAuth] instance if Firebase is configured, or null safely.
 */
fun getFirebaseAuthOrNull(context: Context): FirebaseAuth? {
    if (!isFirebaseAvailable(context)) return null
    return try {
        Firebase.auth
    } catch (e: Exception) {
        Log.w(TAG, "Unable to access FirebaseAuth: ${e.message}")
        null
    }
}

/**
 * Resolves the configured Firestore database ID resource without throwing if absent.
 */
@Suppress("DiscouragedApi")
fun resolveFirestoreDatabaseId(context: Context): String {
    val resId = context.resources.getIdentifier(
        "firestore_database_id",
        "string",
        context.packageName
    )
    if (resId == 0) return ""
    return try {
        context.getString(resId).trim()
    } catch (_: Exception) {
        ""
    }
}

/**
 * Safely initializes [FirebaseFirestore] using the named database ID resource, or returns null.
 */
fun getFirebaseFirestoreOrNull(context: Context): FirebaseFirestore? {
    if (!isFirebaseAvailable(context)) return null
    val databaseId = resolveFirestoreDatabaseId(context)
    if (databaseId.isEmpty()) {
        Log.w(TAG, "firestore_database_id string resource is missing")
        return null
    }
    return try {
        FirebaseFirestore.getInstance(databaseId)
    } catch (e: Exception) {
        Log.w(TAG, "Unable to initialize FirebaseFirestore: ${e.message}")
        null
    }
}

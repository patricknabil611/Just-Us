package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

/**
 * Provides the provisioned named Firestore database instance with persistent offline cache
 * explicitly enabled using the database ID from R.string.firestore_database_id.
 */
object FirestoreProvider {

    private const val TAG = "FirestoreProvider"

    @Volatile
    private var configuredDbId: String? = null

    fun getDatabase(context: Context): FirebaseFirestore {
        val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(databaseId)
        if (configuredDbId != databaseId) {
            synchronized(this) {
                if (configuredDbId != databaseId) {
                    try {
                        db.firestoreSettings = firestoreSettings {
                            setLocalCacheSettings(persistentCacheSettings {})
                        }
                    } catch (e: IllegalStateException) {
                        // Firestore instance already started; persistent cache is active by default on Android.
                        Log.d(TAG, "Firestore settings already initialized for $databaseId")
                    }
                    configuredDbId = databaseId
                }
            }
        }
        return db
    }
}

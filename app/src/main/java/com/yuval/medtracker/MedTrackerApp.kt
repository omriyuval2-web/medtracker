package com.yuval.medtracker

import android.app.Application
import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestore
import com.yuval.medtracker.notify.NotificationCenter

class MedTrackerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Keep a full copy of the household's data on the phone so recording works offline.
        Firebase.firestore.firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(
                PersistentCacheSettings.newBuilder().setSizeBytes(100L * 1024 * 1024).build(),
            )
            .build()
        ensureSetUp(this)
    }

    companion object {
        /** Notification channels (safe to call more than once). */
        fun ensureSetUp(context: Context) = NotificationCenter.createChannels(context.applicationContext)
    }
}

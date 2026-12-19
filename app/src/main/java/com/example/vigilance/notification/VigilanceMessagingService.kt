package com.example.vigilance.notification

import android.util.Log
import com.example.vigilance.worker.VigilanceSyncWorker
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Réception uniquement de signaux génériques publics ("VIGILANCE_SYNC") via topic.
 * Aucun traitement personnel ni identifiant patient n'est jamais transmis par FCM.
 */
class VigilanceMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val signalType = message.data["type"]
        if (signalType == "VIGILANCE_SYNC") {
            VigilanceSyncWorker.enqueueImmediateSync(applicationContext)
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM token rafraîchi, réabonnement au topic public.")
        subscribeToPublicVigilanceTopic()
    }

    companion object {
        private const val TAG = "VigilanceFCM"
        const val PUBLIC_TOPIC = "medisnap_vigilance_public"

        fun subscribeToPublicVigilanceTopic() {
            runCatching {
                FirebaseMessaging.getInstance().subscribeToTopic(PUBLIC_TOPIC)
            }
        }
    }
}

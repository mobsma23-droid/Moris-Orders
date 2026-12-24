package com.example.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.model.NotificationImportStatus
import com.example.util.WhatsAppCapturePrefs
import com.example.util.WhatsAppOrderParser
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Listens strictly to WhatsApp (com.whatsapp) and WhatsApp Business (com.whatsapp.w4b)
 * notifications when the signed-in user is an active Seller with capture unpaused.
 * Detected order candidates are saved as DRAFT_REVIEW documents inside
 * shops/{shopId}/notificationImports for manual approval in the WhatsApp Inbox.
 */
class WhatsAppOrderListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg != WHATSAPP_PACKAGE && pkg != WHATSAPP_BUSINESS_PACKAGE) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0) return

        val session = WhatsAppCapturePrefs.getSession(this)
        if (!session.isSeller || session.isCapturePaused) return
        if (session.ownerUid.isBlank() || session.activeShopId.isBlank()) return

        val currentUid = Firebase.auth.currentUser?.uid
        if (currentUid != session.ownerUid) return

        val extras = notification.extras ?: return
        val isGroup = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        val sender = extractSender(extras, isGroup) ?: return
        val text = extractMessageText(notification) ?: return

        val parsed = WhatsAppOrderParser.parse(
            senderName = sender,
            rawMessage = text,
            sourcePackage = pkg,
            receivedAtMillis = sbn.postTime
        )
        if (!parsed.isOrderCandidate) return
        if (WhatsAppCapturePrefs.hasRecentHash(this, parsed.dedupHash)) return

        serviceScope.launch {
            saveImportIfAbsent(
                shopId = session.activeShopId,
                ownerUid = session.ownerUid,
                parsed = parsed
            )
        }
    }

    private fun extractSender(extras: android.os.Bundle, isGroup: Boolean): String? {
        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim()
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        val candidate = if (isGroup) {
            // In group chats, ignore noisy summary titles unless a specific sender title is present
            if (!title.isNullOrBlank() && title != convTitle) title else return null
        } else {
            title ?: convTitle
        }
        return candidate?.takeIf { it.isNotBlank() }
    }

    private fun extractMessageText(notification: Notification): String? {
        val extras = notification.extras ?: return null
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
        if (!lines.isNullOrEmpty()) {
            return lines.takeLast(5).joinToString("\n")
        }
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        if (!bigText.isNullOrEmpty()) return bigText

        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        val messages = style?.messages
            ?.mapNotNull { it.text?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
        if (!messages.isNullOrEmpty()) {
            return messages.takeLast(5).joinToString("\n")
        }
        return extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private suspend fun saveImportIfAbsent(
        shopId: String,
        ownerUid: String,
        parsed: com.example.util.ParsedWhatsAppOrder
    ) {
        try {
            val databaseId = getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            val docRef = db.collection("shops")
                .document(shopId)
                .collection("notificationImports")
                .document(parsed.dedupHash)

            // Do not overwrite an already-captured, approved, or dismissed draft
            val existing = docRef.get().await()
            if (existing.exists()) {
                WhatsAppCapturePrefs.recordHash(this, parsed.dedupHash, parsed.receivedAtMillis)
                return
            }

            val payload = hashMapOf<String, Any>(
                "shopId" to shopId,
                "ownerUid" to ownerUid,
                "sourcePackage" to parsed.sourcePackage,
                "dedupHash" to parsed.dedupHash,
                "senderName" to parsed.senderName,
                "rawMessage" to parsed.rawMessage,
                "parsedPhone" to parsed.parsedPhone,
                "parsedArea" to parsed.parsedArea,
                "parsedItems" to parsed.parsedItems,
                "parsedAmountRs" to parsed.parsedAmountRs,
                "orderSignalScore" to parsed.orderSignalScore,
                "signalReasons" to parsed.signalReasons,
                "status" to NotificationImportStatus.DRAFT_REVIEW.name,
                "source" to "whatsapp_notification",
                "receivedAtMillis" to parsed.receivedAtMillis,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            WhatsAppCapturePrefs.recordHash(this, parsed.dedupHash, parsed.receivedAtMillis)
            Log.d(TAG, "Captured WhatsApp order draft ${parsed.dedupHash} (score=${parsed.orderSignalScore})")
        } catch (e: Exception) {
            Log.w(TAG, "Failed saving WhatsApp notification import", e)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "WhatsAppOrderListener"
        const val WHATSAPP_PACKAGE = "com.whatsapp"
        const val WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b"
    }
}

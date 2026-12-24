package com.example.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import com.example.service.WhatsAppOrderListenerService

data class SellerCaptureSession(
    val isSeller: Boolean,
    val ownerUid: String,
    val activeShopId: String,
    val isCapturePaused: Boolean
)

object WhatsAppCapturePrefs {
    private const val PREFS_NAME = "moris_wa_capture"
    private const val KEY_IS_SELLER = "is_seller"
    private const val KEY_OWNER_UID = "owner_uid"
    private const val KEY_ACTIVE_SHOP_ID = "active_shop_id"
    private const val KEY_PAUSED = "is_paused"
    private const val KEY_RECENT_HASHES = "recent_hashes_csv"
    private const val KEY_LAST_CAPTURE_MILLIS = "last_capture_millis"
    private const val MAX_RECENT_HASHES = 100

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun syncSellerSession(
        context: Context,
        isSeller: Boolean,
        ownerUid: String,
        activeShopId: String
    ) {
        prefs(context).edit()
            .putBoolean(KEY_IS_SELLER, isSeller)
            .putString(KEY_OWNER_UID, ownerUid)
            .putString(KEY_ACTIVE_SHOP_ID, activeShopId)
            .apply()
    }

    fun clearSession(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_IS_SELLER, false)
            .putString(KEY_OWNER_UID, "")
            .putString(KEY_ACTIVE_SHOP_ID, "")
            .apply()
    }

    fun getSession(context: Context): SellerCaptureSession {
        val p = prefs(context)
        return SellerCaptureSession(
            isSeller = p.getBoolean(KEY_IS_SELLER, false),
            ownerUid = p.getString(KEY_OWNER_UID, "").orEmpty(),
            activeShopId = p.getString(KEY_ACTIVE_SHOP_ID, "").orEmpty(),
            isCapturePaused = p.getBoolean(KEY_PAUSED, false)
        )
    }

    fun isPaused(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PAUSED, false)

    fun setPaused(context: Context, paused: Boolean) {
        prefs(context).edit().putBoolean(KEY_PAUSED, paused).apply()
    }

    fun hasRecentHash(context: Context, hash: String): Boolean {
        val raw = prefs(context).getString(KEY_RECENT_HASHES, "").orEmpty()
        if (raw.isEmpty()) return false
        return raw.split(",").contains(hash)
    }

    fun recordHash(context: Context, hash: String, capturedAtMillis: Long) {
        val p = prefs(context)
        val existing = p.getString(KEY_RECENT_HASHES, "").orEmpty()
            .split(",")
            .filter { it.isNotBlank() && it != hash }
            .toMutableList()
        existing.add(hash)
        val trimmed = if (existing.size > MAX_RECENT_HASHES) {
            existing.takeLast(MAX_RECENT_HASHES)
        } else {
            existing
        }
        p.edit()
            .putString(KEY_RECENT_HASHES, trimmed.joinToString(","))
            .putLong(KEY_LAST_CAPTURE_MILLIS, capturedAtMillis)
            .apply()
    }

    fun lastCaptureMillis(context: Context): Long =
        prefs(context).getLong(KEY_LAST_CAPTURE_MILLIS, 0L)

    fun isNotificationListenerEnabled(context: Context): Boolean {
        return try {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            val expected = ComponentName(context, WhatsAppOrderListenerService::class.java)
            enabled.split(":").any { flat ->
                ComponentName.unflattenFromString(flat) == expected
            }
        } catch (_: Exception) {
            false
        }
    }

    fun openNotificationListenerSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Open Settings > Apps > Special app access > Notification access",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

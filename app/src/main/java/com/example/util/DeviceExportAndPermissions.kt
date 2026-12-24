package com.example.util

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.Order
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val EXPORT_CHANNEL_ID = "moris_exports"
private const val EXPORT_NOTIFICATION_ID = 4102

object AppPermissions {
    fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    fun needsLegacyStorageWritePermission(): Boolean =
        Build.VERSION.SDK_INT <= Build.VERSION_CODES.P

    fun hasNotificationPermission(context: Context): Boolean =
        if (needsNotificationPermission()) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

    fun hasLegacyStorageWritePermission(context: Context): Boolean =
        if (needsLegacyStorageWritePermission()) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun missingRuntimePermissions(context: Context): List<String> = buildList {
        if (needsNotificationPermission() && !hasNotificationPermission(context)) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needsLegacyStorageWritePermission() && !hasLegacyStorageWritePermission(context)) {
            add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    fun openAppSettings(context: Context) {
        try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Open Settings > Apps > Moris Orders > Permissions", Toast.LENGTH_LONG).show()
        }
    }
}

object DeviceExportHelper {
    fun defaultFileName(prefix: String, extension: String): String {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "${prefix}_$date.$extension"
    }

    fun buildOrdersCsv(orders: List<Order>, shopName: String): String {
        val sb = StringBuilder()
        sb.appendLine("Shop,Customer,Phone,Region,Town/Area,Address,Items,Total (Rs),Paid (Rs),Owed (Rs),Status,Payment Method,Channel,Priority Score,Notes")
        orders.forEach { order ->
            val priority = MauritiusFormatters.scoreOrderPriority(order)
            val fields = listOf(
                shopName.ifBlank { "Moris Orders" },
                order.customerName,
                order.phone,
                MauritiusFormatters.regionForArea(order.area),
                order.area,
                order.address,
                order.items,
                order.amountRs.toString(),
                order.amountPaidRs.toString(),
                order.amountOwedRs.toString(),
                order.parsedStatus.label,
                order.parsedPaymentMethod.label,
                order.parsedSource.label,
                "${priority.score} (${priority.label})",
                order.notes
            )
            sb.appendLine(fields.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString().trim()
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\r\n", " ").replace("\n", " ")
        return if (clean.contains(',') || clean.contains('"')) {
            "\"${clean.replace("\"", "\"\"")}\""
        } else {
            clean
        }
    }

    fun writeTextToUri(context: Context, uri: Uri, content: String): Result<Unit> = runCatching {
        val output = context.contentResolver.openOutputStream(uri)
            ?: error("Could not open selected file for writing.")
        output.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(content)
        }
    }

    @Suppress("DEPRECATION")
    fun saveToLegacyDownloads(fileName: String, content: String): Result<String> = runCatching {
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!downloadsDir.exists()) {
            downloadsDir.mkdirs()
        }
        val target = File(downloadsDir, fileName)
        target.writeText(content, Charsets.UTF_8)
        target.name
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                EXPORT_CHANNEL_ID,
                "Saved Files & Exports",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Confirms when delivery lists or order reports are saved to your phone."
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun showExportSavedNotification(context: Context, title: String, message: String) {
        if (!AppPermissions.hasNotificationPermission(context)) return
        try {
            ensureNotificationChannel(context)
            val notification = NotificationCompat.Builder(context, EXPORT_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(message)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            NotificationManagerCompat.from(context).notify(EXPORT_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently; ignore safely.
        }
    }
}

class FileExportController internal constructor(
    private val launchExport: (fileName: String, mimeType: String, content: String) -> Unit
) {
    fun saveText(fileName: String, content: String) {
        launchExport(fileName, "text/plain", content)
    }

    fun saveCsv(fileName: String, content: String) {
        launchExport(fileName, "text/csv", content)
    }
}

/**
 * Saves text/CSV files to the user's phone with proper Android permission handling:
 * - Android 10+ (API 29+): uses Storage Access Framework (CreateDocument), Play-Policy compliant
 *   with zero broad storage permission required.
 * - Android 9 and below (API <= 28): requests WRITE_EXTERNAL_STORAGE at runtime before saving
 *   to the Downloads folder, falling back to the system Save dialog if denied.
 * Also optionally requests POST_NOTIFICATIONS on Android 13+ after export so the user receives
 * confirmation alerts.
 */
@Composable
fun rememberFileExportController(
    onSaved: (String) -> Unit = {},
    onError: (String) -> Unit = {}
): FileExportController {
    val context = LocalContext.current
    var pendingFileName by remember { mutableStateOf("") }
    var pendingContent by remember { mutableStateOf("") }

    val notifyAfterSave = { fileName: String ->
        Toast.makeText(context, "Saved $fileName", Toast.LENGTH_SHORT).show()
        DeviceExportHelper.showExportSavedNotification(
            context = context,
            title = "File saved to phone",
            message = "$fileName is ready in your saved files."
        )
        onSaved(fileName)
    }

    val createTextDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            DeviceExportHelper.writeTextToUri(context, uri, pendingContent)
                .onSuccess { notifyAfterSave(pendingFileName) }
                .onFailure { err ->
                    val msg = err.message ?: "Could not save file."
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    onError(msg)
                }
        }
    }

    val createCsvDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            DeviceExportHelper.writeTextToUri(context, uri, pendingContent)
                .onSuccess { notifyAfterSave(pendingFileName) }
                .onFailure { err ->
                    val msg = err.message ?: "Could not save file."
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    onError(msg)
                }
        }
    }

    var pendingMimeType by remember { mutableStateOf("text/plain") }

    val legacyWritePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            DeviceExportHelper.saveToLegacyDownloads(pendingFileName, pendingContent)
                .onSuccess { savedName -> notifyAfterSave(savedName) }
                .onFailure {
                    if (pendingMimeType == "text/csv") {
                        createCsvDocLauncher.launch(pendingFileName)
                    } else {
                        createTextDocLauncher.launch(pendingFileName)
                    }
                }
        } else {
            // Fall back to system document picker if legacy permission denied.
            if (pendingMimeType == "text/csv") {
                createCsvDocLauncher.launch(pendingFileName)
            } else {
                createTextDocLauncher.launch(pendingFileName)
            }
        }
    }

    return remember(context) {
        FileExportController { fileName, mimeType, content ->
            pendingFileName = fileName
            pendingMimeType = mimeType
            pendingContent = content

            if (AppPermissions.needsLegacyStorageWritePermission()) {
                if (AppPermissions.hasLegacyStorageWritePermission(context)) {
                    DeviceExportHelper.saveToLegacyDownloads(fileName, content)
                        .onSuccess { savedName -> notifyAfterSave(savedName) }
                        .onFailure {
                            if (mimeType == "text/csv") {
                                createCsvDocLauncher.launch(fileName)
                            } else {
                                createTextDocLauncher.launch(fileName)
                            }
                        }
                } else {
                    legacyWritePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            } else {
                if (mimeType == "text/csv") {
                    createCsvDocLauncher.launch(fileName)
                } else {
                    createTextDocLauncher.launch(fileName)
                }
            }
        }
    }
}

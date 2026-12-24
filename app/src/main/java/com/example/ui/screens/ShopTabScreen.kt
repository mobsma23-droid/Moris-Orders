package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PauseCircleOutline
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.model.Order
import com.example.model.SellerProfile
import com.example.model.Shop
import com.example.model.ShopCustomer
import com.example.ui.theme.AmberTertiaryContainerLight
import com.example.ui.theme.AmberTertiaryLight
import com.example.ui.theme.OnWhatsAppGreenContainer
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.theme.WhatsAppGreenContainer
import com.example.ui.viewmodel.UiState
import com.example.util.AppPermissions
import com.example.util.DeviceExportHelper
import com.example.util.ExternalActions
import com.example.util.MauritiusFormatters
import com.example.util.WhatsAppCapturePrefs
import com.example.util.rememberFileExportController
import java.util.Date

@Composable
fun ShopTabScreen(
    userDisplayName: String,
    userEmail: String,
    profile: SellerProfile,
    activeShop: Shop?,
    orders: List<Order>,
    customersState: UiState<List<ShopCustomer>>,
    pendingImportsCount: Int,
    isSaving: Boolean,
    onOpenWhatsAppInbox: () -> Unit,
    onSaveProfile: (shopName: String, sellerPhone: String, juiceNumber: String) -> Unit,
    onRemoveCustomer: (ShopCustomer) -> Unit,
    onSwitchToCustomer: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val fileExporter = rememberFileExportController()
    var hasNotificationPermission by remember { mutableStateOf(AppPermissions.hasNotificationPermission(context)) }
    var hasLegacyStoragePermission by remember { mutableStateOf(AppPermissions.hasLegacyStorageWritePermission(context)) }
    var isListenerEnabled by remember { mutableStateOf(WhatsAppCapturePrefs.isNotificationListenerEnabled(context)) }
    var isCapturePaused by remember { mutableStateOf(WhatsAppCapturePrefs.isPaused(context)) }
    var lastCaptureMillis by remember { mutableStateOf(WhatsAppCapturePrefs.lastCaptureMillis(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = AppPermissions.hasNotificationPermission(context)
                hasLegacyStoragePermission = AppPermissions.hasLegacyStorageWritePermission(context)
                isListenerEnabled = WhatsAppCapturePrefs.isNotificationListenerEnabled(context)
                isCapturePaused = WhatsAppCapturePrefs.isPaused(context)
                lastCaptureMillis = WhatsAppCapturePrefs.lastCaptureMillis(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }
    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasLegacyStoragePermission = granted
    }

    var shopName by remember { mutableStateOf(profile.shopName.ifBlank { activeShop?.shopName.orEmpty() }) }
    var sellerPhone by remember { mutableStateOf(profile.sellerPhone.ifBlank { activeShop?.sellerPhone.orEmpty() }) }
    var juiceNumber by remember { mutableStateOf(profile.juiceNumber.ifBlank { activeShop?.juiceNumber.orEmpty() }) }
    var pendingRemove by remember { mutableStateOf<ShopCustomer?>(null) }

    LaunchedEffect(profile, activeShop) {
        shopName = profile.shopName.ifBlank { activeShop?.shopName.orEmpty() }
        sellerPhone = profile.sellerPhone.ifBlank { activeShop?.sellerPhone.orEmpty() }
        juiceNumber = profile.juiceNumber.ifBlank { activeShop?.juiceNumber.orEmpty() }
    }

    val initial = userDisplayName.trim().firstOrNull()?.uppercaseChar()?.toString()
        ?: userEmail.trim().firstOrNull()?.uppercaseChar()?.toString()
        ?: "S"

    val customers = (customersState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "header") {
            Text(
                text = "Shop Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (activeShop != null && activeShop.referenceCode.isNotBlank()) {
            item(key = "reference_code_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                            Column {
                                Text(
                                    text = "Your Shop Reference Code",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = activeShop.referenceCode,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Text(
                            text = "Share this code so customers can join your shop, browse your catalogue, and place orders directly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    ExternalActions.copyToClipboard(context, "Shop Reference Code", activeShop.referenceCode)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("shop_copy_code_button")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy")
                            }
                            Button(
                                onClick = {
                                    val msg = MauritiusFormatters.buildShopInviteMessage(
                                        shopName.ifBlank { activeShop.shopName },
                                        activeShop.referenceCode
                                    )
                                    ExternalActions.openWhatsApp(context, "", msg)
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = WhatsAppGreen,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(48.dp)
                                    .testTag("shop_share_wa_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share on WhatsApp")
                            }
                        }
                    }
                }
            }
        }

        item(key = "account") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userDisplayName.ifBlank { "Seller Account" },
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (userEmail.isNotBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Shop Admin",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        item(key = "whatsapp_capture") {
            val statusBg = when {
                !isListenerEnabled -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                isCapturePaused -> AmberTertiaryContainerLight
                else -> WhatsAppGreenContainer
            }
            val statusFg = when {
                !isListenerEnabled -> MaterialTheme.colorScheme.onErrorContainer
                isCapturePaused -> AmberTertiaryLight
                else -> OnWhatsAppGreenContainer
            }
            val statusLabel = when {
                !isListenerEnabled -> "Access Off"
                isCapturePaused -> "Paused"
                else -> "Listening"
            }
            val statusIcon = when {
                !isListenerEnabled -> Icons.Filled.WarningAmber
                isCapturePaused -> Icons.Filled.PauseCircleOutline
                else -> Icons.Filled.NotificationsActive
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("whatsapp_capture_card")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = null,
                                tint = statusFg,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "WhatsApp Order Capture",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Surface(
                            color = statusBg,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = statusFg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Listens only to WhatsApp and WhatsApp Business messages while you are signed in as Seller. Order-like messages are saved as drafts in your WhatsApp Inbox for manual review — never auto-confirmed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (lastCaptureMillis > 0L) {
                        Text(
                            text = "Last draft captured: ${MauritiusFormatters.formatDate(Date(lastCaptureMillis))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isCapturePaused) "Capture paused" else "Capture active",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Toggle off anytime without revoking Android access.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = !isCapturePaused,
                            onCheckedChange = { enabled ->
                                val paused = !enabled
                                isCapturePaused = paused
                                WhatsAppCapturePrefs.setPaused(context, paused)
                            },
                            modifier = Modifier.testTag("whatsapp_capture_toggle")
                        )
                    }

                    OutlinedButton(
                        onClick = { WhatsAppCapturePrefs.openNotificationListenerSettings(context) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_notification_access_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (isListenerEnabled) "Open Notification Access"
                            else "Enable Notification Access"
                        )
                    }

                    Button(
                        onClick = onOpenWhatsAppInbox,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WhatsAppGreen,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("shop_open_whatsapp_inbox_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Inbox,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (pendingImportsCount > 0) "Open WhatsApp Inbox ($pendingImportsCount pending)"
                            else "Open WhatsApp Inbox"
                        )
                    }
                }
            }
        }

        item(key = "shop_profile") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column {
                        Text(
                            text = "Shop & Juice Details",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Shown to joined customers at checkout and inserted inside your WhatsApp messages.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = shopName,
                        onValueChange = { shopName = it.take(80) },
                        label = { Text("Shop Name") },
                        placeholder = { Text("e.g., Island Glow Boutique") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("shop_name_input")
                    )

                    OutlinedTextField(
                        value = sellerPhone,
                        onValueChange = { sellerPhone = it.take(30) },
                        label = { Text("Shop Phone / WhatsApp") },
                        placeholder = { Text("e.g., 5712 3456") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = juiceNumber,
                        onValueChange = { juiceNumber = it.take(30) },
                        label = { Text("MCB Juice Number") },
                        placeholder = { Text("Included in payment reminders") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("juice_number_input")
                    )

                    Button(
                        onClick = { onSaveProfile(shopName, sellerPhone, juiceNumber) },
                        enabled = !isSaving && shopName.trim().isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_profile_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save Shop Details")
                        }
                    }
                }
            }
        }

        item(key = "customers_header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Joined Customers (${customers.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (customersState is UiState.Loading) {
            item(key = "customers_loading") {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
        } else if (customers.isEmpty()) {
            item(key = "customers_empty") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No customers have joined yet. Share your code above so buyers can follow your catalogue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(customers, key = { it.customerUid.ifBlank { it.id } }) { customer ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = customer.displayName.ifBlank { "Customer" },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Joined ${MauritiusFormatters.formatDate(customer.joinedAt?.toDate())}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { pendingRemove = customer }) {
                            Icon(
                                imageVector = Icons.Filled.PersonRemove,
                                contentDescription = "Remove ${customer.displayName}",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        item(key = "permissions_and_export") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Phone Permissions & Export",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    PermissionStatusRow(
                        icon = Icons.Filled.FolderOpen,
                        title = "Write / Save Files on Phone",
                        subtitle = if (AppPermissions.needsLegacyStorageWritePermission()) {
                            if (hasLegacyStoragePermission) "Granted for Downloads folder exports."
                            else "Needed to save delivery lists & CSV files to Downloads."
                        } else {
                            "Protected by Android Save Picker — asks automatically when saving a file."
                        },
                        isGranted = hasLegacyStoragePermission,
                        actionLabel = if (AppPermissions.needsLegacyStorageWritePermission() && !hasLegacyStoragePermission) "Allow" else null,
                        onAction = {
                            legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                    )

                    PermissionStatusRow(
                        icon = Icons.Filled.Notifications,
                        title = "Notifications",
                        subtitle = if (hasNotificationPermission) {
                            "Allowed for saved file & order alerts."
                        } else {
                            "Allow alerts when files are saved to your phone."
                        },
                        isGranted = hasNotificationPermission,
                        actionLabel = if (!hasNotificationPermission) {
                            if (AppPermissions.needsNotificationPermission()) "Allow" else "Settings"
                        } else null,
                        onAction = {
                            if (AppPermissions.needsNotificationPermission()) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                AppPermissions.openAppSettings(context)
                            }
                        }
                    )

                    PermissionStatusRow(
                        icon = Icons.Filled.Wifi,
                        title = "Internet & WhatsApp",
                        subtitle = "Active automatically for cloud sync, dialer, and WhatsApp links.",
                        isGranted = true,
                        actionLabel = null,
                        onAction = {}
                    )

                    OutlinedButton(
                        onClick = {
                            val csv = DeviceExportHelper.buildOrdersCsv(
                                orders = orders,
                                shopName = shopName.ifBlank { activeShop?.shopName.orEmpty() }
                            )
                            val fileName = DeviceExportHelper.defaultFileName("moris_orders", "csv")
                            fileExporter.saveCsv(fileName, csv)
                        },
                        enabled = orders.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_orders_csv_button")
                    ) {
                        Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (orders.isEmpty()) "No orders to export yet"
                            else "Save Orders CSV to Phone (${orders.size})"
                        )
                    }
                }
            }
        }

        item(key = "mode_and_sign_out") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onSwitchToCustomer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("switch_to_customer_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShoppingBag,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Browse as Customer")
                }

                OutlinedButton(
                    onClick = onSignOutClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_sign_out))
                }
            }
        }
    }

    pendingRemove?.let { customer ->
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = { Text("Remove customer?") },
            text = {
                Text("${customer.displayName.ifBlank { "This customer" }} will no longer be able to browse your private shop catalogue until they re-enter your code.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveCustomer(customer)
                        pendingRemove = null
                    }
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isGranted: Boolean,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isGranted) WhatsAppGreen else MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (actionLabel != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        } else {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Allowed",
                tint = WhatsAppGreen,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

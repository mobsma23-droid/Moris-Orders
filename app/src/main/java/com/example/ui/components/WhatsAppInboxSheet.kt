package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CatalogueItem
import com.example.model.MauritiusLocations
import com.example.model.NotificationImport
import com.example.model.NotificationImportStatus
import com.example.model.OrderDraft
import com.example.model.OrderStatus
import com.example.model.PaymentMethod
import com.example.model.SalesChannel
import com.example.ui.theme.OnWhatsAppGreenContainer
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.theme.WhatsAppGreenContainer
import com.example.util.MauritiusFormatters
import com.example.util.WhatsAppOrderParser
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsAppInboxSheet(
    imports: List<NotificationImport>,
    catalogueItems: List<CatalogueItem>,
    isSaving: Boolean,
    isListenerEnabled: Boolean,
    isCapturePaused: Boolean,
    onOpenSettings: () -> Unit,
    onApprove: (NotificationImport, OrderDraft, onSuccess: () -> Unit) -> Unit,
    onDismissDraft: (NotificationImport) -> Unit,
    onDismissSheet: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingImport by remember { mutableStateOf<NotificationImport?>(null) }
    val pendingImports = remember(imports) {
        imports.filter { it.parsedStatus == NotificationImportStatus.DRAFT_REVIEW }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissSheet,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        val selected = editingImport
        if (selected != null) {
            DraftReviewEditor(
                importItem = selected,
                catalogueItems = catalogueItems,
                isSaving = isSaving,
                onBack = { editingImport = null },
                onDismissDraft = {
                    onDismissDraft(selected)
                    editingImport = null
                },
                onApprove = { draft ->
                    onApprove(selected, draft) {
                        editingImport = null
                    }
                }
            )
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 580.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(WhatsAppGreenContainer)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Inbox,
                                contentDescription = null,
                                tint = WhatsAppGreen,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "WhatsApp Inbox",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${pendingImports.size} captured draft${if (pendingImports.size == 1) "" else "s"} waiting for review",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismissSheet) {
                        Icon(Icons.Filled.Close, contentDescription = "Close inbox")
                    }
                }

                if (!isListenerEnabled || isCapturePaused) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = if (!isListenerEnabled) {
                                    "Notification access is off. Enable it to capture WhatsApp orders."
                                } else {
                                    "Capture is paused in Shop settings."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            if (!isListenerEnabled) {
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = onOpenSettings,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Enable")
                                }
                            }
                        }
                    }
                }

                if (pendingImports.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Sms,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "No captured drafts yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Incoming WhatsApp and WhatsApp Business messages mentioning orders, Rs amounts, quantities, or Mauritius towns appear here safely for review — nothing is auto-confirmed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    pendingImports.forEach { item ->
                        CapturedImportCard(
                            item = item,
                            onReview = { editingImport = item },
                            onDismiss = { onDismissDraft(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapturedImportCard(
    item: NotificationImport,
    onReview: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onReview)
            .testTag("wa_import_card_${item.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = item.senderName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = WhatsAppGreenContainer,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = if (item.isBusinessWhatsApp) "WA Business • ${item.orderSignalScore}" else "WA • ${item.orderSignalScore}",
                        style = MaterialTheme.typography.labelSmall,
                        color = OnWhatsAppGreenContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = item.rawMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (item.signalReasons.isNotEmpty()) {
                Text(
                    text = item.signalReasons.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = MauritiusFormatters.formatDate(
                    if (item.receivedAtMillis > 0L) Date(item.receivedAtMillis) else item.createdAt?.toDate()
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dismiss_import_${item.id}")
                ) {
                    Text("Dismiss")
                }
                Button(
                    onClick = onReview,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WhatsAppGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("review_import_${item.id}")
                ) {
                    Text("Review & Edit")
                }
            }
        }
    }
}

@Composable
private fun DraftReviewEditor(
    importItem: NotificationImport,
    catalogueItems: List<CatalogueItem>,
    isSaving: Boolean,
    onBack: () -> Unit,
    onDismissDraft: () -> Unit,
    onApprove: (OrderDraft) -> Unit
) {
    var customerName by remember(importItem.id) { mutableStateOf(importItem.senderName) }
    var phone by remember(importItem.id) { mutableStateOf(importItem.parsedPhone) }
    var area by remember(importItem.id) { mutableStateOf(importItem.parsedArea) }
    var address by remember(importItem.id) { mutableStateOf("") }
    var items by remember(importItem.id) { mutableStateOf(importItem.parsedItems) }
    var amountText by remember(importItem.id) {
        mutableStateOf(if (importItem.parsedAmountRs > 0L) importItem.parsedAmountRs.toString() else "")
    }
    var paymentMethod by remember(importItem.id) { mutableStateOf(PaymentMethod.COD) }
    var notes by remember(importItem.id) { mutableStateOf("Captured from WhatsApp notification") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val matchedCatalogue = remember(importItem.rawMessage, catalogueItems) {
        WhatsAppOrderParser.matchCatalogueItems(importItem.rawMessage, catalogueItems)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Back to inbox")
            }
            Text("Review Captured Order", style = MaterialTheme.typography.titleLarge)
        }

        Surface(
            color = WhatsAppGreenContainer.copy(alpha = 0.5f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = "Original message",
                    style = MaterialTheme.typography.labelSmall,
                    color = OnWhatsAppGreenContainer,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = importItem.rawMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (matchedCatalogue.isNotEmpty()) {
            Text(
                text = "Tap to match catalogue item",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                matchedCatalogue.forEach { catItem ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            items = catItem.name
                            if (catItem.priceRs > 0L) {
                                amountText = catItem.priceRs.toString()
                            }
                            errorMsg = null
                        },
                        label = { Text("${catItem.name} • ${MauritiusFormatters.formatRs(catItem.priceRs)}") }
                    )
                }
            }
        }

        OutlinedTextField(
            value = customerName,
            onValueChange = { customerName = it.take(100); errorMsg = null },
            label = { Text("Customer name *") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it.take(30); errorMsg = null },
            label = { Text("Phone / WhatsApp *") },
            placeholder = { Text("e.g., 5712 3456") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = area,
            onValueChange = { area = it.take(80); errorMsg = null },
            label = { Text("Mauritius delivery area *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            MauritiusLocations.popularAreas.take(10).forEach { town ->
                FilterChip(
                    selected = area.equals(town, ignoreCase = true),
                    onClick = { area = town; errorMsg = null },
                    label = { Text(town) }
                )
            }
        }
        OutlinedTextField(
            value = address,
            onValueChange = { address = it.take(300); errorMsg = null },
            label = { Text("Delivery address *") },
            placeholder = { Text("Street, landmark, apartment...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = items,
            onValueChange = { items = it.take(500); errorMsg = null },
            label = { Text("Items *") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter { ch -> ch.isDigit() }.take(8); errorMsg = null },
            label = { Text("Total amount (Rs) *") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaymentMethod.entries.forEach { method ->
                FilterChip(
                    selected = paymentMethod == method,
                    onClick = { paymentMethod = method },
                    label = { Text(method.shortLabel) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it.take(300) },
            label = { Text("Notes") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (errorMsg != null) {
            Text(
                text = errorMsg ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onDismissDraft,
                enabled = !isSaving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                Text("Dismiss")
            }
            Button(
                enabled = !isSaving,
                onClick = {
                    val amount = amountText.toLongOrNull() ?: -1L
                    when {
                        customerName.trim().isEmpty() -> errorMsg = "Enter customer name."
                        phone.trim().length < 4 -> errorMsg = "Enter a valid phone number."
                        area.trim().isEmpty() -> errorMsg = "Choose a Mauritius delivery area."
                        address.trim().isEmpty() -> errorMsg = "Enter a delivery address."
                        items.trim().isEmpty() -> errorMsg = "Enter ordered items."
                        amount < 0L -> errorMsg = "Enter total amount in Rs."
                        else -> onApprove(
                            OrderDraft(
                                customerName = customerName,
                                phone = phone,
                                address = address,
                                area = area,
                                items = items,
                                amountRs = amount,
                                amountPaidRs = 0L,
                                status = OrderStatus.NEW,
                                paymentMethod = paymentMethod,
                                source = SalesChannel.WHATSAPP,
                                notes = notes
                            )
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WhatsAppGreen,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .weight(1.6f)
                    .height(50.dp)
                    .testTag("approve_import_button")
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isSaving) "Approving..." else "Approve into Orders")
            }
        }
    }
}

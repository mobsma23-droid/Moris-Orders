package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Order
import com.example.model.PaymentMethod
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OwedBannerCard
import com.example.ui.components.PartialPaymentDialog
import com.example.ui.components.PaymentBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.CoralSecondaryLight
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.theme.WhatsAppGreenContainer
import com.example.ui.viewmodel.UiState
import com.example.util.MauritiusFormatters

@Composable
fun UnpaidTabScreen(
    ordersState: UiState<List<Order>>,
    methodFilter: PaymentMethod?,
    onMethodFilterChange: (PaymentMethod?) -> Unit,
    onOrderClick: (Order) -> Unit,
    onMarkPaid: (Order) -> Unit,
    onRecordPartial: (Order, Long) -> Unit,
    onSendReminder: (Order) -> Unit
) {
    var partialDialogOrder by remember { mutableStateOf<Order?>(null) }

    when (ordersState) {
        UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            EmptyStateView(title = "Could not load payments", subtitle = ordersState.message)
        }

        is UiState.Success -> {
            val owingOrders by remember(ordersState.data) {
                derivedStateOf {
                    ordersState.data
                        .filter { it.amountOwedRs > 0L }
                        .sortedByDescending { it.amountOwedRs }
                }
            }
            val totalOwed by remember(owingOrders) { derivedStateOf { owingOrders.sumOf { it.amountOwedRs } } }
            val codTotal by remember(owingOrders) {
                derivedStateOf { owingOrders.filter { it.parsedPaymentMethod == PaymentMethod.COD }.sumOf { it.amountOwedRs } }
            }
            val juiceTotal by remember(owingOrders) {
                derivedStateOf { owingOrders.filter { it.parsedPaymentMethod == PaymentMethod.JUICE }.sumOf { it.amountOwedRs } }
            }
            val bankTotal by remember(owingOrders) {
                derivedStateOf { owingOrders.filter { it.parsedPaymentMethod == PaymentMethod.BANK_TRANSFER }.sumOf { it.amountOwedRs } }
            }
            val visibleOrders by remember(owingOrders, methodFilter) {
                derivedStateOf {
                    if (methodFilter == null) owingOrders
                    else owingOrders.filter { it.parsedPaymentMethod == methodFilter }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "header") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Who Owes Money",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Track COD, Juice & Bank Transfer balances",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item(key = "banner") {
                    OwedBannerCard(
                        totalOwed = totalOwed,
                        unpaidCount = owingOrders.size,
                        codTotal = codTotal,
                        juiceTotal = juiceTotal,
                        bankTotal = bankTotal
                    )
                }

                item(key = "filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = methodFilter == null,
                            onClick = { onMethodFilterChange(null) },
                            label = { Text("All (${owingOrders.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                        PaymentMethod.entries.forEach { method ->
                            val count = owingOrders.count { it.parsedPaymentMethod == method }
                            FilterChip(
                                selected = methodFilter == method,
                                onClick = { onMethodFilterChange(if (methodFilter == method) null else method) },
                                label = { Text("${method.shortLabel} ($count)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                }

                if (visibleOrders.isEmpty()) {
                    item(key = "empty") {
                        EmptyStateView(
                            title = stringResource(R.string.empty_unpaid_title),
                            subtitle = stringResource(R.string.empty_unpaid_subtitle)
                        )
                    }
                } else {
                    items(visibleOrders, key = { it.id }) { order ->
                        UnpaidOrderCard(
                            order = order,
                            onClick = { onOrderClick(order) },
                            onMarkPaid = { onMarkPaid(order) },
                            onPartPay = { partialDialogOrder = order },
                            onReminder = { onSendReminder(order) }
                        )
                    }
                }
            }
        }
    }

    partialDialogOrder?.let { order ->
        PartialPaymentDialog(
            order = order,
            onDismiss = { partialDialogOrder = null },
            onConfirm = { paid -> onRecordPartial(order, paid) }
        )
    }
}

@Composable
private fun UnpaidOrderCard(
    order: Order,
    onClick: () -> Unit,
    onMarkPaid: () -> Unit,
    onPartPay: () -> Unit,
    onReminder: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("unpaid_card_${order.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = order.customerName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${order.phone} • ${order.area}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = MauritiusFormatters.formatRs(order.amountOwedRs),
                        style = MaterialTheme.typography.titleLarge,
                        color = CoralSecondaryLight
                    )
                    if (order.amountPaidRs > 0L) {
                        Text(
                            text = "Paid ${MauritiusFormatters.formatRs(order.amountPaidRs)} of ${MauritiusFormatters.formatRs(order.amountRs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = "owed",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralSecondaryLight
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaymentBadge(order.parsedPaymentMethod)
                StatusPill(order.parsedStatus)
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = order.items,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onReminder,
                    modifier = Modifier.testTag("remind_whatsapp_${order.id}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(WhatsAppGreenContainer)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sms,
                            contentDescription = "Send WhatsApp payment reminder to ${order.customerName}",
                            tint = WhatsAppGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                OutlinedButton(
                    onClick = onPartPay,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Deposit", maxLines = 1)
                }

                Button(
                    onClick = onMarkPaid,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("mark_paid_${order.id}")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_mark_paid), maxLines = 1)
                }
            }
        }
    }
}

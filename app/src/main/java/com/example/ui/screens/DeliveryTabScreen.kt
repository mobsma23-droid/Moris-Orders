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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.SellerProfile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.PriorityBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.CoralSecondaryLight
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.theme.WhatsAppGreenContainer
import com.example.ui.viewmodel.UiState
import com.example.util.DeviceExportHelper
import com.example.util.ExternalActions
import com.example.util.MauritiusFormatters
import com.example.util.rememberFileExportController

@Composable
fun DeliveryTabScreen(
    ordersState: UiState<List<Order>>,
    profile: SellerProfile,
    packedOnly: Boolean,
    onTogglePackedOnly: (Boolean) -> Unit,
    onOrderClick: (Order) -> Unit,
    onMarkDelivered: (Order) -> Unit,
    onWhatsAppOnTheWay: (Order) -> Unit
) {
    val context = LocalContext.current
    val fileExporter = rememberFileExportController()
    var groupByRegion by rememberSaveable { mutableStateOf(true) }

    when (ordersState) {
        UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            EmptyStateView(title = "Could not load deliveries", subtitle = ordersState.message)
        }

        is UiState.Success -> {
            val deliveryOrders by remember(ordersState.data, packedOnly) {
                derivedStateOf {
                    ordersState.data.filter { order ->
                        when {
                            order.parsedStatus == OrderStatus.DELIVERED -> false
                            order.parsedStatus == OrderStatus.CANCELLED -> false
                            packedOnly -> order.parsedStatus == OrderStatus.PACKED
                            else -> true
                        }
                    }
                }
            }
            val groupedOrders by remember(deliveryOrders, groupByRegion) {
                derivedStateOf {
                    deliveryOrders
                        .groupBy { order ->
                            if (groupByRegion) {
                                MauritiusFormatters.regionForArea(order.area)
                            } else {
                                order.area.trim().ifBlank { "Unspecified Area" }
                            }
                        }
                        .mapValues { (_, list) ->
                            list.sortedByDescending { MauritiusFormatters.scoreOrderPriority(it).score }
                        }
                        .toSortedMap(String.CASE_INSENSITIVE_ORDER)
                }
            }
            val totalToCollect by remember(deliveryOrders) {
                derivedStateOf { deliveryOrders.sumOf { it.amountOwedRs } }
            }
            val groupLabel = if (groupByRegion) "region" else "town"

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "header") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (groupByRegion) "Delivery by Region" else "Delivery by Town",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${deliveryOrders.size} stop${if (deliveryOrders.size == 1) "" else "s"} across ${groupedOrders.size} $groupLabel${if (groupedOrders.size == 1) "" else "s"} • sorted by priority",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item(key = "controls") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        FilterChip(
                            selected = groupByRegion,
                            onClick = { groupByRegion = true },
                            leadingIcon = {
                                Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("By Region") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.testTag("group_by_region")
                        )
                        FilterChip(
                            selected = !groupByRegion,
                            onClick = { groupByRegion = false },
                            leadingIcon = {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("By Town") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.testTag("group_by_town")
                        )
                        FilterChip(
                            selected = !packedOnly,
                            onClick = { onTogglePackedOnly(false) },
                            label = { Text("All Undelivered") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                        FilterChip(
                            selected = packedOnly,
                            onClick = { onTogglePackedOnly(true) },
                            label = { Text("Packed Only") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }

                if (deliveryOrders.isNotEmpty()) {
                    item(key = "courier_actions") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Courier Cash to Collect",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = MauritiusFormatters.formatRs(totalToCollect),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val text = MauritiusFormatters.buildCourierListText(
                                                groupedOrders = groupedOrders,
                                                shopName = profile.shopName,
                                                groupedByRegion = groupByRegion
                                            )
                                            ExternalActions.copyToClipboard(context, "Courier Delivery List", text)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("copy_courier_list_button")
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Copy List")
                                    }
                                    Button(
                                        onClick = {
                                            val text = MauritiusFormatters.buildCourierListText(
                                                groupedOrders = groupedOrders,
                                                shopName = profile.shopName,
                                                groupedByRegion = groupByRegion
                                            )
                                            ExternalActions.shareText(context, text, "Share delivery list to courier")
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .height(48.dp)
                                            .testTag("share_courier_list_button")
                                    ) {
                                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_share_courier))
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        val text = MauritiusFormatters.buildCourierListText(
                                            groupedOrders = groupedOrders,
                                            shopName = profile.shopName,
                                            groupedByRegion = groupByRegion
                                        )
                                        val fileName = DeviceExportHelper.defaultFileName("moris_delivery", "txt")
                                        fileExporter.saveText(fileName, text)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("save_courier_file_button")
                                ) {
                                    Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Save Delivery List to Phone (.txt)")
                                }
                            }
                        }
                    }

                    groupedOrders.forEach { (group, groupStops) ->
                        val areaCollect = groupStops.sumOf { it.amountOwedRs }
                        item(key = "group_header_$group") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (groupByRegion) Icons.Filled.Map else Icons.Filled.LocationOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = group,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = "${groupStops.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (areaCollect > 0L) "Collect ${MauritiusFormatters.formatRs(areaCollect)}" else "All paid",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (areaCollect > 0L) CoralSecondaryLight else WhatsAppGreen
                                )
                            }
                        }

                        items(groupStops, key = { "del_${it.id}" }) { order ->
                            DeliveryStopCard(
                                order = order,
                                onClick = { onOrderClick(order) },
                                onCall = { ExternalActions.dialPhone(context, order.phone) },
                                onWhatsApp = { onWhatsAppOnTheWay(order) },
                                onDelivered = { onMarkDelivered(order) }
                            )
                        }
                    }
                } else {
                    item(key = "empty_delivery") {
                        EmptyStateView(
                            imageRes = R.drawable.img_empty_deliveries_1798069261620,
                            title = stringResource(R.string.empty_delivery_title),
                            subtitle = stringResource(R.string.empty_delivery_subtitle)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeliveryStopCard(
    order: Order,
    onClick: () -> Unit,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onDelivered: () -> Unit
) {
    val priority = remember(order) { MauritiusFormatters.scoreOrderPriority(order) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = order.customerName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                PriorityBadge(priority)
                StatusPill(order.parsedStatus)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${order.address}, ${order.area}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${order.items} • ${order.phone}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (priority.reasons.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Dispatch cues: ${priority.reasons.joinToString(" • ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (order.amountOwedRs > 0L) {
                        "Collect ${MauritiusFormatters.formatRs(order.amountOwedRs)} (${order.parsedPaymentMethod.shortLabel})"
                    } else {
                        "PAID — Hand over parcel"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (order.amountOwedRs > 0L) CoralSecondaryLight else WhatsAppGreen,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCall) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = "Call ${order.customerName}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onWhatsApp) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(WhatsAppGreenContainer)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Sms,
                                contentDescription = "Send On the way WhatsApp to ${order.customerName}",
                                tint = WhatsAppGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable(onClick = onDelivered)
                            .testTag("deliver_button_${order.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Done",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

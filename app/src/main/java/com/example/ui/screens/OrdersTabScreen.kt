package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.SellerProfile
import com.example.model.Shop
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OrderCard
import com.example.ui.components.SummaryMetricCard
import com.example.ui.theme.AmberTertiaryContainerLight
import com.example.ui.theme.AmberTertiaryLight
import com.example.ui.theme.CoralSecondaryContainerLight
import com.example.ui.theme.CoralSecondaryLight
import com.example.ui.theme.OnWhatsAppGreenContainer
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.theme.WhatsAppGreenContainer
import com.example.ui.viewmodel.UiState
import com.example.util.ExternalActions
import com.example.util.MauritiusFormatters

@Composable
fun OrdersTabScreen(
    ordersState: UiState<List<Order>>,
    profile: SellerProfile,
    activeShop: Shop?,
    searchQuery: String,
    statusFilter: OrderStatus?,
    pendingImportsCount: Int,
    onOpenWhatsAppInbox: () -> Unit,
    onSearchChange: (String) -> Unit,
    onStatusFilterChange: (OrderStatus?) -> Unit,
    onOrderClick: (Order) -> Unit,
    onWhatsAppClick: (Order) -> Unit,
    onAdvanceStatus: (Order, OrderStatus) -> Unit,
    onAddOrderClick: () -> Unit
) {
    val context = LocalContext.current
    var sortByPriority by rememberSaveable { mutableStateOf(false) }

    when (ordersState) {
        UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            EmptyStateView(
                title = "Could not load orders",
                subtitle = ordersState.message
            )
        }

        is UiState.Success -> {
            val allOrders = ordersState.data
            val displayShopName = activeShop?.shopName?.ifBlank { profile.shopName } ?: profile.shopName
            val activeCount by remember(allOrders) {
                derivedStateOf {
                    allOrders.count { it.parsedStatus != OrderStatus.DELIVERED && it.parsedStatus != OrderStatus.CANCELLED }
                }
            }
            val totalOwed by remember(allOrders) {
                derivedStateOf { allOrders.sumOf { it.amountOwedRs } }
            }
            val readyCount by remember(allOrders) {
                derivedStateOf { allOrders.count { it.parsedStatus == OrderStatus.PACKED } }
            }
            val filteredOrders by remember(allOrders, searchQuery, statusFilter, sortByPriority) {
                derivedStateOf {
                    val q = searchQuery.trim().lowercase()
                    val filtered = allOrders.filter { order ->
                        val matchesStatus = statusFilter == null || order.parsedStatus == statusFilter
                        val matchesQuery = q.isEmpty() ||
                            order.customerName.lowercase().contains(q) ||
                            order.phone.lowercase().contains(q) ||
                            order.area.lowercase().contains(q) ||
                            order.items.lowercase().contains(q) ||
                            order.address.lowercase().contains(q)
                        matchesStatus && matchesQuery
                    }
                    if (sortByPriority) {
                        filtered.sortedWith(
                            compareBy<Order> {
                                it.parsedStatus == OrderStatus.DELIVERED || it.parsedStatus == OrderStatus.CANCELLED
                            }.thenByDescending { MauritiusFormatters.scoreOrderPriority(it).score }
                        )
                    } else {
                        filtered
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = displayShopName.ifBlank { stringResource(R.string.app_name) },
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${allOrders.size} total order${if (allOrders.size == 1) "" else "s"} across chats & catalogue",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onOpenWhatsAppInbox,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (pendingImportsCount > 0) WhatsAppGreen else MaterialTheme.colorScheme.outlineVariant
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("header_whatsapp_inbox_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Inbox,
                                contentDescription = "Open WhatsApp Inbox",
                                tint = if (pendingImportsCount > 0) WhatsAppGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (pendingImportsCount > 0) "Inbox ($pendingImportsCount)" else "Inbox",
                                color = if (pendingImportsCount > 0) WhatsAppGreen else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (pendingImportsCount > 0) {
                    item(key = "whatsapp_inbox_banner") {
                        Surface(
                            onClick = onOpenWhatsAppInbox,
                            shape = RoundedCornerShape(18.dp),
                            color = WhatsAppGreenContainer.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, WhatsAppGreen.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("whatsapp_inbox_banner")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Inbox,
                                    contentDescription = null,
                                    tint = WhatsAppGreen,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "$pendingImportsCount WhatsApp draft${if (pendingImportsCount == 1) "" else "s"} ready for review",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = OnWhatsAppGreenContainer
                                    )
                                    Text(
                                        text = "Verify customer details & approve into Orders",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnWhatsAppGreenContainer.copy(alpha = 0.85f)
                                    )
                                }
                                Button(
                                    onClick = onOpenWhatsAppInbox,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = WhatsAppGreen,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("whatsapp_inbox_review_button")
                                ) {
                                    Text("Review")
                                }
                            }
                        }
                    }
                }

                if (activeShop != null && activeShop.referenceCode.isNotBlank()) {
                    item(key = "shop_code_banner") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.QrCode2,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "Customer Reference Code",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                            )
                                            Text(
                                                text = activeShop.referenceCode,
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                            .testTag("copy_shop_code_banner_button")
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Copy Code")
                                    }
                                    Button(
                                        onClick = {
                                            val invite = MauritiusFormatters.buildShopInviteMessage(
                                                displayShopName.ifBlank { "my shop" },
                                                activeShop.referenceCode
                                            )
                                            ExternalActions.openWhatsApp(context, "", invite)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = WhatsAppGreen,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .height(48.dp)
                                            .testTag("share_shop_code_banner_button")
                                    ) {
                                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Share on WA")
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "metrics") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SummaryMetricCard(
                            label = "Active",
                            value = activeCount.toString(),
                            accentBg = MaterialTheme.colorScheme.primaryContainer,
                            accentFg = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryMetricCard(
                            label = "Packed",
                            value = readyCount.toString(),
                            accentBg = AmberTertiaryContainerLight,
                            accentFg = AmberTertiaryLight,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryMetricCard(
                            label = "Still Owed",
                            value = MauritiusFormatters.formatRs(totalOwed),
                            accentBg = CoralSecondaryContainerLight,
                            accentFg = CoralSecondaryLight,
                            modifier = Modifier.weight(1.35f)
                        )
                    }
                }

                item(key = "search") {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_orders_hint),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Clear search",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("orders_search_input")
                    )
                }

                item(key = "sort_toggle") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Sort:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilterChip(
                            selected = !sortByPriority,
                            onClick = { sortByPriority = false },
                            leadingIcon = {
                                Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Newest") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("sort_newest")
                        )
                        FilterChip(
                            selected = sortByPriority,
                            onClick = { sortByPriority = true },
                            leadingIcon = {
                                Icon(Icons.Filled.PriorityHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("Priority Score") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CoralSecondaryContainerLight,
                                selectedLabelColor = CoralSecondaryLight
                            ),
                            modifier = Modifier.testTag("sort_priority")
                        )
                    }
                }

                item(key = "filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { onStatusFilterChange(null) },
                            label = { Text("All (${allOrders.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("filter_all")
                        )
                        OrderStatus.entries.forEach { status ->
                            val count = allOrders.count { it.parsedStatus == status }
                            FilterChip(
                                selected = statusFilter == status,
                                onClick = {
                                    onStatusFilterChange(if (statusFilter == status) null else status)
                                },
                                label = { Text("${status.label} ($count)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("filter_${status.name.lowercase()}")
                            )
                        }
                    }
                }

                if (allOrders.isEmpty()) {
                    item(key = "empty_all") {
                        EmptyStateView(
                            imageRes = R.drawable.img_empty_orders_1798069260815,
                            title = stringResource(R.string.empty_orders_title),
                            subtitle = stringResource(R.string.empty_orders_subtitle),
                            actionLabel = "Add First Order",
                            onAction = onAddOrderClick
                        )
                    }
                } else if (filteredOrders.isEmpty()) {
                    item(key = "empty_filter") {
                        EmptyStateView(
                            title = "No matching orders",
                            subtitle = "Try clearing your search or choosing a different status filter."
                        )
                    }
                } else {
                    items(filteredOrders, key = { it.id }) { order ->
                        OrderCard(
                            order = order,
                            onClick = { onOrderClick(order) },
                            onWhatsAppClick = { onWhatsAppClick(order) },
                            onQuickAdvance = order.parsedStatus.nextAction()?.let { next ->
                                { onAdvanceStatus(order, next) }
                            }
                        )
                    }
                }

                item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(8.dp)) }
            }
        }
    }
}

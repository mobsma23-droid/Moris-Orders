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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CatalogueItem
import com.example.model.MauritiusLocations
import com.example.model.Order
import com.example.model.PaymentMethod
import com.example.model.Shop
import com.example.ui.components.EmptyStateView
import com.example.ui.components.PaymentBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.CoralSecondaryLight
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.theme.WhatsAppGreenContainer
import com.example.ui.viewmodel.UiState
import com.example.util.ExternalActions
import com.example.util.MauritiusFormatters

@Composable
fun CustomerCatalogueScreen(
    activeShop: Shop?,
    itemsState: UiState<List<CatalogueItem>>,
    cart: Map<String, Int>,
    userDisplayName: String,
    isSaving: Boolean,
    onUpdateCart: (String, Int) -> Unit,
    onPlaceOrder: (
        customerName: String,
        phone: String,
        address: String,
        area: String,
        itemsSummary: String,
        totalRs: Long,
        paymentMethod: PaymentMethod,
        notes: String,
        onSuccess: () -> Unit
    ) -> Unit,
    onGoToShops: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var showCheckout by remember { mutableStateOf(false) }

    if (activeShop == null) {
        EmptyStateView(
            title = "Join a shop to browse",
            subtitle = "Enter a seller's Reference Code on the Shops tab to view their catalogue and place orders.",
            actionLabel = "Enter Shop Code",
            onAction = onGoToShops
        )
        return
    }

    when (itemsState) {
        UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is UiState.Error -> EmptyStateView(title = "Could not load catalogue", subtitle = itemsState.message)

        is UiState.Success -> {
            val allItems = itemsState.data
            val categories by remember(allItems) {
                derivedStateOf {
                    allItems.map { it.category.ifBlank { MauritiusFormatters.classifyItemCategory(it.name, it.description) } }
                        .distinct()
                        .sorted()
                }
            }
            val visibleItems by remember(allItems, selectedCategory) {
                derivedStateOf {
                    if (selectedCategory == null) allItems
                    else allItems.filter {
                        it.category.ifBlank { MauritiusFormatters.classifyItemCategory(it.name, it.description) } == selectedCategory
                    }
                }
            }
            val cartLines by remember(allItems, cart) {
                derivedStateOf {
                    allItems.mapNotNull { item ->
                        val qty = cart[item.id] ?: 0
                        if (qty > 0) item to qty else null
                    }
                }
            }
            val cartCount = cartLines.sumOf { it.second }
            val cartTotalRs = cartLines.sumOf { it.first.priceRs * it.second }

            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = if (cartCount > 0) 110.dp else 32.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(activeShop.shopName, style = MaterialTheme.typography.headlineMedium)
                                Text(
                                    text = "Code ${activeShop.referenceCode}" +
                                        if (activeShop.juiceNumber.isNotBlank()) " • Juice ${activeShop.juiceNumber}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = onGoToShops,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Switch")
                            }
                        }
                    }

                    if (categories.isNotEmpty()) {
                        item(key = "cats") {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                FilterChip(
                                    selected = selectedCategory == null,
                                    onClick = { selectedCategory = null },
                                    label = { Text("All") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                                categories.forEach { cat ->
                                    FilterChip(
                                        selected = selectedCategory == cat,
                                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                        label = { Text(cat) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }

                    if (visibleItems.isEmpty()) {
                        item(key = "empty") {
                            EmptyStateView(
                                title = "No items listed yet",
                                subtitle = "This seller hasn't added products to their catalogue yet. Check back soon!"
                            )
                        }
                    } else {
                        items(visibleItems, key = { it.id }) { item ->
                            val qty = cart[item.id] ?: 0
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.description.isNotBlank()) {
                                            Text(
                                                text = item.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = MauritiusFormatters.formatRs(item.priceRs),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    if (!item.inStock) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = "Sold out",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                    } else if (qty == 0) {
                                        Button(
                                            onClick = { onUpdateCart(item.id, 1) },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("add_to_cart_${item.id}")
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Add")
                                        }
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = { onUpdateCart(item.id, -1) }) {
                                                Icon(Icons.Filled.Remove, contentDescription = "Remove one")
                                            }
                                            Text(qty.toString(), style = MaterialTheme.typography.titleMedium)
                                            IconButton(onClick = { onUpdateCart(item.id, 1) }) {
                                                Icon(Icons.Filled.Add, contentDescription = "Add one")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (cartCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primary,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .clickable { showCheckout = true }
                            .testTag("checkout_bar")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Filled.ShoppingCart, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                                Text(
                                    text = "$cartCount item${if (cartCount == 1) "" else "s"} • Place Order",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                            Text(
                                text = MauritiusFormatters.formatRs(cartTotalRs),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }

            if (showCheckout && cartLines.isNotEmpty()) {
                CustomerCheckoutSheet(
                    shop = activeShop,
                    cartLines = cartLines,
                    totalRs = cartTotalRs,
                    defaultName = userDisplayName,
                    isSaving = isSaving,
                    onDismiss = { showCheckout = false },
                    onSubmit = { name, phone, address, area, method, notes ->
                        val summary = cartLines.joinToString(", ") { (item, qty) -> "${qty}x ${item.name}" }
                        onPlaceOrder(name, phone, address, area, summary, cartTotalRs, method, notes) {
                            showCheckout = false
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomerCheckoutSheet(
    shop: Shop,
    cartLines: List<Pair<CatalogueItem, Int>>,
    totalRs: Long,
    defaultName: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (name: String, phone: String, address: String, area: String, PaymentMethod, notes: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(defaultName) }
    var phone by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.COD) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("Send Order to ${shop.shopName}", style = MaterialTheme.typography.titleLarge)
            Text(
                text = cartLines.joinToString(", ") { (item, qty) -> "${qty}x ${item.name}" } +
                    " — Total ${MauritiusFormatters.formatRs(totalRs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(100); errorMsg = null },
                label = { Text("Your name *") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.take(30); errorMsg = null },
                label = { Text("Your phone / WhatsApp *") },
                placeholder = { Text("e.g., 5712 3456") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = area,
                onValueChange = { area = it.take(80); errorMsg = null },
                label = { Text("Town / Region *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                MauritiusLocations.popularAreas.take(10).forEach { preset ->
                    FilterChip(
                        selected = area.equals(preset, ignoreCase = true),
                        onClick = { area = preset; errorMsg = null },
                        label = { Text(preset) }
                    )
                }
            }
            OutlinedTextField(
                value = address,
                onValueChange = { address = it.take(300); errorMsg = null },
                label = { Text("Delivery address *") },
                singleLine = true,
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
            if (paymentMethod == PaymentMethod.JUICE && shop.juiceNumber.isNotBlank()) {
                Text(
                    text = "Juice number to pay after confirmation: ${shop.juiceNumber}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(300) },
                label = { Text("Notes (size, color, landmark)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (errorMsg != null) {
                Text(errorMsg ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Button(
                enabled = !isSaving,
                onClick = {
                    when {
                        name.trim().isEmpty() -> errorMsg = "Enter your name."
                        phone.trim().length < 4 -> errorMsg = "Enter a valid phone number."
                        area.trim().isEmpty() -> errorMsg = "Choose or enter your area."
                        address.trim().isEmpty() -> errorMsg = "Enter your delivery address."
                        else -> onSubmit(name, phone, address, area, paymentMethod, notes)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("submit_customer_order_button")
            ) {
                Text(if (isSaving) "Sending..." else "Confirm Order • ${MauritiusFormatters.formatRs(totalRs)}")
            }
        }
    }
}

@Composable
fun CustomerOrdersScreen(
    activeShop: Shop?,
    ordersState: UiState<List<Order>>
) {
    val context = LocalContext.current
    when (ordersState) {
        UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is UiState.Error -> EmptyStateView(title = "Could not load your orders", subtitle = ordersState.message)

        is UiState.Success -> {
            val orders = ordersState.data
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "header") {
                    Column {
                        Text("My Orders", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = activeShop?.shopName ?: "Select a shop",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (orders.isEmpty()) {
                    item(key = "empty") {
                        EmptyStateView(
                            title = "No orders placed yet",
                            subtitle = "Add items from the Shop tab to send your first order."
                        )
                    }
                } else {
                    items(orders, key = { it.id }) { order ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = MauritiusFormatters.formatDate(order.createdAt?.toDate()),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    StatusPill(order.parsedStatus)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(order.items, style = MaterialTheme.typography.bodyLarge)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        Text(
                                            text = MauritiusFormatters.formatRs(order.amountRs),
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                        Text(
                                            text = if (order.amountOwedRs > 0L) "Due: ${MauritiusFormatters.formatRs(order.amountOwedRs)}" else "Paid in full",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (order.amountOwedRs > 0L) CoralSecondaryLight else WhatsAppGreen
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        PaymentBadge(order.parsedPaymentMethod)
                                        if (activeShop != null && activeShop.sellerPhone.isNotBlank()) {
                                            IconButton(onClick = {
                                                val msg = "Hi ${activeShop.shopName}, checking on my order (${order.items}) — ${MauritiusFormatters.formatRs(order.amountRs)}."
                                                ExternalActions.openWhatsApp(context, activeShop.sellerPhone, msg)
                                            }) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(WhatsAppGreenContainer)
                                                ) {
                                                    Icon(Icons.Filled.Sms, contentDescription = "WhatsApp seller", tint = WhatsAppGreen, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomerShopsScreen(
    followedShops: List<Shop>,
    activeShopId: String,
    isSaving: Boolean,
    hasOwnedShop: Boolean,
    onSelectShop: (String) -> Unit,
    onJoinShop: (String, onError: (String) -> Unit) -> Unit,
    onLeaveShop: (Shop) -> Unit,
    onSwitchToSeller: () -> Unit,
    onSignOut: () -> Unit
) {
    var codeInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "header") {
            Text("My Shops", style = MaterialTheme.typography.headlineMedium)
        }

        item(key = "join") {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                    Text("Join another shop", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = {
                            codeInput = MauritiusFormatters.normalizeReferenceCode(it).take(14)
                            errorMsg = null
                        },
                        label = { Text("Reference Code") },
                        placeholder = { Text("MOR-4821") },
                        leadingIcon = { Icon(Icons.Filled.QrCode2, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("join_another_code_input")
                    )
                    if (errorMsg != null) {
                        Text(errorMsg ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        enabled = !isSaving,
                        onClick = {
                            if (codeInput.isBlank()) errorMsg = "Enter a reference code."
                            else onJoinShop(codeInput) { errorMsg = it }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(if (isSaving) "Checking..." else "Join Shop")
                    }
                }
            }
        }

        items(followedShops, key = { it.id }) { shop ->
            val isActive = shop.id == activeShopId
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectShop(shop.id) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(shop.shopName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Code: ${shop.referenceCode}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isActive) {
                        Icon(Icons.Filled.Check, contentDescription = "Active shop", tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    IconButton(onClick = { onLeaveShop(shop) }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Leave ${shop.shopName}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        item(key = "actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onSwitchToSeller,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Filled.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (hasOwnedShop) "Switch to My Seller Shop" else "I Also Want to Sell")
                }
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign out")
                }
            }
        }
    }
}

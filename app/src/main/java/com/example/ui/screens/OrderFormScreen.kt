package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.MauritiusLocations
import com.example.model.OrderDraft
import com.example.model.OrderStatus
import com.example.model.PaymentMethod
import com.example.model.SalesChannel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderFormScreen(
    initialDraft: OrderDraft,
    isSaving: Boolean,
    onSave: (OrderDraft) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(enabled = !isSaving, onBack = onBack)

    val isEditing = !initialDraft.id.isNullOrBlank()
    var customerName by remember(initialDraft.id) { mutableStateOf(initialDraft.customerName) }
    var phone by remember(initialDraft.id) { mutableStateOf(initialDraft.phone) }
    var area by remember(initialDraft.id) { mutableStateOf(initialDraft.area) }
    var address by remember(initialDraft.id) { mutableStateOf(initialDraft.address) }
    var items by remember(initialDraft.id) { mutableStateOf(initialDraft.items) }
    var amountText by remember(initialDraft.id) {
        mutableStateOf(if (initialDraft.amountRs > 0L) initialDraft.amountRs.toString() else "")
    }
    var amountPaidText by remember(initialDraft.id) {
        mutableStateOf(if (initialDraft.amountPaidRs > 0L) initialDraft.amountPaidRs.toString() else "")
    }
    var status by remember(initialDraft.id) { mutableStateOf(initialDraft.status) }
    var paymentMethod by remember(initialDraft.id) { mutableStateOf(initialDraft.paymentMethod) }
    var source by remember(initialDraft.id) { mutableStateOf(initialDraft.source) }
    var notes by remember(initialDraft.id) { mutableStateOf(initialDraft.notes) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isEditing) "Edit Order" else "New Order",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !isSaving) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            if (errorMessage != null) {
                Text(
                    text = errorMessage ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            SectionLabel("Customer")
            OutlinedTextField(
                value = customerName,
                onValueChange = { customerName = it.take(100); errorMessage = null },
                label = { Text("Customer name *") },
                placeholder = { Text("e.g., Priya Ramgoolam") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("order_customer_name_input")
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.take(30); errorMessage = null },
                label = { Text("Phone / WhatsApp number *") },
                placeholder = { Text("e.g., 5712 3456") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("order_phone_input")
            )

            SectionLabel("Delivery Area (for courier list)")
            OutlinedTextField(
                value = area,
                onValueChange = { area = it.take(80); errorMessage = null },
                label = { Text("Town / Region *") },
                placeholder = { Text("Type or tap a Mauritius area below") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("order_area_input")
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                MauritiusLocations.popularAreas.forEach { preset ->
                    FilterChip(
                        selected = area.equals(preset, ignoreCase = true),
                        onClick = { area = preset; errorMessage = null },
                        label = { Text(preset) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            OutlinedTextField(
                value = address,
                onValueChange = { address = it.take(300); errorMessage = null },
                label = { Text("Street address / landmark *") },
                placeholder = { Text("e.g., Royal Road, near Winners") },
                minLines = 2,
                maxLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("order_address_input")
            )

            SectionLabel("Items & Amount")
            OutlinedTextField(
                value = items,
                onValueChange = { items = it.take(500); errorMessage = null },
                label = { Text("Items ordered *") },
                placeholder = { Text("e.g., 2x Linen Dress (M), 1x Tote Bag") },
                minLines = 2,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("order_items_input")
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter { ch -> ch.isDigit() }.take(8)
                        errorMessage = null
                    },
                    label = { Text("Total (Rs) *") },
                    prefix = { Text("Rs ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("order_amount_input")
                )
                OutlinedTextField(
                    value = amountPaidText,
                    onValueChange = {
                        amountPaidText = it.filter { ch -> ch.isDigit() }.take(8)
                        errorMessage = null
                    },
                    label = { Text("Paid so far") },
                    prefix = { Text("Rs ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("order_paid_input")
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = amountPaidText == "0" || amountPaidText.isBlank(),
                    onClick = { amountPaidText = "0" },
                    label = { Text("Unpaid (Rs 0)") }
                )
                FilterChip(
                    selected = amountText.isNotBlank() && amountPaidText == amountText,
                    onClick = {
                        if (amountText.isNotBlank()) {
                            amountPaidText = amountText
                            if (status == OrderStatus.NEW) status = OrderStatus.PAID
                        }
                    },
                    label = { Text("Paid in Full") }
                )
            }

            SectionLabel("Payment Method")
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                PaymentMethod.entries.forEach { method ->
                    FilterChip(
                        selected = paymentMethod == method,
                        onClick = { paymentMethod = method },
                        label = { Text(method.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }

            SectionLabel("Order Status")
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                OrderStatus.entries.forEach { st ->
                    FilterChip(
                        selected = status == st,
                        onClick = {
                            status = st
                            if (st == OrderStatus.PAID && amountText.isNotBlank()) {
                                amountPaidText = amountText
                            }
                        },
                        label = { Text(st.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }

            SectionLabel("Sales Channel")
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                SalesChannel.entries.forEach { ch ->
                    FilterChip(
                        selected = source == ch,
                        onClick = { source = ch },
                        label = { Text(ch.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(300) },
                label = { Text("Notes / courier instructions (optional)") },
                placeholder = { Text("e.g., Call before arriving, leave at gate") },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = {
                    val total = amountText.toLongOrNull()
                    val paid = if (amountPaidText.isBlank()) 0L else amountPaidText.toLongOrNull()
                    when {
                        customerName.trim().isEmpty() -> errorMessage = "Please enter the customer's name."
                        phone.trim().length < 4 -> errorMessage = "Please enter a valid phone number."
                        area.trim().isEmpty() -> errorMessage = "Please choose or type a Mauritius area."
                        address.trim().isEmpty() -> errorMessage = "Please enter the delivery address."
                        items.trim().isEmpty() -> errorMessage = "Please describe the items ordered."
                        total == null || total < 0L || total > 10_000_000L -> errorMessage = "Enter a valid amount in Rs."
                        paid == null || paid < 0L || paid > total -> errorMessage = "Paid amount cannot exceed the total Rs."
                        else -> {
                            onSave(
                                OrderDraft(
                                    id = initialDraft.id,
                                    customerName = customerName.trim(),
                                    phone = phone.trim(),
                                    address = address.trim(),
                                    area = area.trim(),
                                    items = items.trim(),
                                    amountRs = total,
                                    amountPaidRs = if (status == OrderStatus.PAID) total else paid,
                                    status = status,
                                    paymentMethod = paymentMethod,
                                    source = source,
                                    notes = notes.trim()
                                )
                            )
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_order_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Saving...")
                } else {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isEditing) stringResource(R.string.action_update_order) else stringResource(R.string.action_save_order),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary
    )
}

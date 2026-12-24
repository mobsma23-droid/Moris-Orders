package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CatalogueItem
import com.example.model.CatalogueItemDraft
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.CoralSecondaryContainerLight
import com.example.ui.theme.CoralSecondaryLight
import com.example.ui.theme.OnWhatsAppGreenContainer
import com.example.ui.theme.WhatsAppGreenContainer
import com.example.ui.viewmodel.UiState
import com.example.util.MauritiusFormatters

@Composable
fun SellerCatalogueScreen(
    itemsState: UiState<List<CatalogueItem>>,
    isSaving: Boolean,
    onSaveItem: (CatalogueItemDraft, onSuccess: () -> Unit) -> Unit,
    onToggleStock: (CatalogueItem) -> Unit,
    onDeleteItem: (CatalogueItem) -> Unit
) {
    var editingDraft by remember { mutableStateOf<CatalogueItemDraft?>(null) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<CatalogueItem?>(null) }

    when (itemsState) {
        UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        is UiState.Error -> EmptyStateView(title = "Could not load items", subtitle = itemsState.message)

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
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Catalogue", style = MaterialTheme.typography.headlineMedium)
                            Text(
                                text = "${allItems.size} item${if (allItems.size == 1) "" else "s"} • Auto-sorted by category",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { editingDraft = CatalogueItemDraft() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_catalogue_item_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Item")
                        }
                    }
                }

                if (categories.isNotEmpty()) {
                    item(key = "category_chips") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("All (${allItems.size})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                            categories.forEach { cat ->
                                val count = allItems.count {
                                    it.category.ifBlank { MauritiusFormatters.classifyItemCategory(it.name, it.description) } == cat
                                }
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                    label = { Text("$cat ($count)") },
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
                            title = "Your catalogue is empty",
                            subtitle = "Add products with prices in Rs so customers who join with your Reference Code can browse and order directly.",
                            actionLabel = "Add First Item",
                            onAction = { editingDraft = CatalogueItemDraft() }
                        )
                    }
                } else {
                    items(visibleItems, key = { it.id }) { item ->
                        val effectiveCategory = item.category.ifBlank {
                            MauritiusFormatters.classifyItemCategory(item.name, item.description)
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingDraft = CatalogueItemDraft(
                                        id = item.id,
                                        name = item.name,
                                        description = item.description,
                                        priceRs = item.priceRs,
                                        category = effectiveCategory,
                                        inStock = item.inStock
                                    )
                                }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = MauritiusFormatters.formatRs(item.priceRs),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant
                                            ) {
                                                Text(
                                                    text = effectiveCategory,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (item.inStock) WhatsAppGreenContainer else CoralSecondaryContainerLight
                                    ) {
                                        Text(
                                            text = if (item.inStock) "In stock" else "Sold out",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (item.inStock) OnWhatsAppGreenContainer else CoralSecondaryLight,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                if (item.description.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = item.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = if (item.inStock) "Available" else "Hidden from cart",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Switch(
                                            checked = item.inStock,
                                            onCheckedChange = { onToggleStock(item) }
                                        )
                                    }

                                    Row {
                                        IconButton(onClick = {
                                            editingDraft = CatalogueItemDraft(
                                                id = item.id,
                                                name = item.name,
                                                description = item.description,
                                                priceRs = item.priceRs,
                                                category = effectiveCategory,
                                                inStock = item.inStock
                                            )
                                        }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit ${item.name}", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { pendingDelete = item }) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = "Delete ${item.name}",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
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

    editingDraft?.let { draft ->
        ItemEditorDialog(
            initial = draft,
            isSaving = isSaving,
            onDismiss = { editingDraft = null },
            onSave = { updated ->
                onSaveItem(updated) { editingDraft = null }
            }
        )
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove ${item.name}?") },
            text = { Text("Customers will no longer see this item in your catalogue.") },
            confirmButton = {
                Button(onClick = { onDeleteItem(item); pendingDelete = null }) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ItemEditorDialog(
    initial: CatalogueItemDraft,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (CatalogueItemDraft) -> Unit
) {
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var priceText by remember(initial.id) { mutableStateOf(if (initial.priceRs > 0L) initial.priceRs.toString() else "") }
    var description by remember(initial.id) { mutableStateOf(initial.description) }
    var category by remember(initial.id) { mutableStateOf(initial.category) }
    var inStock by remember(initial.id) { mutableStateOf(initial.inStock) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val suggestedCategory = remember(name, description) {
        if (name.length >= 3) MauritiusFormatters.classifyItemCategory(name, description) else ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Inventory2, contentDescription = null) },
        title = { Text(if (initial.id.isNullOrBlank()) "Add Catalogue Item" else "Edit Item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(100); errorMsg = null },
                    label = { Text("Item Name *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth().testTag("item_name_input")
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { ch -> ch.isDigit() }.take(8); errorMsg = null },
                    label = { Text("Price (Rs) *") },
                    prefix = { Text("Rs ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("item_price_input")
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it.take(60) },
                    label = { Text("Category (auto-detected if empty)") },
                    placeholder = { Text(suggestedCategory.ifBlank { "e.g., Clothing, Bags" }) },
                    singleLine = true,
                    trailingIcon = {
                        if (suggestedCategory.isNotBlank() && category != suggestedCategory) {
                            IconButton(onClick = { category = suggestedCategory }) {
                                Icon(
                                    Icons.Filled.AutoAwesome,
                                    contentDescription = "Apply suggested category $suggestedCategory",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(400) },
                    label = { Text("Description / sizes (optional)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("In Stock", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = inStock, onCheckedChange = { inStock = it })
                }
                if (errorMsg != null) {
                    Text(errorMsg ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val price = priceText.toLongOrNull()
                    when {
                        name.trim().isEmpty() -> errorMsg = "Enter an item name."
                        price == null || price < 0L -> errorMsg = "Enter a valid price in Rs."
                        else -> onSave(
                            CatalogueItemDraft(
                                id = initial.id,
                                name = name.trim(),
                                description = description.trim(),
                                priceRs = price,
                                category = category.trim().ifBlank { MauritiusFormatters.classifyItemCategory(name, description) },
                                inStock = inStock
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_item_button")
            ) {
                Text(if (isSaving) "Saving..." else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

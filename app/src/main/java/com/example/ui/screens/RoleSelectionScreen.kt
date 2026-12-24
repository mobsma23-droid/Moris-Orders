package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.util.MauritiusFormatters

private enum class RoleSetupStep { CHOOSE, SELLER_FORM, CUSTOMER_FORM }

@Composable
fun RoleSelectionScreen(
    userDisplayName: String,
    isSaving: Boolean,
    initialMode: String? = null,
    onCreateShop: (shopName: String, phone: String, juiceNumber: String, onError: (String) -> Unit) -> Unit,
    onJoinShop: (code: String, onError: (String) -> Unit) -> Unit,
    onSignOut: () -> Unit
) {
    var step by remember(initialMode) {
        mutableStateOf(
            when (initialMode) {
                "SELLER" -> RoleSetupStep.SELLER_FORM
                "CUSTOMER" -> RoleSetupStep.CUSTOMER_FORM
                else -> RoleSetupStep.CHOOSE
            }
        )
    }
    var shopName by remember { mutableStateOf("") }
    var sellerPhone by remember { mutableStateOf("") }
    var juiceNumber by remember { mutableStateOf("") }
    var refCode by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (step != RoleSetupStep.CHOOSE) {
                    IconButton(onClick = { step = RoleSetupStep.CHOOSE; errorMsg = null }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back to role choice")
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text("Moris Orders", style = MaterialTheme.typography.titleLarge)
                    }
                }

                TextButton(onClick = onSignOut) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sign out")
                }
            }

            when (step) {
                RoleSetupStep.CHOOSE -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (userDisplayName.isNotBlank()) "Welcome, ${userDisplayName.substringBefore(" ")}" else "Welcome!",
                            style = MaterialTheme.typography.headlineLarge
                        )
                        Text(
                            text = "How will you use Moris Orders today?",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    RoleChoiceCard(
                        icon = Icons.Filled.Storefront,
                        title = "I am a Seller (Create Shop)",
                        subtitle = "Manage orders from WhatsApp, Facebook, Instagram & TikTok, track payments, publish items, and share your unique Shop Code.",
                        accentPrimary = true,
                        onClick = { step = RoleSetupStep.SELLER_FORM; errorMsg = null },
                        modifier = Modifier.testTag("choose_seller_button")
                    )

                    RoleChoiceCard(
                        icon = Icons.Filled.ShoppingBag,
                        title = "I am a Customer (Join a Shop)",
                        subtitle = "Enter a seller's Reference Code (like MOR-4821) to browse their catalogue and send orders directly.",
                        accentPrimary = false,
                        onClick = { step = RoleSetupStep.CUSTOMER_FORM; errorMsg = null },
                        modifier = Modifier.testTag("choose_customer_button")
                    )
                }

                RoleSetupStep.SELLER_FORM -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Create your shop",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "We'll automatically generate a unique Reference Code you can share with customers on WhatsApp.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            OutlinedTextField(
                                value = shopName,
                                onValueChange = { shopName = it.take(80); errorMsg = null },
                                label = { Text("Shop Name *") },
                                placeholder = { Text("e.g., Island Glow Boutique") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("create_shop_name_input")
                            )
                            OutlinedTextField(
                                value = sellerPhone,
                                onValueChange = { sellerPhone = it.take(30) },
                                label = { Text("Shop Phone / WhatsApp (optional)") },
                                placeholder = { Text("e.g., 5712 3456") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = juiceNumber,
                                onValueChange = { juiceNumber = it.take(30) },
                                label = { Text("MCB Juice Number (optional)") },
                                placeholder = { Text("Shown to customers & payment reminders") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (errorMsg != null) {
                                Text(
                                    text = errorMsg ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Button(
                                onClick = {
                                    if (shopName.trim().isEmpty()) {
                                        errorMsg = "Please enter your shop name."
                                    } else {
                                        errorMsg = null
                                        onCreateShop(shopName, sellerPhone, juiceNumber) { errorMsg = it }
                                    }
                                },
                                enabled = !isSaving,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("confirm_create_shop_button")
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Create Shop & Get Code")
                                }
                            }
                        }
                    }
                }

                RoleSetupStep.CUSTOMER_FORM -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Join a shop",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "Ask your seller for their Reference Code (for example, GLOW-4821).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(18.dp)
                        ) {
                            OutlinedTextField(
                                value = refCode,
                                onValueChange = {
                                    refCode = MauritiusFormatters.normalizeReferenceCode(it).take(14)
                                    errorMsg = null
                                },
                                label = { Text("Shop Reference Code") },
                                placeholder = { Text("MOR-4821") },
                                leadingIcon = { Icon(Icons.Filled.QrCode2, contentDescription = null) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("join_code_input")
                            )
                            if (errorMsg != null) {
                                Text(
                                    text = errorMsg ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Button(
                                onClick = {
                                    if (refCode.isBlank()) {
                                        errorMsg = "Please enter the seller's reference code."
                                    } else {
                                        errorMsg = null
                                        onJoinShop(refCode) { errorMsg = it }
                                    }
                                },
                                enabled = !isSaving,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("confirm_join_shop_button")
                            ) {
                                if (isSaving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Join Shop & Browse Items")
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
private fun RoleChoiceCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (accentPrimary) 1.5.dp else 1.dp,
            color = if (accentPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        tonalElevation = if (accentPrimary) 2.dp else 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(18.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (accentPrimary) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.secondaryContainer
                    )
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (accentPrimary) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

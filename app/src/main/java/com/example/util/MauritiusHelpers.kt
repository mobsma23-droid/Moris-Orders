package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.model.Order
import com.example.model.OrderStatus
import com.example.model.PaymentMethod
import com.example.model.SellerProfile
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class WhatsAppTemplate(val title: String, val shortTitle: String) {
    ORDER_CONFIRMED("Order Confirmed", "Confirmed"),
    PAYMENT_REMINDER("Payment Reminder", "Payment"),
    PACKED_READY("Packed & Ready", "Packed"),
    ON_THE_WAY("On the Way", "On the way"),
    DELIVERED_THANKS("Delivered & Thanks", "Delivered")
}

data class OrderPriorityResult(
    val score: Int,
    val label: String,
    val reasons: List<String>
)

object MauritiusFormatters {
    fun formatRs(amount: Long): String {
        val formatted = NumberFormat.getIntegerInstance(Locale.US).format(amount)
        return "Rs $formatted"
    }

    fun formatDate(date: Date?): String {
        if (date == null) return "Just now"
        return SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(date)
    }

    fun toWhatsAppDigits(rawPhone: String): String {
        val digits = rawPhone.filter { it.isDigit() }
        return when {
            digits.startsWith("00") && digits.length > 4 -> digits.drop(2)
            digits.length == 8 -> "230$digits"
            digits.length == 7 -> "230$digits"
            else -> digits
        }
    }

    // ─── Rule-Based Classification & Priority Scoring ───────────────────────────

    /**
     * Automatically classifies a Mauritius town/village into its delivery region.
     */
    fun regionForArea(area: String): String {
        val a = area.trim().lowercase(Locale.US)
        return when {
            a.contains("port louis") || a.contains("pailles") || a.contains("cassis") ||
                a.contains("roche bois") || a.contains("sainte croix") || a.contains("vallée pitot") -> "Port Louis"

            a.contains("grand baie") || a.contains("triolet") || a.contains("goodlands") ||
                a.contains("pamplemousses") || a.contains("rivière du rempart") || a.contains("pereybère") ||
                a.contains("pereybere") || a.contains("trou aux biches") || a.contains("cap malheureux") ||
                a.contains("fond du sac") || a.contains("terrier") || a.contains("terre rouge") ||
                a.contains("long mountain") -> "North"

            a.contains("quatre bornes") || a.contains("rose hill") || a.contains("beau bassin") ||
                a.contains("curepipe") || a.contains("vacoas") || a.contains("phoenix") ||
                a.contains("moka") || a.contains("st pierre") || a.contains("saint pierre") ||
                a.contains("floreal") || a.contains("floréal") || a.contains("coromandel") ||
                a.contains("eau coulée") || a.contains("trianon") || a.contains("ebene") ||
                a.contains("ébène") -> "Plaines Wilhems & Moka"

            a.contains("flacq") || a.contains("belle mare") || a.contains("trou d'eau douce") ||
                a.contains("quartier militaire") || a.contains("bel air") || a.contains("lallmatie") ||
                a.contains("brisee verd") || a.contains("brisée verd") -> "East"

            a.contains("flic en flac") || a.contains("bambous") || a.contains("tamarin") ||
                a.contains("black river") || a.contains("rivière noire") || a.contains("albion") ||
                a.contains("case noyale") || a.contains("le morne") || a.contains("petite rivière") -> "West"

            a.contains("mahébourg") || a.contains("mahebourg") || a.contains("rose belle") ||
                a.contains("plaine magnien") || a.contains("souillac") || a.contains("chemin grenier") ||
                a.contains("blue bay") || a.contains("rivière des anguilles") || a.contains("l'escalier") ||
                a.contains("st hubert") -> "South"

            else -> "Other Areas"
        }
    }

    /**
     * Rule-based item category classifier so sellers can auto-sort catalogue items into clean categories.
     */
    fun classifyItemCategory(name: String, description: String = ""): String {
        val text = "$name $description".lowercase(Locale.US)
        return when {
            listOf("dress", "shirt", "tshirt", "t-shirt", "top", "jeans", "pant", "short", "skirt", "jacket", "kurti", "saree", "hoodie", "abayas", "abaya", "linen", "cotton").any { text.contains(it) } -> "Clothing"
            listOf("shoe", "sneaker", "sandal", "heel", "slipper", "boot", "slide", "loafer").any { text.contains(it) } -> "Footwear"
            listOf("bag", "tote", "purse", "wallet", "backpack", "clutch", "handbag", "pouch").any { text.contains(it) } -> "Bags"
            listOf("perfume", "scent", "serum", "cream", "lotion", "lipstick", "makeup", "oil", "soap", "skincare", "mask", "shampoo", "gloss").any { text.contains(it) } -> "Beauty"
            listOf("ring", "necklace", "bracelet", "earring", "watch", "jewel", "chain", "sunglass").any { text.contains(it) } -> "Accessories"
            listOf("phone", "case", "charger", "cable", "earbud", "headphone", "speaker", "lamp", "gadget", "usb").any { text.contains(it) } -> "Electronics"
            listOf("cake", "cookie", "achard", "spicy", "snack", "honey", "tea", "coffee", "juice", "sweet", "box", "treat", "brownie", "macaron").any { text.contains(it) } -> "Food & Treats"
            listOf("candle", "mug", "pillow", "cushion", "decor", "vase", "towel", "bedsheet", "blanket", "home").any { text.contains(it) } -> "Home"
            else -> "General"
        }
    }

    /**
     * Automatically evaluates delivery dispatch rules and computes a 0–100 priority score per order.
     */
    fun scoreOrderPriority(order: Order, nowMillis: Long = System.currentTimeMillis()): OrderPriorityResult {
        var score = 20
        val reasons = mutableListOf<String>()

        when (order.parsedStatus) {
            OrderStatus.PACKED -> {
                score += 30
                reasons.add("Packed & ready")
            }
            OrderStatus.PAID -> {
                score += 20
                reasons.add("Paid")
            }
            OrderStatus.NEW -> {
                score += 5
            }
            else -> {}
        }

        if (order.amountOwedRs == 0L && order.amountRs > 0L) {
            score += 15
            reasons.add("Settled")
        } else if (order.parsedPaymentMethod != PaymentMethod.COD && order.amountOwedRs > 0L) {
            score -= 10
            reasons.add("Awaiting ${order.parsedPaymentMethod.shortLabel}")
        }

        val ageHours = order.createdAt?.toDate()?.time?.let { (nowMillis - it) / 3_600_000L } ?: 0L
        if (ageHours >= 48L) {
            score += 25
            reasons.add("48h+ waiting")
        } else if (ageHours >= 24L) {
            score += 15
            reasons.add("24h+ waiting")
        }

        if (order.amountRs >= 2500L) {
            score += 15
            reasons.add("High value")
        }

        val noteLower = order.notes.lowercase(Locale.US)
        if (noteLower.contains("urgent") || noteLower.contains("today") || noteLower.contains("asap") || noteLower.contains("birthday") || noteLower.contains("gift")) {
            score += 20
            reasons.add("Urgent note")
        }

        val clamped = score.coerceIn(0, 100)
        val label = when {
            clamped >= 70 -> "High"
            clamped >= 45 -> "Medium"
            else -> "Normal"
        }
        return OrderPriorityResult(score = clamped, label = label, reasons = reasons)
    }

    // ─── WhatsApp Templates & Placeholder Resolution ────────────────────────────

    fun rawTemplateText(template: WhatsAppTemplate): String = when (template) {
        WhatsAppTemplate.ORDER_CONFIRMED ->
            "Hi {name}! Thank you for your order with {shop}.\n" +
                "Items: {items}\n" +
                "Total: {total} ({payment})\n" +
                "Status: {status}\n" +
                "Delivery to: {area}\n" +
                "We'll update you as soon as it's packed."

        WhatsAppTemplate.PAYMENT_REMINDER ->
            "Hi {name}, a friendly reminder that {owed} is still pending for your order ({items}) with {shop}. " +
                "Status: {status}. Please settle via {payment}{juiceInfo}. Thank you!"

        WhatsAppTemplate.PACKED_READY ->
            "Hi {name}, good news! Your order ({items}) from {shop} is {status} and ready for delivery to {area}. Total: {total} | Due: {owed}."

        WhatsAppTemplate.ON_THE_WAY ->
            "Hi {name}, your order is on the way! Our courier is heading to {address}, {area}.\n" +
                "Items: {items}\n" +
                "Status: {status}\n" +
                "Amount to pay: {owed} ({payment}). Please keep your phone handy."

        WhatsAppTemplate.DELIVERED_THANKS ->
            "Hi {name}, your order ({items}) — {total} — is {status}! Thank you for shopping with {shop}. We hope you love it!"
    }

    fun resolveWhatsAppPlaceholders(
        rawTemplate: String,
        order: Order,
        profile: SellerProfile
    ): String {
        val shop = profile.shopName.trim().ifBlank { "our shop" }
        val firstName = order.customerName.trim().substringBefore(" ").ifBlank { "there" }
        val totalText = formatRs(order.amountRs)
        val owedText = if (order.amountOwedRs > 0L) formatRs(order.amountOwedRs) else "Rs 0 (Paid)"
        val juiceInfo = if (profile.juiceNumber.isNotBlank() && order.parsedPaymentMethod == PaymentMethod.JUICE) {
            " to Juice ${profile.juiceNumber.trim()}"
        } else if (profile.juiceNumber.isNotBlank()) {
            " (or Juice ${profile.juiceNumber.trim()})"
        } else {
            ""
        }

        return rawTemplate
            .replace("{name}", firstName)
            .replace("{items}", order.items)
            .replace("{total}", totalText)
            .replace("{owed}", owedText)
            .replace("{status}", order.parsedStatus.label)
            .replace("{payment}", order.parsedPaymentMethod.label)
            .replace("{area}", order.area)
            .replace("{address}", order.address)
            .replace("{shop}", shop)
            .replace("{juiceInfo}", juiceInfo)
    }

    fun buildWhatsAppMessage(
        template: WhatsAppTemplate,
        order: Order,
        profile: SellerProfile
    ): String = resolveWhatsAppPlaceholders(rawTemplateText(template), order, profile)

    fun buildCourierListText(
        groupedOrders: Map<String, List<Order>>,
        shopName: String,
        groupedByRegion: Boolean = false
    ): String {
        val headerShop = shopName.trim().ifBlank { "Moris Orders" }
        val totalOrders = groupedOrders.values.sumOf { it.size }
        val grandTotalCod = groupedOrders.values.flatten().sumOf { it.amountOwedRs }
        val groupWord = if (groupedByRegion) "REGION" else "AREA"

        val sb = StringBuilder()
        sb.appendLine("DELIVERY LIST BY $groupWord — $headerShop")
        sb.appendLine("$totalOrders stop${if (totalOrders == 1) "" else "s"} • Total to collect: ${formatRs(grandTotalCod)}")
        sb.appendLine("────────────────────────")

        groupedOrders.entries.forEach { (group, areaOrders) ->
            val areaCollect = areaOrders.sumOf { it.amountOwedRs }
            sb.appendLine()
            sb.appendLine("📍 ${group.uppercase(Locale.getDefault())} (${areaOrders.size}) — Collect ${formatRs(areaCollect)}")
            areaOrders
                .sortedByDescending { scoreOrderPriority(it).score }
                .forEachIndexed { idx, order ->
                    val priority = scoreOrderPriority(order)
                    val paymentTag = if (order.amountOwedRs == 0L) {
                        "PAID"
                    } else {
                        "COLLECT ${formatRs(order.amountOwedRs)} (${order.parsedPaymentMethod.shortLabel})"
                    }
                    sb.appendLine("${idx + 1}. [${priority.label.uppercase(Locale.US)} ${priority.score}] ${order.customerName} | ${order.phone}")
                    sb.appendLine("   Addr: ${order.address}, ${order.area}")
                    sb.appendLine("   Items: ${order.items}")
                    sb.appendLine("   Pay: $paymentTag")
                    if (order.notes.isNotBlank()) {
                        sb.appendLine("   Note: ${order.notes}")
                    }
                }
        }
        return sb.toString().trim()
    }

    fun generateReferenceCode(shopName: String): String {
        val lettersOnly = shopName.uppercase(Locale.US).filter { it in 'A'..'Z' || it in '0'..'9' }
        val prefix = when {
            lettersOnly.length >= 4 -> lettersOnly.take(4)
            lettersOnly.length >= 2 -> lettersOnly
            else -> "MOR"
        }
        val digits = (1000..9999).random()
        return "$prefix-$digits"
    }

    fun normalizeReferenceCode(input: String): String =
        input.trim().uppercase(Locale.US).replace(" ", "")

    fun buildShopInviteMessage(shopName: String, referenceCode: String): String =
        "Hi! Browse my latest items and order directly from $shopName on Moris Orders.\n" +
            "Enter my Shop Reference Code: $referenceCode"
}

object ExternalActions {
    fun openWhatsApp(context: Context, phone: String, message: String) {
        val digits = MauritiusFormatters.toWhatsAppDigits(phone)
        val encoded = Uri.encode(message)
        val uri = if (digits.isNotBlank()) {
            Uri.parse("https://wa.me/$digits?text=$encoded")
        } else {
            Uri.parse("https://wa.me/?text=$encoded")
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            shareText(context, message, "Send message")
        }
    }

    fun dialPhone(context: Context, phone: String) {
        val clean = phone.filter { it.isDigit() || it == '+' }
        if (clean.isBlank()) return
        try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Could not open phone dialer", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareText(context: Context, text: String, chooserTitle: String) {
        try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (_: Exception) {
            copyToClipboard(context, chooserTitle, text)
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }
}

package com.example.util

import com.example.model.CatalogueItem
import com.example.model.MauritiusLocations
import java.security.MessageDigest
import java.util.Locale

data class ParsedWhatsAppOrder(
    val isOrderCandidate: Boolean,
    val orderSignalScore: Int,
    val signalReasons: List<String>,
    val dedupHash: String,
    val senderName: String,
    val rawMessage: String,
    val parsedPhone: String,
    val parsedArea: String,
    val parsedItems: String,
    val parsedAmountRs: Long,
    val sourcePackage: String,
    val receivedAtMillis: Long
)

object WhatsAppOrderParser {
    const val MIN_ORDER_SIGNAL_SCORE = 35
    private const val DEDUP_BUCKET_MILLIS = 120_000L // 2-minute window for grouped notification updates

    private val orderKeywords = listOf(
        "order", "commande", "buy", "want", "need", "reserve", "book", "take",
        "send me", "deliver", "delivery", "livraison", "cod", "cash on delivery",
        "juice", "bank transfer", "available", "price", "size ", "qty", "quantity"
    )

    private val noisePhrases = listOf(
        "checking for new messages",
        "missed voice call",
        "missed video call",
        "incoming voice call",
        "incoming video call",
        "calling",
        "ringing",
        "ongoing voice call",
        "ongoing video call",
        "backing up messages",
        "backup in progress",
        "whatsapp web is currently active",
        "this message was deleted",
        "reacted ",
        "waiting for this message"
    )

    private val summaryOnlyRegex = Regex("""^\d+\s+(new\s+)?messages?(\s+from\s+\d+\s+chats?)?$""", RegexOption.IGNORE_CASE)
    private val phoneRegex = Regex("""(?<!\d)(?:\+?230[\s-]?)?([45]\d{3}[\s-]?\d{4}|\d{8})(?!\d)""")
    private val amountRegexList = listOf(
        Regex("""(?:rs\.?|mur)\s*([0-9][0-9,\s]{0,8})""", RegexOption.IGNORE_CASE),
        Regex("""([0-9][0-9,]{1,7})\s*(?:rs\.?|mur|rupees?)\b""", RegexOption.IGNORE_CASE)
    )
    private val qtyRegex = Regex("""\b(?:\d{1,2}\s*[x×]|[x×]\s*\d{1,2}|qty[:\s]*\d{1,2}|\d{1,2}\s*(?:pcs?|pieces?|boxes?|packs?|bottles?|bags?|dresses?|shirts?|sets?|pairs?))\b""", RegexOption.IGNORE_CASE)

    private val extraAreas = listOf(
        "Grand Bay" to "Grand Baie",
        "Mahebourg" to "Mahébourg",
        "Pereybere" to "Pereybère",
        "St Pierre" to "Saint Pierre",
        "Saint Pierre" to "Saint Pierre",
        "Ebene" to "Ébène",
        "Trianon" to "Trianon",
        "Floreal" to "Floréal",
        "Coromandel" to "Coromandel",
        "Albion" to "Albion",
        "Tamarin" to "Tamarin",
        "Black River" to "Black River",
        "Riviere Noire" to "Black River",
        "Eau Coulee" to "Eau Coulée",
        "Belle Mare" to "Belle Mare",
        "Quartier Militaire" to "Quartier Militaire",
        "Chemin Grenier" to "Chemin Grenier",
        "Blue Bay" to "Blue Bay",
        "Pailles" to "Pailles"
    )

    fun isNoiseNotification(senderName: String, rawMessage: String): Boolean {
        val cleanText = rawMessage.trim().lowercase(Locale.US)
        val cleanSender = senderName.trim().lowercase(Locale.US)
        if (cleanText.isEmpty()) return true
        if (cleanSender == "whatsapp" || cleanSender == "whatsapp business") return true
        if (summaryOnlyRegex.matches(cleanText)) return true
        if (noisePhrases.any { cleanText.contains(it) }) return true
        return false
    }

    fun parse(
        senderName: String,
        rawMessage: String,
        sourcePackage: String,
        receivedAtMillis: Long
    ): ParsedWhatsAppOrder {
        val cleanSender = senderName.trim().take(100).ifBlank { "WhatsApp Customer" }
        val cleanMessage = rawMessage.trim().replace(Regex("[\\r\\t]+"), " ").take(1500)
        val lower = cleanMessage.lowercase(Locale.US)

        var score = 0
        val reasons = mutableListOf<String>()

        val matchedKeyword = orderKeywords.firstOrNull { lower.contains(it) }
        if (matchedKeyword != null) {
            score += 25
            reasons.add("Keyword: ${matchedKeyword.trim()}")
        }

        val hasQty = qtyRegex.containsMatchIn(cleanMessage)
        if (hasQty) {
            score += 20
            reasons.add("Quantity detected")
        }

        val amountRs = extractAmountRs(cleanMessage)
        if (amountRs > 0L) {
            score += 25
            reasons.add("Amount: ${MauritiusFormatters.formatRs(amountRs)}")
        }

        val area = extractMauritiusArea(cleanMessage)
        if (area.isNotEmpty()) {
            score += 20
            reasons.add("Area: $area")
        }

        val phone = extractPhone(cleanMessage)
        if (phone.isNotEmpty()) {
            score += 15
            reasons.add("Phone: $phone")
        }

        val clampedScore = score.coerceIn(0, 100)
        val itemsSnippet = extractItemsSnippet(cleanMessage)
        val dedupHash = computeDedupHash(sourcePackage, cleanSender, cleanMessage, receivedAtMillis)

        return ParsedWhatsAppOrder(
            isOrderCandidate = clampedScore >= MIN_ORDER_SIGNAL_SCORE && !isNoiseNotification(cleanSender, cleanMessage),
            orderSignalScore = clampedScore,
            signalReasons = reasons.take(10),
            dedupHash = dedupHash,
            senderName = cleanSender,
            rawMessage = cleanMessage,
            parsedPhone = phone,
            parsedArea = area,
            parsedItems = itemsSnippet,
            parsedAmountRs = amountRs,
            sourcePackage = sourcePackage,
            receivedAtMillis = maxOf(0L, receivedAtMillis)
        )
    }

    fun extractAmountRs(text: String): Long {
        for (regex in amountRegexList) {
            val match = regex.find(text) ?: continue
            val digits = match.groupValues[1].filter { it.isDigit() }
            val value = digits.toLongOrNull() ?: continue
            if (value in 1L..10_000_000L) return value
        }
        return 0L
    }

    fun extractPhone(text: String): String {
        val match = phoneRegex.find(text) ?: return ""
        return match.groupValues[1].replace(" ", "").replace("-", "").take(30)
    }

    fun extractMauritiusArea(text: String): String {
        val lower = text.lowercase(Locale.US)
        MauritiusLocations.popularAreas.forEach { area ->
            if (lower.contains(area.lowercase(Locale.US))) return area
        }
        extraAreas.forEach { (needle, canonical) ->
            if (lower.contains(needle.lowercase(Locale.US))) return canonical
        }
        return ""
    }

    private fun extractItemsSnippet(text: String): String {
        val singleLine = text.replace("\n", ", ").trim()
        return singleLine.take(180)
    }

    fun computeDedupHash(
        sourcePackage: String,
        senderName: String,
        rawMessage: String,
        receivedAtMillis: Long
    ): String {
        val bucket = (receivedAtMillis / DEDUP_BUCKET_MILLIS).coerceAtLeast(0L)
        val normSender = senderName.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
        val normMsg = rawMessage.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")
        val input = "$sourcePackage|$normSender|$normMsg|$bucket"
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }
        return "wa_${hex.take(32)}"
    }

    /**
     * Suggests seller catalogue items whose name words appear in the captured WhatsApp message.
     */
    fun matchCatalogueItems(rawMessage: String, catalogue: List<CatalogueItem>): List<CatalogueItem> {
        val lower = rawMessage.lowercase(Locale.US)
        return catalogue.mapNotNull { item ->
            val nameLower = item.name.trim().lowercase(Locale.US)
            if (nameLower.isEmpty()) return@mapNotNull null
            val tokens = nameLower.split(Regex("[^a-z0-9]+")).filter { it.length >= 3 }
            val matchScore = when {
                lower.contains(nameLower) -> 100
                tokens.isNotEmpty() -> tokens.count { lower.contains(it) } * 20
                else -> 0
            }
            if (matchScore >= 20) item to matchScore else null
        }
            .sortedByDescending { it.second }
            .take(5)
            .map { it.first }
    }
}

package com.example.proxystore

object PaymentParser {
    data class ParsedPayment(
        val platform: String,
        val trxId: String,
        val amount: Double
    )

    fun parse(text: String, packageName: String = ""): ParsedPayment? {
        if (text.isBlank()) return null
        val low = text.lowercase()
        val pkg = packageName.lowercase()

        val platform = when {
            pkg.contains("nagad") || low.contains("nagad") -> "NAGAD"
            pkg.contains("bkash") || low.contains("bkash") -> "BKASH"
            pkg.contains("rocket") || low.contains("dbbl") || low.contains("rocket") -> "ROCKET"
            else -> return null
        }

        // Ignore outgoing/failed alerts unless it is a received/cash-in confirmation
        val isIncoming = low.contains("received") || low.contains("cash in") || low.contains("got tk") || low.contains("পেয়েছেন") || low.contains("trxid") || low.contains("txn id")
        if (!isIncoming && !low.contains("tk") && !low.contains("bdt")) return null

        val trxRegex = Regex("(?:trx\\s*id|txn\\s*id|txnid|transaction\\s*id)[:\\s-]*([A-Za-z0-9]{6,20})", RegexOption.IGNORE_CASE)
        val trxId = trxRegex.find(text)?.groupValues?.get(1)?.trim()?.uppercase().orEmpty()
        if (trxId.isBlank()) return null

        val amtRegex1 = Regex("(?:tk|bdt|amount|৳)[:\\s]*([0-9,]+(?:\\.[0-9]{1,2})?)", RegexOption.IGNORE_CASE)
        val amtRegex2 = Regex("([0-9,]+(?:\\.[0-9]{1,2})?)\\s*(?:tk|bdt|৳)", RegexOption.IGNORE_CASE)
        val rawAmt = (amtRegex1.find(text)?.groupValues?.get(1) ?: amtRegex2.find(text)?.groupValues?.get(1))?.replace(",", "")
        val amount = rawAmt?.toDoubleOrNull() ?: 0.0
        if (amount <= 0.0) return null

        return ParsedPayment(platform = platform, trxId = trxId, amount = amount)
    }
}

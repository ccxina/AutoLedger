package com.autoledger.app.engine

import com.autoledger.app.data.model.CaptureChannel
import com.autoledger.app.data.model.PaymentPlatform
import com.autoledger.app.data.model.TransactionType

data class RawCaptureEvent(
    val platform: PaymentPlatform,
    val channel: CaptureChannel,
    val packageName: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val windowClassName: String = "",
    val texts: List<String> = emptyList(),
    val notificationTitle: String = "",
    val notificationText: String = "",
) {
    fun toDebugPayload(): String = buildString {
        appendLine("platform=${platform.name}, channel=${channel.name}, pkg=$packageName")
        if (windowClassName.isNotBlank()) appendLine("window=$windowClassName")
        if (notificationTitle.isNotBlank()) appendLine("notifTitle=$notificationTitle")
        if (notificationText.isNotBlank()) appendLine("notifText=$notificationText")
        if (texts.isNotEmpty()) {
            appendLine("texts(${texts.size}):")
            texts.take(120).forEachIndexed { idx, s ->
                appendLine("  [$idx] $s")
            }
        }
    }
}

data class ParsedTransaction(
    val amountCents: Long,
    val type: TransactionType,
    val merchant: String,
    val rawPaymentMethod: String = "",
    val platform: PaymentPlatform,
    val channel: CaptureChannel,
    val timestampMillis: Long,
    val externalOrderId: String? = null,
    val confidence: Int = 80,
    val rawSummary: String = "",
)

interface PlatformParser {
    val platform: PaymentPlatform
    fun parse(event: RawCaptureEvent): ParsedTransaction?
    fun parseAll(event: RawCaptureEvent): List<ParsedTransaction> = listOfNotNull(parse(event))
}

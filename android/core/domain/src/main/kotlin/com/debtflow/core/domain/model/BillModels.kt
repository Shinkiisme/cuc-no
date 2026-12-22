package com.debtflow.core.domain.model

import java.io.Serializable

/** One line of text found in a photo. The box is in pixels of the upright image. */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int)

/** One thing on a bill. [amountVnd] is what the whole line costs, already multiplied by [quantity]. */
data class BillItem(
    val id: String,
    val name: String,
    val quantity: Int,
    val amountVnd: Long,
    /** Set when the photo itself says whose item this is, as in a group food order. */
    val personName: String? = null,
    val reviewReason: String? = null
) : Serializable

/** Shipping, service, tax (positive) or a discount (negative): belongs to nobody in particular. */
data class BillCharge(val id: String, val label: String, val amountVnd: Long) : Serializable

data class BillDraft(
    val items: List<BillItem>,
    val charges: List<BillCharge>,
    /** What the bill says was paid in the end; null when it could not be read. */
    val statedTotalVnd: Long? = null,
    val title: String? = null
) : Serializable

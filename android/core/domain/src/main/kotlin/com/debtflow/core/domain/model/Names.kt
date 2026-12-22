package com.debtflow.core.domain.model

import java.text.Normalizer

/** Banks strip accents and change case, so names are compared in this form. */
fun foldName(value: String): String = Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").replace('đ', 'd')
    .replace(Regex("[\\s\\p{Z}]+"), " ")

/** True when two sender names can be one person: "Huy" typed by hand and "NGUYEN VAN HUY" from the bank, or one of them unknown. */
fun maybeSameName(a: String?, b: String?): Boolean {
    if (a.isNullOrBlank() || b.isNullOrBlank()) return true
    val (x, y) = foldName(a) to foldName(b)
    return x == y || x.endsWith(" $y") || y.endsWith(" $x")
}

fun sameName(a: String?, b: String?): Boolean =
    !a.isNullOrBlank() && !b.isNullOrBlank() && foldName(a) == foldName(b)

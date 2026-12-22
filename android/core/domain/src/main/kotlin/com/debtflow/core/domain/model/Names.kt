package com.debtflow.core.domain.model

import java.text.Normalizer

/** Banks strip accents and change case, so names are compared in this form. */
fun foldName(value: String): String = Normalizer.normalize(value.trim().lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").replace('đ', 'd')
    .replace(Regex("[\\s\\p{Z}]+"), " ")

fun sameName(a: String?, b: String?): Boolean =
    !a.isNullOrBlank() && !b.isNullOrBlank() && foldName(a) == foldName(b)

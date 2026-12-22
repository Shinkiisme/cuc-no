package com.debtflow.core.domain.engine

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.model.MoneyVnd.safeSubVnd
import com.debtflow.core.domain.model.MoneyVnd.safeSumVnd

internal fun Person.matchesSender(name: String?): Boolean =
    (aliases + displayName).any { sameName(it, name) }

internal fun balances(obligations: List<Obligation>, allocations: List<Allocation>): List<ObligationBalance> {
    val byItem = allocations.groupBy { it.obligationId }
    return obligations.map {
        val paid = safeSumVnd(byItem[it.id].orEmpty().map { a -> a.amountVnd })
        ObligationBalance(it, paid, safeSubVnd(it.amountVnd, paid))
    }
}

class ReconciliationEngine {
    fun reconcile(
        payment: Payment, people: List<Person>, obligations: List<Obligation>,
        activeAllocations: List<Allocation> = emptyList()
    ): ReconciliationResult {
        val empty = ReconciliationResult(payment.id, emptyList(), false)
        if (payment.verificationStatus != PaymentVerificationStatus.VERIFIED_IN_SCOPE ||
            payment.isOverpaymentSurplus || payment.amountVnd <= 0) return empty
        val active = activeAllocations.filter { it.status == AllocationStatus.ACTIVE }
        val existing = active.filter { it.paymentId == payment.id }
        val budget = safeSubVnd(payment.amountVnd, safeSumVnd(existing.map { it.amountVnd }))
        if (budget <= 0) return empty
        val items = obligations.filter { !it.isVoided && it.sessionId == payment.sessionId }
        val open = balances(items, active).filter { it.remainingVnd > 0 }.groupBy { it.obligation.personId }
        val assigned = existing.map { it.obligationId }.toSet()
        val owners = items.filter { it.id in assigned }.map { it.personId }.toSet()
        val truncated = mutableListOf<String>()
        val ranked = mutableListOf<Option>()
        val note = words(payment.note.orEmpty())
        for (person in people.distinctBy { it.id }) {
            if (owners.any { it != person.id } ||
                (payment.assignedPersonId != null && payment.assignedPersonId != person.id)) continue
            val rows = open[person.id].orEmpty().sortedByDescending { it.obligation.createdAtMillis }
            if (rows.size > 12) truncated += person.id
            val recent = rows.take(12)
            fun add(subset: List<ObligationBalance>) {
                option(person, payment, budget, note, subset)?.let(ranked::add)
            }
            for (i in recent.indices) {
                add(listOf(recent[i]))
                for (j in i + 1 until recent.size) {
                    add(listOf(recent[i], recent[j]))
                    for (k in j + 1 until recent.size) add(listOf(recent[i], recent[j], recent[k]))
                }
            }
        }
        ranked.sortWith(compareByDescending<Option> { it.candidate.score }
            .thenBy { it.candidate.unallocatedRemainderVnd }.thenByDescending { it.time })
        val top = ranked.firstOrNull() ?: return empty
        val choices = ranked.filter {
            val tied = it.candidate.score == top.candidate.score &&
                it.candidate.unallocatedRemainderVnd == top.candidate.unallocatedRemainderVnd
            val conflict = it.candidate.personId != top.candidate.personId &&
                ((it.sender && !top.sender) || (it.specific && !top.specific && it.candidate.isExactMatch))
            tied || conflict
        }
        // Several people fit the sender's name: ask, even when only one of them has a matching debt.
        val namesakes = if (owners.isNotEmpty() || payment.assignedPersonId != null) emptyList()
            else people.distinctBy { it.id }.filter { it.matchesSender(payment.senderName) }.map { it.displayName }
        val ambiguous = choices.size > 1 || namesakes.size > 1 || (!payment.senderName.isNullOrBlank() && !top.sender && !top.specific)
        val names = (choices.map { it.candidate.personName } + namesakes.takeIf { it.size > 1 }.orEmpty()).distinct()
        val labels = choices.map { it.label }.distinct()
        val amount = MoneyVnd.formatVnd(budget)
        val question = when {
            names.size > 1 -> "${payment.senderName ?: "Người gửi"} chuyển $amount trả hộ ${names.joinToString(" hay ")}?"
            labels.size > 1 -> "$amount này cho ${labels.joinToString(" hay ")}?"
            ambiguous && !top.sender && !payment.senderName.isNullOrBlank() -> "${payment.senderName} chuyển $amount trả hộ ${names.first()} phải không?"
            else -> null
        }
        return ReconciliationResult(payment.id, ranked.map { it.candidate }, ambiguous, question,
            truncated.isNotEmpty(), truncated)
    }

    private data class Option(
        val candidate: ReconciliationCandidate, val time: Long, val label: String,
        val sender: Boolean, val specific: Boolean
    )

    private fun option(
        person: Person, payment: Payment, budget: Long, note: Set<String>, rows: List<ObligationBalance>
    ): Option? {
        var left = budget
        val assignments = rows.map { row ->
            // Only individual items can be partial. Never invent a distribution across several items.
            if (rows.size > 1 && row.remainingVnd > left) return null
            val amount = minOf(left, row.remainingVnd)
            left = safeSubVnd(left, amount)
            AllocationAssignment(row.obligation.id, amount)
        }
        val partial = assignments.first().amountVnd < rows.first().remainingVnd
        val exact = !partial && left == 0L
        val reasons = mutableListOf<String>()
        var score = when {
            exact -> 60
            partial -> 10
            else -> 0
        }
        reasons += when {
            exact -> "Khớp đúng tổng tiền"
            partial -> "Trả một phần"
            else -> "Còn dư ${MoneyVnd.formatVnd(left)}"
        }
        val sender = person.matchesSender(payment.senderName) || payment.assignedPersonId == person.id
        if (sender) {
            score += 80
            reasons += "Khớp người gửi hoặc tên đã duyệt"
        }
        val reference = rows.any {
            val id = it.obligation.id
            id.equals(payment.txnCode, true) || Regex("(?<![\\p{L}\\d])${Regex.escape(id)}(?![\\p{L}\\d])",
                RegexOption.IGNORE_CASE).containsMatchIn(payment.note.orEmpty())
        }
        if (reference) {
            score += 160
            reasons += "Khớp mã tham chiếu khoản"
        }
        val matches = rows.filter { words(it.obligation.description).intersect(note).isNotEmpty() }
        if (matches.isNotEmpty()) {
            score += 15 * matches.size
            reasons += "Khớp nội dung ${matches.joinToString { it.obligation.description }}"
        }
        reasons += "Ưu tiên khoản gần đây khi bằng điểm"
        val label = rows.joinToString(" và ") { it.obligation.description.lowercase() }
        val id = payment.id + ":" + assignments.joinToString("+") { it.obligationId }
        return Option(ReconciliationCandidate(id, person.id, person.displayName, assignments,
            safeSubVnd(budget, left), left, reasons, score, exact, partial, rows.size > 1),
            rows.first().obligation.createdAtMillis, label, sender, reference || matches.isNotEmpty())
    }

    private fun words(s: String) = foldName(s)
        .split(Regex("[^a-z0-9]+")).toSet() - setOf("", "va", "tien", "cho")
}

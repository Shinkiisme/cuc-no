package com.cucno.core.domain.engine

import com.cucno.core.domain.model.*
import com.cucno.core.domain.model.MoneyVnd.safeSubVnd
import com.cucno.core.domain.model.MoneyVnd.safeSumVnd

internal fun Person.matchesSender(name: String?): Boolean =
    (aliases + displayName).any { sameName(it, name) }

private val payVerbs = "(?:ck|chuyen|gui|tt|thanh toan|nop|tra(?! (?:sua|da|dao|chanh|tac|vai|xanh|gung)))"

/**
 * How many words of a saved name end the sender's full name, or stand before "chuyen", "tra"... in the note:
 * "NGUYEN THI LAN" is probably the "Lan" of the group. 0 when neither.
 */
internal fun Person.nearSender(sender: String?, note: String?): Int = (aliases + displayName).maxOf { name ->
    val own = foldName(name)
    val near = own.isNotEmpty() && (foldName(sender.orEmpty()).endsWith(" $own") ||
        Regex("(?<![a-z0-9])${Regex.escape(own)} $payVerbs(?![a-z0-9])").containsMatchIn(foldName(note.orEmpty())))
    if (near) own.split(' ').size else 0
}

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
        val items = obligations.filter { !it.isVoided && !it.isOwnShare && it.sessionId == payment.sessionId }
        val open = balances(items, active).filter { it.remainingVnd > 0 }.groupBy { it.obligation.personId }
        val assigned = existing.map { it.obligationId }.toSet()
        val owners = items.filter { it.id in assigned }.map { it.personId }.toSet()
        val truncated = mutableListOf<String>()
        val ranked = mutableListOf<Option>()
        val note = words(payment.note.orEmpty())
        // "Lan Anh" fits "TRAN LAN ANH" better than "Anh" does, so only the longest fit counts.
        val nearness = people.associate { it.id to it.nearSender(payment.senderName, payment.note) }
        val nearest = nearness.values.maxOrNull() ?: 0
        val near = nearness.filterValues { it > 0 && it == nearest }.keys
        for (person in people.distinctBy { it.id }) {
            if (owners.any { it != person.id } ||
                (payment.assignedPersonId != null && payment.assignedPersonId != person.id)) continue
            val rows = open[person.id].orEmpty().sortedByDescending { it.obligation.createdAtMillis }
            if (rows.size > 12) truncated += person.id
            val recent = rows.take(12)
            fun add(subset: List<ObligationBalance>) {
                option(person, payment, budget, note, person.id in near, subset)?.let(ranked::add)
            }
            if (recent.size > 3) add(rows)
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
            // The code was made for one person in one order; nothing else outweighs it.
            val conflict = !top.coded && it.candidate.personId != top.candidate.personId && ((it.sender && !top.sender) ||
                (it.candidate.isExactMatch && ((it.specific && !top.specific) || (it.near && !top.near))))
            tied || conflict
        }
        // Several people fit the sender's name: ask, even when only one of them has a matching debt.
        val namesakes = if (owners.isNotEmpty() || payment.assignedPersonId != null) emptyList()
            else people.distinctBy { it.id }.filter { it.matchesSender(payment.senderName) }.map { it.displayName }
        val ambiguous = choices.size > 1 || (!top.coded && (namesakes.size > 1 ||
            (!payment.senderName.isNullOrBlank() && !top.sender && !top.specific)))
        val names = (choices.map { it.candidate.personName } + namesakes.takeIf { it.size > 1 }.orEmpty()).distinct()
        val labels = choices.map { it.label }.distinct()
        val amount = MoneyVnd.formatVnd(budget)
        val question = when {
            !ambiguous -> null
            names.size > 1 -> "${payment.senderName ?: "Người gửi"} chuyển $amount trả hộ ${names.joinToString(" hay ")}?"
            labels.size > 1 -> "$amount này cho ${labels.joinToString(" hay ")}?"
            top.near && !payment.senderName.isNullOrBlank() -> "${payment.senderName} là ${names.first()} à?"
            !top.sender && !payment.senderName.isNullOrBlank() -> "${payment.senderName} chuyển $amount trả hộ ${names.first()} phải không?"
            else -> null
        }
        return ReconciliationResult(payment.id, ranked.map { it.candidate }, ambiguous, question,
            truncated.isNotEmpty(), truncated, if (ranked.any { it.candidate.isExactMatch } || owners.isNotEmpty() || payment.assignedPersonId != null) emptyList()
                else groups(payment, budget, people.distinctBy { it.id }.filter { it.id in open }, open, near))
    }

    /** Somebody paying for others too: people whose debts together are exactly this amount. Only a suggestion, the user decides. */
    private fun groups(
        payment: Payment, budget: Long, debtors: List<Person>, open: Map<String, List<ObligationBalance>>, near: Set<String>
    ): List<ReconciliationCandidate> {
        val owed = debtors.associate { it.id to safeSumVnd(open.getValue(it.id).map { row -> row.remainingVnd }) }
        val payer = debtors.singleOrNull { it.matchesSender(payment.senderName) } ?: debtors.singleOrNull { it.id in near }
        val note = " " + foldName(payment.note.orEmpty()).replace(Regex("[^a-z0-9]+"), " ") + " "
        val found = mutableListOf<List<Person>>()
        // shortcut: at most 4 people out of the first 14, or everybody; bigger groups are ticked by hand.
        fun pick(from: Int, chosen: List<Person>, left: Long) {
            if (left == 0L && chosen.size > 1) found += chosen
            if (left <= 0 || chosen.size == 4) return
            for (i in from until minOf(debtors.size, 14)) pick(i + 1, chosen + debtors[i], left - owed.getValue(debtors[i].id))
        }
        pick(0, emptyList(), budget)
        if (debtors.size > 4 && safeSumVnd(owed.values) == budget) found += debtors
        fun named(group: List<Person>) = group.filter { p -> (p.aliases + p.displayName).any { " ${foldName(it)} " in note } }
        return found.filter { payer == null || payer in it }.sortedByDescending { named(it).size }.take(3).map { group ->
            val people = if (payer == null) group else listOf(payer) + (group - payer)
            val rows = people.flatMap { open.getValue(it.id) }
            val names = people.map { it.displayName }
            ReconciliationCandidate(payment.id + ":" + people.joinToString("+") { it.id }, people.first().id,
                names.dropLast(1).joinToString() + " và " + names.last(), rows.map { AllocationAssignment(it.obligation.id, it.remainingVnd) },
                budget, 0L, listOfNotNull(named(group).takeIf { it.isNotEmpty() }?.let { "Có ghi “${it.joinToString { p -> p.displayName }}”" }),
                0, isExactMatch = true, isPartial = false, isCombined = true)
        }
    }

    private data class Option(
        val candidate: ReconciliationCandidate, val time: Long, val label: String,
        val sender: Boolean, val near: Boolean, val coded: Boolean, val specific: Boolean
    )

    private fun option(
        person: Person, payment: Payment, budget: Long, note: Set<String>, near: Boolean, rows: List<ObligationBalance>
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
        val sender = person.matchesSender(payment.senderName) || payment.assignedPersonId == person.id
        if (sender) {
            score += 80
            reasons += "Đúng tên người gửi"
        } else if (near) {
            score += 65 // More than an exact amount alone.
            reasons += "Tên gần giống"
        }
        val coded = payment.note.orEmpty().contains(payCode(payment.sessionId, person.id), ignoreCase = true)
        val reference = coded || rows.any {
            val id = it.obligation.id
            id.equals(payment.txnCode, true) || Regex("(?<![\\p{L}\\d])${Regex.escape(id)}(?![\\p{L}\\d])",
                RegexOption.IGNORE_CASE).containsMatchIn(payment.note.orEmpty())
        }
        if (reference) {
            score += 160
            reasons += "Đúng mã"
        }
        val matches = rows.filter { words(it.obligation.description).intersect(note).isNotEmpty() }
        if (matches.isNotEmpty()) {
            score += 15 * matches.size
            reasons += "Có ghi “${matches.joinToString { it.obligation.description }}”"
        }
        val label = rows.joinToString(" và ") { it.obligation.description.lowercase() }
        val id = payment.id + ":" + assignments.joinToString("+") { it.obligationId }
        return Option(ReconciliationCandidate(id, person.id, person.displayName, assignments,
            safeSubVnd(budget, left), left, reasons, score, exact, partial, rows.size > 1, sender || near || coded),
            rows.first().obligation.createdAtMillis, label, sender, near, coded, reference || matches.isNotEmpty())
    }

    private fun words(s: String) = foldName(s)
        .split(Regex("[^a-z0-9]+")).toSet() - setOf("", "va", "tien", "cho")
}

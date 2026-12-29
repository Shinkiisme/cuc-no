package com.cucno.app.ui

import com.cucno.core.domain.model.CollectionSession
import com.cucno.core.domain.model.GroupLedger
import com.cucno.core.domain.model.ME
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.ParsedDraftLine
import com.cucno.core.domain.model.PayTo
import com.cucno.core.domain.model.PaymentVerificationStatus
import com.cucno.core.domain.model.Person
import com.cucno.core.domain.model.SessionLedgerSummary
import com.cucno.core.domain.model.Settlement
import com.cucno.core.domain.model.TICKED
import com.cucno.core.domain.model.TextLineRole
import com.cucno.core.domain.model.TextParseResult
import com.cucno.core.domain.model.foldName
import com.cucno.core.domain.model.sameName
import com.cucno.core.domain.model.toId
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** What I still have to send to others in this order. */
fun GroupLedger.iOweVnd() = transfers.filter { it.fromId == ME }.sumOf { it.amountVnd }

/** Where the order stands for me, as words and an amount; zero when I am out of it. Without me in it, what the others still have to send. */
fun GroupLedger.standing(): Pair<String, Long> {
    val gets = transfers.filter { it.toId == ME }.sumOf { it.amountVnd }
    return when {
        gets > 0 -> "Tôi nhận " to gets
        !withMe -> "Còn " to transfers.sumOf { it.amountVnd }
        else -> "Tôi trả " to iOweVnd()
    }
}

/** Only one person paid, it was not me, and I had some: all that counts for me is what I owe them. */
fun GroupLedger.onlyMyDebt(): String? = payers.singleOrNull()?.takeIf { payer ->
    payer != ME && spends.any { ME in it.sharers } && transfers.none { it.toId == ME }
}

/** Money that came to me. What the user ticked off in a group order is listed with the transfers instead. */
val SessionData.moneyIn get() = payments.filter {
    it.toId == ME && it.assignedPersonId != ME && it.verificationStatus != PaymentVerificationStatus.REVERSED && !(summary.group != null && it.id.startsWith(TICKED))
}

/** The order in a list: what is left to collect, what I have to pay, or done. */
fun orderStatus(s: SessionLedgerSummary): String {
    val mine = s.group?.iOweVnd() ?: 0
    val groupOpen = s.group?.transfers?.sumOf { it.amountVnd } ?: 0
    return when {
        s.groupRemainingVnd > 0 -> "Còn ${MoneyVnd.formatVnd(s.groupRemainingVnd)}"
        mine > 0 -> "Tôi trả ${MoneyVnd.formatVnd(mine)}"
        groupOpen > 0 -> "Còn ${MoneyVnd.formatVnd(groupOpen)}"
        else -> "Xong"
    }
}

/** What one person and I owe each other in different orders. [moves] sets off as much as possible, oldest orders first. */
data class BothWays(val theyOweVnd: Long, val iOweVnd: Long, val iOweIn: List<String>, val moves: List<Settlement>) {
    val nettedVnd get() = minOf(theyOweVnd, iOweVnd)
}

/** Null unless both sides owe something. Orders with money of unclear origin stay out of it, as with reminders. */
fun bothWays(orders: List<SessionLedgerSummary>, personId: String): BothWays? {
    val old = orders.sortedBy { it.session.createdAtMillis }
    val theirs = old.mapNotNull { o -> o.personSummaries.firstOrNull { it.person.id == personId && it.canRemindIndividually }?.let { Settlement(o.session.id, personId, ME, it.remainingVnd) } }
    val mine = old.filter { it.unassignedInScopePayments.isEmpty() }.mapNotNull { o -> o.group?.transfers?.firstOrNull { it.fromId == ME && it.toId == personId }?.let { o.session.title to Settlement(o.session.id, ME, personId, it.amountVnd) } }
    if (theirs.isEmpty() || mine.isEmpty()) return null
    val (they, me) = theirs.sumOf { it.amountVnd } to mine.sumOf { it.second.amountVnd }
    fun upTo(all: List<Settlement>): List<Settlement> {
        var left = minOf(they, me)
        return all.mapNotNull { m -> minOf(left, m.amountVnd).takeIf { it > 0 }?.let { left -= it; m.copy(amountVnd = it) } }
    }
    return BothWays(they, me, mine.map { it.first }, upTo(theirs) + upTo(mine.map { it.second }))
}

/** What everybody is owed over all [orders], less what they owe themselves: below zero is behind. */
fun balances(orders: List<SessionLedgerSummary>): Map<String, Long> {
    val out = HashMap<String, Long>()
    fun owes(from: String, to: String, amount: Long) { out[from] = (out[from] ?: 0) - amount; out[to] = (out[to] ?: 0) + amount }
    orders.forEach { o ->
        val group = o.group
        if (group != null) group.transfers.forEach { owes(it.fromId, it.toId, it.amountVnd) } else o.personSummaries.forEach { owes(it.person.id, ME, it.remainingVnd) }
    }
    return out
}

/** Whoever is furthest behind on the bills pays the next one; null when none of [ids] owes anything. shortcut: a tie goes to the first. */
fun nextPayer(orders: List<SessionLedgerSummary>, ids: Collection<String>): String? {
    val all = balances(orders)
    return ids.filter { (all[it] ?: 0) < 0 }.minByOrNull { all.getValue(it) }
}

/** What this person owes me over all [orders], less what I owe them. Counts the same orders as [bothWays]. */
fun owesMe(orders: List<SessionLedgerSummary>, personId: String): Long = orders.sumOf { o ->
    (o.personSummaries.firstOrNull { it.person.id == personId && it.canRemindIndividually }?.remainingVnd ?: 0) -
        (o.group?.transfers?.firstOrNull { it.fromId == ME && it.toId == personId }?.amountVnd ?: 0)
}

/** What is left between somebody and me: above zero they owe it. */
fun restWords(name: String, leftVnd: Long) = when { leftVnd > 0 -> "$name còn ${MoneyVnd.formatVnd(leftVnd)}"; leftVnd < 0 -> "Tôi còn ${MoneyVnd.formatVnd(-leftVnd)}"; else -> "Hết nợ nhau" }

/** The friends I share a bill with most often lately; the latest ones when nobody stands out. */
fun usualCrowd(orders: List<SessionLedgerSummary>): List<Person> {
    val lately = orders.sortedByDescending { it.session.createdAtMillis }.take(10).map { o -> (o.group?.people ?: o.personSummaries.map { it.person }).filter { it.id != ME } }.filter { it.isNotEmpty() }
    return lately.groupBy { all -> all.map { it.id }.toSet() }.values.maxByOrNull { it.size }?.first().orEmpty()
}

/** One message for the group chat when several people paid: who sends whom how much. */
fun transferMessage(summary: SessionLedgerSummary, payTo: PayTo?): String? {
    val group = summary.group?.takeIf { it.transfers.isNotEmpty() } ?: return null
    return buildString {
        appendLine("“${summary.session.title}”, ai chuyển cho ai:")
        group.transfers.forEach { appendLine("• ${group.name(it.fromId)} chuyển ${if (it.toId == ME) "tôi" else group.name(it.toId)} ${MoneyVnd.formatVnd(it.amountVnd)}") }
        if (payTo != null && group.transfers.any { it.toId == ME }) appendLine("Tôi: ${payTo.bank.name} ${payTo.account} ${payTo.owner}".trimEnd())
        append("Vậy là hết nợ.")
    }
}

/** An order that can be had again: "Như hôm qua". */
data class LastOrder(val session: CollectionSession, val people: List<Person>, val heading: String)

fun againHeading(orderMillis: Long, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    fun day(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    return when (ChronoUnit.DAYS.between(day(orderMillis), day(nowMillis))) { 0L -> "Như lúc nãy"; 1L -> "Như hôm qua"; else -> "Như lần trước" }
}

/** Orders in which only one person paid; which dish belongs to which payer would be a question again otherwise. */
fun SessionLedgerSummary.canRepeat() = group == null || group!!.payers.size == 1

/** What the message calls somebody the user knows under another name: "Béo" for Vy. */
fun heardAs(line: ParsedDraftLine, person: Person): String? {
    val said = " " + foldName(line.rawClause.replace(Regex("[^\\p{L}\\p{N}\\p{M}]+"), " ")) + " "
    fun has(name: String) = foldName(name).let { it.isNotEmpty() && " $it " in said }
    return if (has(person.displayName)) null else person.aliases.firstOrNull(::has)
}

/**
 * The name in a message to ask about ("“Béo” là ai?"), or null. A stranger who paid is always asked about, because everything hangs on it.
 * Others only when they are no more than the people already known: in a message full of strangers they are simply new.
 */
fun nameToAsk(lines: List<ParsedDraftLine>, payer: String?, everyone: List<Person>, newcomers: List<String>): String? {
    fun strange(name: String?) = !name.isNullOrBlank() && newcomers.none { sameName(it, name) } && everyone.none { MainUiFormatting.nameMatches(it, name) }
    if (strange(payer)) return payer
    val named = lines.filter { it.role != TextLineRole.BILL_TOTAL && it.ambiguousPersonIds.isEmpty() }
    val strangers = named.filter { it.matchedPersonId == null && strange(it.personName) }.mapNotNull { it.personName }.distinctBy(::foldName)
    return strangers.firstOrNull()?.takeIf { strangers.size <= named.mapNotNull { it.matchedPersonId }.filter { it != ME }.distinct().size }
}

/** The lines of a message, and after them what the writer and the payer had themselves, so everybody it names can be seen. */
fun withOwnParts(read: TextParseResult, everyone: List<Person>): List<ParsedDraftLine> {
    val dish = read.lines.filter { it.role == TextLineRole.OBLIGATION }.map { it.description }.distinct().singleOrNull() ?: "Khoản nợ"
    fun part(name: String, id: String?, amount: Long) =
        ParsedDraftLine("part:$name", rawClause = name, personName = name, matchedPersonId = id, description = dish, amountVnd = amount, role = TextLineRole.OBLIGATION, needsReview = false)
    val payer = read.payerName?.let { name -> everyone.firstOrNull { MainUiFormatting.nameMatches(it, name) } ?: Person("", name, createdAtMillis = 0) }
    return if (read.lines.isEmpty()) emptyList() else read.lines + listOfNotNull(
        read.ownShareVnd.takeIf { it > 0 }?.let { part(ME_NAME, ME, it) },
        payer?.takeIf { read.payerShareVnd > 0 }?.let { part(it.displayName, it.id.ifEmpty { null }, read.payerShareVnd) })
}

/** The phone's owner first, so they are always there to be picked. */
fun withMe(people: List<Person>): List<Person> = listOf(people.firstOrNull { it.id == ME } ?: Person(ME, ME_NAME, createdAtMillis = 0)) + people.filter { it.id != ME }

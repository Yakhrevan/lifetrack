package com.yakhrevan.lifetrack

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Locale

/** Cash movements remain immutable source records. Personal reports are projections. */
internal object MoneyLedger {
    const val PAID = "Paid for someone"
    const val SPLIT = "Split expense"
    const val LENT = "Money lent"
    const val RECEIVED = "Repayment received"
    const val BORROWED = "Money borrowed"
    const val REPAID = "Debt repayment"
    const val REFUND = "Purchase refund"
    const val TRANSFER = "Own-account transfer"
    val kinds = listOf(PAID, SPLIT, LENT, RECEIVED, BORROWED, REPAID, REFUND, TRANSFER)
    private val claims = setOf(PAID, SPLIT, LENT)
    private val peopleKinds = claims + setOf(RECEIVED, BORROWED, REPAID)
    private val credits = setOf(RECEIVED, BORROWED, REFUND)
    fun direction(kind: String) = if (kind in credits) "Income" else "Expense"
    fun personRequired(kind: String) = kind in peopleKinds
    fun label(e: LogEntry) = e.moneyKind.ifBlank { e.category }
    fun isMoney(e: LogEntry) = e.category == "Income" || e.category == "Expense"
    fun personKey(value: String) = value.trim().lowercase(Locale.ROOT)
    fun legacyPersonId(value: String): String = java.util.UUID.nameUUIDFromBytes(("legacy-person:" + personKey(value)).toByteArray(Charsets.UTF_8)).toString()
    fun personId(entry: LogEntry): String = entry.moneyPersonId.ifBlank { legacyPersonId(entry.moneyPerson) }
    fun cents(raw: String): Long? = try {
        val value = BigDecimal(raw.trim())
        if (value < BigDecimal.ZERO || value > BigDecimal("1000000000")) null
        else value.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
    } catch (_: Exception) { null }
    fun rupees(cents: Long) = BigDecimal.valueOf(cents, 2).toPlainString()
    private fun amount(e: LogEntry) = cents(e.amount)?.takeIf { it > 0 }
    private fun own(e: LogEntry): Long? = if (e.moneyKind == SPLIT) cents(e.moneyOwnShare) else 0L
    private fun date(raw: String) = runCatching { LocalDate.parse(raw) }.getOrNull()

    data class Claim(val id: String, val person: String, val kind: String, val date: String, val due: String,
        val original: Long, val remaining: Long, val personId: String)
    data class Snapshot(val claims: List<Claim>, val issues: List<String>) {
        val receivable get() = claims.filter { it.kind != BORROWED }.sumOf { it.remaining }
        val payable get() = claims.filter { it.kind == BORROWED }.sumOf { it.remaining }
    }
    private data class Open(val row: LogEntry, val original: Long, var remaining: Long)
    private fun structural(e: LogEntry): String? {
        if (e.moneyKind.isBlank()) return null
        if (e.moneyKind !in kinds) return "Unknown money classification"
        if (!isMoney(e) || e.category != direction(e.moneyKind)) return "Incorrect cash direction"
        val value = amount(e) ?: return "Use a positive amount with at most two decimal places"
        if (date(e.date) == null) return "Use a valid YYYY-MM-DD date"
        if (personRequired(e.moneyKind) && e.moneyPerson.isBlank()) return "Enter a person"
        if (e.moneyKind == SPLIT && (own(e) == null || own(e)!! >= value)) return "Own share must be between zero and the total (exclusive)"
        if (e.moneyDueDate.isNotBlank() && (date(e.moneyDueDate) == null || e.moneyDueDate < e.date)) return "Due date must be on or after the transaction date"
        if (e.moneyKind == REFUND && e.moneyLinkId.isBlank()) return "Select the original personal purchase"
        return null
    }

    /** Stable FIFO allocation by person, direction and transaction date; never matches by category. */
    fun snapshot(logs: List<LogEntry>): Snapshot {
        val open = mutableListOf<Open>()
        val issues = mutableListOf<String>()
        val valid = logs.filter(::isMoney).distinctBy { it.id }.filter {
            val error = structural(it)
            if (error != null) issues += it.id + ": " + error
            error == null && it.moneyKind.isNotBlank()
        }
        val refunds = mutableMapOf<String, Long>()
        val byId = logs.distinctBy { it.id }.associateBy { it.id }
        valid.sortedWith(compareBy<LogEntry> { it.date }.thenBy { if (it.moneyKind in claims || it.moneyKind == BORROWED) 0 else 1 }.thenBy { it.id }).forEach { e ->
            val value = amount(e) ?: return@forEach
            when (e.moneyKind) {
                in claims, BORROWED -> {
                    val claim = value - (own(e) ?: 0L)
                    if (claim > 0) open += Open(e, claim, claim)
                }
                RECEIVED, REPAID -> {
                    var remaining = value
                    val eligible = open.filter { personId(it.row) == personId(e) &&
                        (if (e.moneyKind == RECEIVED) it.row.moneyKind != BORROWED else it.row.moneyKind == BORROWED) &&
                        it.row.date <= e.date }
                    if (eligible.sumOf { it.remaining } < value) {
                        issues += e.id + ": Repayment exceeds outstanding principal on this date"
                        return@forEach
                    }
                    eligible.forEach { c ->
                        val applied = minOf(remaining, c.remaining)
                        c.remaining -= applied
                        remaining -= applied
                    }
                    if (remaining > 0) issues += e.id + ": Repayment exceeds outstanding principal on this date"
                }
                REFUND -> {
                    val purchase = byId[e.moneyLinkId]
                    val available = purchase?.takeIf { it.category == "Expense" && it.moneyKind.isBlank() && it.date <= e.date }
                        ?.let { amount(it) } ?: 0L
                    val sum = (refunds[e.moneyLinkId] ?: 0L) + value
                    if (sum > available) issues += e.id + ": Refund exceeds linked personal purchase or purchase is missing"
                    else refunds[e.moneyLinkId] = sum
                }
            }
        }
        return Snapshot(open.map { Claim(it.row.id, it.row.moneyPerson.trim(), it.row.moneyKind, it.row.date, it.row.moneyDueDate, it.original, it.remaining, personId(it.row)) }, issues)
    }

    fun changeError(logs: List<LogEntry>, candidate: LogEntry): String? {
        structural(candidate)?.let { return it }
        val before = snapshot(logs).issues.toSet()
        val after = snapshot(logs.filterNot { it.id == candidate.id } + candidate).issues
        return after.firstOrNull { it !in before || it.startsWith(candidate.id + ":") }?.substringAfter(": ")
    }
    fun deleteError(logs: List<LogEntry>, entry: LogEntry): String? {
        val before = snapshot(logs).issues.toSet()
        return snapshot(logs.filterNot { it.id == entry.id }).issues.firstOrNull { it !in before }?.substringAfter(": ")
    }

    /** Transfers have no net external cash flow in this single consolidated account. */
    fun cashEntries(logs: List<LogEntry>) = logs.filter { isMoney(it) && it.moneyKind != TRANSFER }

    /** Refunds restate the original purchase period, not current earned income. */
    fun personalEntries(logs: List<LogEntry>, sharedKeys: Set<String> = emptySet()): List<LogEntry> {
        val invalid = snapshot(logs).issues.map { it.substringBefore(": ") }.toSet()
        val refunds = logs.distinctBy { it.id }.filter { it.moneyKind == REFUND && it.id !in invalid }
            .groupBy { it.moneyLinkId }.mapValues { (_, values) -> values.sumOf { amount(it) ?: 0L } }
        return logs.distinctBy { it.id }.mapNotNull { e ->
            if (!isMoney(e)) return@mapNotNull e
            if (e.id in invalid || SmartCategoryEngine.isSharedEntry(e, sharedKeys)) return@mapNotNull null
            if (e.moneyKind.isBlank()) {
                val refund = refunds[e.id] ?: 0L
                if (refund == 0L) return@mapNotNull e
                val net = (amount(e) ?: 0L) - refund
                return@mapNotNull if (net > 0) e.copy(amount = rupees(net)) else null
            }
            if (e.moneyKind == SPLIT) {
                val share = own(e) ?: 0L
                if (share > 0) return@mapNotNull e.copy(amount = rupees(share), moneyKind = "", moneyPerson = "", moneyOwnShare = "", moneyLinkId = "", moneyDueDate = "", moneyPersonId = "")
            }
            null
        }
    }
}

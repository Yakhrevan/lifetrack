package com.yakhrevan.lifetrack

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.util.Locale

private val ledgerBg = Color(0xFF070B14)
private val ledgerCard = Color(0xFF141F33)
private val ledgerText = Color(0xFFF1F5F9)
private val ledgerMuted = Color(0xFF94A3B8)
private val ledgerGreen = Color(0xFF10B981)
private val ledgerAmber = Color(0xFFF59E0B)
private fun money(cents: Long) = "₹" + String.format(Locale.US, "%,.2f", cents / 100.0)

@Composable
internal fun MoneyPeopleLedger(logs: List<LogEntry>, onClose: () -> Unit, onSave: (LogEntry) -> Unit, onDelete: (LogEntry) -> Unit) {
    val state = remember(logs) { MoneyLedger.snapshot(logs) }
    var editor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<LogEntry?>(null) }
    var selectedKind by remember { mutableStateOf(MoneyLedger.PAID) }
    var showLegacy by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    val today = LocalDate.now().toString()
    fun open(row: LogEntry?, kind: String) {
        editing = row; selectedKind = kind; editor = true
    }
    Column(Modifier.fillMaxSize().background(ledgerBg).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, "Back", tint = ledgerText) }
            Column(Modifier.weight(1f)) {
                Text("People & settlements", color = ledgerText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Outstanding principal · all dates", color = ledgerMuted, fontSize = 12.sp)
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 90.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LedgerMetric("To receive", money(state.receivable), ledgerGreen, Modifier.weight(1f))
                    LedgerMetric("To pay", money(state.payable), ledgerAmber, Modifier.weight(1f))
                }
            }
            item {
                Button(onClick = { open(null, MoneyLedger.PAID) }, modifier = Modifier.fillMaxWidth()) { Text("New settlement transaction") }
                OutlinedButton(onClick = { showLegacy = !showLegacy }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (showLegacy) "Hide existing transactions" else "Classify existing transactions")
                }
                Text("Repayments are allocated oldest-first for the selected person. Classify advances before their returns. Existing records are never reclassified automatically.", color = ledgerMuted, fontSize = 12.sp)
                if (state.issues.isNotEmpty()) Text("${state.issues.size} settlement issue(s). Review linked records before relying on totals.", color = ledgerAmber, fontSize = 12.sp)
            }
            items(state.claims.groupBy { it.personId }.values.toList()) { group ->
                val name = group.first().person
                val personId = group.first().personId
                val duplicateName = state.claims.filter { MoneyLedger.personKey(it.person) == MoneyLedger.personKey(name) }.map { it.personId }.distinct().size > 1
                val dueIn = group.filter { it.kind != MoneyLedger.BORROWED }.sumOf { it.remaining }
                val dueOut = group.filter { it.kind == MoneyLedger.BORROWED }.sumOf { it.remaining }
                Column(Modifier.fillMaxWidth().background(ledgerCard, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(name + if (duplicateName) " · " + personId.take(6) else "", color = ledgerText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Receive ${money(dueIn)}  ·  Pay ${money(dueOut)}", color = ledgerMuted)
                    group.forEach { claim ->
                        val overdue = claim.remaining > 0 && claim.due.isNotBlank() && claim.due < today
                        Text(claim.kind + " · " + money(claim.remaining) + " / " + money(claim.original) +
                            if (claim.remaining == 0L) " · Settled" else if (claim.due.isNotBlank()) " · Due ${claim.due}" else "",
                            color = if (overdue) ledgerAmber else ledgerText, fontSize = 12.sp)
                    }
                    logs.filter { it.moneyPerson.isNotBlank() && MoneyLedger.personId(it) == personId }
                        .sortedByDescending { it.date }.forEach { row ->
                            TextButton(onClick = { open(row, row.moneyKind) }) { Text(MoneyLedger.label(row) + " · ₹" + row.amount + " · " + row.date) }
                        }
                }
            }
            item { Text("Other classified transactions", color = ledgerText, fontWeight = FontWeight.Bold) }
            items(logs.filter { it.moneyKind.isNotBlank() && it.moneyPerson.isBlank() }) { row ->
                TextButton(onClick = { open(row, row.moneyKind) }) { Text(MoneyLedger.label(row) + " · ₹" + row.amount + " · " + row.date) }
            }
            if (showLegacy) {
                item {
                    OutlinedTextField(search, { search = it }, label = { Text("Search existing transactions") }, modifier = Modifier.fillMaxWidth())
                    Text("Select a record to classify without creating a duplicate.", color = ledgerMuted, fontSize = 12.sp)
                }
                items(logs.filter { MoneyLedger.isMoney(it) && it.moneyKind.isBlank() &&
                    (it.title + " " + it.moneyCategory + " " + it.note).contains(search, true) }.sortedByDescending { it.date }) { row ->
                    TextButton(onClick = { open(row, if (row.category == "Income") MoneyLedger.RECEIVED else MoneyLedger.PAID) }) {
                        Text(row.date + " · " + row.title + " · ₹" + row.amount)
                    }
                }
            }
        }
    }
    if (editor) {
        MoneySettlementEditor(logs, editing, selectedKind, onDismiss = { editor = false }, onSave = { onSave(it); editor = false },
            onDelete = { onDelete(it); editor = false })
    }
}

@Composable
private fun LedgerMetric(label: String, value: String, tint: Color, modifier: Modifier) {
    Column(modifier.background(ledgerCard, RoundedCornerShape(14.dp)).padding(14.dp)) {
        Text(label, color = ledgerMuted, fontSize = 12.sp)
        Text(value, color = tint, fontWeight = FontWeight.Bold, fontSize = 21.sp)
    }
}

@Composable
internal fun MoneySettlementEditor(logs: List<LogEntry>, existing: LogEntry?, initialKind: String,
    onDismiss: () -> Unit, onSave: (LogEntry) -> Unit, onDelete: (LogEntry) -> Unit) {
    var kind by remember(existing?.id) { mutableStateOf(initialKind) }
    var person by remember(existing?.id) { mutableStateOf(existing?.moneyPerson.orEmpty()) }
    var selectedPersonId by remember(existing?.id) { mutableStateOf(existing?.takeIf { it.moneyPerson.isNotBlank() }?.let { MoneyLedger.personId(it) }.orEmpty()) }
    var amount by remember(existing?.id) { mutableStateOf(existing?.amount.orEmpty()) }
    var share by remember(existing?.id) { mutableStateOf(existing?.moneyOwnShare.orEmpty().ifBlank { "0" }) }
    var date by remember(existing?.id) { mutableStateOf(existing?.date ?: LocalDate.now().toString()) }
    var due by remember(existing?.id) { mutableStateOf(existing?.moneyDueDate.orEmpty()) }
    var category by remember(existing?.id) { mutableStateOf(existing?.moneyCategory ?: "Other") }
    var note by remember(existing?.id) { mutableStateOf(existing?.note.orEmpty()) }
    var link by remember(existing?.id) { mutableStateOf(existing?.moneyLinkId.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val options = if (existing == null) MoneyLedger.kinds else MoneyLedger.kinds.filter { MoneyLedger.direction(it) == existing.category } + listOf("Normal transaction")
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "New transaction" else "Classify / edit transaction") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { option -> FilterChip(selected = kind == option, onClick = { kind = option; error = null }, label = { Text(option) }) }
                if (MoneyLedger.personRequired(kind)) {
                    OutlinedTextField(person, { person = it; if (!selectedPersonId.startsWith("new:")) selectedPersonId = "" }, label = { Text("Person") }, singleLine = true)
                    val contacts = logs.filter { it.moneyPerson.isNotBlank() }.distinctBy { MoneyLedger.personId(it) }
                    contacts.forEach { contact ->
                        val id = MoneyLedger.personId(contact)
                        val sameName = contacts.count { MoneyLedger.personKey(it.moneyPerson) == MoneyLedger.personKey(contact.moneyPerson) } > 1
                        FilterChip(selected = selectedPersonId == id, onClick = { person = contact.moneyPerson; selectedPersonId = id },
                            label = { Text(contact.moneyPerson + if (sameName) " · " + id.take(6) else "") })
                    }
                    FilterChip(selected = selectedPersonId.startsWith("new:"), onClick = { selectedPersonId = "new:" + java.util.UUID.randomUUID() }, label = { Text("New person") })
                }
                OutlinedTextField(amount, { amount = it }, label = { Text("Total amount ₹") }, singleLine = true)
                if (kind == MoneyLedger.SPLIT) {
                    OutlinedTextField(share, { share = it }, label = { Text("Your share ₹") }, singleLine = true)
                    val total = MoneyLedger.cents(amount)
                    if (total != null) TextButton(onClick = { share = MoneyLedger.rupees(total / 2) }) { Text("Split equally with one person") }
                }
                OutlinedTextField(date, { date = it }, label = { Text("Transaction date YYYY-MM-DD") }, singleLine = true)
                if (kind in listOf(MoneyLedger.PAID, MoneyLedger.SPLIT, MoneyLedger.LENT, MoneyLedger.BORROWED))
                    OutlinedTextField(due, { due = it }, label = { Text("Due date (optional)") }, singleLine = true)
                OutlinedTextField(category, { category = it }, label = { Text("Reporting category") }, singleLine = true)
                if (kind == MoneyLedger.REFUND) {
                    Text("Select original personal expense. This reduces its original spending period; cash is credited on the refund date.")
                    logs.filter { it.category == "Expense" && it.moneyKind.isBlank() && it.id != existing?.id }.forEach { purchase ->
                        FilterChip(selected = link == purchase.id, onClick = { link = purchase.id }, label = { Text(purchase.date + " · " + purchase.title + " · ₹" + purchase.amount) })
                    }
                }
                OutlinedTextField(note, { note = it }, label = { Text("Notes") })
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
                if (existing != null) TextButton(onClick = { confirmDelete = true }) { Text("Delete transaction", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { Button(onClick = {
            val value = MoneyLedger.cents(amount)
            if (value == null || value <= 0 || runCatching { LocalDate.parse(date) }.isFailure) { error = "Enter a valid positive amount and date."; return@Button }
            val normal = kind == "Normal transaction"
            val base = existing ?: LogEntry(MoneyLedger.direction(kind), person.trim().ifBlank { kind }, amount, date, note)
            val matching = logs.filter { it.moneyPerson.isNotBlank() && MoneyLedger.personKey(it.moneyPerson) == MoneyLedger.personKey(person) }.distinctBy { MoneyLedger.personId(it) }
            if (MoneyLedger.personRequired(kind) && selectedPersonId.isBlank() && matching.size > 1) { error = "Select the correct person."; return@Button }
            val personId = if (!MoneyLedger.personRequired(kind)) "" else selectedPersonId.removePrefix("new:").ifBlank { matching.singleOrNull()?.let { MoneyLedger.personId(it) } ?: java.util.UUID.randomUUID().toString() }
            val candidate = base.copy(category = if (normal) base.category else MoneyLedger.direction(kind),
                amount = MoneyLedger.rupees(value), date = date, note = note,
                moneyCategory = category.trim().ifBlank { "Other" }, moneyKind = if (normal) "" else kind,
                moneyPerson = if (MoneyLedger.personRequired(kind)) person.trim() else "", moneyPersonId = personId,
                moneyOwnShare = if (kind == MoneyLedger.SPLIT) share else "",
                moneyLinkId = if (kind == MoneyLedger.REFUND) link else "",
                moneyDueDate = if (kind in listOf(MoneyLedger.PAID, MoneyLedger.SPLIT, MoneyLedger.LENT, MoneyLedger.BORROWED)) due else "")
            val problem = MoneyLedger.changeError(logs, candidate)
            if (problem != null) error = problem else try { onSave(candidate) } catch (failure: Exception) { error = failure.message ?: "Save failed" }
        }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
    if (confirmDelete && existing != null) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this transaction?") },
        confirmButton = { TextButton(onClick = {
            val problem = MoneyLedger.deleteError(logs, existing)
            confirmDelete = false
            if (problem == null) {
                try { onDelete(existing) } catch (failure: Exception) { error = failure.message ?: "Delete failed" }
            } else error = problem
        }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } })
}

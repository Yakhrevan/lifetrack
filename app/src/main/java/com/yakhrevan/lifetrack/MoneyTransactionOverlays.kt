package com.yakhrevan.lifetrack

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yakhrevan.lifetrack.ui.theme.LifeTrackColors
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.cos
import kotlin.math.sin

// Design Tokens matching Reference Screens
private val DarkBg         = Color(0xFF070B14)
private val CardBg         = Color(0xFF0E1626)
private val CardInner      = Color(0xFF141F33)
private val CardBorder     = Color(0x1AFFFFFF)
private val TextWhite      = Color(0xFFF1F5F9)
private val TextMuted      = Color(0xFF8896AB)
private val CyanBrand      = Color(0xFF38BDF8)
private val EmeraldIncome  = Color(0xFF10B981)
private val CoralExpense   = Color(0xFFEF4444)
private val PurpleAccent   = Color(0xFFA855F7)
private val VioletTab      = Color(0xFF6366F1)
private val GoldAccent     = Color(0xFFF59E0B)

private fun moneyDisplay(amount: Double): String = "₹" + String.format(Locale.US, "%,.2f", amount)

@Composable
internal fun CategoryDetailOverlay(
    categoryName: String,
    logs: List<LogEntry>,
    personalCategoryLogs: List<LogEntry>,
    periodLabel: String,
    sharedBalance: SmartCategoryEngine.Balance? = null,
    onDismiss: () -> Unit,
    onEditTransaction: (LogEntry) -> Unit
) {
    val icon = MoneyCategory.iconFor(categoryName)
    val color = MoneyCategory.colorFor(categoryName)
    val state = remember(logs, personalCategoryLogs, categoryName) {
        MoneyCategoryDetailPresenter.project(logs, personalCategoryLogs, categoryName)
    }
    val categoryEntries = state.entries
    val summary = state.summary
    val actualExpense = state.actualExpense
    var filter by remember(categoryName, periodLabel) { mutableStateOf("All") }
    val visible = remember(state, filter) { state.visible(filter) }
    val netColor = when {
        summary.netExpense > 0.0 -> CoralExpense
        summary.netExpense < 0.0 -> EmeraldIncome
        else -> TextWhite
    }

    Column(Modifier.fillMaxSize().background(DarkBg).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss) { Icon(Icons.Default.ArrowBack, "Back", tint = Color.White) }
            Box(Modifier.size(44.dp).background(color.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(categoryName, color = TextWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(periodLabel + " · Category insights", color = TextMuted, fontSize = 12.sp)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 90.dp)) {
            if (sharedBalance != null) item {
                Column(Modifier.fillMaxWidth().background(CardBg, RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(when { sharedBalance.pending > 0 -> "Pending to receive"; sharedBalance.excess > 0 -> "Excess received"; else -> "Fully settled" }, color = TextMuted, fontSize = 13.sp)
                    Text(moneyDisplay(kotlin.math.abs(sharedBalance.net) / 100.0), color = if (sharedBalance.pending > 0) GoldAccent else EmeraldIncome, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                    Text("All-time balance · ordinary entries", color = TextMuted, fontSize = 11.sp)
                    val ratio = if (sharedBalance.paid > 0) (sharedBalance.returned.toDouble() / sharedBalance.paid).coerceIn(0.0, 1.0) else if (sharedBalance.returned == 0L) 1.0 else 0.0
                    LinearProgressIndicator(progress = { ratio.toFloat() }, modifier = Modifier.fillMaxWidth(), color = EmeraldIncome, trackColor = CardInner)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column { Text("Total paid", color = TextMuted, fontSize = 11.sp); Text(moneyDisplay(sharedBalance.paid / 100.0), color = CoralExpense, fontWeight = FontWeight.Bold) }
                        Column { Text("Returned", color = TextMuted, fontSize = 11.sp); Text(moneyDisplay(sharedBalance.returned / 100.0), color = EmeraldIncome, fontWeight = FontWeight.Bold) }
                    }
                    if (sharedBalance.invalid > 0) Text("Invalid amounts excluded: ${sharedBalance.invalid}", color = GoldAccent, fontSize = 11.sp)
                }
            }
            if (sharedBalance == null || periodLabel != "All time" || categoryEntries.any { it.moneyKind.isNotBlank() }) item {
                Surface(color = CardBg, shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (sharedBalance != null) "Selected period · Net cash outflow" else if (categoryEntries.any { it.moneyKind.isNotBlank() }) "Net cash outflow" else summary.netLabel, color = TextMuted, fontSize = 13.sp)
                        Text(moneyDisplay(if (categoryEntries.any { it.moneyKind.isNotBlank() }) summary.netExpense else kotlin.math.abs(summary.netExpense)), color = netColor, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Cash out minus cash in · ${categoryEntries.size} transactions", color = TextMuted, fontSize = 11.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f).background(CardInner, RoundedCornerShape(12.dp)).padding(12.dp)) {
                                Text("Expenses", color = TextMuted, fontSize = 12.sp)
                                Text(moneyDisplay(summary.expense), color = CoralExpense, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            Column(Modifier.weight(1f).background(CardInner, RoundedCornerShape(12.dp)).padding(12.dp)) {
                                Text("Income", color = TextMuted, fontSize = 12.sp)
                                Text(moneyDisplay(summary.income), color = EmeraldIncome, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (sharedBalance == null) Text("Actual personal expense: " + moneyDisplay(actualExpense), color = CyanBrand, fontSize = 13.sp)
                        val gross = summary.income + summary.expense
                        if (gross > 0.0) Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)) {
                            if (summary.expense > 0.0) Box(Modifier.weight((summary.expense / gross).toFloat()).fillMaxHeight().background(CoralExpense))
                            if (summary.income > 0.0) Box(Modifier.weight((summary.income / gross).toFloat()).fillMaxHeight().background(EmeraldIncome))
                        }
                        if (summary.invalidCount > 0) Text("${summary.invalidCount} invalid amount(s) excluded from totals.", color = GoldAccent, fontSize = 12.sp)
                    }
                }
            }
            item {
                Text("Transactions · ${visible.size}", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Expense", "Income").forEach { type ->
                        val selected = filter == type
                        Surface(color = if (selected) VioletTab else CardInner, shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).clickable { filter = type }) {
                            Text(type, color = if (selected) Color.White else TextMuted, fontSize = 13.sp,
                                textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 12.dp))
                        }
                    }
                }
            }
            if (visible.isEmpty()) item {
                Text("No matching transactions in this period.", color = TextMuted, fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 12.dp))
            }
            items(visible) { entry ->
                val isIncome = entry.category == "Income"
                val amount = MoneyAmounts.parse(entry.amount)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardInner)
                    .clickable { onEditTransaction(entry) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(if (isIncome) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward, null,
                        tint = if (isIncome) EmeraldIncome else CoralExpense, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.title.ifBlank { categoryName }, color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("${SmartCategoryEngine.label(entry, MoneyCategory.sharedKeys())} · ${entry.date}", color = TextMuted, fontSize = 11.sp)
                        if (entry.note.isNotBlank()) Text(entry.note, color = TextMuted, fontSize = 11.sp)
                    }
                    Text(if (amount == null) "Invalid amount" else (if (isIncome) "+" else "−") + moneyDisplay(amount),
                        color = if (amount == null) GoldAccent else if (isIncome) EmeraldIncome else CoralExpense,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ==========================================
// 8. TRANSACTION HISTORY OVERLAY
// ==========================================
@Composable
internal fun TransactionHistoryOverlay(
    logs: List<LogEntry>,
    onDismiss: () -> Unit,
    onEditTransaction: (LogEntry) -> Unit,
    onDeleteTransaction: (LogEntry) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("All") } // "All", "Expense", "Income"
    var paymentMethodFilter by remember { mutableStateOf("All") } // "All", "UPI", "Cash", "Card", "Bank"

    val filteredList = remember(logs, searchQuery, typeFilter, paymentMethodFilter) {
        logs.filter { entry ->
            (entry.category == "Expense" || entry.category == "Income") &&
            (typeFilter == "All" || (entry.moneyKind != MoneyLedger.TRANSFER && entry.category == typeFilter)) &&
            (paymentMethodFilter == "All" || entry.note.contains(paymentMethodFilter, ignoreCase = true)) &&
            (searchQuery.isBlank() ||
                entry.title.contains(searchQuery, ignoreCase = true) ||
                entry.moneyCategory.contains(searchQuery, ignoreCase = true) ||
                entry.amount.contains(searchQuery, ignoreCase = true) ||
                entry.date.contains(searchQuery, ignoreCase = true))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.ArrowBack, "Back", tint = Color.White)
                }
                Spacer(Modifier.width(6.dp))
                Text("Transaction History", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(8.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search transactions...", color = TextMuted, fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = TextMuted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanBrand,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))

            // Type Filter Chips: All | Expense | Income
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("All", "Expense", "Income").forEach { t ->
                    val isSelected = typeFilter == t
                    Surface(
                        color = if (isSelected) VioletTab else CardInner,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { typeFilter = t }
                    ) {
                        Text(
                            t,
                            color = if (isSelected) Color.White else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Payment Method Filter: All | UPI | Card | Bank | Cash
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("All", "UPI", "Card", "Bank", "Cash").forEach { pm ->
                    val isSelected = paymentMethodFilter == pm
                    Surface(
                        color = if (isSelected) CyanBrand.copy(alpha = 0.25f) else CardInner,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isSelected) CyanBrand else Color.Transparent),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { paymentMethodFilter = pm }
                    ) {
                        Text(
                            pm,
                            color = if (isSelected) CyanBrand else TextMuted,
                            fontSize = 10.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Transactions Count
            Text("${filteredList.size} Transactions", color = TextMuted, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))

            // Transaction List
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(filteredList) { entry ->
                    val isTransfer = entry.moneyKind == MoneyLedger.TRANSFER
                    val isExpense = entry.category == "Expense"
                    val catName = entry.moneyCategory.ifBlank { if (isExpense) "Food" else "Salary" }
                    val icon = MoneyCategory.iconFor(catName)
                    val color = MoneyCategory.colorFor(catName)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CardInner)
                            .clickable { onEditTransaction(entry) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(color.copy(alpha = 0.18f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
                        }

                        Column(Modifier.weight(1f)) {
                            Text(entry.title.ifBlank { catName }, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("${MoneyLedger.label(entry)} · ${entry.date} · ${entry.note}", color = TextMuted, fontSize = 9.sp)
                        }

                        Text(
                            "${if (isTransfer) "↔ ₹" else if (isExpense) "-₹" else "+₹"}${entry.amount}",
                            color = if (isTransfer) TextMuted else if (isExpense) CoralExpense else EmeraldIncome,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

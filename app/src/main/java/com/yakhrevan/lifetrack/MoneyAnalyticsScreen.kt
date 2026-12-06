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

@Composable
internal fun MoneyAnalyticsTab(
    logs: List<LogEntry>,
    selectedMonth: String,
    analyticsType: String,
    onAnalyticsTypeChange: (String) -> Unit,
    timeComparisonTab: String,
    onTimeComparisonTabChange: (String) -> Unit,
    onSelectCategory: (String, MoneyDateScope) -> Unit
) {
    val monthDate = remember(selectedMonth) {
        runCatching { SimpleDateFormat("yyyy-MM", Locale.US).parse(selectedMonth) }.getOrNull() ?: Date()
    }
    val monthCalendar = remember(monthDate) { Calendar.getInstance().apply { time = monthDate } }
    val monthDays = monthCalendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    val currentCalendar = Calendar.getInstance()
    val isCurrentMonth = currentCalendar.get(Calendar.YEAR) == monthCalendar.get(Calendar.YEAR) &&
        currentCalendar.get(Calendar.MONTH) == monthCalendar.get(Calendar.MONTH)
    val elapsedDays = if (isCurrentMonth) currentCalendar.get(Calendar.DAY_OF_MONTH) else monthDays
    val prevMonth = remember(selectedMonth) {
        SimpleDateFormat("yyyy-MM", Locale.US).format(
            Calendar.getInstance().apply { time = monthDate; add(Calendar.MONTH, -1) }.time
        )
    }
    val comparableDays = remember(selectedMonth) {
        val selected = runCatching { java.time.YearMonth.parse(selectedMonth) }.getOrNull()
            ?: java.time.YearMonth.from(java.time.LocalDate.now())
        if (selected == java.time.YearMonth.from(java.time.LocalDate.now())) {
            java.time.LocalDate.now().dayOfMonth
        } else {
            selected.lengthOfMonth()
        }
    }
    fun totalForMonth(month: String, type: String, throughDay: Int): Double {
        val monthLogs = logs.filter { entry ->
            if (!entry.date.startsWith(month)) false
            else (entry.date.substringAfterLast("-", "0").toIntOrNull() ?: Int.MAX_VALUE) <= throughDay
        }
        val income = monthLogs.filter { it.category.equals("Income", true) }.sumOf { MoneyAmounts.value(it.amount) }
        val expenses = monthLogs.filter { it.category.equals("Expense", true) }.sumOf { MoneyAmounts.value(it.amount) }
        return when (type) {
            "Income" -> income
            "Savings" -> income - expenses
            else -> expenses
        }
    }
    val previousMonthDays = remember(prevMonth, comparableDays) {
        val length = runCatching { java.time.YearMonth.parse(prevMonth).lengthOfMonth() }.getOrDefault(comparableDays)
        comparableDays.coerceAtMost(length)
    }
    val currentTotal = remember(logs, selectedMonth, analyticsType, comparableDays) {
        totalForMonth(selectedMonth, analyticsType, comparableDays)
    }
    val previousTotal = remember(logs, prevMonth, analyticsType, previousMonthDays) {
        totalForMonth(prevMonth, analyticsType, previousMonthDays)
    }
    val dailyAverage = currentTotal / comparableDays.coerceAtLeast(1)
    val totalLabel = when (analyticsType) { "Income" -> "Total Income"; "Savings" -> "Net Savings"; else -> "Total Expenses" }
    val dailyLabel = when (analyticsType) { "Income" -> "Avg. Daily Income"; "Savings" -> "Avg. Daily Net"; else -> "Avg. Daily Spend" }
    val deltaLabel = if (previousTotal == 0.0) "No baseline" else {
        val percent = ((currentTotal - previousTotal) / kotlin.math.abs(previousTotal) * 100).toInt()
        "${if (percent > 0) "+" else ""}$percent% vs last month"
    }
    val deltaColor = when {
        previousTotal == 0.0 -> TextMuted
        analyticsType == "Expense" && currentTotal > previousTotal -> CoralExpense
        analyticsType != "Expense" && currentTotal > previousTotal -> EmeraldIncome
        else -> CyanBrand
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 90.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().background(CardInner, RoundedCornerShape(14.dp)).padding(3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("Expense", "Income", "Savings").forEach { type ->
                    val selected = analyticsType == type
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(if (selected) VioletTab else Color.Transparent)
                            .clickable { onAnalyticsTypeChange(type) }.padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(type, color = if (selected) Color.White else TextMuted, fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(totalLabel to currentTotal, dailyLabel to dailyAverage).forEach { (label, value) ->
                    Surface(
                        color = CardBg, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, CardBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(label, color = TextMuted, fontSize = 11.sp)
                            Text("₹ ${String.format(Locale.US, "%,.0f", value)}", color = TextWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(deltaLabel, color = deltaColor, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        if (analyticsType == "Expense") {
            item { SpendingTrendCard(logs = logs, selectedMonth = selectedMonth) }
            item { CategoryComparisonChartCard(logs = logs, selectedMonth = selectedMonth, onSelectCategory = { onSelectCategory(it, MoneyDateScope.monthComparison(selectedMonth)) }) }
            item { TopSpendingCategoriesCard(logs = logs, selectedMonth = selectedMonth, onSelectCategory = { onSelectCategory(it, MoneyDateScope.fullMonth(selectedMonth)) }) }
        } else {
            item {
                MoneyFlowAnalyticsCard(
                    logs = logs,
                    selectedMonth = selectedMonth,
                    previousMonth = prevMonth,
                    analyticsType = analyticsType,
                    onSelectCategory = { onSelectCategory(it, MoneyDateScope.fullMonth(selectedMonth)) }
                )
            }
        }
        item {
            TimeComparisonSection(
                logs = logs,
                selectedMonth = selectedMonth,
                currentTab = timeComparisonTab,
                onTabSelect = onTimeComparisonTabChange,
                onSelectCategory = { onSelectCategory(it, MoneyDateScope.comparison(selectedMonth, timeComparisonTab)) }
            )
        }
    }
}

@Composable
private fun MoneyFlowAnalyticsCard(
    logs: List<LogEntry>,
    selectedMonth: String,
    previousMonth: String,
    analyticsType: String,
    onSelectCategory: (String) -> Unit
) {
    val title = if (analyticsType == "Income") "Income Trend & Categories" else "Personal Net Savings"
    val days = remember(selectedMonth) {
        val parsed = runCatching { SimpleDateFormat("yyyy-MM", Locale.US).parse(selectedMonth) }.getOrNull() ?: Date()
        val cal = Calendar.getInstance().apply { time = parsed }
        cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    val bucketCount = 6
    fun amount(entry: LogEntry): Double = MoneyAmounts.value(entry.amount)
    val currentBuckets = remember(logs, selectedMonth, analyticsType, days) {
        (0 until bucketCount).map { index ->
            val first = (index * days / bucketCount) + 1
            val last = (((index + 1) * days / bucketCount)).coerceAtLeast(first)
            val bucketLogs = logs.filter { entry ->
                entry.date.startsWith(selectedMonth) && (entry.date.substringAfterLast("-", "0").toIntOrNull() ?: 0) in first..last
            }
            val income = bucketLogs.filter { it.category.equals("Income", true) }.sumOf(::amount)
            val expenses = bucketLogs.filter { it.category.equals("Expense", true) }.sumOf(::amount)
            if (analyticsType == "Income") income else income - expenses
        }
    }
    val categoryRows = remember(logs, selectedMonth, analyticsType) {
        val monthLogs = logs.filter { it.date.startsWith(selectedMonth) }
        val grouped = if (analyticsType == "Income") {
            monthLogs.filter { it.category.equals("Income", true) }
                .groupBy { it.moneyCategory.ifBlank { "Other" } }
                .mapValues { (_, entries) -> entries.sumOf(::amount) }
        } else {
            val incomeByCategory = monthLogs.filter { it.category.equals("Income", true) }
                .groupBy { it.moneyCategory.ifBlank { "Other" } }.mapValues { (_, entries) -> entries.sumOf(::amount) }
            val expenseByCategory = monthLogs.filter { it.category.equals("Expense", true) }
                .groupBy { it.moneyCategory.ifBlank { "Other" } }.mapValues { (_, entries) -> entries.sumOf(::amount) }
            (incomeByCategory.keys + expenseByCategory.keys).distinct().associateWith { (incomeByCategory[it] ?: 0.0) - (expenseByCategory[it] ?: 0.0) }
        }
        grouped.entries.sortedByDescending { it.value }.take(8)
    }
    Surface(Modifier.fillMaxWidth(), color = CardBg, shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, CardBorder)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (logs.none { it.date.startsWith(selectedMonth) && (it.category.equals("Income", true) || it.category.equals("Expense", true)) }) {
                Text("No income or expense records for $selectedMonth yet. Add a transaction to populate this chart.", color = TextMuted, fontSize = 12.sp)
            } else {
                Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                    val maxAbs = currentBuckets.maxOfOrNull { kotlin.math.abs(it) }?.toFloat()?.coerceAtLeast(1f) ?: 1f
                    val slot = size.width / currentBuckets.size
                    val baseline = if (analyticsType == "Savings") size.height / 2f else size.height - 4.dp.toPx()
                    drawLine(TextMuted.copy(alpha = 0.35f), Offset(0f, baseline), Offset(size.width, baseline), 1.dp.toPx())
                    currentBuckets.forEachIndexed { index, value ->
                        val barHeight = (kotlin.math.abs(value.toFloat()) / maxAbs) * (size.height * if (analyticsType == "Savings") 0.42f else 0.88f)
                        val top = if (analyticsType == "Savings" && value < 0) baseline else baseline - barHeight
                        drawRoundRect(
                            color = if (value < 0) CoralExpense else if (analyticsType == "Income") EmeraldIncome else CyanBrand,
                            topLeft = Offset(index * slot + slot * 0.2f, top),
                            size = Size(slot * 0.6f, barHeight),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                        )
                    }
                }
                Text("Six date-range buckets · actual saved transactions", color = TextMuted, fontSize = 10.sp)
                Text("Category breakdown", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                categoryRows.forEach { (category, value) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onSelectCategory(category) }.padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(MoneyCategory.iconFor(category), null, tint = MoneyCategory.colorFor(category), modifier = Modifier.size(22.dp))
                        Text(category, color = TextWhite, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text("₹ ${String.format(Locale.US, "%,.0f", value)}", color = if (value < 0) CoralExpense else EmeraldIncome, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

// ==========================================
// SPENDING TREND CHART CARD
// ==========================================
@Composable
private fun SpendingTrendCard(
    logs: List<LogEntry>,
    selectedMonth: String
) {
    val prevMonth = remember(selectedMonth) {
        try {
            val d = SimpleDateFormat("yyyy-MM", Locale.US).parse(selectedMonth)
            val c = Calendar.getInstance().apply { time = d ?: Date(); add(Calendar.MONTH, -1) }
            SimpleDateFormat("yyyy-MM", Locale.US).format(c.time)
        } catch (_: Exception) { "" }
    }

    val hasRealData = remember(logs, selectedMonth, prevMonth) {
        logs.any { it.category.equals("Expense", true) && (it.date.startsWith(selectedMonth) || it.date.startsWith(prevMonth)) }
    }
    val (thisMonthPoints, lastMonthPoints) = remember(logs, selectedMonth, prevMonth, hasRealData) {
        if (hasRealData) {
            val selectedMonthDays = runCatching {
                java.time.YearMonth.parse(selectedMonth).lengthOfMonth()
            }.getOrDefault(30)
            val days = (0..5).map { index ->
                if (index == 0) 1 else (index * selectedMonthDays / 5).coerceAtLeast(1)
            }
            val curPoints = FloatArray(6)
            val prevPoints = FloatArray(6)

            val curEntries = logs.filter { it.category == "Expense" && it.date.startsWith(selectedMonth) }
            val prevEntries = logs.filter { it.category == "Expense" && it.date.startsWith(prevMonth) }

            days.forEachIndexed { idx, targetDay ->
                val startDay = if (idx == 0) 1 else days[idx - 1] + 1
                val curSum = curEntries.filter {
                    val d = it.date.substringAfterLast("-", "0").toIntOrNull() ?: 0
                    d in startDay..targetDay
                }.sumOf { MoneyAmounts.value(it.amount) }

                val prevSum = prevEntries.filter {
                    val d = it.date.substringAfterLast("-", "0").toIntOrNull() ?: 0
                    d in startDay..targetDay
                }.sumOf { MoneyAmounts.value(it.amount) }

                curPoints[idx] = curSum.toFloat()
                prevPoints[idx] = prevSum.toFloat()
            }

            val maxSpend = maxOf(curPoints.maxOrNull() ?: 0f, prevPoints.maxOrNull() ?: 0f).coerceAtLeast(100f)
            val p1 = curPoints.map { (1f - (it / maxSpend) * 0.75f).coerceIn(0.15f, 1f) }
            val p2 = prevPoints.map { (1f - (it / maxSpend) * 0.75f).coerceIn(0.15f, 1f) }
            p1 to p2
        } else {
            emptyList<Float>() to emptyList<Float>()
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = CardBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Spending Trend", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(PurpleAccent, CircleShape))
                        Text("This Month", color = TextMuted, fontSize = 10.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(CyanBrand, CircleShape))
                        Text("Last Month", color = TextMuted, fontSize = 10.sp)
                    }
                }
            }

            // Trend Canvas with Beziers & Gradient Fill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height - 20.dp.toPx()

                    // Grid lines
                    for (i in 0..3) {
                        val y = h * (i / 3f)
                        drawLine(
                            color = Color.White.copy(alpha = 0.05f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Path 1: This Month (Purple with gradient fill)
                    if (hasRealData && thisMonthPoints.size == 6) {
                    val p1 = Path().apply {
                        moveTo(0f, h * thisMonthPoints[0])
                        cubicTo(w * 0.2f, h * thisMonthPoints[1], w * 0.35f, h * thisMonthPoints[2], w * 0.5f, h * thisMonthPoints[3])
                        cubicTo(w * 0.65f, h * thisMonthPoints[3], w * 0.75f, h * thisMonthPoints[4], w, h * thisMonthPoints[5])
                    }

                    val fillPath = Path().apply {
                        addPath(p1)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            listOf(PurpleAccent.copy(alpha = 0.35f), Color.Transparent)
                        )
                    )

                    drawPath(
                        path = p1,
                        color = PurpleAccent,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Path 2: Last Month (Cyan line)
                    val p2 = Path().apply {
                        moveTo(0f, h * lastMonthPoints[0])
                        cubicTo(w * 0.25f, h * lastMonthPoints[1], w * 0.45f, h * lastMonthPoints[2], w * 0.6f, h * lastMonthPoints[3])
                        cubicTo(w * 0.75f, h * lastMonthPoints[4], w * 0.9f, h * lastMonthPoints[5], w, h * lastMonthPoints[5])
                    }

                    drawPath(
                        path = p2,
                        color = CyanBrand.copy(alpha = 0.7f),
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                    )
                    }
                }

                if (!hasRealData) {
                    Text(
                        "No expense records for this month or the previous month.",
                        color = TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                // X-axis day points
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val axisDays = remember(selectedMonth) {
                        val count = runCatching { java.time.YearMonth.parse(selectedMonth).lengthOfMonth() }.getOrDefault(30)
                        (0..5).map { index -> if (index == 0) 1 else (index * count / 5).coerceAtLeast(1) }
                    }
                    axisDays.forEach { day ->
                        Text(day.toString(), color = TextMuted, fontSize = 9.sp)
                    }
                }
            }
        }
    }
}

// ==========================================
// CATEGORY COMPARISON CHART CARD
// ==========================================
@Composable
private fun CategoryComparisonChartCard(
    logs: List<LogEntry>,
    selectedMonth: String,
    onSelectCategory: (String) -> Unit
) {
    val prevMonth = remember(selectedMonth) {
        try {
            val d = SimpleDateFormat("yyyy-MM", Locale.US).parse(selectedMonth)
            val c = Calendar.getInstance().apply { time = d ?: Date(); add(Calendar.MONTH, -1) }
            SimpleDateFormat("yyyy-MM", Locale.US).format(c.time)
        } catch (_: Exception) { "" }
    }

    val hasRealData = remember(logs, selectedMonth, prevMonth) {
        logs.any { it.category.equals("Expense", true) && (it.date.startsWith(selectedMonth) || it.date.startsWith(prevMonth)) }
    }
    val (cats, thisMonthHeights, lastMonthHeights) = remember(logs, selectedMonth, prevMonth, hasRealData) {
        if (hasRealData) {
            val cur = logs.filter { it.category == "Expense" && it.date.startsWith(selectedMonth) }
                .groupBy { it.moneyCategory.ifBlank { "Other" } }
                .mapValues { (_, v) -> v.sumOf { MoneyAmounts.value(it.amount) } }
            val prev = logs.filter { it.category == "Expense" && it.date.startsWith(prevMonth) }
                .groupBy { it.moneyCategory.ifBlank { "Other" } }
                .mapValues { (_, v) -> v.sumOf { MoneyAmounts.value(it.amount) } }

            val topCats = (cur.keys + prev.keys).distinct().sortedByDescending { maxOf(cur[it] ?: 0.0, prev[it] ?: 0.0) }.take(6)
            val maxVal = maxOf(cur.values.maxOrNull() ?: 0.0, prev.values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
            val b1 = topCats.map { ((cur[it] ?: 0.0) / maxVal).toFloat().coerceIn(0f, 1f) }
            val b2 = topCats.map { ((prev[it] ?: 0.0) / maxVal).toFloat().coerceIn(0f, 1f) }
            Triple(topCats, b1, b2)
        } else {
            Triple(emptyList<String>(), emptyList<Float>(), emptyList<Float>())
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = CardBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Category Comparison", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(CyanBrand, CircleShape))
                        Text("This Month", color = TextMuted, fontSize = 10.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(PurpleAccent, CircleShape))
                        Text("Last Month", color = TextMuted, fontSize = 10.sp)
                    }
                }
            }

            // Dual Grouped Bar Chart
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height - 18.dp.toPx()

                    val groupW = w / cats.size
                    val barW = 8.dp.toPx()

                    cats.forEachIndexed { i, _ ->
                        val centerX = (i * groupW) + (groupW / 2f)

                        // This month (Cyan)
                        val b1H = h * thisMonthHeights[i]
                        drawRoundRect(
                            color = CyanBrand,
                            topLeft = Offset(centerX - barW - 1.5.dp.toPx(), h - b1H),
                            size = Size(barW, b1H),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
                        )

                        // Last month (Purple)
                        val b2H = h * lastMonthHeights[i]
                        drawRoundRect(
                            color = PurpleAccent,
                            topLeft = Offset(centerX + 1.5.dp.toPx(), h - b2H),
                            size = Size(barW, b2H),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
                        )
                    }
                }

                if (cats.isEmpty()) {
                    Text(
                        "No category spending records for this month or last month.",
                        color = TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    cats.forEach { c ->
                        Text(
                            c.take(5),
                            color = TextMuted,
                            fontSize = 9.sp,
                            modifier = Modifier.clickable { onSelectCategory(c) }
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// TOP SPENDING CATEGORIES CARD
// ==========================================
@Composable
private fun TopSpendingCategoriesCard(
    logs: List<LogEntry>,
    selectedMonth: String,
    onSelectCategory: (String) -> Unit
) {
    val prevMonth = remember(selectedMonth) {
        try {
            val d = SimpleDateFormat("yyyy-MM", Locale.US).parse(selectedMonth)
            val c = Calendar.getInstance().apply { time = d ?: Date(); add(Calendar.MONTH, -1) }
            SimpleDateFormat("yyyy-MM", Locale.US).format(c.time)
        } catch (_: Exception) { "" }
    }

    val hasRealData = remember(logs, selectedMonth, prevMonth) {
        logs.any { it.category.equals("Expense", true) && (it.date.startsWith(selectedMonth) || it.date.startsWith(prevMonth)) }
    }
    val items = remember(logs, selectedMonth, prevMonth, hasRealData) {
        if (hasRealData) {
            val cur = logs.filter { it.category == "Expense" && it.date.startsWith(selectedMonth) }
                .groupBy { it.moneyCategory.ifBlank { "Other" } }
                .mapValues { (_, v) -> v.sumOf { MoneyAmounts.value(it.amount) } }
            val prev = logs.filter { it.category == "Expense" && it.date.startsWith(prevMonth) }
                .groupBy { it.moneyCategory.ifBlank { "Other" } }
                .mapValues { (_, v) -> v.sumOf { MoneyAmounts.value(it.amount) } }

            val sorted = cur.entries.sortedByDescending { it.value }.take(6)
            if (sorted.isNotEmpty()) {
                sorted.map { (cat, amount) ->
                    val prevAmt = prev[cat] ?: 0.0
                    val changeStr = if (prevAmt <= 0.0) "No baseline" else {
                        val pctChange = ((amount - prevAmt) / prevAmt * 100).toInt()
                        "${if (pctChange > 0) "+" else ""}$pctChange%"
                    }
                    Triple(cat, amount.toInt(), changeStr)
                }
            } else {
                emptyList()
            }
        } else {
            emptyList()
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = CardBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Top Spending Categories", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)

            if (items.isEmpty()) {
                Text(
                    "No expense transactions for $selectedMonth yet. Add an expense to populate this list.",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }

            items.forEach { (cat, amount, change) ->
                val icon = MoneyCategory.iconFor(cat)
                val color = MoneyCategory.colorFor(cat)
                val isUp = change.startsWith("+")

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectCategory(cat) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(color.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
                    }

                    Column(Modifier.weight(1f)) {
                        Text(cat, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("₹ $amount", color = TextMuted, fontSize = 10.sp)
                    }

                    // Change indicator below is derived from recorded amounts; no synthetic sparkline.
                    Text(
                        if (change == "No baseline") change else "${if (isUp) "↑ " else "↓ "}$change",
                        color = if (change == "No baseline") TextMuted else if (isUp) CoralExpense else EmeraldIncome,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// ==========================================
// TIME COMPARISON SECTION (SCREEN 3)
// ==========================================
@Composable
private fun TimeComparisonSection(
    logs: List<LogEntry>,
    selectedMonth: String,
    currentTab: String,
    onTabSelect: (String) -> Unit,
    onSelectCategory: (String) -> Unit
) {
    val hasAnyTransactions = remember(logs) { logs.any { it.category == "Expense" || it.category == "Income" } }

    val comparisonData = remember(logs, currentTab, hasAnyTransactions, selectedMonth) {
        if (hasAnyTransactions) {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val today = java.time.LocalDate.now()
            val selectedMonthDate = runCatching {
                java.time.YearMonth.parse(selectedMonth)
            }.getOrNull() ?: java.time.YearMonth.from(today)
            val selectedMonthEnd = selectedMonthDate.atEndOfMonth()
            // For the current month compare through today; for a historical/future month use its last day.
            val anchor = if (selectedMonthDate == java.time.YearMonth.from(today)) today
                else if (selectedMonthEnd.isAfter(today)) selectedMonthDate.atDay(1) else selectedMonthEnd

            val comparisonScope = MoneyDateScope.comparison(selectedMonth, currentTab, today)
            val currentRange = comparisonScope.ranges[0]
            val previousRange = comparisonScope.ranges[1]
            val thisEntries = MoneyDateScope(listOf(currentRange), "").entries(logs)
            val lastEntries = MoneyDateScope(listOf(previousRange), "").entries(logs)
            val (thisLbl, lastLbl) = when (currentTab) {
                "Month" -> selectedMonth to previousRange.first.toString().substring(0, 7)
                "Year" -> "${selectedMonth.take(4)} YTD" to "${previousRange.first.year} comparable"
                "Custom" -> "Last 30 Days" to "Previous 30 Days"
                else -> "Selected week" to "Previous week"
            }

            val inc1 = thisEntries.filter { it.category == "Income" }.sumOf { MoneyAmounts.value(it.amount) }
            val exp1 = thisEntries.filter { it.category == "Expense" }.sumOf { MoneyAmounts.value(it.amount) }
            val sav1 = inc1 - exp1

            val inc2 = lastEntries.filter { it.category == "Income" }.sumOf { MoneyAmounts.value(it.amount) }
            val exp2 = lastEntries.filter { it.category == "Expense" }.sumOf { MoneyAmounts.value(it.amount) }
            val sav2 = inc2 - exp2

            // Daily breakdown Mon-Sun
            val dThis = FloatArray(7)
            val dLast = FloatArray(7)
            thisEntries.filter { it.category == "Expense" }.forEach {
                try {
                    val c = Calendar.getInstance().apply { time = fmt.parse(it.date) ?: Date() }
                    val dayOfWeek = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
                    dThis[dayOfWeek] += MoneyAmounts.value(it.amount).toFloat()
                } catch (_: Exception) {}
            }
            lastEntries.filter { it.category == "Expense" }.forEach {
                try {
                    val c = Calendar.getInstance().apply { time = fmt.parse(it.date) ?: Date() }
                    val dayOfWeek = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
                    dLast[dayOfWeek] += MoneyAmounts.value(it.amount).toFloat()
                } catch (_: Exception) {}
            }
            val maxD = maxOf(dThis.maxOrNull() ?: 0f, dLast.maxOrNull() ?: 0f).coerceAtLeast(10f)
            val rThis = dThis.map { (it / maxD).coerceIn(0f, 1f) }
            val rLast = dLast.map { (it / maxD).coerceIn(0f, 1f) }

            val diffSavings = sav1 - sav2
            val bannerText = if (sav2 == 0.0) {
                "No previous savings baseline for comparison"
            } else {
                val pct = ((diffSavings / kotlin.math.abs(sav2)) * 100).toInt()
                "${if (pct > 0) "+" else ""}$pct% net savings vs $lastLbl"
            }

            ComparisonSummary(
                inc1, exp1, sav1,
                inc2, exp2, sav2,
                thisLbl, lastLbl,
                rThis, rLast,
                bannerText, diffSavings >= 0
            )
        } else {
            ComparisonSummary(
                0.0, 0.0, 0.0,
                0.0, 0.0, 0.0,
                "This Period", "Last Period",
                List(7) { 0f },
                List(7) { 0f },
                "No comparison data recorded yet", true
            )
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = CardBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Time Comparison", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)

            // Period selector tabs: Week | Month | Year | Custom
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardInner, RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("Week", "Month", "Year", "30 Days").forEach { period ->
                    val isSelected = if (period == "30 Days") currentTab == "Custom" else currentTab == period
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) VioletTab else Color.Transparent)
                            .clickable { onTabSelect(if (period == "30 Days") "Custom" else period) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            period,
                            color = if (isSelected) Color.White else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            // Dual Comparison Summary Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // This Period Card
                Surface(
                    color = CardInner,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(comparisonData.label1, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("Selected date range", color = TextMuted, fontSize = 8.sp)
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Income: ", color = TextMuted, fontSize = 10.sp)
                            Text("₹ ${String.format(Locale.US, "%,.0f", comparisonData.income1)}", color = EmeraldIncome, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Expense: ", color = TextMuted, fontSize = 10.sp)
                            Text("₹ ${String.format(Locale.US, "%,.0f", comparisonData.expense1)}", color = CoralExpense, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Savings: ", color = TextMuted, fontSize = 10.sp)
                            Text("₹ ${String.format(Locale.US, "%,.0f", comparisonData.savings1)}", color = CyanBrand, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Last Period Card
                Surface(
                    color = CardInner,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(comparisonData.label2, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("Comparable previous range", color = TextMuted, fontSize = 8.sp)
                        Spacer(Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Income: ", color = TextMuted, fontSize = 10.sp)
                            Text("₹ ${String.format(Locale.US, "%,.0f", comparisonData.income2)}", color = EmeraldIncome, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Expense: ", color = TextMuted, fontSize = 10.sp)
                            Text("₹ ${String.format(Locale.US, "%,.0f", comparisonData.expense2)}", color = CoralExpense, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Savings: ", color = TextMuted, fontSize = 10.sp)
                            Text("₹ ${String.format(Locale.US, "%,.0f", comparisonData.savings2)}", color = CyanBrand, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Insight Banner
            val bannerColor = if (comparisonData.insightText.startsWith("No previous") || comparisonData.insightText.startsWith("No comparison")) TextMuted
                else if (comparisonData.isHigherSavings) EmeraldIncome else CoralExpense
            Surface(
                color = bannerColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Stars, null, tint = bannerColor, modifier = Modifier.size(16.dp))
                    Text(
                        comparisonData.insightText,
                        color = bannerColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Daily Expense Comparison Dual Bars
            Text("Expense by weekday (period total)", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(95.dp)
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height - 18.dp.toPx()
                    val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

                    val groupW = w / days.size
                    val barW = 6.dp.toPx()

                    days.forEachIndexed { i, _ ->
                        val centerX = (i * groupW) + (groupW / 2f)

                        // This period (Purple)
                        val b1H = h * comparisonData.dailyThis[i]
                        drawRoundRect(
                            color = PurpleAccent,
                            topLeft = Offset(centerX - barW - 1.dp.toPx(), h - b1H),
                            size = Size(barW, b1H),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
                        )

                        // Last period (Slate)
                        val b2H = h * comparisonData.dailyLast[i]
                        drawRoundRect(
                            color = Color(0xFF64748B),
                            topLeft = Offset(centerX + 1.dp.toPx(), h - b2H),
                            size = Size(barW, b2H),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
                        )
                    }
                }

                if (comparisonData.income1 == 0.0 && comparisonData.expense1 == 0.0 &&
                    comparisonData.income2 == 0.0 && comparisonData.expense2 == 0.0) {
                    Text(
                        "No transactions in these comparison periods yet.",
                        color = TextMuted,
                        fontSize = 10.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { d ->
                        Text(d, color = TextMuted, fontSize = 8.sp)
                    }
                }
            }

            // Category Wise Comparison
            var showAllCategoryComparisons by remember(currentTab, selectedMonth) { mutableStateOf(false) }
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Category Wise Comparison", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    if (showAllCategoryComparisons) "Show less" else "See all >",
                    color = CyanBrand,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { showAllCategoryComparisons = !showAllCategoryComparisons }
                )
            }

            val categoryComparisons = remember(logs, currentTab, selectedMonth) {
                val ranges = MoneyDateScope.comparison(selectedMonth, currentTab).ranges
                val currentRange = ranges[0]
                val previousRange = ranges[1]
                fun categoryTotals(range: Pair<java.time.LocalDate, java.time.LocalDate>): Map<String, Double> =
                    logs.filter { entry ->
                        entry.category.equals("Expense", true) &&
                            runCatching { java.time.LocalDate.parse(entry.date) }.getOrNull()?.let { date ->
                                !date.isBefore(range.first) && !date.isAfter(range.second)
                            } == true
                    }.groupBy { it.moneyCategory.ifBlank { "Other" } }
                        .mapValues { (_, entries) -> entries.sumOf { MoneyAmounts.value(it.amount) } }

                val current = categoryTotals(currentRange)
                val previous = categoryTotals(previousRange)
                (current.keys + previous.keys).distinct()
                    .sortedByDescending { (current[it] ?: 0.0) + (previous[it] ?: 0.0) }
                    .map { category ->
                        val nowAmount = current[category] ?: 0.0
                        val oldAmount = previous[category] ?: 0.0
                        val change = if (oldAmount <= 0.0) "No baseline" else {
                            val pct = ((nowAmount - oldAmount) / oldAmount * 100).toInt()
                            "${if (pct > 0) "+" else ""}$pct%"
                        }
                        Triple(category, change, change.startsWith("+"))
                    }
            }

            if (categoryComparisons.isEmpty()) {
                Text("No expense category records for these date ranges yet.", color = TextMuted, fontSize = 11.sp)
            }
            val visibleCategoryComparisons = if (showAllCategoryComparisons) categoryComparisons else categoryComparisons.take(6)
            visibleCategoryComparisons.forEach { (cat, change, isIncrease) ->
                val icon = MoneyCategory.iconFor(cat)
                val color = MoneyCategory.colorFor(cat)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectCategory(cat) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(color.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
                    }

                    Text(cat, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))

                    // Change indicator below is derived from recorded amounts; no synthetic sparkline.
                    Text(
                        if (change == "No baseline") change else "${if (isIncrease) "↑ " else "↓ "}$change",
                        color = if (change == "No baseline") TextMuted else if (isIncrease) CoralExpense else EmeraldIncome,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private data class ComparisonSummary(
    val income1: Double,
    val expense1: Double,
    val savings1: Double,
    val income2: Double,
    val expense2: Double,
    val savings2: Double,
    val label1: String,
    val label2: String,
    val dailyThis: List<Float>,
    val dailyLast: List<Float>,
    val insightText: String,
    val isHigherSavings: Boolean
)

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)


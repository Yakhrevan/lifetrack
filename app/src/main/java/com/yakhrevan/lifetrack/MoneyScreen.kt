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
fun MoneyScreen(
    logs: List<LogEntry>,
    onSaveTransaction: (LogEntry) -> Unit = {},
    onDeleteTransaction: (LogEntry) -> Unit = {},
    onAdd: (String) -> Unit = {},
    onEdit: (LogEntry) -> Unit = {},
    onDelete: (LogEntry) -> Unit = {},
    onNavigateHome: () -> Unit = {},
    initialTab: Int = 0,
    initialShowCategories: Boolean = false,
    initialQuickAddType: String? = null,
    onResetQuickAddType: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        MoneyCategory.load(context)
    }

    // Main navigation tabs: 0 = Overview, 1 = Analytics, 2 = Budgets
    var selectedMainTab by remember { mutableIntStateOf(initialTab) }

    // Sub-screens & Dialog states
    var showQuickAdd by remember { mutableStateOf(initialQuickAddType != null) }
    var quickAddType by remember { mutableStateOf(initialQuickAddType ?: "Expense") }

    LaunchedEffect(initialQuickAddType) {
        if (initialQuickAddType != null) {
            quickAddType = initialQuickAddType
            showQuickAdd = true
        }
    }
    var editingTransaction by remember { mutableStateOf<LogEntry?>(null) }
    var showCategoryManagement by remember { mutableStateOf(initialShowCategories) }
    var showAddEditCategory by remember { mutableStateOf(false) }
    var editingCategoryName by remember { mutableStateOf<String?>(null) }
    var selectedCategoryForDetail by remember { mutableStateOf<String?>(null) }
    var selectedCategoryScope by remember { mutableStateOf(MoneyDateScope(emptyList(), "All time")) }
    var showTransactionHistory by remember { mutableStateOf(false) }
    var showPeopleLedger by remember { mutableStateOf(false) }
    val sharedKeys = MoneyCategory.sharedKeys()
    val personalLogs = remember(logs, sharedKeys) { MoneyLedger.personalEntries(logs, sharedKeys) }

    // Filter states. Overview intentionally starts at Overall for every new screen session.
    val currentMonthKey = remember { SimpleDateFormat("yyyy-MM", Locale.US).format(Date()) }
    var selectedMonth by remember { mutableStateOf(currentMonthKey) }
    var budgetRefreshKey by remember { mutableIntStateOf(0) }
    var overviewPeriodFilter by remember { mutableStateOf("Overall") } // Overall, This Week, This Month, Last Month
    var analyticsTypeFilter by remember { mutableStateOf("Expense") } // "Expense", "Income", "Savings"
    var timeComparisonTab by remember { mutableStateOf("Week") } // "Week", "Month", "Year", "Custom"
    var budgetsSubTab by remember { mutableStateOf("Category Budgets") } // "Category Budgets", "Overall Budget"

    // SharedPreferences for budgets
    val budgetPrefs = remember { context.getSharedPreferences("lifetrack_money", Context.MODE_PRIVATE) }
    var overallBudgetAmount by remember {
        mutableDoubleStateOf(
            budgetPrefs.getString("monthly_expense_budget", "0")?.toDoubleOrNull() ?: 0.0
        )
    }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var budgetInput by remember { mutableStateOf(if (overallBudgetAmount > 0.0) String.format(Locale.US, "%.0f", overallBudgetAmount) else "") }
    var showCategoryBudgetDialog by remember { mutableStateOf(false) }
    var categoryForBudgetEdit by remember { mutableStateOf<String?>(null) }
    var categoryBudgetAmountInput by remember { mutableStateOf("") }

    // Handlers for transactions
    fun handleSave(entry: LogEntry) {
        MoneyLedger.changeError(logs, entry)?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); return }
        try { onSaveTransaction(entry) } catch (failure: Exception) {
            Toast.makeText(context, failure.message ?: "Save failed", Toast.LENGTH_LONG).show(); return
        }
        showQuickAdd = false
        editingTransaction = null
        onResetQuickAddType()
    }

    fun handleDelete(entry: LogEntry) {
        MoneyLedger.deleteError(logs, entry)?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); return }
        try { onDeleteTransaction(entry) } catch (failure: Exception) {
            Toast.makeText(context, failure.message ?: "Delete failed", Toast.LENGTH_LONG).show(); return
        }
        showQuickAdd = false
        editingTransaction = null
        onResetQuickAddType()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBg)
    ) {
        Column(Modifier.fillMaxSize()) {
            // Main Top Bar
            MoneyTopBar(
                selectedTab = selectedMainTab,
                onTabSelect = { selectedMainTab = it },
                selectedMonth = selectedMonth,
                onMonthChange = { selectedMonth = it },
                onOpenAnalytics = { selectedMainTab = 1 },
                onOpenCategories = { showCategoryManagement = true },
                onOpenHistory = { showTransactionHistory = true }
            )

            // Content based on Selected Tab
            when (selectedMainTab) {
                0 -> MoneyOverviewTab(
                    logs = logs,
                    selectedMonth = selectedMonth,
                    periodFilter = overviewPeriodFilter,
                    onPeriodFilterChange = { overviewPeriodFilter = it },
                    overallBudget = overallBudgetAmount,
                    onAddExpense = {
                        quickAddType = "Expense"
                        editingTransaction = null
                        showQuickAdd = true
                    },
                    onAddIncome = {
                        quickAddType = "Income"
                        editingTransaction = null
                        showQuickAdd = true
                    },
                    onOpenAnalytics = { selectedMainTab = 1 },
                    onOpenBudgets = { selectedMainTab = 2 },
                    onOpenCategories = { showCategoryManagement = true },
                    onSelectCategory = { category ->
                        selectedCategoryScope = MoneyDateScope.overview(selectedMonth, overviewPeriodFilter)
                        selectedCategoryForDetail = category
                    },
                    onSelectTransaction = {
                        editingTransaction = it
                        quickAddType = it.category
                        showQuickAdd = true
                    },
                    onSeeAllTransactions = { showTransactionHistory = true },
                    onOpenPeople = { showPeopleLedger = true },
                    onOpenSharedCategory = { category ->
                        selectedCategoryScope = MoneyDateScope(emptyList(), "All time")
                        selectedCategoryForDetail = category
                    }
                )
                1 -> MoneyAnalyticsTab(
                    logs = personalLogs,
                    selectedMonth = selectedMonth,
                    analyticsType = analyticsTypeFilter,
                    onAnalyticsTypeChange = { analyticsTypeFilter = it },
                    timeComparisonTab = timeComparisonTab,
                    onTimeComparisonTabChange = { timeComparisonTab = it },
                    onSelectCategory = { category, scope ->
                        selectedCategoryScope = scope
                        selectedCategoryForDetail = category
                    }
                )
                2 -> MoneyBudgetsTab(
                    logs = personalLogs,
                    selectedMonth = selectedMonth,
                    refreshKey = budgetRefreshKey,
                    budgetsSubTab = budgetsSubTab,
                    onBudgetsSubTabChange = { budgetsSubTab = it },
                    overallBudget = overallBudgetAmount,
                    onEditOverallBudget = {
                        budgetInput = if (overallBudgetAmount > 0.0) String.format(Locale.US, "%.0f", overallBudgetAmount) else ""
                        showBudgetDialog = true
                    },
                    onAddCategoryBudget = {
                        categoryForBudgetEdit = null
                        categoryBudgetAmountInput = ""
                        showCategoryBudgetDialog = true
                    },
                    onEditCategoryBudget = { cat ->
                        categoryForBudgetEdit = cat
                        val curr = MoneyCategory.categoryBudgetForMonth(cat, selectedMonth) ?: 0.0
                        categoryBudgetAmountInput = if (curr > 0.0) String.format(Locale.US, "%.0f", curr) else ""
                        showCategoryBudgetDialog = true
                    }
                )
            }
        }

        // Sub-screen Overlays

        // 1. Quick Add / Edit Transaction Screen (Keypad, Category Grid, Payment method)
        if ((showQuickAdd || editingTransaction != null) && editingTransaction?.moneyKind?.isNotBlank() == true) {
            MoneySettlementEditor(logs, editingTransaction, editingTransaction!!.moneyKind,
                onDismiss = { showQuickAdd = false; editingTransaction = null; onResetQuickAddType() },
                onSave = { handleSave(it) }, onDelete = { handleDelete(it) })
        } else if (showQuickAdd || editingTransaction != null) {
            QuickAddTransactionOverlay(
                initialType = editingTransaction?.category ?: quickAddType,
                existingEntry = editingTransaction,
                onSave = { handleSave(it) },
                onDelete = { editingTransaction?.let { handleDelete(it) } },
                onDismiss = {
                    showQuickAdd = false
                    editingTransaction = null
                    onResetQuickAddType()
                },
                onOpenCategoryManagement = { showCategoryManagement = true },
                onOpenHistory = {
                    showQuickAdd = false
                    editingTransaction = null
                    showTransactionHistory = true
                }
            )
        }

        // 2. Category Management Screen
        if (showCategoryManagement) {
            CategoryManagementOverlay(
                logs = logs,
                onDismiss = {
                    showCategoryManagement = false
                    if (initialShowCategories) onNavigateHome()
                },
                onAddCategory = {
                    editingCategoryName = null
                    showAddEditCategory = true
                },
                onEditCategory = { cat ->
                    editingCategoryName = cat
                    showAddEditCategory = true
                }
            )
        }

        // 3. Add / Edit Category Screen (Icon Library & Color Picker)
        if (showAddEditCategory) {
            AddEditCategoryOverlay(
                editingName = editingCategoryName,
                onDismiss = { showAddEditCategory = false },
                onSaved = {
                    showAddEditCategory = false
                    editingCategoryName = null
                }
            )
        }

        // 4. Category Detail & Spending Insights Screen
        selectedCategoryForDetail?.takeUnless { showQuickAdd || editingTransaction != null }?.let { cat ->
            CategoryDetailOverlay(
                categoryName = cat,
                logs = selectedCategoryScope.entries(MoneyLedger.cashEntries(logs)),
                personalCategoryLogs = selectedCategoryScope.entries(personalLogs),
                periodLabel = selectedCategoryScope.label,
                sharedBalance = SmartCategoryEngine.balances(logs, sharedKeys).firstOrNull { SmartCategoryEngine.key(it.name) == SmartCategoryEngine.key(cat) }
                    ?: if (SmartCategoryEngine.key(cat) in sharedKeys) SmartCategoryEngine.Balance(cat, 0, 0, 0) else null,
                onDismiss = { selectedCategoryForDetail = null },
                onEditTransaction = {
                    editingTransaction = it
                    quickAddType = it.category
                    showQuickAdd = true
                }
            )
        }

        if (showPeopleLedger) MoneyPeopleLedger(logs, { showPeopleLedger = false }, onSaveTransaction, onDeleteTransaction)

        // 5. Transaction History Screen (Filters, Search, Sorting)
        if (showTransactionHistory && !showQuickAdd && editingTransaction == null) {
            TransactionHistoryOverlay(
                logs = logs,
                onDismiss = { showTransactionHistory = false },
                onEditTransaction = {
                    editingTransaction = it
                    quickAddType = it.category
                    showQuickAdd = true
                },
                onDeleteTransaction = { handleDelete(it) }
            )
        }

        // 6. Overall Budget Edit Dialog
        if (showBudgetDialog) {
            AlertDialog(
                onDismissRequest = { showBudgetDialog = false },
                containerColor = Color(0xFF0F172A),
                titleContentColor = Color.White,
                textContentColor = Color(0xFF94A3B8),
                title = { Text("Set Overall Monthly Budget", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Enter your spending budget limit for the month:", fontSize = 12.sp, color = TextMuted)
                        OutlinedTextField(
                            value = budgetInput,
                            onValueChange = { budgetInput = it.filter { c -> c.isDigit() } },
                            label = { Text("Monthly Budget (₹)") },
                            prefix = { Text("₹ ", color = CyanBrand) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanBrand,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val v = budgetInput.toDoubleOrNull()
                            if (v != null && v > 0.0) {
                                overallBudgetAmount = v
                                budgetPrefs.edit().putString("monthly_expense_budget", v.toString()).apply()
                                budgetRefreshKey++
                            }
                            showBudgetDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CyanBrand)
                    ) {
                        Text("Save Budget", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBudgetDialog = false }) {
                        Text("Cancel", color = TextMuted)
                    }
                }
            )
        }

        // 7. Category Budget Edit / Add Dialog
        if (showCategoryBudgetDialog) {
            val allExpenseCats = remember { (MoneyCategory.expenses + MoneyCategory.customExpenses).distinct() }
            var selectedCat by remember(showCategoryBudgetDialog, categoryForBudgetEdit) {
                mutableStateOf(categoryForBudgetEdit ?: allExpenseCats.firstOrNull() ?: "Food")
            }

            AlertDialog(
                onDismissRequest = { showCategoryBudgetDialog = false },
                containerColor = Color(0xFF0F172A),
                titleContentColor = Color.White,
                textContentColor = Color(0xFF94A3B8),
                title = {
                    Text(
                        if (categoryForBudgetEdit != null) "Edit Budget: $categoryForBudgetEdit" else "Set Category Budget",
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (categoryForBudgetEdit == null) {
                            Text("Select an expense category:", fontSize = 12.sp, color = TextMuted)
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                modifier = Modifier.fillMaxWidth().heightIn(max = 190.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(allExpenseCats) { cat ->
                                    val isSelected = selectedCat == cat
                                    val tint = MoneyCategory.colorFor(cat)
                                    Surface(
                                        color = if (isSelected) tint.copy(alpha = 0.16f) else Color(0xFF1E293B),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, if (isSelected) tint else Color(0xFF334155)),
                                        modifier = Modifier.fillMaxWidth().clickable { selectedCat = cat }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(MoneyCategory.iconFor(cat), null, tint = tint, modifier = Modifier.size(21.dp))
                                            Text(
                                                cat,
                                                color = if (isSelected) tint else Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Text("Monthly spending limit · $selectedMonth", fontSize = 12.sp, color = TextMuted, fontWeight = FontWeight.SemiBold)
                        Text(
                            "This category budget is saved for $selectedMonth only. Changing another month will not overwrite this month's limit.",
                            fontSize = 10.sp,
                            color = TextMuted
                        )
                        OutlinedTextField(
                            value = categoryBudgetAmountInput,
                            onValueChange = { categoryBudgetAmountInput = it.filter { c -> c.isDigit() } },
                            label = { Text("Budget Limit (₹)") },
                            prefix = { Text("₹ ", color = CyanBrand) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyanBrand,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val v = categoryBudgetAmountInput.toDoubleOrNull()
                            val targetCat = categoryForBudgetEdit ?: selectedCat
                            if (v != null && v > 0.0) {
                                MoneyCategory.setCategoryBudget(context, targetCat, v, selectedMonth)
                                budgetRefreshKey++
                            }
                            showCategoryBudgetDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CyanBrand)
                    ) {
                        Text("Save Budget", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (categoryForBudgetEdit != null && MoneyCategory.categoryBudgetForMonth(categoryForBudgetEdit!!, selectedMonth) != null) {
                            TextButton(
                                onClick = {
                                    MoneyCategory.setCategoryBudget(context, categoryForBudgetEdit!!, null, selectedMonth)
                                    budgetRefreshKey++
                                    showCategoryBudgetDialog = false
                                }
                            ) {
                                Text("Remove", color = CoralExpense)
                            }
                        }
                        TextButton(onClick = { showCategoryBudgetDialog = false }) {
                            Text("Cancel", color = TextMuted)
                        }
                    }
                }
            )
        }
    }
}

// ==========================================
// TOP BAR & TAB SELECTOR
// ==========================================
@Composable
private fun MoneyTopBar(
    selectedTab: Int,
    onTabSelect: (Int) -> Unit,
    selectedMonth: String,
    onMonthChange: (String) -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val context = LocalContext.current
    fun showMonthPicker() {
        val initial = runCatching {
            SimpleDateFormat("yyyy-MM", Locale.US).parse(selectedMonth)
        }.getOrNull() ?: Date()
        val cal = Calendar.getInstance().apply { time = initial }
        android.app.DatePickerDialog(
            context,
            { _, year, month, _ ->
                onMonthChange(String.format(Locale.US, "%04d-%02d", year, month + 1))
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            1
        ).show()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DarkBg)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // App title & actions row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Money", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Month selector badge
                Surface(
                    color = CardInner,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.clickable { showMonthPicker() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.CalendarToday, null, tint = CyanBrand, modifier = Modifier.size(13.dp))
                        val formattedMonth = remember(selectedMonth) {
                            try {
                                val d = SimpleDateFormat("yyyy-MM", Locale.US).parse(selectedMonth)
                                SimpleDateFormat("MMM yyyy", Locale.US).format(d ?: Date())
                            } catch (_: Exception) { selectedMonth }
                        }
                        Text(formattedMonth, color = TextWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Default.KeyboardArrowDown, null, tint = TextMuted, modifier = Modifier.size(14.dp))
                    }
                }

                // Bar chart shortcut
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(CardInner)
                        .clickable(onClick = onOpenAnalytics),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.BarChart, "Analytics", tint = CyanBrand, modifier = Modifier.size(18.dp))
                }

                // Categories manager shortcut
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(CardInner)
                        .clickable(onClick = onOpenCategories),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Category, "Categories", tint = TextWhite, modifier = Modifier.size(17.dp))
                }

                // History shortcut
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(CardInner)
                        .clickable(onClick = onOpenHistory),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.ReceiptLong, "Transaction history", tint = TextWhite, modifier = Modifier.size(17.dp))
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // 3 Main Tabs: Overview | Analytics | Budgets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardInner, RoundedCornerShape(14.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val tabs = listOf("Overview", "Analytics", "Budgets")
            tabs.forEachIndexed { index, title ->
                val isSelected = selectedTab == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSelected) Brush.horizontalGradient(
                                listOf(Color(0xFF6366F1), Color(0xFF8B5CF6))
                            ) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        )
                        .clickable { onTabSelect(index) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        title,
                        color = if (isSelected) Color.White else TextMuted,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

// ==========================================
// 1. OVERVIEW TAB
// ==========================================
@Composable
private fun MoneyOverviewTab(
    logs: List<LogEntry>,
    selectedMonth: String,
    periodFilter: String,
    onPeriodFilterChange: (String) -> Unit,
    overallBudget: Double,
    onAddExpense: () -> Unit,
    onAddIncome: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenCategories: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectTransaction: (LogEntry) -> Unit,
    onSeeAllTransactions: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenSharedCategory: (String) -> Unit
) {
    val today = remember { java.time.LocalDate.now() }
    val selectedYearMonth = remember(selectedMonth) {
        runCatching { java.time.YearMonth.parse(selectedMonth) }.getOrElse { java.time.YearMonth.now() }
    }

    // All overview summaries and drill-downs share the same period selector.
    val activeLogs = remember(logs, selectedMonth, periodFilter, today) {
        MoneyCategoryInsights.periodEntries(logs, selectedMonth, periodFilter, today)
    }

    val sharedKeys = MoneyCategory.sharedKeys()
    val sharedBalances = remember(logs, sharedKeys) { SmartCategoryEngine.balances(logs, sharedKeys) }
    var ownExpenses by remember { mutableStateOf(false) }
    var showSharedBalances by remember { mutableStateOf(false) }
    val personalActive = remember(logs, sharedKeys, selectedMonth, periodFilter, today) {
        MoneyCategoryInsights.periodEntries(MoneyLedger.personalEntries(logs, sharedKeys), selectedMonth, periodFilter, today)
    }
    val cashActive = remember(activeLogs) { MoneyLedger.cashEntries(activeLogs) }
    val personalSummary = remember(personalActive) { MoneyCategoryInsights.summary(personalActive) }
    val totalIncome = remember(cashActive) {
        cashActive.filter { it.category == "Income" }.sumOf { MoneyAmounts.parse(it.amount) ?: 0.0 }
    }
    val totalExpense = remember(cashActive) {
        cashActive.filter { it.category == "Expense" }.sumOf { MoneyAmounts.parse(it.amount) ?: 0.0 }
    }
    val totalBalance = totalIncome - totalExpense

    // Category breakdown and recent rows are derived from the same eligible transactions.
    val categoryBreakdown = remember(cashActive, personalActive, sharedKeys, ownExpenses) {
        if (ownExpenses && sharedKeys.isNotEmpty()) MoneyCategoryInsights.expenseBreakdown(personalActive)
        else SmartCategoryEngine.netBreakdown(cashActive, sharedKeys)
    }

    val recentTransactions = remember(activeLogs) {
        activeLogs.sortedWith(
            compareByDescending<LogEntry> { AnalyticsEngine.parseDate(it.date) }
                .thenByDescending { it.id }
        ).take(6)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 90.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Total Balance Card (with glowing background wave)
        item {
            TotalBalanceCard(
                balance = totalBalance,
                income = totalIncome,
                expense = totalExpense,
                savings = totalBalance
            )
        }

        // A monthly budget is only comparable with the selected calendar month's expenses.
        if (overallBudget > 0.0 && periodFilter == "This Month" && selectedYearMonth == java.time.YearMonth.now()) item {
            val budgetSpent = personalSummary.expense
            val progress = (budgetSpent / overallBudget).toFloat().coerceAtLeast(0f)
            Surface(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenBudgets),
                color = CardBg,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Monthly budget", color = TextWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("${(progress * 100).toInt()}% used", color = if (progress >= 1f) CoralExpense else CyanBrand, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(
                        progress = { progress.coerceAtMost(1f) },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(8.dp)),
                        color = if (progress >= 1f) CoralExpense else CyanBrand,
                        trackColor = CardInner
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Spent ₹${String.format(Locale.US, "%,.0f", budgetSpent)}", color = TextMuted, fontSize = 11.sp)
                        Text(if (budgetSpent <= overallBudget) "₹${String.format(Locale.US, "%,.0f", overallBudget - budgetSpent)} left" else "₹${String.format(Locale.US, "%,.0f", budgetSpent - overallBudget)} over budget", color = if (budgetSpent <= overallBudget) EmeraldIncome else CoralExpense, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 2. Quick Action Buttons (+ Add Expense / + Add Income)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Add Expense Button
                Button(
                    onClick = onAddExpense,
                    colors = ButtonDefaults.buttonColors(containerColor = CoralExpense),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Expense", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                // Add Income Button
                Button(
                    onClick = onAddIncome,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldIncome),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Income", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 3. Time Filter Pills (This Week | This Month | Last Month)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Overall", "This Week", "This Month", "Last Month").forEach { filter ->
                    val isSelected = periodFilter == filter
                    Surface(
                        color = if (isSelected) VioletTab else CardInner,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (isSelected) VioletTab else CardBorder),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onPeriodFilterChange(filter) }
                    ) {
                        Text(
                            filter,
                            color = if (isSelected) Color.White else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // 4. Income vs Expenses Grouped Bar Chart
        item {
            IncomeVsExpensesChartCard(
                logs = cashActive,
                totalIncome = totalIncome,
                totalExpense = totalExpense
            )
        }

        // 5. Expense Breakdown Donut Chart — compact original layout, accurate cash expense totals.
        item {
            ExpenseBreakdownDonutCard(
                categoryBreakdown = categoryBreakdown,
                periodLabel = MoneyCategoryInsights.periodLabel(selectedMonth, periodFilter, today),
                periodFilter = periodFilter,
                showTrackingModes = sharedKeys.isNotEmpty(),
                ownExpenses = ownExpenses,
                onModeChange = { ownExpenses = it },
                onSelectCategory = onSelectCategory
            )
        }

        if (sharedBalances.isNotEmpty()) item {
            Surface(color = CardBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().clickable { showSharedBalances = true }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.People, null, tint = GoldAccent)
                    Column(Modifier.weight(1f)) {
                        Text("Pending returns", color = TextWhite, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("${sharedBalances.count { it.pending > 0 }} outstanding · All time", color = TextMuted, fontSize = 11.sp)
                    }
                    Text(moneyDisplay(sharedBalances.sumOf { it.pending } / 100.0), color = GoldAccent, fontWeight = FontWeight.Bold)
                    Icon(Icons.Default.ChevronRight, "Open shared categories", tint = TextMuted)
                }
            }
        }
        // 6. Recent Transactions List
        item {
            RecentTransactionsSection(
                transactions = recentTransactions,
                onSelect = onSelectTransaction,
                onSeeAll = onSeeAllTransactions
            )
        }
        item {
            TextButton(onClick = onOpenPeople, modifier = Modifier.fillMaxWidth()) {
                Text("People & settlements", color = CyanBrand, fontSize = 12.sp)
            }
        }
    }
    if (showSharedBalances) AlertDialog(onDismissRequest = { showSharedBalances = false }, title = { Text("Shared categories") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                sharedBalances.forEach { balance ->
                    Row(Modifier.fillMaxWidth().clickable { showSharedBalances = false; onOpenSharedCategory(balance.name) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(balance.name, fontWeight = FontWeight.SemiBold)
                            Text(when { balance.pending > 0 -> "Pending return"; balance.excess > 0 -> "Excess received"; else -> "Fully settled" }, fontSize = 11.sp)
                        }
                        Text(moneyDisplay(kotlin.math.abs(balance.net) / 100.0))
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { showSharedBalances = false }) { Text("Close") } })
}

// ==========================================
// TOTAL BALANCE CARD COMPONENT
// ==========================================
@Composable
private fun TotalBalanceCard(
    balance: Double,
    income: Double,
    expense: Double,
    savings: Double
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = CardBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Box(Modifier.fillMaxWidth()) {
            // Subtle background sparkline
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .align(Alignment.BottomCenter)
            ) {
                val path = Path().apply {
                    moveTo(0f, size.height * 0.7f)
                    cubicTo(
                        size.width * 0.25f, size.height * 0.9f,
                        size.width * 0.5f, size.height * 0.3f,
                        size.width * 0.75f, size.height * 0.5f
                    )
                    cubicTo(
                        size.width * 0.85f, size.height * 0.6f,
                        size.width * 0.95f, size.height * 0.2f,
                        size.width, size.height * 0.35f
                    )
                }
                drawPath(
                    path = path,
                    color = EmeraldIncome.copy(alpha = 0.25f),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Balance amount & Badge
                Column {
                    Text("Recorded Net Balance", color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "₹ ${String.format(Locale.US, "%,.0f", balance)}",
                            color = TextWhite,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (balance >= 0) "Net inflow" else "Net outflow",
                            color = if (balance >= 0) EmeraldIncome else CoralExpense,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .background(
                                    (if (balance >= 0) EmeraldIncome else CoralExpense).copy(alpha = 0.14f),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // 3 Stats: Income | Expenses | Savings
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BalanceMetricItem(
                        label = "Cash in",
                        amount = "₹ ${String.format(Locale.US, "%,.0f", income)}",
                        color = EmeraldIncome,
                        icon = Icons.Default.ArrowDownward
                    )
                    BalanceMetricItem(
                        label = "Cash out",
                        amount = "₹ ${String.format(Locale.US, "%,.0f", expense)}",
                        color = CoralExpense,
                        icon = Icons.Default.ArrowUpward
                    )
                    BalanceMetricItem(
                        label = "Net balance",
                        amount = "₹ ${String.format(Locale.US, "%,.0f", savings)}",
                        color = CyanBrand,
                        icon = Icons.Default.AccountBalanceWallet
                    )
                }
            }
        }
    }
}

@Composable
private fun BalanceMetricItem(
    label: String,
    amount: String,
    color: Color,
    icon: ImageVector
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(icon, null, tint = color, modifier = Modifier.size(12.dp))
            Text(label, color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Text(amount, color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

// ==========================================
// INCOME VS EXPENSES GROUPED BAR CHART
// ==========================================
@Composable
private fun IncomeVsExpensesChartCard(
    logs: List<LogEntry>,
    totalIncome: Double,
    totalExpense: Double
) {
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
            // Header
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Cash In vs Cash Out", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)

                // Legend
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(EmeraldIncome, CircleShape))
                        Text("Cash in", color = TextMuted, fontSize = 10.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(CoralExpense, CircleShape))
                        Text("Cash out", color = TextMuted, fontSize = 10.sp)
                    }
                }
            }

            // Custom Canvas Grouped Bar Chart
            val hasRealData = remember(logs) { logs.any { it.category == "Expense" || it.category == "Income" } }
            val (incomeHeights, expenseHeights) = remember(logs, hasRealData) {
                if (hasRealData) {
                    val incBins = DoubleArray(7)
                    val expBins = DoubleArray(7)
                    logs.forEach { entry ->
                        val day = entry.date.substringAfterLast("-", "1").toIntOrNull() ?: 1
                        val bin = ((day - 1) * 7 / 31).coerceIn(0, 6)
                        val v = MoneyAmounts.value(entry.amount)
                        if (entry.category == "Income") incBins[bin] += v
                        else if (entry.category == "Expense") expBins[bin] += v
                    }
                    val maxVal = maxOf(incBins.maxOrNull() ?: 0.0, expBins.maxOrNull() ?: 0.0).coerceAtLeast(10.0)
                    val incH = incBins.map { (it / maxVal).toFloat().coerceIn(0.02f, 1f) }
                    val expH = expBins.map { (it / maxVal).toFloat().coerceIn(0.02f, 1f) }
                    incH to expH
                } else {
                    List(7) { 0f } to List(7) { 0f }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height - 24.dp.toPx()
                    val bottomY = h

                    // Draw 3 subtle horizontal gridlines
                    for (i in 0..3) {
                        val y = bottomY * (i / 3f)
                        drawLine(
                            color = Color.White.copy(alpha = 0.05f),
                            start = Offset(24.dp.toPx(), y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // 7 intervals: days 1, 5, 10, 15, 20, 25, 30
                    val days = listOf("1", "5", "10", "15", "20", "25", "30")

                    val startX = 30.dp.toPx()
                    val usableW = w - startX - 10.dp.toPx()
                    val groupSpacing = usableW / days.size
                    val barW = 7.dp.toPx()

                    days.forEachIndexed { i, _ ->
                        val groupCenterX = startX + (i * groupSpacing) + (groupSpacing / 2f)

                        // Income Bar (Green)
                        val incH = bottomY * incomeHeights[i]
                        drawRoundRect(
                            color = EmeraldIncome,
                            topLeft = Offset(groupCenterX - barW - 1.5.dp.toPx(), bottomY - incH),
                            size = Size(barW, incH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                        )

                        // Expense Bar (Coral)
                        val expH = bottomY * expenseHeights[i]
                        drawRoundRect(
                            color = CoralExpense,
                            topLeft = Offset(groupCenterX + 1.5.dp.toPx(), bottomY - expH),
                            size = Size(barW, expH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                        )
                    }
                }

                // X-axis day labels below chart
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(start = 28.dp),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    listOf("1", "5", "10", "15", "20", "25", "30").forEach { d ->
                        Text(d, color = TextMuted, fontSize = 9.sp)
                    }
                }
            }
        }
    }
}

// ==========================================
// EXPENSE BREAKDOWN DONUT CHART CARD
// ==========================================
@Composable
private fun ExpenseBreakdownDonutCard(
    categoryBreakdown: Map<String, Double>,
    periodLabel: String,
    periodFilter: String,
    showTrackingModes: Boolean,
    ownExpenses: Boolean,
    onModeChange: (Boolean) -> Unit,
    onSelectCategory: (String) -> Unit
) {
    var showAllCategories by remember(periodLabel) { mutableStateOf(false) }
    val categories = remember(categoryBreakdown) { categoryBreakdown.toList().sortedByDescending { it.second } }
    val total = categories.sumOf { it.second }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = CardBg,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Expense Breakdown", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                if (categories.size > 6) Text(if (showAllCategories) "Show less" else "See all >",
                    color = CyanBrand, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { showAllCategories = !showAllCategories })
            }
            if (showTrackingModes) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !ownExpenses, onClick = { onModeChange(false) }, label = { Text("Net outflow", fontSize = 11.sp) })
                    FilterChip(selected = ownExpenses, onClick = { onModeChange(true) }, label = { Text("Own expenses", fontSize = 11.sp) })
                }
                Text(if (ownExpenses) "Personal spending only" else "Returns offset the same shared category; positive net spending only", color = TextMuted, fontSize = 10.sp)
            }
            if (categories.isEmpty() || total <= 0.0) {
                Text("No expenses in this period.", color = TextMuted, fontSize = 11.sp)
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(115.dp), contentAlignment = Alignment.Center) {
                        val currentSelect by rememberUpdatedState(onSelectCategory)
                        Canvas(Modifier.fillMaxSize().pointerInput(categories) {
                            detectTapGestures { tap ->
                                val radius = minOf(size.width, size.height) / 2f
                                val dx = tap.x - size.width / 2f
                                val dy = tap.y - size.height / 2f
                                val distance = kotlin.math.sqrt(dx * dx + dy * dy)
                                if (distance >= radius - 19.dp.toPx() && distance <= radius) {
                                    val angle = (Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())) + 450.0) % 360.0
                                    MoneyCategoryInsights.categoryAtAngle(categories, angle)?.let { currentSelect(it) }
                                }
                            }
                        }) {
                            val stroke = 14.dp.toPx()
                            val diameter = size.minDimension - stroke
                            val offset = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                            var angle = -90f
                            categories.forEach { (cat, amount) ->
                                val sweep = (amount / total * 360.0).toFloat()
                                drawArc(color = MoneyCategory.colorFor(cat), startAngle = angle, sweepAngle = sweep,
                                    useCenter = false, topLeft = offset, size = Size(diameter, diameter), style = Stroke(stroke))
                                angle += sweep
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(82.dp)) {
                            Text("₹ " + String.format(Locale.US, "%,.0f", total), color = TextWhite,
                                fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                            Text(if (periodFilter == "Overall") "All time" else periodFilter,
                                color = TextMuted, fontSize = 8.sp)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        (if (showAllCategories) categories else categories.take(6)).forEach { (cat, amount) ->
                            Row(Modifier.fillMaxWidth().clickable { onSelectCategory(cat) },
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(8.dp).background(MoneyCategory.colorFor(cat), CircleShape))
                                    Text(cat, color = TextWhite, fontSize = 11.sp, fontWeight = FontWeight.Medium,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    if (showTrackingModes) Text(moneyDisplay(amount), color = TextWhite, fontSize = 10.sp)
                                    Text(String.format(Locale.US, "%.1f%%", amount / total * 100.0), color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun moneyDisplay(amount: Double): String = "₹" + String.format(Locale.US, "%,.2f", amount)

// ==========================================
// RECENT TRANSACTIONS COMPONENT
// ==========================================
@Composable
private fun RecentTransactionsSection(
    transactions: List<LogEntry>,
    onSelect: (LogEntry) -> Unit,
    onSeeAll: () -> Unit
) {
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
                Text("Recent Transactions", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    "See all >",
                    color = CyanBrand,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onSeeAll)
                )
            }

            transactions.forEach { entry ->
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
                        .clickable { onSelect(entry) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Category icon tile
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .background(color.copy(alpha = 0.18f), RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
                    }

                    // Title & Note/Payment
                    Column(Modifier.weight(1f)) {
                        Text(entry.title.ifBlank { catName }, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        val subtitle = SmartCategoryEngine.label(entry, MoneyCategory.sharedKeys()) + " · " + if (entry.note.isNotBlank()) "${entry.date} · ${entry.note}" else entry.date
                        Text(subtitle, color = TextMuted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    // Amount with +/-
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

// ==========================================
// 2. ANALYTICS TAB (TRENDS & COMPARISONS)
// ==========================================
// ==========================================
// 3. BUDGETS TAB (OVERALL & CATEGORY)
// ==========================================
@Composable
private fun MoneyBudgetsTab(
    logs: List<LogEntry>,
    selectedMonth: String,
    refreshKey: Int,
    budgetsSubTab: String,
    onBudgetsSubTabChange: (String) -> Unit,
    overallBudget: Double,
    onEditOverallBudget: () -> Unit,
    onAddCategoryBudget: () -> Unit,
    onEditCategoryBudget: (String) -> Unit
) {
    val currentMonthExpenses = remember(logs, selectedMonth, refreshKey) {
        logs.filter { it.category == "Expense" && it.date.startsWith(selectedMonth) }
            .sumOf { MoneyAmounts.value(it.amount) }
    }
    val remainingBudget = if (overallBudget > 0.0) (overallBudget - currentMonthExpenses).coerceAtLeast(0.0) else 0.0
    val budgetProgress = if (overallBudget > 0.0) (currentMonthExpenses / overallBudget).toFloat().coerceIn(0f, 1f) else 0f

    val daysLeftInMonth = remember(selectedMonth, refreshKey) {
        val monthDate = runCatching { SimpleDateFormat("yyyy-MM", Locale.US).parse(selectedMonth) }.getOrNull() ?: Date()
        val cal = Calendar.getInstance().apply { time = monthDate }
        val totalDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val selectedCal = Calendar.getInstance()
        val sameMonth = selectedCal.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
            selectedCal.get(Calendar.MONTH) == cal.get(Calendar.MONTH)
        if (sameMonth) (totalDays - selectedCal.get(Calendar.DAY_OF_MONTH)).coerceAtLeast(0) else 0
    }

    val categoryBudgetsList = remember(logs, selectedMonth, MoneyCategory.categoryBudgets, MoneyCategory.monthlyCategoryBudgets, refreshKey) {
        MoneyCategory.categoryBudgetsForMonth(selectedMonth).mapNotNull { (cat, budget) ->
            if (budget <= 0.0) null
            else {
                val spent = logs.filter {
                    it.category == "Expense" &&
                    it.moneyCategory.equals(cat, ignoreCase = true) &&
                    it.date.startsWith(selectedMonth)
                }.sumOf { MoneyAmounts.value(it.amount) }
                val progress = if (budget > 0.0) (spent / budget).toFloat() else 0f
                CategoryBudgetItem(cat, spent, budget, progress)
            }
        }.sortedByDescending { it.budget }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 90.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Sub-tabs: Category Budgets | Overall Budget
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardInner, RoundedCornerShape(14.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("Category Budgets", "Overall Budget").forEach { tab ->
                    val isSelected = budgetsSubTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) VioletTab else Color.Transparent)
                            .clickable { onBudgetsSubTabChange(tab) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            tab,
                            color = if (isSelected) Color.White else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Overall Budget Card
        item {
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
                        Text("Overall Budget", color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "Edit Limit",
                            color = CyanBrand,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable(onClick = onEditOverallBudget)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "₹ ${String.format(Locale.US, "%,.0f", currentMonthExpenses)}",
                                color = TextWhite,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                " / ₹ ${String.format(Locale.US, "%,.0f", overallBudget)}",
                                color = TextMuted,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text("${(budgetProgress * 100).toInt()}%", color = CyanBrand, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }

                    // Progress Bar
                    LinearProgressIndicator(
                        progress = { budgetProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (budgetProgress > 0.9f) CoralExpense else CyanBrand,
                        trackColor = Color(0xFF1E293B)
                    )

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "₹ ${String.format(Locale.US, "%,.0f", remainingBudget)} remaining",
                            color = EmeraldIncome,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text("$daysLeftInMonth days left", color = TextMuted, fontSize = 11.sp)
                    }
                }
            }
        }

        // Category Budgets Header
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Category Budgets", color = TextWhite, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(onClick = onAddCategoryBudget)
                ) {
                    Icon(Icons.Default.Add, null, tint = CyanBrand, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("Add Budget", color = CyanBrand, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (categoryBudgetsList.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = CardBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(CyanBrand.copy(alpha = 0.15f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AccountBalanceWallet, null, tint = CyanBrand, modifier = Modifier.size(22.dp))
                        }
                        Text("No Category Budgets Set", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Set monthly limits for specific spending categories like Food, Travel, or Shopping.",
                            color = TextMuted,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = onAddCategoryBudget,
                            colors = ButtonDefaults.buttonColors(containerColor = CyanBrand),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Add, null, tint = Color(0xFF0F172A), modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Set Category Budget", color = Color(0xFF0F172A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Category Budgets Items
        items(categoryBudgetsList) { item ->
            val icon = MoneyCategory.iconFor(item.category)
            val color = MoneyCategory.colorFor(item.category)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEditCategoryBudget(item.category) },
                color = CardBg,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(color.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
                    }

                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(item.category, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("${(item.progress * 100).toInt()}%", color = if (item.progress > 0.9f) CoralExpense else TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("₹ ${String.format(Locale.US, "%,.0f", item.spent)} / ₹ ${String.format(Locale.US, "%,.0f", item.budget)}", color = TextMuted, fontSize = 10.sp)
                        }

                        LinearProgressIndicator(
                            progress = { item.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = if (item.progress > 0.9f) CoralExpense else color,
                            trackColor = Color(0xFF1E293B)
                        )
                    }
                }
            }
        }
    }
}

private data class CategoryBudgetItem(
    val category: String,
    val spent: Double,
    val budget: Double,
    val progress: Float
)

// ==========================================
// 4. QUICK ADD / EDIT TRANSACTION OVERLAY (SCREENS 5 & 6)
// ==========================================
@Composable
private fun QuickAddTransactionOverlay(
    initialType: String,
    existingEntry: LogEntry?,
    onSave: (LogEntry) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onOpenCategoryManagement: () -> Unit,
    onOpenHistory: () -> Unit
) {
    var type by remember { mutableStateOf(initialType) } // "Expense", "Income", "Transfer"
    var amountString by remember { mutableStateOf(existingEntry?.amount ?: "0") }
    var selectedCategory by remember { mutableStateOf(existingEntry?.moneyCategory ?: if (type == "Income") "Salary" else "Food") }
    var selectedDate by remember { mutableStateOf(existingEntry?.date ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
    var selectedTime by remember {
        mutableStateOf(
            existingEntry?.note?.split(" · ")?.firstOrNull { it.contains("AM", ignoreCase = true) || it.contains("PM", ignoreCase = true) }
                ?: SimpleDateFormat("h:mm a", Locale.US).format(Date())
        )
    }
    var selectedPaymentMethod by remember {
        mutableStateOf(
            if (existingEntry != null && existingEntry.note.contains("UPI")) "UPI"
            else if (existingEntry != null && existingEntry.note.contains("Card")) "Card"
            else if (existingEntry != null && existingEntry.note.contains("Bank")) "Bank"
            else if (existingEntry != null && existingEntry.note.contains("Cash")) "Cash"
            else "UPI"
        )
    }
    var noteInput by remember {
        mutableStateOf(
            existingEntry?.note?.let { n ->
                val parts = n.split(" · ")
                val remaining = parts.filterNot { part ->
                    part.contains("AM", ignoreCase = true) || part.contains("PM", ignoreCase = true) ||
                    listOf("UPI", "Cash", "Card", "Bank", "Other").contains(part)
                }
                remaining.joinToString(" · ")
            } ?: ""
        )
    }
    var titleInput by remember { mutableStateOf(existingEntry?.title ?: "") }
    var categoriesExpanded by remember { mutableStateOf(true) }
    var keypadVisible by remember { mutableStateOf(false) }
    val context = LocalContext.current

    fun openDatePicker() {
        val initial = Calendar.getInstance()
        runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(selectedDate) }
            .getOrNull()?.let { initial.time = it }
        android.app.DatePickerDialog(
            context,
            { _, year, month, day ->
                selectedDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
            },
            initial.get(Calendar.YEAR),
            initial.get(Calendar.MONTH),
            initial.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun openTimePicker() {
        val initial = Calendar.getInstance()
        runCatching { SimpleDateFormat("h:mm a", Locale.US).parse(selectedTime) }
            .getOrNull()?.let { initial.time = it }
        android.app.TimePickerDialog(
            context,
            { _, hour, minute ->
                val picked = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                selectedTime = SimpleDateFormat("h:mm a", Locale.US).format(picked.time)
            },
            initial.get(Calendar.HOUR_OF_DAY),
            initial.get(Calendar.MINUTE),
            false
        ).show()
    }

    fun formatDisplayDate(dateStr: String): String {
        return try {
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -1)
            val yestStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)

            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateStr)
            val pretty = if (parsed != null) SimpleDateFormat("d MMM yyyy", Locale.US).format(parsed) else dateStr
            when (dateStr) {
                todayStr -> "Today, $pretty"
                yestStr -> "Yesterday, $pretty"
                else -> pretty
            }
        } catch (_: Exception) {
            dateStr
        }
    }

    // Keypad button click
    fun handleKeypad(key: String) {
        when (key) {
            "⌫" -> {
                if (amountString.length > 1) amountString = amountString.dropLast(1)
                else amountString = "0"
            }
            "." -> {
                if (!amountString.contains(".")) amountString += "."
            }
            else -> {
                if (amountString == "0") amountString = key
                else if (amountString.length < 9) amountString += key
            }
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
          Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
          ) {
            // Header: Back Arrow | Title | Delete/History icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.ArrowBack, "Back", tint = Color.White)
                }
                Text(
                    if (existingEntry != null) "Edit Transaction" else if (type == "Income") "Add Income" else "Add Expense",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                if (existingEntry != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, "Delete", tint = CoralExpense)
                    }
                } else {
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.Default.History, "All Transactions", tint = TextMuted)
                    }
                }
            }

            // Type Switcher: Expense | Income | Transfer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardInner, RoundedCornerShape(14.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("Expense", "Income", "Transfer").forEach { t ->
                    val isSelected = type == t
                    val activeBg = if (t == "Expense") CoralExpense else if (t == "Income") EmeraldIncome else VioletTab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) activeBg else Color.Transparent)
                            .clickable {
                                keypadVisible = false
                                type = t
                                if (t == "Income" && selectedCategory == "Food") selectedCategory = "Salary"
                                else if (t == "Expense" && selectedCategory == "Salary") selectedCategory = "Food"
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            t,
                            color = if (isSelected) Color.White else TextMuted,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Prominent Amount Display: ₹ 180 (x)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { keypadVisible = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    "₹ $amountString",
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(Color.White.copy(alpha = 0.15f), CircleShape)
                        .clickable { amountString = "0" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, "Clear", tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }

            Spacer(Modifier.height(8.dp))

            // Quick Amount Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(50, 100, 250, 500, 1000, 2000).forEach { preset ->
                    val isChosen = amountString == preset.toString()
                    Surface(
                        color = if (isChosen) VioletTab else CardInner,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isChosen) VioletTab else CardBorder),
                        modifier = Modifier.weight(1f).clickable { amountString = preset.toString(); keypadVisible = false }
                    ) {
                        Text(
                            "₹$preset",
                            color = if (isChosen) Color.White else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Category Selector Grid
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Select Category", color = TextWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = CyanBrand.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.clickable {
                            keypadVisible = false
                            onOpenCategoryManagement()
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Add category", tint = CyanBrand, modifier = Modifier.size(14.dp))
                            Text("Add", color = CyanBrand, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        if (categoriesExpanded) "Collapse ↑" else "See all >",
                        color = CyanBrand,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable {
                            keypadVisible = false
                            categoriesExpanded = !categoriesExpanded
                        }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            val allCategories = remember(type, MoneyCategory.customExpenses.size, MoneyCategory.customIncomes.size, MoneyCategory.sharedKeys()) {
                MoneyCategory.optionsFor(type).distinct()
            }
            val currentCategories = if (categoriesExpanded) allCategories else allCategories.take(8)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                currentCategories.chunked(4).forEach { categoryRow ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categoryRow.forEach { cat ->
                            val isSelected = selectedCategory == cat
                            val icon = MoneyCategory.iconFor(cat)
                            val color = MoneyCategory.colorFor(cat)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) color.copy(alpha = 0.25f) else CardInner)
                                    .border(
                                        1.5.dp,
                                        if (isSelected) color else Color.Transparent,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { selectedCategory = cat; keypadVisible = false }
                                    .padding(horizontal = 3.dp, vertical = 7.dp)
                            ) {
                                Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    cat,
                                    color = TextWhite,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        repeat((4 - categoryRow.size).coerceAtLeast(0)) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Quick Date Presets: Today | Yesterday | Custom
            val todayDateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val yestCalObj = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
            val yestDateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(yestCalObj.time)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Today" to todayDateStr, "Yesterday" to yestDateStr, "Custom" to null).forEach { (lbl, dateVal) ->
                    val isChosen = if (dateVal != null) selectedDate == dateVal else (selectedDate != todayDateStr && selectedDate != yestDateStr)
                    Surface(
                        color = if (isChosen) VioletTab else CardInner,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (isChosen) VioletTab else CardBorder),
                        modifier = Modifier.weight(1f).clickable {
                            keypadVisible = false
                            if (dateVal != null) selectedDate = dateVal
                            else openDatePicker()
                        }
                    ) {
                        Text(
                            lbl,
                            color = if (isChosen) Color.White else TextMuted,
                            fontSize = 10.sp,
                            fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Date & Time Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = CardInner,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .clickable { keypadVisible = false; openDatePicker() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.CalendarToday, null, tint = CyanBrand, modifier = Modifier.size(15.dp))
                        Text(
                            formatDisplayDate(selectedDate),
                            color = TextWhite,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Surface(
                    color = CardInner,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .clickable { keypadVisible = false; openTimePicker() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.AccessTime, null, tint = CyanBrand, modifier = Modifier.size(15.dp))
                        Text(
                            selectedTime,
                            color = TextWhite,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Default.ChevronRight, null, tint = TextMuted, modifier = Modifier.size(14.dp))
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Payment Method Section
            Text("Payment Method", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("UPI", "Cash", "Card", "Bank", "Other").forEach { pm ->
                    val isSelected = selectedPaymentMethod == pm
                    Surface(
                        color = if (isSelected) VioletTab else CardInner,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedPaymentMethod = pm; keypadVisible = false }
                    ) {
                        Text(
                            pm,
                            color = if (isSelected) Color.White else TextMuted,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Note (Optional)
            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it },
                placeholder = {
                    Text(
                        if (type == "Income") "Note: e.g. Monthly salary" else "Note: e.g. Lunch with friends",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.Notes, null, tint = TextMuted, modifier = Modifier.size(16.dp))
                },
                trailingIcon = {
                    Icon(Icons.Default.Mic, null, tint = TextMuted, modifier = Modifier.size(16.dp))
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CardInner,
                    unfocusedContainerColor = CardInner,
                    focusedBorderColor = CyanBrand.copy(alpha = 0.5f),
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = TextWhite,
                    unfocusedTextColor = TextWhite
                ),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .onFocusChanged { focusState -> if (focusState.isFocused) keypadVisible = false }
            )

            Spacer(Modifier.height(8.dp))

            // Save Button
            val activeColor = if (type == "Income") EmeraldIncome else CoralExpense
            Button(
                onClick = {
                    val amountVal = amountString.toDoubleOrNull() ?: 0.0
                    if (MoneyLedger.cents(amountString)?.let { it > 0L } != true) {
                        Toast.makeText(context, "Please enter an amount greater than 0", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (amountVal > 0.0) {
                        val fullNote = "$selectedTime · $selectedPaymentMethod" + if (noteInput.isNotBlank()) " · $noteInput" else ""
                        val finalTitle = titleInput.ifBlank { selectedCategory }
                        val entry = LogEntry(
                            id = existingEntry?.id ?: UUID.randomUUID().toString(),
                            category = if (type == "Transfer") "Expense" else type,
                            title = finalTitle,
                            amount = String.format(Locale.US, "%.2f", amountVal).trimEnd('0').trimEnd('.'),
                            date = selectedDate,
                            note = fullNote,
                            moneyCategory = selectedCategory,
                            moneyKind = if (type == "Transfer") MoneyLedger.TRANSFER else ""
                        )
                        onSave(entry)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = activeColor),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    if (existingEntry != null) "Update Transaction" else if (type == "Transfer") "Save Transfer" else if (type == "Income") "Save Income" else "Save Expense",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
          } // Scrollable transaction details

            if (keypadVisible) {
                Spacer(Modifier.height(8.dp))

                // Numeric keypad is shown only while the amount is active.
                Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val keys = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf(".", "0", "⌫")
                )
                keys.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        row.forEach { key ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clickable { handleKeypad(key) },
                                color = CardInner,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(key, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                }
            }
        }

    }
}

// ==========================================
// 5. CATEGORY MANAGEMENT OVERLAY (SCREEN 7)
// ==========================================
@Composable
private fun CategoryManagementOverlay(
    logs: List<LogEntry>,
    onDismiss: () -> Unit,
    onAddCategory: () -> Unit,
    onEditCategory: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf("Expense") } // "Expense", "Income", "Both"
    var searchQuery by remember { mutableStateOf("") }

    val builtInCategories = if (selectedFilter == "Income") MoneyCategory.incomes
    else if (selectedFilter == "Expense") MoneyCategory.expenses
    else (MoneyCategory.expenses + MoneyCategory.incomes).distinct()

    val filteredCategories = remember(builtInCategories, searchQuery) {
        if (searchQuery.isBlank()) builtInCategories
        else builtInCategories.filter { it.contains(searchQuery, ignoreCase = true) }
    }

    val customCategories = ((if (selectedFilter == "Income") MoneyCategory.customIncomes.toList()
    else if (selectedFilter == "Expense") MoneyCategory.customExpenses.toList()
    else MoneyCategory.customExpenses + MoneyCategory.customIncomes) + MoneyCategory.sharedCategoryNames).distinctBy { SmartCategoryEngine.key(it) }
        .filter { it.contains(searchQuery, ignoreCase = true) }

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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.ArrowBack, "Back", tint = Color.White)
                }
                Text("Categories", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onAddCategory) {
                    Icon(Icons.Default.Add, "Add Category", tint = CyanBrand)
                }
            }

            // Filter Tabs: Expense | Income | Both
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardInner, RoundedCornerShape(14.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("Expense", "Income", "Both").forEach { f ->
                    val isSelected = selectedFilter == f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) CoralExpense else Color.Transparent)
                            .clickable { selectedFilter = f }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            f,
                            color = if (isSelected) Color.White else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search categories...", color = TextMuted, fontSize = 12.sp) },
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

            Spacer(Modifier.height(12.dp))

            // Grid of categories
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filteredCategories) { cat ->
                    val icon = MoneyCategory.iconFor(cat)
                    val color = MoneyCategory.colorFor(cat)

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardInner)
                            .padding(vertical = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(color.copy(alpha = 0.2f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
                        }
                        Text(cat, color = TextWhite, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }

                // Custom Categories Header
                item(span = { GridItemSpan(4) }) {
                    if (customCategories.isNotEmpty()) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Custom Categories", color = TextWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("${customCategories.size} created", color = TextMuted, fontSize = 10.sp)
                        }
                    }
                }

                // Custom Categories Items
                items(customCategories.toList()) { cat ->
                    val icon = MoneyCategory.iconFor(cat)
                    val color = MoneyCategory.colorFor(cat)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardInner)
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(color.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon, null, tint = color, modifier = Modifier.size(16.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(cat, color = TextWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            if (MoneyCategory.isShared(cat)) Text("Shared", color = GoldAccent, fontSize = 9.sp)
                        }
                        IconButton(onClick = { onEditCategory(cat) }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Edit, "Edit", tint = TextMuted, modifier = Modifier.size(14.dp))
                        }
                        IconButton(
                            onClick = {
                                if (MoneyCategory.isShared(cat)) Toast.makeText(context, "Disable shared tracking before deleting the category.", Toast.LENGTH_LONG).show()
                                else MoneyCategory.deleteCustom(context, if (selectedFilter == "Both" && cat in MoneyCategory.customIncomes && cat !in MoneyCategory.customExpenses) "Income" else selectedFilter, cat)
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Delete, "Delete", tint = CoralExpense, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Add Custom Category Button
            Button(
                onClick = onAddCategory,
                colors = ButtonDefaults.buttonColors(containerColor = VioletTab),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Default.Add, null, tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text("Add Custom Category", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ==========================================
// 6. ADD / EDIT CATEGORY OVERLAY (SCREEN 8)
// ==========================================
@Composable
private fun AddEditCategoryOverlay(
    editingName: String?,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    var type by remember(editingName) { mutableStateOf(if (editingName != null && editingName in MoneyCategory.customIncomes && editingName !in MoneyCategory.customExpenses) "Income" else "Expense") }
    var nameInput by remember(editingName) { mutableStateOf(editingName ?: "") }
    var shared by remember(editingName) { mutableStateOf(editingName?.let { MoneyCategory.isShared(it) } ?: false) }
    var selectedIconKey by remember(editingName) { mutableStateOf(editingName?.let { MoneyCategory.iconKeyFor(it) } ?: "restaurant") }
    var selectedColor by remember(editingName) { mutableStateOf(editingName?.let { MoneyCategory.colorFor(it) } ?: MoneyCategory.colorPalette[0]) }
    var includeInBudget by remember(editingName) { mutableStateOf(editingName == null || editingName?.let { MoneyCategory.categoryBudgets[it] } != null) }
    var budgetInput by remember(editingName) { mutableStateOf(editingName?.let { MoneyCategory.categoryBudgets[it]?.toString() }.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }
    fun saveCategory() {
        val err = MoneyCategory.saveCategorySettings(context, editingName, type, nameInput, selectedIconKey,
            selectedColor.value.toLong(), if (includeInBudget && !shared) budgetInput.toDoubleOrNull() else null, shared)
        if (err != null) errorText = err else onSaved()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.ArrowBack, "Back", tint = Color.White)
                }
                Text(
                    if (editingName != null) "Edit Category" else "Add / Edit Category",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = {
                        saveCategory()
                    }
                ) {
                    Icon(Icons.Default.Check, "Save", tint = EmeraldIncome)
                }
            }

            Text("Category tracking type", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !shared, onClick = { shared = false }, label = { Text("Normal") })
                FilterChip(selected = shared, onClick = { shared = true; if (editingName == null) selectedIconKey = "person" }, label = { Text("Person / Shared expenses") })
            }
            if (shared) Text("Same category appears in Expense and Income. Existing ordinary entries in this category are included; expenses increase pending returns, income reduces them. Advanced settlement entries stay separate.", color = TextMuted, fontSize = 11.sp)
            else if (editingName?.let { MoneyCategory.isShared(it) } == true) Text("Disabling shared tracking treats past ordinary entries as normal expenses and income again.", color = GoldAccent, fontSize = 11.sp)
            // Type Switcher: Expense | Income
            if (!shared && editingName == null) Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardInner, RoundedCornerShape(14.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("Expense", "Income").forEach { t ->
                    val isSelected = type == t
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) (if (t == "Expense") CoralExpense else EmeraldIncome) else Color.Transparent)
                            .clickable { type = t }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            t,
                            color = if (isSelected) Color.White else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            // Icon Picker Grid
            Text("Select Icon", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(130.dp)
            ) {
                items(MoneyCategory.iconChoices) { key ->
                    val isSelected = selectedIconKey == key
                    val icon = MoneyCategory.iconByKey(key)
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) selectedColor.copy(alpha = 0.25f) else CardInner)
                            .border(1.5.dp, if (isSelected) selectedColor else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { selectedIconKey = key },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, null, tint = if (isSelected) selectedColor else TextMuted, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Category Name Field
            Text("Category Name", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = nameInput,
                readOnly = editingName != null,
                onValueChange = {
                    nameInput = it
                    errorText = null
                },
                placeholder = { Text("e.g. Project Materials", color = TextMuted) },
                singleLine = true,
                isError = errorText != null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanBrand,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (errorText != null) {
                Text(errorText!!, color = CoralExpense, fontSize = 10.sp)
            }

            // Select Color Palette
            Text("Select Color", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MoneyCategory.colorPalette.forEach { c ->
                    val isSelected = selectedColor == c
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(2.dp, if (isSelected) Color.White else Color.Transparent, CircleShape)
                            .clickable { selectedColor = c }
                    )
                }
            }

            // Include in Budget toggle
            if (!shared) Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Include in Budget", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Track monthly spending for this category", color = TextMuted, fontSize = 10.sp)
                }
                Switch(
                    checked = includeInBudget,
                    onCheckedChange = { includeInBudget = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = CyanBrand)
                )
            }

            // Monthly Budget Input
            if (includeInBudget && !shared) {
                OutlinedTextField(
                    value = budgetInput,
                    onValueChange = { budgetInput = it.filter { c -> c.isDigit() } },
                    label = { Text("Monthly Budget (Optional)") },
                    prefix = { Text("₹ ", color = CyanBrand) },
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
            }

            Spacer(Modifier.height(8.dp))

            // Save Category Button
            Button(
                onClick = {
                    saveCategory()
                },
                colors = ButtonDefaults.buttonColors(containerColor = VioletTab),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Save Category", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ==========================================
// 7. CATEGORY DETAIL & SPENDING INSIGHTS
// ==========================================

package dev.martinvergara.capturas.ui.expenses

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.R
import dev.martinvergara.capturas.actions.Expenses
import dev.martinvergara.capturas.analysis.Receipts
import dev.martinvergara.capturas.index.Expense
import dev.martinvergara.capturas.ui.Navigator
import dev.martinvergara.capturas.ui.components.BackBox
import dev.martinvergara.capturas.ui.components.EmptyState
import dev.martinvergara.capturas.ui.components.LineButton
import dev.martinvergara.capturas.ui.components.SolidButton
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** What the receipts add up to, month by month. Each amount can be corrected by hand. */
@Composable
fun ExpensesScreen(navigator: Navigator) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rows by remember { Graph.db.expenses().all() }.collectAsStateWithLifecycle(null)
    var editing by remember { mutableStateOf<Expense?>(null) }
    var message by remember { mutableStateOf<Int?>(null) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            message = runCatching { Expenses.export(context, uri, rows.orEmpty().map { it.expense }) }.fold({ R.string.expenses_exported }, { R.string.expenses_export_failed })
        }
    }
    val zone = ZoneId.systemDefault()
    val months = remember(rows) {
        rows.orEmpty().groupBy { YearMonth.from(Instant.ofEpochMilli(it.expense.at).atZone(zone)) }.toSortedMap(reverseOrder())
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            if (rows?.isEmpty() == true) {
                Box(Modifier.padding(20.dp)) { EmptyState(Icons.Outlined.ReceiptLong, stringResource(R.string.expenses_none), stringResource(R.string.expenses_none_body)) }
            } else {
                LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(20.dp)) {
                    months.entries.forEachIndexed { i, (month, list) ->
                        item(key = month.toString()) { Month(month, list.map { it.expense }, first = i == 0) }
                        items(list, key = { it.expense.screenshotId }) { row ->
                            ExpenseLine(row.expense, row.sourceApp, Modifier.animateItem()) { editing = row.expense }
                        }
                    }
                }
            }
        }
        message?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) }
        BackBox(navigator::back) {
            SolidButton(
                stringResource(R.string.expenses_export), { exporter.launch("shoebox-expenses.csv") },
                Modifier.weight(1f), Icons.Outlined.TableChart, enabled = !rows.isNullOrEmpty(),
            )
        }
    }
    editing?.let { e ->
        ExpenseSheet(e, onOpen = { navigator.openScreenshot(e.screenshotId, "expenses", rows.orEmpty().map { it.expense.screenshotId }) }, onDismiss = { editing = null })
    }
}

@Composable
private fun Month(month: YearMonth, expenses: List<Expense>, first: Boolean) {
    val name = month.format(DateTimeFormatter.ofPattern("LLLL yyyy")).replaceFirstChar { it.uppercase() }
    // One total per currency: adding pesos to dollars would mean nothing
    val totals = expenses.groupBy { it.currency }.map { (currency, list) -> Expenses.format(list.sumOf { it.cents }, currency) }
    Column(Modifier.fillMaxWidth().padding(top = if (first) 0.dp else 32.dp, bottom = 8.dp)) {
        Text(name, style = MaterialTheme.typography.titleMedium)
        totals.forEach { Text(it, style = if (first) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineMedium) }
    }
}

@Composable
private fun ExpenseLine(expense: Expense, app: String?, modifier: Modifier, onClick: () -> Unit) {
    val date = remember(expense.at) { Instant.ofEpochMilli(expense.at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM")) }
    Column(modifier.clickable(onClick = onClick)) {
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    expense.merchant.ifBlank { app ?: stringResource(R.string.unknown_app) },
                    style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(date, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(Expenses.format(expense.cents, expense.currency), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Correct an amount, or say it is not an expense. Saved by hand, so reading again never changes it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseSheet(expense: Expense, onOpen: (() -> Unit)?, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val zone = ZoneId.systemDefault()
    var merchant by remember { mutableStateOf(expense.merchant) }
    var amount by remember { mutableStateOf(if (expense.cents == 0L) "" else BigDecimal.valueOf(expense.cents, 2).toPlainString().removeSuffix(".00")) }
    var currency by remember { mutableStateOf(expense.currency) }
    var at by remember { mutableStateOf(expense.at) }
    var picking by remember { mutableStateOf(false) }
    val cents = Receipts.cents(amount)?.takeIf { it > 0 }
    fun save(e: Expense) = scope.launch {
        Graph.db.expenses().save(e.copy(manual = true))
        onDismiss()
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().imePadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(merchant, { merchant = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.expense_merchant)) }, singleLine = true)
            OutlinedTextField(
                amount, { amount = it.take(16) }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.expense_amount)) },
                supportingText = { if (cents != null) Text(Expenses.format(cents, currency)) },
                isError = cents == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf("$", "USD", "EUR", "GBP") + expense.currency).distinct().forEach { c ->
                    FilterChip(selected = c == currency, onClick = { currency = c }, label = { Text(c) })
                }
            }
            LineButton(
                Instant.ofEpochMilli(at).atZone(zone).format(DateTimeFormatter.ofPattern("d MMM yyyy")),
                { picking = true }, Modifier.fillMaxWidth(), Icons.Outlined.CalendarMonth,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { save(expense.copy(excluded = true)) }) { Text(stringResource(R.string.expense_not)) }
                if (onOpen != null) TextButton(onClick = { onDismiss(); onOpen() }) { Text(stringResource(R.string.expense_open)) }
            }
            SolidButton(
                stringResource(R.string.save),
                { save(expense.copy(merchant = merchant.trim(), cents = cents ?: expense.cents, currency = currency, at = at, excluded = false)) },
                Modifier.fillMaxWidth(), enabled = cents != null,
            )
        }
    }
    if (picking) {
        val state = rememberDatePickerState(Instant.ofEpochMilli(at).atZone(zone).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    picking = false
                    // The picker works in UTC days
                    state.selectedDateMillis?.let { at = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli() }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state) }
    }
}

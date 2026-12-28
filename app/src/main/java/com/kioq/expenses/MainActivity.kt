package com.kioq.expenses

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.withTransaction
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = ExpensesDatabase.get(this)
        val dao = db.dao()
        kotlinx.coroutines.MainScope().launch { seedCategories(dao) }
        setContent { KioqExpensesApp(dao) }
    }
}

private val ink = Color(0xFF172B4D)
private val teal = Color(0xFF087E78)
private val pale = Color(0xFFF4F7FA)
private fun money(v: Long) = "%,d دج".format(Locale.US, v)
private fun dateText(ms: Long) = SimpleDateFormat("yyyy/MM/dd", Locale("ar", "DZ")).format(Date(ms))
private fun timeText(ms: Long) = SimpleDateFormat("HH:mm", Locale("ar", "DZ")).format(Date(ms))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KioqExpensesApp(dao: ExpenseDao) {
    val transactions by dao.allTransactions().collectAsState(initial = emptyList())
    val categories by dao.allCategories().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(0) }
    var editItem by remember { mutableStateOf<MoneyTransaction?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var showCategories by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var filterCategory by remember { mutableStateOf("الكل") }

    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = lightColorScheme(primary = teal, secondary = ink, background = pale)) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Column { Text("KIOQ.EXPENSES", fontWeight = FontWeight.Bold); Text("إدارة مالية المحل", fontSize = 12.sp) } },
                        actions = { IconButton(onClick = { showCategories = true }) { Icon(Icons.Default.Category, "أنواع المصاريف") } }
                    )
                },
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(selected = page == 0, onClick = { page = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("الرئيسية") })
                        NavigationBarItem(selected = page == 1, onClick = { page = 1 }, icon = { Icon(Icons.Default.History, null) }, label = { Text("السجل") })
                        NavigationBarItem(selected = page == 2, onClick = { page = 2 }, icon = { Icon(Icons.Default.BarChart, null) }, label = { Text("التقارير") })
                    }
                },
                floatingActionButton = {
                    if (page != 2) FloatingActionButton(onClick = { editItem = null; showAdd = true }) { Icon(Icons.Default.Add, "إضافة") }
                },
                containerColor = pale
            ) { padding ->
                when (page) {
                    0 -> HomePage(transactions, categories, Modifier.padding(padding),
                        onAdd = { editItem = null; showAdd = true },
                        onEdit = { editItem = it; showAdd = true },
                        onDelete = { item -> scope.launch { dao.deleteTransaction(item.id) } })
                    1 -> HistoryPage(transactions, categories, search, { search = it }, filterCategory, { filterCategory = it },
                        Modifier.padding(padding), { editItem = it; showAdd = true },
                        { item -> scope.launch { dao.deleteTransaction(item.id) } })
                    else -> ReportsPage(transactions, Modifier.padding(padding))
                }
            }
            if (showAdd) TransactionDialog(editItem, categories, onDismiss = { showAdd = false }) { item ->
                scope.launch { if (item.id == 0L) dao.insertTransaction(item) else dao.updateTransaction(item) }
                showAdd = false
            }
            if (showCategories) CategoryDialog(categories, dao, { showCategories = false })
        }
    }
}

@Composable
fun HomePage(items: List<MoneyTransaction>, categories: List<ExpenseCategory>, modifier: Modifier, onAdd: () -> Unit, onEdit: (MoneyTransaction) -> Unit, onDelete: (MoneyTransaction) -> Unit) {
    val cal = Calendar.getInstance()
    val start = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY,0); set(Calendar.MINUTE,0); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0) }.timeInMillis
    val today = items.filter { it.occurredAt >= start }
    val expense = today.filter { it.kind == "expense" }.sumOf { it.amount }
    val income = today.filter { it.kind == "income" }.sumOf { it.amount }
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 16.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryCard("مصاريف اليوم", money(expense), Color(0xFFFFE9E7), Modifier.weight(1f))
                SummaryCard("مداخيل اليوم", money(income), Color(0xFFE2F5EF), Modifier.weight(1f))
            }
        }
        item { SummaryCard("صافي اليوم", money(income - expense), Color(0xFFE8EDF8), Modifier.fillMaxWidth()) }
        item {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("تسجيل مصروف أو مدخول")
            }
        }
        item { Text("آخر العمليات", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = ink) }
        items(items.take(8), key = { it.id }) { tx -> TransactionRow(tx, onEdit, onDelete) }
        if (items.isEmpty()) item { EmptyState("لا توجد عمليات بعد. ابدأ بإضافة أول مصروف.") }
    }
}

@Composable
fun SummaryCard(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = color), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = ink.copy(alpha = .75f), fontSize = 13.sp)
            Spacer(Modifier.height(7.dp))
            Text(value, color = ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun TransactionRow(tx: MoneyTransaction, onEdit: (MoneyTransaction) -> Unit, onDelete: (MoneyTransaction) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tx.categoryName, fontWeight = FontWeight.SemiBold, color = ink)
                Text("${dateText(tx.occurredAt)}  •  ${timeText(tx.occurredAt)}", fontSize = 12.sp, color = Color.Gray)
                if (tx.note.isNotBlank()) Text(tx.note, fontSize = 12.sp, color = Color.DarkGray)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text((if (tx.kind == "income") "+" else "−") + money(tx.amount), color = if (tx.kind == "income") teal else Color(0xFFB33A3A), fontWeight = FontWeight.Bold)
                Row {
                    IconButton(onClick = { onEdit(tx) }) { Icon(Icons.Default.Edit, "تعديل", tint = ink) }
                    IconButton(onClick = { confirm = true }) { Icon(Icons.Default.DeleteOutline, "حذف", tint = Color(0xFFB33A3A)) }
                }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("حذف العملية؟") }, text = { Text("لا يمكن التراجع عن الحذف.") },
        confirmButton = { TextButton(onClick = { onDelete(tx); confirm = false }) { Text("حذف") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("إلغاء") } })
}

@Composable
fun HistoryPage(items: List<MoneyTransaction>, categories: List<ExpenseCategory>, search: String, onSearch: (String) -> Unit, filter: String, onFilter: (String) -> Unit, modifier: Modifier, onEdit: (MoneyTransaction) -> Unit, onDelete: (MoneyTransaction) -> Unit) {
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(search, onSearch, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("بحث بالتاريخ أو الملاحظة أو النوع") }, leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        var expanded by remember { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { expanded = true }) { Text(filter); Icon(Icons.Default.ArrowDropDown, null) }
            DropdownMenu(expanded, { expanded = false }) {
                (listOf("الكل") + categories.map { it.name }.distinct()).forEach { c ->
                    DropdownMenuItem(text = { Text(c) }, onClick = { onFilter(c); expanded = false })
                }
            }
        }
        val filtered = items.filter {
            (filter == "الكل" || it.categoryName == filter) &&
            (search.isBlank() || dateText(it.occurredAt).contains(search) || it.note.contains(search, true) || it.categoryName.contains(search, true))
        }
        Text("عدد العمليات: ${filtered.size}", modifier = Modifier.padding(vertical = 10.dp), color = ink)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(filtered, key = { it.id }) { TransactionRow(it, onEdit, onDelete) }
        }
    }
}

@Composable
fun ReportsPage(items: List<MoneyTransaction>, modifier: Modifier) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    val now = Calendar.getInstance()
    val dayStart = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY,0); set(Calendar.MINUTE,0); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0) }.timeInMillis
    val weekStart = Calendar.getInstance().apply { set(Calendar.DAY_OF_WEEK, firstDayOfWeek); set(Calendar.HOUR_OF_DAY,0); set(Calendar.MINUTE,0); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0) }.timeInMillis
    val monthStart = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH,1); set(Calendar.HOUR_OF_DAY,0); set(Calendar.MINUTE,0); set(Calendar.SECOND,0); set(Calendar.MILLISECOND,0) }.timeInMillis
    val start = when(tab) { 0 -> dayStart; 1 -> weekStart; else -> monthStart }
    val list = items.filter { it.occurredAt >= start && it.occurredAt <= System.currentTimeMillis() }
    val exp = list.filter { it.kind == "expense" }.sumOf { it.amount }
    val inc = list.filter { it.kind == "income" }.sumOf { it.amount }
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("التقارير والإحصائيات", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = ink)
        TabRow(selectedTabIndex = tab) {
            listOf("يومي", "أسبوعي", "شهري").forEachIndexed { i, label -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) }) }
        }
        Spacer(Modifier.height(14.dp))
        SummaryCard("إجمالي المصاريف", money(exp), Color(0xFFFFE9E7), Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        SummaryCard("إجمالي المداخيل", money(inc), Color(0xFFE2F5EF), Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        SummaryCard("الصافي", money(inc-exp), Color(0xFFE8EDF8), Modifier.fillMaxWidth())
        Spacer(Modifier.height(18.dp))
        Text("المصاريف حسب النوع", fontWeight = FontWeight.Bold, color = ink)
        val byCat = list.filter { it.kind == "expense" }.groupBy { it.categoryName }.mapValues { e -> e.value.sumOf { it.amount } }
        SimpleBarChart(byCat.values.toList(), Modifier.fillMaxWidth().height(150.dp))
        byCat.forEach { (name, value) -> Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(name); Text(money(value), fontWeight = FontWeight.SemiBold) } }
        Spacer(Modifier.height(12.dp))
        Button(onClick = { exportPdf(context, items, tab) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.PictureAsPdf, null); Spacer(Modifier.width(8.dp)); Text("تصدير التقرير PDF ومشاركته") }
        Text("يمكن اختيار البريد الإلكتروني أو WhatsApp من قائمة المشاركة.", fontSize = 12.sp, color = Color.Gray)
    }
}

@Composable
fun SimpleBarChart(values: List<Long>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.isNotEmpty()) {
            val max = (values.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
            val gap = size.width / (values.size * 2f + 1f)
            values.forEachIndexed { i, v ->
                val h = (v / max) * size.height * .9f
                val x = gap * (i * 2 + 1)
                drawLine(teal, Offset(x, size.height), Offset(x, size.height - h), strokeWidth = gap)
            }
        }
    }
}

@Composable
fun EmptyState(message: String) {
    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { Text(message, color = Color.Gray) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDialog(existing: MoneyTransaction?, categories: List<ExpenseCategory>, onDismiss: () -> Unit, onSave: (MoneyTransaction) -> Unit) {
    val context = LocalContext.current
    var kind by remember { mutableStateOf(existing?.kind ?: "expense") }
    val available = categories.filter { it.kind == kind }
    var category by remember { mutableStateOf(existing?.categoryName ?: available.firstOrNull()?.name.orEmpty()) }
    var amount by remember { mutableStateOf(existing?.amount?.toString() ?: "") }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var timestamp by remember { mutableLongStateOf(existing?.occurredAt ?: System.currentTimeMillis()) }
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "إضافة عملية" else "تعديل العملية") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == "expense", onClick = { kind = "expense"; category = categories.firstOrNull { it.kind == "expense" }?.name.orEmpty() }, label = { Text("مصروف") })
                    FilterChip(selected = kind == "income", onClick = { kind = "income"; category = categories.firstOrNull { it.kind == "income" }?.name.orEmpty() }, label = { Text("مدخول") })
                }
                OutlinedTextField(amount, { amount = it.filter(Char::isDigit) }, label = { Text("المبلغ بالدينار") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                var expanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(expanded, { expanded = it }) {
                    OutlinedTextField(category, {}, readOnly = true, modifier = Modifier.menuAnchor().fillMaxWidth(), label = { Text("النوع") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) })
                    ExposedDropdownMenu(expanded, { expanded = false }) {
                        available.forEach { c -> DropdownMenuItem(text = { Text(c.name) }, onClick = { category = c.name; expanded = false }) }
                    }
                }
                OutlinedTextField(note, { note = it }, label = { Text("ملاحظات") }, minLines = 2)
                Text("التاريخ والوقت", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        DatePickerDialog(context, { _, y, m, d ->
                            val updated = Calendar.getInstance().apply { timeInMillis = timestamp; set(y,m,d) }
                            timestamp = updated.timeInMillis
                        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
                    }, modifier = Modifier.weight(1f)) { Text(dateText(timestamp)) }
                    OutlinedButton(onClick = {
                        TimePickerDialog(context, { _, h, m ->
                            val updated = Calendar.getInstance().apply { timeInMillis = timestamp; set(Calendar.HOUR_OF_DAY,h); set(Calendar.MINUTE,m) }
                            timestamp = updated.timeInMillis
                        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
                    }, modifier = Modifier.weight(1f)) { Text(timeText(timestamp)) }
                }
                Text("يُضاف التاريخ والوقت الحاليان تلقائياً، ويمكن تغييرهما يدوياً.", fontSize = 11.sp, color = Color.Gray)
            }
        },
        confirmButton = {
            TextButton(enabled = amount.toLongOrNull() != null && amount.toLong() > 0 && category.isNotBlank(), onClick = {
                onSave(MoneyTransaction(existing?.id ?: 0, amount.toLong(), available.firstOrNull { it.name == category }?.id ?: existing?.categoryId ?: 0, category, kind, note, timestamp))
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun CategoryDialog(categories: List<ExpenseCategory>, dao: ExpenseDao, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("expense") }
    var editing by remember { mutableStateOf<ExpenseCategory?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إدارة أنواع العمليات") },
        text = {
            Column {
                Row { FilterChip(kind=="expense", { kind="expense" }, label={Text("مصاريف")}); Spacer(Modifier.width(6.dp)); FilterChip(kind=="income", { kind="income" }, label={Text("مداخيل")}) }
                OutlinedTextField(name, { name=it }, label={Text("اسم النوع")}, singleLine=true)
                Row {
                    Button(onClick = {
                        if (name.isNotBlank()) scope.launch {
                            val old = editing
                            if (old == null) dao.insertCategory(ExpenseCategory(name=name.trim(),kind=kind))
                            else dao.updateCategory(old.copy(name=name.trim(),kind=kind))
                            name=""; editing=null
                        }
                    }) { Text(if(editing==null) "إضافة" else "تحديث") }
                }
                categories.forEach { c ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                        Text(c.name, Modifier.weight(1f))
                        IconButton(onClick={editing=c; name=c.name; kind=c.kind}) { Icon(Icons.Default.Edit,null) }
                        IconButton(onClick = { scope.launch { dao.deleteCategory(c.id) } }) { Icon(Icons.Default.Delete,null) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick=onDismiss) { Text("إغلاق") } }
    )
}


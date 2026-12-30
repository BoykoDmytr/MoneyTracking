package ua.moneytracking

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DailyBorder = Color(0xFF26363C)
private val DailyInk = Color(0xFF10291F)

/** Daily work deliberately contains no account/category configuration actions. */
@Composable
internal fun OverviewScreen(
    state: FinanceState,
    month: YearMonth,
    preferences: UserPreferences,
    onNewEntry: (String, Long?) -> Unit,
    onHistory: () -> Unit,
    onStart: () -> Unit
) {
    var reportCurrency by rememberSaveable { mutableStateOf(state.currencies().first()) }
    val currency = reportCurrency.takeIf { it in state.currencies() } ?: state.currencies().first()
    val monthEntries = state.entries.filter { it.inMonth(month) }
    val currencyEntries = state.entriesInCurrency(currency)
    val totals = monthlyTotals(currencyEntries, month)
    val spending = totals.expense
    val income = totals.income
    val recent = monthEntries.sortedWith(compareByDescending<Entry> { it.time }.thenByDescending { it.id }).take(3)
    val categoryTotals = state.categories.associate { c ->
        c.id to currencyEntries.filter { it.inMonth(month) && it.kind == "expense" && it.categoryId == c.id }.sumOf { it.amount }
    }
    val quickCategories = state.categories.sortedByDescending { categoryTotals[it.id] ?: 0L }
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(22.dp),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // Entry actions come first, within easy reach even on compact screens.
        if (state.accounts.isEmpty()) {
            item {
                DailySurface {
                    Icon(Icons.Default.WavingHand, null, tint = Accent, modifier = Modifier.size(32.dp))
                    Text("Почнімо з першого рахунку", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text("Додайте картку або готівку та вкажіть залишок. Після цього записуйте витрати за кілька дотиків.", color = Muted, lineHeight = 22.sp)
                    Button(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = DailyInk), shape = RoundedCornerShape(16.dp)) {
                        Text("Почати облік", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(19.dp))
                    }
                }
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onNewEntry("expense", null) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = DailyInk),
                        shape = RoundedCornerShape(19.dp)
                    ) {
                        Icon(Icons.Default.Add, null, Modifier.size(24.dp))
                        Text("Записати витрату", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DailySecondaryAction("Дохід", Icons.Default.SouthWest, Modifier.weight(1f)) { onNewEntry("income", null) }
                        DailySecondaryAction("Переказ", Icons.Default.SwapHoriz, Modifier.weight(1f)) { onNewEntry("transfer", null) }
                    }
                }
            }
        }
        item { DailyBalanceHero(state, preferences, month, spending, income, currency) { reportCurrency = it } }
        if (state.accounts.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DailySectionHeader("Мої гроші")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.accounts, key = { it.id }) { account ->
                            Surface(modifier = Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(180), fadeOutSpec = tween(100)), color = Panel, shape = RoundedCornerShape(19.dp), border = BorderStroke(1.dp, DailyBorder)) {
                                Column(Modifier.widthIn(min = 160.dp, max = 240.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(if (account.cash) Icons.Default.Payments else Icons.Default.CreditCard, null, tint = Color(account.color), modifier = Modifier.size(20.dp))
                                        Text("${account.name} · ${account.currency}", Modifier.padding(start = 8.dp), color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(if (preferences.hideBalance) "•••• ${currencyUnit(account.currency)}" else compactMoney(balance(account, state.entries), account.currency), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                                    if (!account.cash && account.lastFour.isNotBlank()) Text("•••• ${account.lastFour}", color = Muted, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
            if (quickCategories.isNotEmpty()) item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DailySectionHeader("Швидка витрата", subtitle = "Оберіть категорію й введіть суму")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(quickCategories, key = { it.id }) { category ->
                            Surface(onClick = { onNewEntry("expense", category.id) }, modifier = Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(180), fadeOutSpec = tween(100)), color = Panel, shape = RoundedCornerShape(18.dp)) {
                                Column(Modifier.width(108.dp).padding(horizontal = 10.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    CategoryBadge(category, Modifier.size(40.dp))
                                    Text(category.name, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(compactMoney(categoryTotals[category.id] ?: 0L, currency), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Muted, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DailySectionHeader("Останні операції", actionText = "Усі", action = onHistory)
                if (recent.isEmpty()) DailyEmpty("Історія починається тут", "Ваші операції за вибраний місяць з’являться після першого запису.", Icons.AutoMirrored.Filled.ReceiptLong)
                else DailySurface(padding = 4) {
                    recent.forEachIndexed { index, entry ->
                        DailyEntryRow(entry, state, onClick = onHistory)
                        if (index != recent.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = DailyBorder)
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyBalanceHero(state: FinanceState, preferences: UserPreferences, month: YearMonth, spending: Long, income: Long, currency: String, changeCurrency: (String) -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), color = Color.Transparent) {
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.linearGradient(listOf(Color(0xFF1E3E34), Color(0xFF172D2B))))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountBalanceWallet, null, tint = Accent, modifier = Modifier.size(20.dp))
                Text("Усього на рахунках", Modifier.weight(1f).padding(start = 9.dp), color = Color(0xFFC2DCD0), fontSize = 14.sp)
                Surface(color = Accent.copy(alpha = .12f), shape = CircleShape) {
                    Text(state.currencies().joinToString(" · "), Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            state.currencies().forEach { code ->
                val total = state.accounts.filter { it.currency == code }.sumOf { balance(it, state.entries) }
                Text(
                    if (preferences.hideBalance) "•••• ${currencyUnit(code)}" else compactMoney(total, code),
                    color = Color(0xFFF1FFF6), fontWeight = FontWeight.SemiBold,
                    fontSize = if (compactMoney(total, code).length > 18 || state.currencies().size > 1) 27.sp else 36.sp,
                    lineHeight = 40.sp
                )
            }
            Text("Поточний баланс усіх рахунків", fontSize = 11.sp, lineHeight = 16.sp, color = Color(0xFFC2DCD0))
            HorizontalDivider(color = Accent.copy(alpha = .15f))
            Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", uk)).replaceFirstChar { it.titlecase(uk) }, color = Color(0xFFC2DCD0), fontSize = 12.sp, lineHeight = 17.sp)
            if (state.currencies().size > 1) DailySelect("Валюта звіту", currency, state.currencies().map { it to currencyName(it) }, change = changeCurrency)
            DailyMetricPair("Витрачено за місяць", spending, Red, "Отримано за місяць", income, Green, "overview-monthly-expense", "overview-monthly-income", currency)
            Text("Власні перекази та корекції не входять у доходи й витрати.", fontSize = 10.sp, lineHeight = 15.sp, color = Color(0xFFADC9BB))
        }
    }
}

@Composable
internal fun TransactionsScreen(
    state: FinanceState,
    month: YearMonth,
    onEdit: (Entry) -> Unit,
    onDelete: (Entry) -> Unit
) {
    var accountId by rememberSaveable { mutableStateOf<Long?>(null) }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var kind by rememberSaveable { mutableStateOf("all") }
    var search by rememberSaveable { mutableStateOf("") }
    var expandedFilters by rememberSaveable { mutableStateOf(false) }
    val activeAccount = accountId?.takeIf { id -> state.accounts.any { it.id == id } }
    val activeCategory = categoryId?.takeIf { id -> state.categories.any { it.id == id } }
    val accountNames = state.accounts.associate { it.id to it.name }
    val categoryNames = state.categories.associate { it.id to it.name }
    val entries = state.entries.filter { e ->
        e.inMonth(month) &&
            (activeAccount == null || e.accountId == activeAccount || e.targetId == activeAccount) &&
            (kind == "all" || e.kind == kind) &&
            (activeCategory == null || e.categoryId == activeCategory) &&
            (search.isBlank() || listOf(e.note, accountNames[e.accountId].orEmpty(), accountNames[e.targetId].orEmpty(), categoryNames[e.categoryId].orEmpty(), compactMoney(e.amount, state.accounts.find { it.id == e.accountId }?.currency ?: "UAH"), e.targetAmount?.let { compactMoney(it, state.accounts.find { a -> a.id == e.targetId }?.currency ?: "UAH") }.orEmpty(), kindName(e.kind), if (e.kind == "income") incomeSourceLabel(e.incomeSource) else "", if (e.kind == "income") e.sender else "").any { it.contains(search.trim(), ignoreCase = true) })
    }.sortedWith(compareByDescending<Entry> { it.time }.thenByDescending { it.id })
    val monthStart = month.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val monthEnd = month.plusMonths(1).atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val accounts = state.accounts.filter { activeAccount == null || it.id == activeAccount }
    val accountGroups = accounts.groupBy { it.currency }
    val hasFilters = activeAccount != null || activeCategory != null || kind != "all" || search.isNotBlank()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(15.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
        item(key = "history-filters") {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    DailySelect("Рахунок", activeAccount, listOf(null to "Усі рахунки") + state.accounts.map { it.id to "${it.name} · ${it.currency}" }, Modifier.weight(1f)) { accountId = it }
                    Surface(onClick = { expandedFilters = !expandedFilters }, color = if (hasFilters || expandedFilters) Accent.copy(alpha = .12f) else Panel, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, if (hasFilters || expandedFilters) Accent.copy(alpha = .3f) else DailyBorder)) {
                        Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 15.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Tune, "Фільтри історії", Modifier.size(20.dp), tint = if (hasFilters) Accent else Muted)
                            Text(if (hasFilters) "Активні" else "Фільтри", Modifier.padding(start = 7.dp), fontSize = 13.sp, color = if (hasFilters) Accent else Muted)
                        }
                    }
                }
                AnimatedVisibility(
                    visible = expandedFilters,
                    enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                    exit = shrinkVertically(tween(150)) + fadeOut(tween(100))
                ) {
                    Column(Modifier.padding(top = 15.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
                        OutlinedTextField(value = search, onValueChange = { search = it.take(100) }, placeholder = { Text("Коментар, джерело, категорія або сума") }, leadingIcon = { Icon(Icons.Default.Search, null) }, trailingIcon = if (search.isNotBlank()) ({ IconButton(onClick = { search = "" }) { Icon(Icons.Default.Close, "Очистити пошук") } }) else null, singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DailySelect("Тип", kind, listOf("all" to "Усі типи", "expense" to "Витрати", "income" to "Доходи", "transfer" to "Перекази", "correction" to "Корекції"), Modifier.weight(1f)) { kind = it }
                            DailySelect("Категорія", activeCategory, listOf(null to "Усі категорії") + state.categories.map { it.id to it.name }, Modifier.weight(1f)) { categoryId = it }
                        }
                        AnimatedVisibility(visible = hasFilters, enter = expandVertically(tween(150)) + fadeIn(tween(120)), exit = shrinkVertically(tween(120)) + fadeOut(tween(90))) {
                            TextButton(onClick = { accountId = null; categoryId = null; kind = "all"; search = "" }) { Icon(Icons.Default.Close, null, Modifier.size(17.dp)); Text("Скинути фільтри", Modifier.padding(start = 6.dp)) }
                        }
                    }
                }
            }
        }
        item {
            DailySurface {
                accountGroups.forEach { (code, group) ->
                    if (accountGroups.size > 1) Text(code, color = Muted, fontSize = 12.sp)
                    val opening = group.sumOf { balance(it, state.entries.filter { e -> e.time < monthStart }) }
                    val closing = group.sumOf { balance(it, state.entries.filter { e -> e.time < monthEnd }) }
                    DailyMetricPair("На початок місяця", opening, MaterialTheme.colorScheme.onSurface, "На кінець місяця", closing, Accent, currency = code)
                }
                if (hasFilters && (activeCategory != null || kind != "all" || search.isNotBlank())) Text("Залишки показано за всіма операціями вибраних рахунків.", fontSize = 11.sp, lineHeight = 16.sp, color = Muted)
            }
        }
        if (entries.isEmpty()) item {
            DailyEmpty(if (hasFilters) "Нічого не знайшлося" else "Поки без операцій", if (hasFilters) "Змініть фільтри або пошуковий запит." else "Запишіть першу витрату чи дохід на вкладці «Огляд».", Icons.AutoMirrored.Filled.ReceiptLong)
        }
        entries.groupBy { it.date().toLocalDate() }.forEach { (date, dayEntries) ->
            item(key = "day-$date") {
                val dayTotals = accountGroups.filterValues { group -> group.any { a -> dayEntries.any { it.accountId == a.id || it.targetId == a.id } } }
                    .mapValues { (_, group) -> group.sumOf { a -> dayEntries.sumOf { delta(it, a.id) } } }
                Row(Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(180), fadeOutSpec = tween(100)).fillMaxWidth().padding(top = 8.dp, bottom = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(date.format(DateTimeFormatter.ofPattern("d MMMM", uk)), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(date.format(DateTimeFormatter.ofPattern("EEEE", uk)), fontSize = 12.sp, color = Muted)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        dayTotals.forEach { (code, net) ->
                            Text((if (net > 0) "+" else "") + compactMoney(net, code), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (net > 0) Green else if (net < 0) Red else Muted)
                        }
                    }
                }
            }
            items(dayEntries, key = { it.id }) { entry ->
                Surface(modifier = Modifier.animateItem(fadeInSpec = tween(160), placementSpec = tween(180), fadeOutSpec = tween(100)), color = Panel, shape = RoundedCornerShape(18.dp)) {
                    DailyEntryRow(entry, state, onClick = { onEdit(entry) }, onDelete = { onDelete(entry) })
                }
            }
        }
    }
}

@Composable
internal fun InsightsScreen(state: FinanceState, month: YearMonth, onEdit: ((Entry) -> Unit)? = null) {
    var preset by rememberSaveable { mutableStateOf(AnalyticsPreset.MONTH) }
    var anchorDay by rememberSaveable {
        mutableLongStateOf((if (month == YearMonth.now()) LocalDate.now() else month.atEndOfMonth()).toEpochDay())
    }
    var customFrom by rememberSaveable { mutableLongStateOf(month.atDay(1).toEpochDay()) }
    var customThrough by rememberSaveable { mutableLongStateOf(month.atEndOfMonth().toEpochDay()) }
    var showDates by rememberSaveable { mutableStateOf(false) }
    val anchor = LocalDate.ofEpochDay(anchorDay)
    val period = if (preset == AnalyticsPreset.CUSTOM) {
        AnalyticsPeriod(LocalDate.ofEpochDay(customFrom), LocalDate.ofEpochDay(customThrough))
    } else preset.period(anchor)
    var accountId by rememberSaveable { mutableStateOf<Long?>(null) }
    val activeAccount = accountId?.takeIf { id -> state.accounts.any { it.id == id } }
    var expenseCategory by rememberSaveable { mutableStateOf<Long?>(null) }
    var reportCurrency by rememberSaveable { mutableStateOf(state.currencies().first()) }
    val currency = state.accounts.find { it.id == activeAccount }?.currency
        ?: reportCurrency.takeIf { it in state.currencies() } ?: state.currencies().first()
    val zone = ZoneId.systemDefault()
    val selected = remember(state, currency, activeAccount, period, zone) {
        period.entries(state.entriesInCurrency(currency), zone)
            .filter { activeAccount == null || it.accountId == activeAccount }
    }
    val expenses = remember(selected) { selected.filter { it.kind == "expense" } }
    val spending = expenses.sumOf { it.amount }
    val income = selected.sumOf { if (it.kind == "income") it.amount else 0L }
    val difference = income - spending
    val groups = remember(expenses, state.categories) {
        expenses.groupBy { it.categoryId }.map { (id, entries) ->
            val category = state.categories.find { it.id == id }
            DailySpendingGroup(id, category?.name ?: "Без категорії", entries.sumOf { it.amount }, category?.let { Color(it.color) } ?: Muted)
        }.sortedByDescending { it.amount }
    }
    val categoryOptions = listOf(null to "Усі категорії") + groups.map { (it.id ?: 0L) to it.name }
    val activeCategory = expenseCategory?.takeIf { id -> categoryOptions.any { it.first == id } }
    val expenseDays = remember(expenses, activeCategory) {
        expenses.filter { activeCategory == null || (it.categoryId ?: 0L) == activeCategory }
            .sortedWith(compareByDescending<Entry> { it.time }.thenByDescending { it.id })
            .groupBy { it.date().toLocalDate() }
    }
    // Only chart geometry animates. The underlying sums and labels update immediately.
    val chartReveal = remember { Animatable(0f) }
    LaunchedEffect(period, currency, activeAccount, groups) {
        chartReveal.snapTo(0f)
        chartReveal.animateTo(1f, animationSpec = tween(240))
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(22.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
        item(key = "analytics-filters") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DailySelect("Період", preset, AnalyticsPreset.entries.map { it to it.label }) { choice ->
                    if (choice == AnalyticsPreset.CUSTOM) showDates = true
                    else preset = choice
                }
                AnalyticsDateBar(period, preset != AnalyticsPreset.CUSTOM, onStep = {
                    anchorDay = preset.move(anchor, it).toEpochDay()
                }, onChooseDates = { showDates = true })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DailySelect("Рахунок", activeAccount, listOf(null to "Усі рахунки") + state.accounts.map { it.id to "${it.name} · ${it.currency}" }, Modifier.weight(1f)) { accountId = it }
                    if (activeAccount == null && state.currencies().size > 1) {
                        DailySelect("Валюта звіту", currency, state.currencies().map { it to currencyName(it) }, Modifier.weight(1f)) { reportCurrency = it }
                    }
                }
            }
        }
        item {
            DailySurface {
                Text("Підсумок за період", color = Muted, fontSize = 14.sp)
                Text((if (difference > 0) "+" else "") + compactMoney(difference, currency), fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = if (difference < 0) Red else Green)
                HorizontalDivider(color = DailyBorder)
                DailyMetricPair("Доходи", income, Green, "Витрати", spending, Red, "insights-monthly-income", "insights-monthly-expense", currency)
                Text("Власні перекази та корекції балансу не враховуються.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DailySectionHeader("Куди йдуть гроші")
                DailySurface {
                    if (groups.isEmpty()) DailyEmpty("Немає витрат за період", "Змініть дати або рахунок.", Icons.Default.PieChartOutline)
                    else {
                        Box(Modifier.fillMaxWidth().height(206.dp), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size(174.dp).padding(13.dp)) {
                                var start = -90f
                                groups.forEach { group ->
                                    val sweep = (group.amount.toDouble() / spending * 360).toFloat() * chartReveal.value
                                    drawArc(group.color, start, sweep, false, style = Stroke(width = 24.dp.toPx(), cap = StrokeCap.Butt))
                                    start += sweep
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Усього витрат", color = Muted, fontSize = 11.sp)
                                Text(compactMoney(spending, currency), fontWeight = FontWeight.SemiBold, fontSize = if (compactMoney(spending, currency).length > 13) 13.sp else 17.sp, modifier = Modifier.widthIn(max = 132.dp), textAlign = TextAlign.Center)
                            }
                        }
                        groups.forEach { group ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(group.color))
                                    Text(group.name, Modifier.weight(1f).padding(start = 9.dp), fontSize = 13.sp, maxLines = 2)
                                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
                                        Text(compactMoney(group.amount, currency), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        Text("${(group.amount.toDouble() / spending * 100).toInt()}%", color = Muted, fontSize = 11.sp)
                                    }
                                }
                                LinearProgressIndicator(progress = { (group.amount.toDouble() / spending).toFloat() * chartReveal.value }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape), color = group.color, trackColor = DailyBorder, drawStopIndicator = {})
                            }
                        }
                    }
                }
            }
        }
        if (expenses.isNotEmpty()) item(key = "analytics-trend") {
            val trend = remember(expenses, period, zone) { expenseTrend(expenses, period, zone) }
            val peak = trend.maxOf { it.second }.coerceAtLeast(1L)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DailySectionHeader("Витрати в динаміці")
                DailySurface {
                    trend.forEach { (bucket, amount) ->
                        val from = bucket.from.format(analyticsDateFormat)
                        val through = bucket.through.format(analyticsDateFormat)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (from == through) from else "$from – $through", Modifier.weight(1f), color = Muted, fontSize = 12.sp)
                            Text(compactMoney(amount, currency), fontSize = 13.sp, textAlign = TextAlign.End)
                        }
                        LinearProgressIndicator(
                            progress = { (amount.toDouble() / peak).toFloat() * chartReveal.value },
                            modifier = Modifier.fillMaxWidth(), color = Accent, trackColor = DailyBorder,
                            drawStopIndicator = {}
                        )
                    }
                }
            }
        }
        item(key = "analytics-expenses") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DailySectionHeader("Окремі витрати")
                if (groups.size > 1) {
                    DailySelect("Категорія витрат", activeCategory, categoryOptions) { expenseCategory = it }
                }
            }
        }
        if (expenseDays.isEmpty()) item {
            Text("За вибраний період витрат немає.", color = Muted, fontSize = 13.sp)
        }
        expenseDays.forEach { (date, dayExpenses) ->
            item(key = "analytics-day-$date") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(date.format(analyticsDateFormat), fontWeight = FontWeight.SemiBold)
                    Text(compactMoney(dayExpenses.sumOf { it.amount }, currency), color = Red)
                }
            }
            items(dayExpenses, key = { it.id }) { entry ->
                Surface(color = Panel, shape = RoundedCornerShape(18.dp)) {
                    DailyEntryRow(entry, state, onClick = onEdit?.let { edit -> { edit(entry) } })
                }
            }
        }
    }
    if (showDates) AnalyticsDateDialog(period, dismiss = { showDates = false }) {
        customFrom = it.from.toEpochDay()
        customThrough = it.through.toEpochDay()
        preset = AnalyticsPreset.CUSTOM
        showDates = false
    }
}

private data class DailySpendingGroup(val id: Long?, val name: String, val amount: Long, val color: Color)

@Composable
private fun DailySurface(padding: Int = 18, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(23.dp), color = Panel) {
        Column(Modifier.fillMaxWidth().padding(padding.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
private fun DailyMetric(label: String, value: Long, color: Color, modifier: Modifier = Modifier, amountTag: String? = null, currency: String = "UAH") {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, fontSize = 11.sp, lineHeight = 16.sp, color = Muted, minLines = 2)
        Text(compactMoney(value, currency), modifier = Modifier.fillMaxWidth().then(if (amountTag != null) Modifier.testTag(amountTag) else Modifier), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp, color = color)
    }
}

/** Keep the full amount visible instead of truncating it in narrow half-width cells. */
@Composable
private fun DailyMetricPair(firstLabel: String, firstValue: Long, firstColor: Color, secondLabel: String, secondValue: Long, secondColor: Color, firstTag: String? = null, secondTag: String? = null, currency: String = "UAH") {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = maxWidth < 260.dp || fontScale > 1.15f || maxOf(compactMoney(firstValue, currency).length, compactMoney(secondValue, currency).length) > 17
        if (stack) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            DailyMetric(firstLabel, firstValue, firstColor, amountTag = firstTag, currency = currency)
            DailyMetric(secondLabel, secondValue, secondColor, amountTag = secondTag, currency = currency)
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            DailyMetric(firstLabel, firstValue, firstColor, Modifier.weight(1f), firstTag, currency)
            DailyMetric(secondLabel, secondValue, secondColor, Modifier.weight(1f), secondTag, currency)
        }
    }
}

@Composable
private fun DailySectionHeader(title: String, subtitle: String? = null, actionText: String? = null, action: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        }
        if (actionText != null && action != null) TextButton(onClick = action) {
            Text(actionText, fontSize = 13.sp)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun DailySecondaryAction(label: String, icon: ImageVector, modifier: Modifier, action: () -> Unit) {
    Surface(onClick = action, modifier = modifier, color = Panel, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, DailyBorder)) {
        Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp), tint = Accent)
            Text(label, Modifier.padding(start = 9.dp), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun DailyEntryRow(entry: Entry, state: FinanceState, onClick: (() -> Unit)?, onDelete: (() -> Unit)? = null) {
    val category = state.categories.find { it.id == entry.categoryId }
    val account = state.accounts.find { it.id == entry.accountId }
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(start = 14.dp, end = if (onDelete == null) 14.dp else 2.dp, top = 15.dp, bottom = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        DailyEntryBadge(entry, category)
        Column(Modifier.weight(1f).padding(horizontal = 11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(when (entry.kind) { "income" -> incomeSourceLabel(entry.incomeSource); "correction" -> "Корекція"; "transfer" -> "Переказ"; else -> category?.name ?: kindName(entry.kind) }, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text((account?.name ?: "Рахунок") + if (entry.targetId != null) " → ${state.accounts.find { it.id == entry.targetId }?.name.orEmpty()}" else "", color = Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (entry.kind == "income" && entry.sender.isNotBlank()) Text((if (entry.incomeSource == "salary") "Роботодавець: " else "Від: ") + entry.sender, color = Green, fontSize = 11.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (entry.note.isNotBlank()) Text(entry.note, color = Muted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 135.dp)) {
            Text(dailyEntryAmount(entry, account?.currency ?: "UAH"), color = when (entry.kind) { "expense" -> Red; "income" -> Green; else -> Accent }, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
            if (entry.targetAmount != null) Text("→ " + compactMoney(entry.targetAmount, state.accounts.find { it.id == entry.targetId }?.currency ?: "UAH"), color = Accent, fontSize = 12.sp, textAlign = TextAlign.End)
            Text(entry.date().format(DateTimeFormatter.ofPattern("HH:mm")), color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp))
        }
        if (onDelete != null) Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.width(34.dp)) { Icon(Icons.Default.MoreVert, "Дії з операцією", Modifier.size(18.dp), tint = Muted) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Редагувати") }, onClick = { menu = false; onClick?.invoke() })
                DropdownMenuItem(text = { Text("Видалити", color = Red) }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

private fun dailyEntryAmount(entry: Entry, currency: String): String = when (entry.kind) {
    "expense" -> "−" + compactMoney(entry.amount, currency)
    "income" -> "+" + compactMoney(entry.amount, currency)
    "correction" -> if (entry.amount > 0) "+" + compactMoney(entry.amount, currency) else compactMoney(entry.amount, currency).replaceFirst("-", "−")
    else -> compactMoney(entry.amount, currency)
}

@Composable
private fun DailyEntryBadge(entry: Entry, category: Category?) {
    if (entry.kind == "expense") {
        CategoryBadge(category, Modifier.size(43.dp))
        return
    }
    val color = if (entry.kind == "income") Green else Accent
    val icon = when (entry.kind) {
        "income" -> when (entry.incomeSource) { "salary" -> Icons.Default.WorkOutline; "person" -> Icons.Default.PersonOutline; else -> Icons.Default.SouthWest }
        "correction" -> Icons.Default.Tune
        else -> Icons.Default.SwapHoriz
    }
    Box(Modifier.size(43.dp).clip(RoundedCornerShape(13.dp)).background(color.copy(alpha = .13f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun DailyEmpty(title: String, message: String, icon: ImageVector) {
    Column(Modifier.fillMaxWidth().padding(vertical = 22.dp, horizontal = 15.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(Accent.copy(alpha = .08f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Accent.copy(alpha = .8f), modifier = Modifier.size(26.dp)) }
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        Text(message, color = Muted, lineHeight = 20.sp, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun <T> DailySelect(label: String, value: T, options: List<Pair<T, String>>, modifier: Modifier = Modifier, change: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val arrowRotation by animateFloatAsState(if (expanded) 180f else 0f, animationSpec = tween(150), label = "Report selector arrow")
    Box(modifier) {
        Surface(onClick = { expanded = true }, color = Panel, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, DailyBorder), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, color = Muted, fontSize = 10.sp)
                    Text(options.firstOrNull { it.first == value }?.second ?: "Оберіть", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Default.ExpandMore, null, Modifier.size(18.dp).graphicsLayer { rotationZ = arrowRotation }, tint = Muted)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 320.dp)) {
            options.forEach { (id, title) -> DropdownMenuItem(text = { Text(title) }, onClick = { change(id); expanded = false }) }
        }
    }
}

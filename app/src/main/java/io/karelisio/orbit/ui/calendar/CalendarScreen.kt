@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.karelisio.orbit.ui.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.karelisio.orbit.logic.MONTH_PAGE_COUNT
import io.karelisio.orbit.logic.NO_PERIOD_DAYS
import io.karelisio.orbit.logic.PeriodDays
import io.karelisio.orbit.logic.WEEKDAY_INITIALS
import io.karelisio.orbit.logic.WennSummary
import io.karelisio.orbit.logic.eventOccursOnDay
import io.karelisio.orbit.logic.monthForPage
import io.karelisio.orbit.logic.monthGridDays
import io.karelisio.orbit.logic.pageForMonth
import io.karelisio.orbit.logic.parseDateParam
import io.karelisio.orbit.logic.periodDaysFromSummary
import io.karelisio.orbit.ui.components.CollectMessages
import io.karelisio.orbit.ui.components.CompactEmptyState
import io.karelisio.orbit.ui.components.Dot
import io.karelisio.orbit.ui.components.SectionTitle
import io.karelisio.orbit.ui.components.screenInsets
import io.karelisio.orbit.ui.navigation.LocalBottomBarSpace
import io.karelisio.orbit.ui.orbitViewModel
import io.karelisio.orbit.ui.tasks.TaskCheckRows
import io.karelisio.orbit.ui.tasks.TaskRowUi
import io.karelisio.orbit.ui.theme.LocalAnimationsEnabled
import io.karelisio.orbit.ui.theme.rememberPersonColors
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

/** Couleur des pastilles de règles (même rouge que la catégorie « Anniversaire » par défaut). */
private const val PERIOD_COLOR = "#b3261e"

/** Pastilles « tâche » affichées au plus par case (comme l'ancienne appli). */
private const val MAX_TASK_DOTS = 3
private val TASK_DOT_SIZE = 5.dp

private val MONTH_TITLE: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)
private val DAY_TITLE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)

private fun String.capitalized(): String = replaceFirstChar { it.titlecase(Locale.FRENCH) }

/**
 * Calendrier : mois au balayage horizontal, jour sélectionné et ses
 * événements / tâches, FAB « Nouvel événement ». [initialDate] (« aaaa-mm-jj »)
 * ouvre directement un jour (lien profond du widget).
 */
@Composable
fun CalendarScreen(initialDate: String?) {
    val viewModel = orbitViewModel { CalendarViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val sheet by viewModel.sheet.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    CollectMessages(viewModel.messages, snackbarHostState)

    // Mois de la page d'origine du balayage : celui du lancement de l'écran.
    val origin = rememberSaveable { YearMonth.now().toString() }.let(YearMonth::parse)
    val initial = parseDateParam(initialDate)?.let(LocalDate::parse)
    val pagerState = rememberPagerState(
        initialPage = pageForMonth(YearMonth.from(initial ?: selected), origin),
        pageCount = { MONTH_PAGE_COUNT }
    )
    val scope = rememberCoroutineScope()
    val animate = LocalAnimationsEnabled.current
    val pageSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    fun goTo(month: YearMonth) {
        val page = pageForMonth(month, origin)
        scope.launch {
            if (animate) pagerState.animateScrollToPage(page, animationSpec = pageSpec) else pagerState.scrollToPage(page)
        }
    }
    LaunchedEffect(initial) {
        if (initial != null) {
            viewModel.select(initial)
            pagerState.scrollToPage(pageForMonth(YearMonth.from(initial), origin))
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.jumps.collect { date -> pagerState.scrollToPage(pageForMonth(YearMonth.from(date), origin)) }
    }

    val bottomSpace = LocalBottomBarSpace.current
    var quickJump by remember { mutableStateOf(false) }
    val currentMonth = monthForPage(pagerState.currentPage, origin)
    val today = LocalDate.now()

    Scaffold(
        contentWindowInsets = screenInsets(),
        snackbarHost = { SnackbarHost(snackbarHostState, Modifier.padding(bottom = bottomSpace)) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = viewModel::openNew,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Nouvel événement") },
                modifier = Modifier.padding(bottom = bottomSpace - 16.dp)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomSpace + 80.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "header") {
                MonthHeader(
                    month = currentMonth,
                    showToday = currentMonth != YearMonth.from(today) || selected != today,
                    onPrevious = { goTo(currentMonth.minusMonths(1)) },
                    onNext = { goTo(currentMonth.plusMonths(1)) },
                    onTitle = { quickJump = true },
                    onToday = {
                        viewModel.select(today)
                        goTo(YearMonth.from(today))
                    }
                )
            }
            item(key = "grid") {
                MonthPager(
                    pagerState = pagerState,
                    origin = origin,
                    state = state,
                    selected = selected,
                    today = today,
                    onSelect = viewModel::select
                )
            }
            item(key = "day") {
                DaySection(
                    day = selected,
                    state = state,
                    onOpenEvent = { viewModel.openEdit(it.event) },
                    onToggleTask = { viewModel.toggleTask(it.task, animate) }
                )
            }
        }
    }

    if (quickJump) {
        QuickJumpDialog(
            month = currentMonth,
            onPick = {
                quickJump = false
                goTo(it)
            },
            onToday = {
                quickJump = false
                viewModel.select(today)
                goTo(YearMonth.from(today))
            },
            onDismiss = { quickJump = false }
        )
    }

    sheet?.let { current ->
        EventSheet(
            state = current,
            categories = state.categories,
            memberId = state.memberId,
            partnerId = state.partnerId,
            partnerHint = state.partnerHint,
            onChange = viewModel::updateForm,
            onSave = viewModel::save,
            onAskDelete = viewModel::askDelete,
            onDelete = viewModel::delete,
            onAddCategory = viewModel::addCategory,
            onDismiss = viewModel::closeSheet
        )
    }
}

/**
 * Événements et tâches du jour sélectionné : glisse dans le sens du
 * changement de jour (jour suivant par la droite), ressorts du thème.
 */
@Composable
private fun DaySection(
    day: LocalDate,
    state: CalendarUiState,
    onOpenEvent: (CalendarEventUi) -> Unit,
    onToggleTask: (TaskRowUi) -> Unit
) {
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = day,
        transitionSpec = {
            val forward = targetState > initialState
            val enter = slideInHorizontally(motion.defaultSpatialSpec()) { width -> (if (forward) width else -width) / DAY_SHIFT } +
                fadeIn(motion.defaultEffectsSpec())
            val exit = slideOutHorizontally(motion.defaultSpatialSpec()) { width -> (if (forward) -width else width) / DAY_SHIFT } +
                fadeOut(motion.fastEffectsSpec())
            (enter togetherWith exit).using(SizeTransform(clip = false) { _, _ -> motion.defaultSpatialSpec() })
        },
        contentAlignment = Alignment.TopStart,
        label = "day"
    ) { shown ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(DAY_TITLE.format(shown).capitalized(), Modifier.padding(top = 12.dp, start = 4.dp))
            val dayEvents = state.events.filter { eventOccursOnDay(it.timing, shown) }
            if (dayEvents.isEmpty()) {
                CompactEmptyState("Aucun événement ce jour-là.")
            } else {
                DayCard {
                    dayEvents.forEachIndexed { index, event ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        EventRow(event) { onOpenEvent(event) }
                    }
                }
            }
            val dayTasks = state.tasksByDay[shown].orEmpty()
            // Dernière tâche du jour cochée : la section entière se replie avec elle.
            AnimatedVisibility(
                visible = dayTasks.any { !it.leaving },
                enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Tâches", Modifier.padding(top = 8.dp, start = 4.dp))
                    DayCard { TaskCheckRows(dayTasks, onToggleTask) }
                }
            }
        }
    }
}

/** Décalage du glissement d'un jour à l'autre (fraction de la largeur). */
private const val DAY_SHIFT = 8

@Composable
private fun MonthHeader(
    month: YearMonth,
    showToday: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTitle: () -> Unit,
    onToday: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        TextButton(
            shapes = ButtonDefaults.shapes(),
            onClick = onTitle,
            modifier = Modifier.weight(1f, fill = false)
        ) {
            Text(
                MONTH_TITLE.format(month).capitalized(),
                style = MaterialTheme.typography.headlineMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Choisir le mois")
        }
        Spacer(Modifier.weight(1f))
        if (showToday) {
            IconButton(shapes = IconButtonDefaults.shapes(), onClick = onToday) {
                Icon(Icons.Rounded.Today, contentDescription = "Aujourd’hui")
            }
        }
        IconButton(shapes = IconButtonDefaults.shapes(), onClick = onPrevious) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Mois précédent")
        }
        IconButton(shapes = IconButtonDefaults.shapes(), onClick = onNext) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Mois suivant")
        }
    }
}

@Composable
private fun MonthPager(
    pagerState: PagerState,
    origin: YearMonth,
    state: CalendarUiState,
    selected: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            WEEKDAY_INITIALS.forEach { initial ->
                Text(
                    initial,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(vertical = 6.dp)
                )
            }
        }
        // Balayage des mois : le mois se cale avec un ressort « expressive ».
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()
            )
        ) { page ->
            MonthGrid(
                month = monthForPage(page, origin),
                state = state,
                selected = selected,
                today = today,
                onSelect = onSelect
            )
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    state: CalendarUiState,
    selected: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit
) {
    val days = remember(month) { monthGridDays(month) }
    val period = remember(state.summary, state.showPeriod, month, today) {
        periodFor(state.summary, state.showPeriod, days.first(), days.last(), today)
    }
    val eventsByDay = remember(state.events, month) {
        days.associateWith { day -> state.events.filter { eventOccursOnDay(it.timing, day) } }
    }
    val selectedIndex = days.indexOf(selected)
    val indicator = rememberSelectionIndicator(selectedIndex)
    val indicatorColor = MaterialTheme.colorScheme.primary
    Column(Modifier.drawSelectionIndicator(indicator, indicatorColor)) {
        days.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    DayCell(
                        day = day,
                        inMonth = YearMonth.from(day) == month,
                        isToday = day == today,
                        isSelected = day == selected,
                        events = eventsByDay[day].orEmpty(),
                        taskDots = state.taskDotsByDay[day].orEmpty(),
                        period = when (day) {
                            in period.recorded -> PeriodMark.RECORDED
                            in period.predicted -> PeriodMark.PREDICTED
                            else -> null
                        },
                        onClick = { onSelect(day) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun periodFor(summary: WennSummary?, show: Boolean, start: LocalDate, end: LocalDate, today: LocalDate): PeriodDays =
    if (show) periodDaysFromSummary(summary, start, end, today) else NO_PERIOD_DAYS

private enum class PeriodMark { RECORDED, PREDICTED }

@Composable
private fun DayCell(
    day: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    events: List<CalendarEventUi>,
    taskDots: List<String>,
    period: PeriodMark?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val periodColor = rememberPersonColors(PERIOD_COLOR).accent
    val description = buildString {
        append(DAY_TITLE.format(day))
        if (events.isNotEmpty()) append(", ${events.size} événement${if (events.size > 1) "s" else ""}")
        if (taskDots.isNotEmpty()) append(", ${taskDots.size} tâche${if (taskDots.size > 1) "s" else ""}")
        if (period == PeriodMark.RECORDED) append(", règles")
        if (period == PeriodMark.PREDICTED) append(", règles prévues")
    }
    Column(
        modifier = modifier
            .height(DAY_CELL_HEIGHT)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                this.selected = isSelected
            }
            .alpha(if (inMonth) 1f else 0.4f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Pastilles « tâche » au-dessus du numéro (comme l'ancienne appli), à la
        // couleur de la personne assignée, gris neutre pour « Ensemble ».
        Row(
            Modifier.height(TASK_DOTS_HEIGHT).padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            taskDots.take(MAX_TASK_DOTS).forEach { hex -> Dot(rememberPersonColors(hex).accent, size = TASK_DOT_SIZE) }
        }
        // Le fond du jour sélectionné est la forme qui glisse (voir SelectionIndicator) ;
        // la couleur du numéro suit son arrivée.
        val numberColor by animateColorAsState(
            when {
                isSelected -> scheme.onPrimary
                isToday -> scheme.onPrimaryContainer
                else -> scheme.onSurface
            },
            animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
            label = "dayNumber"
        )
        Box(
            modifier = Modifier
                .size(SELECTION_SIZE)
                .then(if (isToday && !isSelected) Modifier.background(scheme.primaryContainer, CircleShape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.bodyLarge, color = numberColor)
        }
        Row(
            modifier = Modifier.height(12.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (period != null) Dot(periodColor, size = 6.dp, outlined = period == PeriodMark.PREDICTED)
            events.take(if (period != null) 2 else 3).forEach { event ->
                if (event.birthday) {
                    Text("🎂", fontSize = 8.sp, lineHeight = 10.sp)
                } else {
                    Dot(rememberPersonColors(event.colorHex).accent, size = 6.dp)
                }
            }
        }
    }
}

@Composable
private fun DayCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) { content() }
}

@Composable
private fun EventRow(event: CalendarEventUi, onClick: () -> Unit) {
    val colors = rememberPersonColors(event.colorHex)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (event.birthday) {
            Text("🎂", fontSize = 18.sp)
        } else {
            Dot(colors.accent, size = 12.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(
                event.event.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${event.timeRange} · ${event.event.category}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Saut rapide vers un mois (année ± et grille des 12 mois), comme le menu du titre sur le web. */
@Composable
private fun QuickJumpDialog(month: YearMonth, onPick: (YearMonth) -> Unit, onToday: () -> Unit, onDismiss: () -> Unit) {
    var year by rememberSaveable { mutableIntStateOf(month.year) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(shapes = IconButtonDefaults.shapes(), onClick = { year-- }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Année précédente")
                }
                Text(year.toString(), textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                IconButton(shapes = IconButtonDefaults.shapes(), onClick = { year++ }) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Année suivante")
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..12).chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { m ->
                            val target = YearMonth.of(year, m)
                            val name = target.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.FRENCH).capitalized()
                            val isCurrent = target == month
                            if (isCurrent) {
                                FilledTonalButton(
                                    onClick = { onPick(target) },
                                    shapes = ButtonDefaults.shapes(),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.weight(1f)
                                ) { Text(name, maxLines = 1) }
                            } else {
                                TextButton(
                                    onClick = { onPick(target) },
                                    shapes = ButtonDefaults.shapes(),
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.weight(1f)
                                ) { Text(name, maxLines = 1) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = onToday) { Text("Aujourd’hui") }
        },
        dismissButton = {
            TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text("Fermer") }
        }
    )
}

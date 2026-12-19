package com.marsage.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults

val BG = Color(0xFF0E0B0A)
val ACCENT = Color(0xFFC1440E)
val TXT = Color(0xFFF5EDE6)
val DIM = Color(0xFF9A8F87)
val MONO = FontFamily.Monospace
val EASTER_EGGS = listOf(
    MarsEvent("Илья", "1987-01-20T14:10:00+03:00", builtin = true),
    MarsEvent("Высадка Алисы", "2018-10-10T00:00:00.001+03:00", builtin = true),
    MarsEvent("Egg", "2026-12-17T01:12:00+03:00", builtin = true)
)

const val SHOW_EGGS = false   // переключить на true после отладки

/*
 * Часы тикают благодаря маленькому ма — высадка Алисы 10.10.2018.
 * Пасхалка для будущего читателя кода.
 */

fun ru(x: Double, d: Int = 2): String = String.format(Locale("ru"), "%.${d}f", x)

@Composable
fun everySecond(): Int {
    var t by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); t++ } }
    return t
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = ProfilesRepo(this)
        setContent {
            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme.copy(
                    primary = ACCENT, background = BG, surface = BG,
                    onBackground = TXT, onSurface = TXT
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = BG) { App(repo) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun App(repo: ProfilesRepo) {
    val profiles = remember { repo.load() }
    if (profiles.isEmpty()) return
    val viking = MarsEvent("Викинг-1", "1976-07-20T11:53:06Z", builtin = true)
    var custom by remember { mutableStateOf(repo.loadEvents()) }
    var pendingDelete by remember { mutableStateOf<MarsEvent?>(null) }

    // ПРАВКА 5: сборка списка событий с пасхалками
    val eggs = if (SHOW_EGGS) EASTER_EGGS else emptyList()
    val events = listOf(viking) + profiles.map { MarsEvent(it.name, it.birthISO) } + eggs + custom

    // ПРАВКА 3: prefs для якоря
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("marsage", android.content.Context.MODE_PRIVATE) }
    var eIdx by remember { mutableIntStateOf(prefs.getInt("anchorIdx", 0)) }

    val idx = if (eIdx >= events.size) 0 else eIdx
    val anchor = remember(idx, events) { repo.parse(events[idx].iso) }
    val pagerState = rememberPagerState { 4 }
    val scope = rememberCoroutineScope()   // ПРАВКА 6

    Column(
        Modifier.fillMaxSize().background(BG).systemBarsPadding().padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("MARSAGE", color = ACCENT, fontSize = 20.sp, fontFamily = MONO)

            // ПРАВКА 4: лента событий скрыта на первом экране
            if (pagerState.currentPage != 0) {
                Spacer(Modifier.width(12.dp))
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                    events.forEachIndexed { i, e ->
                        TextButtonLite(
                            e.name.take(12),
                            selected = i == idx,
                            onClick = {
                                eIdx = i
                                prefs.edit().putInt("anchorIdx", i).apply()   // ПРАВКА 3
                            },
                            onLongClick = {
                                // ПРАВКА 5: защита по флагу
                                if (!e.builtin) pendingDelete = e
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // ПРАВКА 6: карточки только на экране 1; фиксированная высота (~3 карточки)
        // с вертикальной прокруткой внутри; горизонтальный свайп пересылается в пейджер
        if (pagerState.currentPage == 0) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(200.dp)   // подогнать под макет: ~3 карточки
                    .pointerInput(pagerState) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.targetPage)
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.targetPage)
                                }
                            }
                        ) { change, dragAmount ->
                            change.consume()
                            scope.launch { pagerState.scrollBy(-dragAmount) }
                        }
                    }
            ) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EventCards(events, idx, onLongPress = { e -> menuFor = e }) { i ->
                        eIdx = i
                        prefs.edit().putInt("anchorIdx", i).apply()
                    }

                }
            }
            Spacer(Modifier.height(8.dp))
        }

        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { page ->
            Box(Modifier.fillMaxSize().graphicsLayer {
                val rel = (page - pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(-1f, 1f)
                rotationY = -50f * rel
                cameraDistance = 16f * density
                val a = abs(rel)
                scaleX = 1f - 0.22f * a
                scaleY = 1f - 0.22f * a
                alpha = 1f - 0.55f * a
            }) {
                when (page) {
                    0 -> SolCounterScreen(anchor)
                    1 -> ConverterScreen(anchor, events[idx].name, custom.size < 9) { e ->
                        custom = custom + e
                        repo.saveEvents(custom)
                    }
                    2 -> BirthdayScreen(anchor)
                    else -> FlightsScreen(anchor)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        StatusStrip(anchor)

        pendingDelete?.let { victim ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                containerColor = BG,
                title = { Text("Подтвердите действие", color = TXT, fontSize = 16.sp) },
                text = { Text("Удалить «${victim.name}»?", color = DIM, fontSize = 13.sp) },
                confirmButton = {
                    TextButton(onClick = {
                        custom = custom - victim
                        repo.saveEvents(custom)
                        pendingDelete = null
                    }) { Text("Удалить", color = ACCENT) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDelete = null }) { Text("Отмена", color = DIM) }
                }
            ) 
        }

        menuFor?.let { e ->
            val canEdit = !e.builtin && custom.any { it.name == e.name && it.iso == e.iso }
             AlertDialog(
                onDismissRequest = { menuFor = null },
                containerColor = BG,
                title = { Text("«${e.name.take(16)}»", color = TXT, fontSize = 16.sp) },
                text = {
                    Text(
                        if (canEdit) "Выберите действие"
                        else "Это событие нельзя изменить",
                        color = DIM, fontSize = 13.sp
                        )
                        },
                confirmButton = {
                    if (canEdit) Column {
                        TextButton(onClick = {
                            renameText = e.name
                            pendingRename = e
                            menuFor = null
                        }) { Text("Переименовать", color = ACCENT) }
                        TextButton(onClick = {
                            pendingDelete = e
                            menuFor = null
                        }) { Text("Удалить", color = ACCENT) }
                    } else {
                        TextButton(onClick = { menuFor = null }) { Text("Понятно", color = DIM) }
                    }
                },
                dismissButton = {
            TextButton(onClick = { menuFor = null }) { Text("Отмена", color = DIM) }
        }
    )
}
        pendingRename?.let { victim ->
            val ci = custom.indexOfFirst { it.name == victim.name && it.iso == victim.iso }
            AlertDialog(
                onDismissRequest = { pendingRename = null },
                containerColor = BG,
                title = { Text("Переименовать", color = TXT, fontSize = 16.sp) },
                text = {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        label = { Text("Новое название") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val nt = renameText.trim()
                        if (nt.isNotEmpty() && ci >= 0) {
                            custom = custom.mapIndexed { j, e ->
                                if (j == ci) e.copy(name = nt) else e
                            }
                            repo.saveEvents(custom)
                        }
                        pendingRename = null
                    }) { Text("Подтвердить", color = ACCENT) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRename = null }) { Text("Отмена", color = DIM) }
                }
            )
        }
    }
}

@Composable
fun EventCards(events: List<MarsEvent>, selected: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        events.forEachIndexed { i, e ->
            Card(
                onClick = { onSelect(i) },
                colors = CardDefaults.cardColors(containerColor = BG),
                border = if (i == selected) BorderStroke(2.dp, ACCENT) else null
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(e.name, color = if (i == selected) ACCENT else TXT,
                         fontSize = 16.sp, fontFamily = MONO)
                    Text(e.iso, color = DIM, fontSize = 12.sp, fontFamily = MONO)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TextButtonLite(label: String, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit = {}) {
    Text(
        label,
        color = if (selected) ACCENT else DIM,
        fontSize = 12.sp,
        fontFamily = MONO,
        modifier = Modifier
            .padding(horizontal = 6.dp, vertical = 10.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    )
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EventCards(
    events: List<MarsEvent>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onLongPress: (MarsEvent) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        events.forEachIndexed { i, e ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onSelect(i) },
                        onLongClick = { onLongPress(e) }
                    ),
                colors = CardDefaults.cardColors(containerColor = BG),
                border = if (i == selected) BorderStroke(2.dp, ACCENT) else null
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(e.name, color = if (i == selected) ACCENT else TXT,
                         fontSize = 16.sp, fontFamily = MONO)
                    Text(e.iso, color = DIM, fontSize = 12.sp, fontFamily = MONO)
                }
            }
        }
    }
}

}

/* ---------- Статус-строка: MY · MSD · возраст ---------- */

@Composable
fun StatusStrip(anchor: ZonedDateTime) {
    everySecond()
    val now = Instant.now()
    val my = MarsCore.marsYear(now).first
    val msd = floor(MarsCore.msd(now))
    val sols = MarsCore.solsBetween(anchor.toInstant(), now)
    Text(
        "MY $my · MSD ${ru(msd, 1)} · возраст: ${ru(sols, 0)} солов",
        color = DIM, fontSize = 10.sp, fontFamily = MONO,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center
    )
}

/* ---------- Экран 1: Сол-счётчик ---------- */

@Composable
fun SolCounterScreen(anchor: ZonedDateTime) {
    everySecond()
    val now = Instant.now()
    val sols = MarsCore.solsBetween(anchor.toInstant(), now)
    val age = MarsCore.ageYears(anchor.toInstant(), now)
    val ey = MarsCore.fullEarthYears(anchor, now.atZone(anchor.zone))
    val frac = MarsCore.solOfDay(anchor.toInstant(), now)
    val (mh, mm, ms) = MarsCore.marsClock(frac)

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Text("СОЛ-СЧЕТЧИК", color = DIM, fontSize = 12.sp)
        Text(ru(sols), color = TXT, fontSize = 52.sp, fontFamily = MONO)
        Text("прожитых солов", color = DIM, fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))
        Text("${ru(age)} марс. года · идёт ${floor(age).toInt() + 1}-й", color = ACCENT, fontSize = 18.sp)
        Text("земной возраст: $ey полн. лет", color = TXT, fontSize = 14.sp)
        Spacer(Modifier.height(24.dp))
        Text("сол №${floor(sols).toLong() + 1}", color = DIM, fontSize = 13.sp)
        Text(
            "марсианские часы: %02d:%02d:%02d".format(mh, mm, ms),
            color = TXT, fontSize = 16.sp, fontFamily = MONO
        )
        Text("сутки на Марсе = 24,6231 ч", color = DIM, fontSize = 11.sp)
    }
}

/* ---------- Экран 2: Конвертер ---------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConverterScreen(anchor: ZonedDateTime, anchorName: String, canAdd: Boolean, onAddEvent: (MarsEvent) -> Unit) {
    var reverse by remember { mutableStateOf(false) }
    var dateISO by remember { mutableStateOf<String?>(null) }
    var timeInput by remember { mutableStateOf("00:00") }
    var solInput by remember { mutableStateOf("10000") }
    var out by remember { mutableStateOf("") }
    var lastT by remember { mutableStateOf<Instant?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("") }
    val dpState = rememberDatePickerState()

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(24.dp))
        Text("КОНВЕРТЕР", color = DIM, fontSize = 12.sp)
        Text("якорь: «$anchorName»", color = ACCENT, fontSize = 11.sp)
        Spacer(Modifier.height(12.dp))

        Row {
            OutlinedButton(onClick = { reverse = false }) {
                Text("Дата — солы", color = if (!reverse) ACCENT else DIM, fontSize = 12.sp)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { reverse = true }) {
                Text("Солы — дата", color = if (reverse) ACCENT else DIM, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))

        if (!reverse) {
            Box {
                OutlinedTextField(
                    value = dateISO ?: "",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Дата — нажмите, открыть календарь") },
                    modifier = Modifier.fillMaxWidth()
                )
                Box(Modifier.matchParentSize().clickable { showPicker = true })
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = timeInput, onValueChange = { timeInput = it },
                label = { Text("ЧЧ:ММ (МСК)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                runCatching {
                    val d = dateISO ?: error("no date")
                    val t = LocalDateTime.parse(d + "T" + timeInput.trim())
                        .atZone(MarsCore.MSK).toInstant()
                    lastT = t
                    val sols = MarsCore.solsBetween(anchor.toInstant(), t)
                    out = ru(sols) + " солов от якоря\n" +
                        ru(sols / MarsCore.YEAR_SOLS) + " марс. года\n" +
                        "MSD " + ru(MarsCore.msd(t), 3) + " · MY " + MarsCore.marsYear(t).first + "\n" +
                        MarsCore.darian(t).toString()
                }.onFailure {
                    out = if (dateISO == null) "Выберите дату в календарике"
                    else "Не разобрал время. Формат: 15:44"
                }
            }) { Text("Пересчитать") }
        } else {
            OutlinedTextField(
                value = solInput, onValueChange = { solInput = it },
                label = { Text("Солов от якоря («$anchorName»)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                runCatching {
                    val sols = solInput.trim().replace(",", ".").toDouble()
                    val t = anchor.toInstant()
                        .plusSeconds((sols * MarsCore.SOL_SEC).roundToLong())
                    lastT = t
                    out = t.atZone(MarsCore.MSK)
                        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")) +
                        " МСК\n" + MarsCore.darian(t).toString() +
                        "\nMars Year: MY " + MarsCore.marsYear(t).first
                }.onFailure { out = "Введите число, например 17913" }
            }) { Text("Пересчитать") }
        }

        if (out.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(out, color = TXT, fontSize = 14.sp, fontFamily = MONO)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { if (lastT != null) showSave = true },
                enabled = lastT != null
            ) {
                Text("ЗАПИСАТЬ СОБЫТИЕ", color = ACCENT, fontSize = 13.sp, fontFamily = MONO)
            }
            if (!canAdd) Text("лимит: 9 событий", color = DIM, fontSize = 10.sp)
        }
    }

    if (showPicker) {
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    dpState.selectedDateMillis?.let { ms ->
                        dateISO = Instant.ofEpochMilli(ms)
                            .atZone(ZoneOffset.UTC).toLocalDate().toString()
                    }
                    showPicker = false
                }) { Text("ОК") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Отмена") } }
        ) {
            DatePicker(state = dpState)
        }
    }

    if (showSave && lastT != null) {
        AlertDialog(
            onDismissRequest = { showSave = false },
            title = { Text("Новое событие", fontSize = 16.sp) },
            text = {
                Column {
                    Text(
                        "Дата: " + lastT!!.atZone(MarsCore.MSK)
                            .format(DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")) + " МСК",
                        color = DIM, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = saveName, onValueChange = { saveName = it },
                        label = { Text("Название (родился кот, диплом...)") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (saveName.isNotBlank() && canAdd) {
                        onAddEvent(MarsEvent(saveName.trim(), lastT!!.atZone(MarsCore.MSK).toString()))
                        saveName = ""
                        showSave = false
                    }
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { showSave = false }) { Text("Отмена") } }
        )
    }
}

/* ---------- Экран 3: Година ---------- */

@Composable
fun BirthdayScreen(anchor: ZonedDateTime) {
    everySecond()
    val now = Instant.now()
    val (n, inst) = MarsCore.nextBirthday(anchor.toInstant(), now)
    val solsLeft = MarsCore.solsBetween(now, inst)
    val progress = (1.0 - solsLeft / MarsCore.YEAR_SOLS).toFloat().coerceIn(0f, 1f)
    val dateStr = inst.atZone(MarsCore.MSK)
        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm"))
    val prevStr = MarsCore.birthday(anchor.toInstant(), n - 1).atZone(MarsCore.MSK)
        .format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    val secs = Duration.between(now, inst).seconds
    val days = secs / 86400
    val h = secs / 3600 % 24
    val m = secs / 60 % 60

    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("ГОДИНА", color = DIM, fontSize = 12.sp)
        Spacer(Modifier.height(12.dp))
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(230.dp)) {
                drawArc(Color(0x55C1440E), -90f, 360f, false, style = Stroke(20f, cap = StrokeCap.Round))
                drawArc(ACCENT, -90f, progress * 360f, false, style = Stroke(20f, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(ru(solsLeft, 1), fontSize = 34.sp, fontFamily = MONO, color = TXT)
                Text("солов до праздника", color = DIM, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("$n-я марсианская година", color = ACCENT, fontSize = 18.sp)
        Text(dateStr + " МСК", color = TXT, fontSize = 14.sp)
        Text("земного времени: $days сут %02d:%02d".format(h, m), color = DIM, fontSize = 12.sp)
        Text("предыдущая: $prevStr", color = DIM, fontSize = 11.sp)
    }
}

/* ---------- Экран 4: Ближайшие рейсы ---------- */

@Composable
fun FlightsScreen(anchor: ZonedDateTime) {
    everySecond()
    val now = Instant.now()
    val dOpp = MarsCore.darian(MarsCore.OPPOSITION)
    val dClose = MarsCore.darian(MarsCore.CLOSEST)
    val durE = Duration.between(now, MarsCore.OPPOSITION)
    val solsM = MarsCore.solsBetween(now, MarsCore.OPPOSITION)
    val secs = durE.seconds
    val days = secs / 86400
    val h = secs / 3600 % 24
    val m = secs / 60 % 60

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(24.dp))
        Text("БЛИЖАЙШИЕ РЕЙСЫ", color = ACCENT, fontSize = 18.sp, fontFamily = MONO)
        Text("табло имитирует рейсы космопорта", color = DIM, fontSize = 11.sp)
        Spacer(Modifier.height(16.dp))

        Text("РЕЙС ОППОЗИЦИЯ", color = TXT, fontSize = 16.sp, fontFamily = MONO)
        Text("отправление 19.02.2027, 18:44 МСК", color = DIM, fontSize = 13.sp)
        Text("СТАТУС: ПО СТОЯНИЮ", color = ACCENT, fontSize = 13.sp, fontFamily = MONO)
        Spacer(Modifier.height(8.dp))
        Text("СБЛИЖЕНИЕ 20.02.2027, 03:07 · 101,4 млн км", color = TXT, fontSize = 13.sp, fontFamily = MONO)
        if (dOpp.sol == dClose.sol && dOpp.month == dClose.month) {
            Text("оппозиция и сближение — один сол: ${dClose.monthName} ${dClose.sol}",
                color = DIM, fontSize = 11.sp)
        }
        Spacer(Modifier.height(16.dp))

        Text("ТАЙМЕР ЗЕМНОЙ: $days сут %02d:%02d:%02d".format(h, m, secs % 60),
            color = TXT, fontSize = 14.sp, fontFamily = MONO)
        Text("ТАЙМЕР МАРСИАНСКИЙ: ${ru(solsM)} солов",
            color = TXT, fontSize = 14.sp, fontFamily = MONO)
        Spacer(Modifier.height(16.dp))

        Text("СЛЕДУЮЩИЙ: 25.03.2029 · ПЕТЛЯ · ОКНО ПЕРЕЛЁТА", color = DIM, fontSize = 12.sp, fontFamily = MONO)
        Spacer(Modifier.height(20.dp))
        OutlinedButton(onClick = {}) {
            Text("КУПИТЬ БИЛЕТ", color = ACCENT, fontSize = 14.sp, fontFamily = MONO)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "рейсы пока не выполняются, планеты просто стоят в одну линию. Марс ближе обычного.",
            color = DIM, fontSize = 10.sp
        )
    }
}

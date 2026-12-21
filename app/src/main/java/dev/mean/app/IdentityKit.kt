package dev.mean.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Illustration paths use a fixed design space. The hit region stays outside its transform.
private fun outline(data: String) = PathParser().parsePathString(data).toPath()

private inline fun DrawScope.illustrate(w: Float, h: Float, crossinline paint: DrawScope.() -> Unit) {
    val s = min(size.width / w, size.height / h)
    if (s <= 0f) return
    translate((size.width - w * s) / 2f, (size.height - h * s) / 2f) {
        scale(s, s, Offset.Zero) { paint() }
    }
}

private fun line(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** 073. Each unit of rotation is one half-turn. Light is fixed in screen space. */
@Composable
fun InkOrb(output: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val motion = motionEnabled()
    val current by rememberUpdatedState(output)
    val change by rememberUpdatedState(onChange)
    val contacts = remember { MutableInteractionSource() }
    val pressed by contacts.collectIsPressedAsState()
    var tracking by remember { mutableStateOf(false) }
    var release by remember { mutableIntStateOf(0) }
    var position by remember { mutableFloatStateOf(if (output) 1f else 0f) }
    var travel by remember { mutableFloatStateOf(0f) }
    val squeeze by animateFloatAsState(
        if (motion && (pressed || tracking)) 1f else 0f,
        if (!motion) snap() else spring(dampingRatio = .7f, stiffness = if (tracking || pressed) 950f else 325f),
        label = "orb pressure"
    )
    LaunchedEffect(output, tracking, motion, release) {
        if (tracking) return@LaunchedEffect
        val face = if (output) 1f else 0f
        val destination = face + 2 * ((position - face) / 2f).roundToInt()
        if (motion && abs(position - destination) > .001f) {
            Animatable(position).animateTo(destination, spring(dampingRatio = .76f, stiffness = 185f)) {
                position = value
            }
        }
        position = face
    }
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        OrbSide("输入", !output) { if (output) onChange(false) }
        Box(Modifier.weight(1f, fill = false).widthIn(max = 182.dp).aspectRatio(1.18f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                if (size.minDimension <= 0f) return@Canvas
                rotate(-12f) {
                    val w = size.width * .54f
                    val h = size.height * .146f
                    drawOval(p.ink.copy(alpha = .34f), center - Offset(w, h), Size(2 * w, 2 * h),
                        style = Stroke(.95.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(.35.dp.toPx(), 3.6.dp.toPx()))))
                    drawCircle(p.sun, 2.1.dp.toPx(), center - Offset(w, 0f))
                    drawCircle(p.green, 2.1.dp.toPx(), center + Offset(w, 0f))
                }
                val base = Offset(center.x, size.height * .913f)
                val r = size.width * .313f
                val shade = if (p.dark) Color.Black else Color(0xff302820)
                drawCircle(Brush.radialGradient(0f to shade.copy(.13f), .69f to shade.copy(.08f), 1f to Color.Transparent,
                    center = center + Offset(3.dp.toPx(), 7.dp.toPx()), radius = r * 1.39f), r * 1.4f, center + Offset(3.dp.toPx(), 7.dp.toPx()))
                scale(1f, .28f, base) {
                    drawCircle(Brush.radialGradient(0f to shade.copy(.29f), .36f to shade.copy(.17f), .76f to shade.copy(.04f),
                        1f to Color.Transparent, center = base, radius = r), r, base)
                }
            }
            Canvas(
                Modifier.fillMaxHeight(.815f).aspectRatio(1f)
                    .semantics { contentDescription = "旋转黑白球"; stateDescription = if (output) "输出" else "输入" }
                    .pointerInput(Unit) {
                        var start = 0f
                        var initial = false
                        detectHorizontalDragGestures(
                            onDragStart = { initial = current; start = position; tracking = true; travel = 0f },
                            onHorizontalDrag = { event, dx ->
                                event.consume()
                                travel = (travel + dx / (size.width * .77f).coerceAtLeast(1f)).coerceIn(-1f, 1f)
                                position = start + travel
                            },
                            onDragEnd = {
                                tracking = false; release++
                                if (current == initial && abs(travel) >= .38f) change(!initial)
                            },
                            onDragCancel = { tracking = false; release++ }
                        )
                    }
                    .clickable(contacts, null, role = Role.Button, onClickLabel = if (output) "切换到输入" else "切换到输出") {
                        onChange(!output)
                    }
            ) {
                translate(top = squeeze * size.height * .016f) {
                    scale(1f + .009f * squeeze, 1f - .044f * squeeze) {
                        drawInkSphere(if (motion) position else if (output) 1f else 0f)
                    }
                }
            }
        }
        OrbSide("输出", output) { if (!output) onChange(true) }
    }
}

@Composable
private fun OrbSide(label: String, active: Boolean, action: () -> Unit) {
    val p = meanPalette()
    Column(Modifier.widthIn(min = 52.dp).clip(RoundedCornerShape(22.dp)).gelPress()
        .selectable(active, role = Role.RadioButton, onClick = action).padding(horizontal = 5.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        Text(label, fontSize = 18.sp, letterSpacing = 1.sp, fontFamily = song(), color = if (active) p.ink else p.muted)
        Spacer(Modifier.padding(top = 5.dp).size(4.5.dp).background(if (active) p.sun else Color.Transparent, CircleShape))
    }
}

private fun DrawScope.drawInkSphere(turns: Float) {
    val r = size.minDimension * .492f
    if (r <= 0f) return
    val light = center - Offset(.43f * r, .68f * r)
    drawCircle(Brush.radialGradient(0f to Color(0xff46474a), .53f to Color(0xff292a2c), .90f to Color(0xff111215),
        1f to Color(0xff0b0b0d), center = light, radius = 1.62f * r), r - .35f)
    // The terminator is a projected great semicircle. Only this mask rotates.
    val phase = turns * PI + 1.08
    val edge = if (sin(phase) >= 0) -r else r
    val seam = -edge * cos(phase).toFloat()
    val k = .55228475f
    val x = center.x
    val y = center.y
    val mask = Path().apply {
        moveTo(x, y - r)
        cubicTo(x + k * seam, y - r, x + seam, y - k * r, x + seam, y)
        cubicTo(x + seam, y + k * r, x + k * seam, y + r, x, y + r)
        cubicTo(x + k * edge, y + r, x + edge, y + k * r, x + edge, y)
        cubicTo(x + edge, y - k * r, x + k * edge, y - r, x, y - r)
        close()
    }
    // Fill the path directly for an antialiased silhouette, instead of clipping a second disk.
    rotate(-19f) {
        val focal = center - Offset(.185f * r, .79f * r)
        drawPath(mask, Brush.radialGradient(0f to Color.White, .2f to Color(0xfffffef9), .49f to Color(0xfff3f1ea),
            .78f to Color(0xffd2d0c9), 1f to Color(0xffaca9a4), center = focal, radius = r * 1.85f))
    }
    drawCircle(Brush.radialGradient(0f to Color.Transparent, .73f to Color.Transparent,
        .92f to Color.White.copy(alpha = .048f), .98f to Color.White.copy(alpha = .17f),
        1f to Color.White.copy(alpha = .36f), center = center, radius = r), r)
    val glint = center - Offset(.35f * r, .63f * r)
    rotate(-33f, glint) {
        scale(1f, .30f, glint) {
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .65f), Color.Transparent), glint, .39f * r), .39f * r, glint)
        }
    }
    val reflection = center + Offset(r * .11f, r * .75f)
    scale(1f, .21f, reflection) {
        drawCircle(Brush.radialGradient(listOf(Color(0x42fff6e8), Color.Transparent), reflection, r * .68f), r * .68f, reflection)
    }
}

/** 034/035. Keep browsing separate from committing a day to the host. */
@Composable
fun HeatCalendar(counts: Map<LocalDate, Int>, onPick: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val today = LocalDate.now()
    var selectedDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var showing by rememberSaveable { mutableLongStateOf(selectedDay) }
    var annual by rememberSaveable { mutableStateOf(false) }
    val selected = LocalDate.ofEpochDay(selectedDay)
    val date = LocalDate.ofEpochDay(showing)
    val month = YearMonth.from(date)
    val first = if (annual) date.withDayOfYear(1) else month.atDay(1)
    val span = if (annual) date.lengthOfYear() else month.lengthOfMonth()
    val summary by remember(counts, first, span) {
        derivedStateOf {
            val end = first.plusDays(span.toLong())
            var days = 0
            var total = 0L
            for ((d, n) in counts) {
                if (n > 0 && !d.isBefore(first) && d.isBefore(end)) { days++; total += n }
            }
            days to total
        }
    }
    var centerRequest by remember { mutableIntStateOf(0) }
    val pick: (LocalDate) -> Unit = { chosen ->
        selectedDay = chosen.toEpochDay(); showing = selectedDay; onPick(chosen)
    }
    fun browse(step: Long) {
        val next = if (annual) date.plusYears(step) else date.plusMonths(step)
        if (next.year in 1..9999) showing = next.toEpochDay()
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${summary.first} 天 · ${summary.second} 条", color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Segment(listOf("按月", "全年"), if (annual) 1 else 0, { annual = it == 1 }, Modifier.width(132.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconAction("prev", if (annual) "上一年" else "上个月", { browse(-1) })
            Text(if (annual) "${date.year} 年" else "${date.year} 年 ${date.monthValue} 月",
                fontFamily = song(), color = p.ink, fontSize = 19.sp, textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clip(CircleShape).gelPress().clickable(onClickLabel = "回到今天") {
                    centerRequest++; pick(today)
                }.padding(vertical = 10.dp))
            IconAction("next", if (annual) "下一年" else "下个月", { browse(1) })
        }
        val leading = first.dayOfWeek.value - 1
        val weeks = (span + leading + 6) / 7
        val day: @Composable (Int, Modifier) -> Unit = { index, cell ->
            if (index in 0 until span) {
                val d = first.plusDays(index.toLong())
                HeatDay(d, counts[d] ?: 0, d == selected, d == today, annual, cell) { pick(d) }
            } else Spacer(cell)
        }
        if (annual) {
            val activeWeek = (date.dayOfYear - 1 + leading) / 7
            val list = rememberLazyListState(initialFirstVisibleItemIndex = (activeWeek - 5).coerceAtLeast(0))
            LaunchedEffect(date.year, centerRequest) { list.scrollToItem((activeWeek - 5).coerceAtLeast(0)) }
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.width(22.dp).padding(top = 24.dp)) {
                    "一 三 五 日".forEach { d -> Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) {
                        Text(d.toString(), fontSize = 11.sp, color = p.muted)
                    } }
                }
                LazyRow(state = list, modifier = Modifier.weight(1f)) {
                    items(weeks) { week ->
                        val start = week * 7 - leading
                        val head = first.plusDays(start.toLong())
                        val monthStart = if (head.dayOfMonth == 1) head else head.withDayOfMonth(1).plusMonths(1)
                        Column(Modifier.width(22.dp)) {
                            Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
                                if (monthStart.year == date.year && monthStart.isBefore(head.plusDays(7))) {
                                    Text("${monthStart.monthValue}", fontFamily = mathFont(), fontSize = 13.sp, color = p.muted)
                                }
                            }
                            repeat(7) { row -> day(start + row, Modifier.size(22.dp)) }
                        }
                    }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth()) {
                "一二三四五六日".forEach { d ->
                    Text(d.toString(), color = p.muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            Column {
                repeat(weeks) { w -> Row(Modifier.fillMaxWidth()) {
                    repeat(7) { j -> day(w * 7 + j - leading, Modifier.weight(1f).height(39.dp)) }
                } }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val visible = selected.year == date.year && (annual || selected.month == date.month)
            val description = if (visible) "${selected.monthValue} 月 ${selected.dayOfMonth} 日 · ${(counts[selected] ?: 0).coerceAtLeast(0)} 条" else "选择日期"
            Text(description, color = p.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("少", fontSize = 11.sp, color = p.muted)
            for (n in listOf(0, 1, 3, 6, 10)) {
                Spacer(Modifier.padding(horizontal = 1.5.dp).size(10.dp).background(heatTint(n, p), RoundedCornerShape(3.dp)))
            }
            Text("多", fontSize = 11.sp, color = p.muted)
        }
    }
}

internal fun heatTint(n: Int, p: MeanPalette): Color = when {
    n < 1 -> if (p.dark) Color(0x16ffffff) else Color(0x1f777d6d)
    n < 3 -> lerp(p.paper, p.green, .28f)
    n < 6 -> lerp(p.paper, p.green, .55f)
    n < 10 -> lerp(p.paper, p.green, .86f)
    else -> lerp(p.green, p.ink, .36f)
}

@Composable
private fun HeatDay(date: LocalDate, count: Int, active: Boolean, today: Boolean, small: Boolean,
                    modifier: Modifier, pick: () -> Unit) {
    val p = meanPalette()
    val shape = RoundedCornerShape(if (small) 3.4.dp else 10.dp)
    val edge = if (active) p.ink else if (today) p.sun else Color.Transparent
    Box(modifier.semantics(mergeDescendants = true) {
        contentDescription = "${date.year} 年 ${date.monthValue} 月 ${date.dayOfMonth} 日，${count.coerceAtLeast(0)} 条" + if (today) "，今天" else ""
    }.selectable(active, role = Role.Button, onClick = pick).padding(if (small) 1.5.dp else 2.dp)
        .background(if (active && !small) p.ink else heatTint(count, p), shape)
        .border(if (active) 2.dp else 1.dp, edge, shape), contentAlignment = Alignment.Center) {
        if (!small) Text("${date.dayOfMonth}", fontFamily = mathFont(), fontSize = 16.sp,
            color = if (active || count >= 6) p.milk else p.ink, modifier = Modifier.clearAndSetSemantics {})
    }
}

/** Profile range is a trailing 365-day window, not a calendar year. */
@Composable
internal fun HeatCalendar(
    counts: Map<LocalDate, Int>, onPick: (LocalDate) -> Unit, today: LocalDate, month: YearMonth?,
    weeks: LazyListState, compact: Boolean, modifier: Modifier = Modifier
) {
    val p = meanPalette()
    val oldest = today.minusDays(364)
    val first = month?.atDay(1) ?: oldest
    val monday = first.minusDays((first.dayOfWeek.value - 1).toLong())
    val step = if (compact) 15.dp else 17.dp
    if (month == null) {
        Row(modifier.fillMaxWidth()) {
            Column(Modifier.width(18.dp).padding(top = 23.dp)) {
                "一 三 五 日".forEach { label ->
                    Box(Modifier.height(step), contentAlignment = Alignment.CenterStart) {
                        Text(label.toString(), fontSize = 10.sp, lineHeight = 12.sp, color = p.muted)
                    }
                }
            }
            // One lazy item per week. Month labels may extend over the following empty headings.
            LazyRow(Modifier.weight(1f), state = weeks) {
                items(53) { index ->
                    val head = monday.plusWeeks(index.toLong())
                    val label = if (head.dayOfMonth == 1) head else head.withDayOfMonth(1).plusMonths(1)
                    Column(Modifier.width(step)) {
                        Box(Modifier.height(23.dp), contentAlignment = Alignment.CenterStart) {
                            if (!label.isBefore(first) && !label.isAfter(today) && label < head.plusDays(7)) {
                                Text("${label.monthValue}月", fontSize = 10.sp, lineHeight = 13.sp, color = p.muted,
                                    modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true), maxLines = 1)
                            }
                        }
                        repeat(7) { row ->
                            val d = head.plusDays(row.toLong())
                            if (d < first || d > today) Spacer(Modifier.size(step))
                            else HeatDay(d, counts[d] ?: 0, false, d == today, true, Modifier.size(step)) { onPick(d) }
                        }
                    }
                }
            }
        }
    } else {
        Column(modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth()) {
                "一二三四五六日".forEach { day ->
                    Text(day.toString(), modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                        fontSize = 12.sp, lineHeight = 22.sp, color = p.muted)
                }
            }
            repeat((month.lengthOfMonth() + first.dayOfWeek.value + 5) / 7) { row ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { col ->
                        val d = monday.plusDays((row * 7 + col).toLong())
                        val slot = Modifier.weight(1f).height(if (compact) 30.dp else 36.dp)
                        when {
                            d.month != first.month -> Spacer(slot)
                            d < oldest || d > today -> Box(slot, contentAlignment = Alignment.Center) {
                                Text("${d.dayOfMonth}", color = p.muted.copy(.45f), fontFamily = mathFont(), fontSize = 15.sp)
                            }
                            else -> HeatDay(d, counts[d] ?: 0, false, d == today, false, slot) { onPick(d) }
                        }
                    }
                }
            }
        }
    }
}

/** 075. The profile and the interactive sample share the same illustration. */
@Composable
fun SleepingCat(modifier: Modifier = Modifier, ribbon: Boolean = false) {
    if (ribbon) BookCat(modifier) else DeskCat(3, modifier)
}

// The Agent illustration faces the opening of the page. Its tail curls around the sun.
@Composable
private fun BookCat(modifier: Modifier) {
    val p = meanPalette()
    val motion = motionEnabled()
    var taps by remember { mutableIntStateOf(0) }
    var awake by remember { mutableStateOf(false) }
    LaunchedEffect(taps) {
        if (taps > 0) { awake = true; delay(1100); awake = false }
    }
    val lift by animateFloatAsState(if (awake) 1f else 0f,
        if (motion) spring(.67f, 255f) else snap(), label = "bookmark cat")
    val surface = remember { outline("M4 80 Q60 76 164 78 M21 83 L141 83 M151 83 L158 83 M45 80 L63 80") }
    val volume = remember { outline("M16 54 Q63 55 133 51 Q129 59 133 66 L17 68 Q22 63 16 54 Z M32 68 L143 66 Q139 72 143 78 L32 78 Q24 74 32 68 Z") }
    val covers = remember { outline("M27 67 H46 Q37 74 46 79 L31 79 Q24 76 27 67 Z M18 53 L133 50 L133 53 L17 55 Z M17 66 L134 64 L133 67 L16 68 Z") }
    val pages = remember { outline("M24 59 L84 58 M23 62 L79 61 M105 57 L124 56 Q128 61 124 63 L103 63 M49 71 L84 70 M48 74 L90 73 M109 70 L136 70 M113 74 L132 73") }
    val marker = remember { outline("M96 59 L106 58 Q105 70 107 84 L101 80 L95 84 Z") }
    val back = remember { outline("M47 53 C46 41 58 23 83 22 C108 20 118 38 120 51 Q92 54 47 53 Z") }
    val tail = remember { outline("M111 43 C125 64 154 50 146 35 C141 26 128 35 136 41") }
    val head = remember { outline("M33 49 Q29 43 36 36 L34 24 L46 31 L56 31 L69 25 L67 39 Q77 53 57 54 Q37 56 33 49 Z") }
    val ears = remember { outline("M34 24 L46 31 L56 31 L69 25 L67 39 Q58 42 51 35 Q46 40 36 37 Z") }
    val face = remember { outline("M39 42 Q42 45 45 42 M54 42 Q57 45 60 42 M47 46 Q49 49 50 46 Q52 49 54 46 M38 46 L30 44 M38 48 L29 49 M61 46 L70 44 M62 48 L71 50") }
    val paws = remember { outline("M30 55 Q29 49 34 49 Q41 49 42 55 Z M61 55 Q61 48 68 49 Q74 49 74 54 Z M35 52 V55 M38 52 V55 M66 52 V55 M69 52 V55") }
    val sparkles = remember { outline("M17 32 Q17 39 12 39 Q17 40 17 46 Q18 39 22 39 Q17 39 17 32 Z M150 18 V26 M146 22 H154") }
    val snooze = remember { outline("M48 20 L53 19 L49 24 L55 23 M58 12 L65 11 L60 18 L67 17 M73 6 L81 4 L76 12 L84 10") }
    Canvas(modifier.size(168.dp, 88.dp).semantics {
        contentDescription = "睡在书堆上的小猫"; stateDescription = if (awake) "醒了" else "休息中"
    }.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = "摸摸头") { taps++ }) {
        illustrate(168f, 88f) {
            drawCircle(if (p.dark) Color(0x996d4734) else Color(0xfffad9bf), 32f, Offset(119f, 39f))
            drawPath(surface, p.ink, style = line(.9f))
            drawPath(volume, p.paper); drawPath(volume, p.ink, style = line(1.35f))
            drawPath(covers, p.ink); drawPath(pages, p.ink, style = line(.82f))
            drawPath(marker, if (p.dark) p.sun else Color(0xffbc5632))
            rotate(-13f * lift, Offset(111f, 43f)) { drawPath(tail, p.ink, style = line(6.2f)) }
            drawPath(back, p.ink)
            translate(top = -lift * 3.5f) {
                drawPath(head, p.paper); drawPath(head, p.ink, style = line(1.35f))
                drawPath(ears, p.ink); drawPath(face, p.ink, style = line(1.15f))
                if (awake) { drawCircle(p.ink, 1.7f, Offset(42f, 42f)); drawCircle(p.ink, 1.7f, Offset(57f, 42f)) }
            }
            drawPath(paws, p.paper); drawPath(paws, p.ink, style = line(1.1f))
            drawPath(sparkles, if (awake) p.sun else p.ink, style = line(.9f))
            if (!awake) drawPath(snooze, p.muted, style = line(1.75f))
        }
    }
}

@Composable
private fun DeskCat(mode: Int, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val motion = motionEnabled()
    var pets by remember { mutableIntStateOf(0) }
    var happy by remember { mutableStateOf(false) }
    LaunchedEffect(pets) {
        if (pets > 0) { happy = true; delay(950); happy = false }
    }
    val nuzzle by animateFloatAsState(if (happy) 1f else 0f,
        if (motion) spring(dampingRatio = .55f, stiffness = 300f) else snap(), label = "cat nuzzle")
    val books = remember { outline("M36 77 Q28 82 36 88 L147 87 Q143 83 147 77Z M40 66 L138 64 Q148 69 139 76 L39 78 Q43 73 40 66Z") }
    val pages = remember { outline("M43 81 L142 80 M68 85 L142 83 M46 70 L101 69 M51 74 L136 72 M9 89 Q76 92 179 88 M34 94 L81 95 M95 94 L132 93") }
    val body = remember { outline("M49 66 Q48 49 65 40 C85 29 106 34 119 48 L136 59 Q150 64 147 51 Q144 43 150 45 C160 54 157 66 139 65 Z") }
    val fur = remember { outline("M62 55 Q76 47 84 55 M69 41 L72 46 M76 39 L78 44") }
    val head = remember { outline("M87 56 Q93 48 92 41 L94 28 L107 38 Q115 36 123 39 L135 31 L136 47 Q145 64 122 65 L99 65 Q83 66 87 56 Z") }
    val ears = remember { outline("M92 41 L94 28 L107 38 Q102 46 92 41 Z M123 39 L135 31 L136 47 Q127 46 123 39Z") }
    val face = remember { outline("M101 50 Q105 54 109 50 M120 50 Q124 54 128 50 M111 55 Q113 58 115 55 Q117 58 119 55 M101 56 L91 54 M101 59 L92 60 M130 55 L141 53 M130 58 L140 60") }
    val paw = remember { outline("M61 66 Q60 59 75 58 L80 57 Q86 66 61 66 Z M99 65 Q104 58 114 63 Q118 68 99 65Z") }
    val leaves = remember { outline("M22 58 Q8 53 9 43 Q21 45 22 58Z M28 73 Q17 72 14 62 Q23 62 28 73Z M32 68 Q30 55 39 50 Q40 60 32 68Z M162 59 Q163 47 172 42 Q174 54 162 59Z M159 72 Q148 64 155 55 Q160 64 159 72Z M164 77 Q171 64 181 67 Q174 75 164 77Z") }
    val stalks = remember { outline("M31 87 Q29 58 14 48 M31 87 Q30 72 36 56 M157 87 Q158 66 168 49 M158 87 Q164 73 177 69") }
    val nap = remember { outline("M53 34 L60 33 L54 26 L61 25 M68 20 L77 18 L68 10 L78 9") }
    val heart = remember { outline("M71 29 C48 17 65 8 71 17 C78 7 93 18 71 29Z") }
    val pencil = remember { outline("M118 72 L121 65 L145 40 L150 45 L125 70 Z M121 65 L125 70 M142 43 L147 48") }
    val reading = remember { outline("M51 61 Q68 59 89 66 Q109 58 126 60 V72 Q109 71 89 77 Q69 72 51 73 Z M89 66 V77 M65 65 L82 68 M68 69 L82 71 M96 68 L109 65 M96 71 L117 66") }
    val eyes = remember { outline("M111 55 Q113 58 115 55 Q117 58 119 55 M101 56 L91 54 M101 59 L92 60 M130 55 L141 53 M130 58 L140 60") }
    val alert = mode != 3
    val lift by animateFloatAsState(if (alert) 8f else 0f, if (motion) spring(.71f, 310f) else snap(), label = "cat posture")
    var dot by remember { mutableIntStateOf(0) }
    LaunchedEffect(mode, motion) {
        if (mode == 2 && motion) repeat(12) { dot = it % 3; delay(200) }
    }
    Canvas(modifier.size(150.dp, 86.dp).clip(RoundedCornerShape(22.dp))
        .semantics { contentDescription = "趴在书上的小猫"; stateDescription = if (happy) "很开心" else listOf("阅读", "写作", "等待", "睡着了")[mode] }
        .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = "摸摸头") { pets++ }) {
        illustrate(190f, 101f) {
            val pen = line(1.6f)
            drawCircle(if (p.dark) p.sun.copy(alpha = .72f) else Color(0xffd88a68), 29f, Offset(129f, 39f))
            drawPath(stalks, p.ink, style = pen); drawPath(leaves, p.ink)
            drawPath(books, p.paper); drawPath(books, p.ink, style = pen)
            drawPath(pages, p.ink, style = line(1.08f))
            drawPath(body, p.ink); drawPath(fur, p.paper, style = pen)
            translate(top = nuzzle * -4f - lift) {
                rotate(-4f * nuzzle, Offset(112f, 54f)) {
                    drawPath(head, p.paper); drawPath(head, p.ink, style = pen)
                    drawPath(ears, p.ink)
                    if (alert && !happy) {
                        drawPath(eyes, p.ink, style = pen)
                        drawCircle(p.ink, 1.8f, Offset(105f, 51f)); drawCircle(p.ink, 1.8f, Offset(124f, 51f))
                    } else drawPath(face, p.ink, style = pen)
                }
            }
            if (mode == 0) { drawPath(reading, p.paper); drawPath(reading, p.ink, style = line(1.15f)) }
            if (mode == 1) { drawPath(pencil, p.paper); drawPath(pencil, p.ink, style = pen) }
            drawPath(paw, p.paper); drawPath(paw, p.ink, style = pen)
            when {
                happy -> drawPath(heart, p.sun)
                mode == 3 -> drawPath(nap, p.ink, style = pen)
                mode == 2 -> repeat(3) { n ->
                    drawCircle(p.ink.copy(alpha = if (!motion || n == dot) 1f else .32f), 2f, Offset(54f + 10f * n, 23f))
                }
            }
            val ribbon = Path().apply { moveTo(108f, 77f); lineTo(118f, 77f); lineTo(118f, 92f); lineTo(113f, 88f); lineTo(108f, 93f); close() }
            drawPath(ribbon, p.ink)
        }
    }
}

/** 074. Clip motion previews the nearest cover, with both covers also directly actionable. */
@Composable
private fun PaperClipSample() {
    val p = meanPalette()
    val motion = motionEnabled()
    var attached by rememberSaveable { mutableIntStateOf(0) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var width by remember { mutableIntStateOf(0) }
    val destination = when (attached) { 0 -> .25f; 1 -> .75f; else -> .5f }
    val location by animateFloatAsState(drag ?: destination,
        if (drag != null || !motion) snap() else spring(dampingRatio = .78f, stiffness = 345f), label = "clip location")
    val pin = remember { outline("M4 18 V12 C4 -1 23 -1 23 12 V48 C23 61 8 61 8 49 V20 C8 11 17 11 17 20 V44") }
    val tail = remember { outline("M4 15 V51 Q4 61 14 61 Q24 61 24 52 V28") }
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width }) {
        // The back wire goes behind the paper. A detached clip reveals both loops.
        Canvas(Modifier.size(48.dp, 64.dp).graphicsLayer {
            translationX = width * location - size.width / 2f
            rotationZ = if (motion && drag != null) -15f else -6f
        }) {
            illustrate(27f, 63f) {
                drawPath(tail, Color(0xff687373), style = line(3.6f))
                translate(-.5f, 0f) { drawPath(tail, Color(0xe6ffffff), style = line(1f)) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf("山居", "看海").forEachIndexed { i, title ->
                val active = attached == i
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(p.paper)
                    .border(1.dp, if (drag?.let { if (i == 0) it < .44f else it > .56f } == true) p.green else Color.Transparent, RoundedCornerShape(14.dp))
                    .gelPress().selectable(active, role = Role.Button) { attached = if (active) -1 else i }
                    .padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.fillMaxWidth().height(82.dp).clip(RoundedCornerShape(10.dp))) {
                        val color = if (i == 0) p.green else p.blue
                        drawRect(Brush.verticalGradient(listOf(lerp(p.paper, color, .44f), lerp(p.paper, p.sun, .16f))))
                        drawCircle(p.sun.copy(alpha = .8f), size.height * .115f, Offset(size.width * .73f, size.height * .36f))
                        repeat(3) { layer ->
                            val base = size.height * (.55f + .14f * layer)
                            val mountain = Path().apply {
                                moveTo(0f, size.height)
                                for (j in 0..40) {
                                    val u = j / 40f
                                    val peak = sin(u * 6.9f + layer * 1.8f) * .12f + cos(u * 18f - layer) * .035f
                                    lineTo(u * size.width, base + size.height * peak * if (i == 0) 1f else .28f)
                                }
                                lineTo(size.width, size.height); close()
                            }
                            drawPath(mountain, lerp(p.paper, color, .48f + .24f * layer))
                        }
                    }
                    Text(title, fontFamily = song(), fontSize = 17.sp, color = p.ink, modifier = Modifier.padding(top = 7.dp))
                    Text(if (active) "已夹住" else "夹住", color = p.muted, fontSize = 12.sp)
                }
            }
        }
        Canvas(Modifier.size(48.dp, 64.dp).graphicsLayer {
            translationX = width * location - size.width / 2f
            rotationZ = if (motion && drag != null) -15f else -6f
        }.semantics { contentDescription = "曲别针"; stateDescription = when (attached) { 0 -> "夹住山居"; 1 -> "夹住看海"; else -> "已松开" } }
            .pointerInput(width) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = location },
                    onHorizontalDrag = { e, dx -> e.consume(); drag = ((drag ?: location) + dx / width.coerceAtLeast(1)).coerceIn(.12f, .88f) },
                    onDragEnd = { val x = drag ?: location; attached = if (x < .44f) 0 else if (x > .56f) 1 else -1; drag = null },
                    onDragCancel = { drag = null }
                )
            }.clickable(role = Role.Button, onClickLabel = if (attached < 0) "夹住山居" else "松开") { attached = if (attached < 0) 0 else -1 }) {
            illustrate(27f, 63f) {
                translate(1.3f, 2.1f) { drawPath(pin, Color.Black.copy(alpha = .25f), style = line(4.4f)) }
                drawPath(pin, Brush.linearGradient(listOf(Color(0xff424c50), Color(0xffb2bdb8), Color(0xff495656), Color(0xff9ca8a2)),
                    Offset.Zero, Offset(23f, 40f)), style = line(3.8f))
                translate(-.6f, -.6f) { drawPath(pin, Color.White.copy(alpha = .82f), style = line(1f)) }
            }
        }
    }
}

/** 076. The same integer drives fill height, ticks and the progress readout. */
@Composable
private fun InkBottleSample() {
    val p = meanPalette()
    val motion = motionEnabled()
    var words by rememberSaveable { mutableIntStateOf(420) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val count = drag?.roundToInt() ?: words
    val level by animateFloatAsState(count / 1000f,
        if (motion && drag == null) spring(.79f, 208f) else snap(), label = "ink level")
    val glass = remember { outline("M44 35 L44 47 C44 58 15 56 15 77 L15 137 Q15 154 32 154 L108 154 Q125 154 125 137 L125 77 C125 56 96 58 96 47 L96 35 Z") }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(Modifier.weight(1f).aspectRatio(140f / 165f).semantics { contentDescription = "墨水瓶，$count 字，共 1000 字" }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { drag = words.toFloat() },
                    onVerticalDrag = { e, dy -> e.consume(); drag = ((drag ?: 0f) - dy * 165000f / (79f * size.height.coerceAtLeast(1))).coerceIn(0f, 1000f) },
                    onDragEnd = { words = drag?.roundToInt() ?: words; drag = null },
                    onDragCancel = { drag = null }
                )
            }) {
            illustrate(140f, 165f) {
                drawOval(Color.Black.copy(alpha = .11f), Offset(18f, 147f), Size(104f, 13f))
                drawPath(glass, Brush.horizontalGradient(listOf(Color(0x55769991), Color(0x55ffffff), Color(0x33718783)), 15f, 125f))
                clipPath(glass) {
                    val height = 148f - 79f * level.coerceIn(0f, 1f)
                    if (level > 0f) {
                        drawRect(Brush.verticalGradient(listOf(Color(0xff3a5550), Color(0xff111a1b)), height, 153f), Offset(15f, height), Size(110f, 153f - height))
                        drawOval(Color(0xff597871), Offset(15f, height - 3.4f), Size(110f, 7f))
                    }
                    drawRoundRect(Color.White.copy(alpha = .42f), Offset(21f, 71f), Size(4f, 66f), CornerRadius(2f))
                    for (i in 0..10) {
                        val y = 148f - 7.9f * i
                        drawLine(if (i <= level * 10) Color.White else p.ink, Offset(if (i % 5 == 0) 93f else 101f, y), Offset(112f, y), 1.25f)
                    }
                }
                drawPath(glass, p.ink.copy(alpha = .55f), style = line(1.5f))
                drawRoundRect(Brush.horizontalGradient(listOf(Color(0xff202526), Color(0xff565c59), Color(0xff1b1e20)), 37f, 104f), Offset(37f, 14f), Size(67f, 26f), CornerRadius(7f))
                repeat(13) { n -> val x = 42f + n * 4.7f; drawLine(Color(0x45ffffff), Offset(x, 18f), Offset(x, 36f), 1.2f) }
            }
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Rolling(count)
            Text("目标 1,000 字", fontSize = 13.sp, color = p.muted)
            MeanButton(if (words == 1000) "已写完" else "写一段", { words = (words + 100).coerceAtMost(1000) }, enabled = words < 1000)
            MeanButton("归零", { words = 0 }, primary = false, enabled = words > 0)
        }
    }
}

/** 077. The slider previews a local minute without touching the app theme or clock. */
@Composable
private fun DaylightSample() {
    val p = meanPalette()
    fun now() = LocalTime.now().toSecondOfDay() / 60
    var minute by rememberSaveable { mutableIntStateOf(now()) }
    var preview by remember { mutableStateOf<Int?>(null) }
    val shown = preview ?: minute
    val time = (shown / 60).toString().padStart(2, '0') + ":" + (shown % 60).toString().padStart(2, '0')
    val t by animateFloatAsState(shown / 1440f, if (preview == null && motionEnabled()) tween(390) else snap(), label = "daylight")
    val rise = sin((t - .25f) * (PI * 2).toFloat())
    val day = ((rise + .38f) / .9f).coerceIn(0f, 1f)
    val warm = (1f - abs(rise) * 2.7f).coerceIn(0f, 1f)
    val sky = lerp(Color(0xff172339), Color(0xff9dc8cf), day)
    val horizon = lerp(lerp(Color(0xff505369), Color(0xfffff0cf), day), Color(0xffffad76), warm)
    Box(Modifier.fillMaxWidth().height(148.dp).clip(RoundedCornerShape(18.dp))) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.verticalGradient(listOf(sky, horizon)))
            val w = size.width
            val h = size.height
            repeat(21) { n ->
                val x = (n * 47 % 97 + 2) / 100f
                val y = (n * n * 11 % 59 + 6) / 100f
                drawCircle(Color.White.copy(alpha = (1f - day) * .65f), (.55f + n % 3 * .28f).dp.toPx(), Offset(w * x, h * y))
            }
            val r = h * .102f
            for (sun in listOf(false, true)) {
                val phase = if (sun) t else (t + .5f) % 1f
                val a = (phase - .25f) * (2 * PI).toFloat()
                val pos = Offset(w * (.5f - cos(a) * .39f), h * (.81f - sin(a) * .57f))
                val light = if (sun) Color(0xfffff6cf) else Color(0xffe4f3ff)
                drawCircle(Brush.radialGradient(listOf(light.copy(alpha = .45f), Color.Transparent), pos, 3.5f * r), 3.5f * r, pos)
                drawCircle(light, r, pos)
            }
            val hill = lerp(Color(0xff24334a), Color(0xff648b80), day)
            repeat(3) { i ->
                val ridge = Path().apply {
                    moveTo(0f, h)
                    for (j in 0..58) {
                        val u = j / 58f
                        lineTo(u * w, h * (.63f + i * .105f + .095f * sin(u * 6f + i * 2f) + .034f * cos(u * 14f + i)))
                    }
                    lineTo(w, h); close()
                }
                drawPath(ridge, lerp(hill, Color(0xff111c29), i * .28f))
            }
        }
        Text(time, fontFamily = mathFont(), color = Color(0xfffffaf2), fontSize = 24.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 15.dp, vertical = 9.dp))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        MeanIcon("moon", null, tint = p.muted)
        Slider(shown.toFloat(), { preview = it.roundToInt() }, modifier = Modifier.weight(1f).semantics {
            contentDescription = "预览时刻"; stateDescription = time
        }, valueRange = 0f..1439f, onValueChangeFinished = { minute = preview ?: minute; preview = null },
            colors = SliderDefaults.colors(thumbColor = p.ink, activeTrackColor = p.ink, inactiveTrackColor = p.hair))
        MeanButton("此刻", { preview = null; minute = now() }, primary = false)
    }
}

@Composable
private fun TypeStep(delta: Int, change: (Int) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val down by source.collectIsPressedAsState()
    val update by rememberUpdatedState(change)
    var repeated by remember { mutableStateOf(false) }
    LaunchedEffect(down) {
        if (!down) return@LaunchedEffect
        repeated = false
        delay(420)
        var steps = 0
        while (down) {
            repeated = true; update(if (steps++ < 12) delta else delta * 10); delay(110)
        }
    }
    Box(Modifier.size(46.dp).gelPress().clip(CircleShape).background(meanPalette().wash)
        .clickable(source, null, role = Role.Button) { if (!repeated) update(delta); repeated = false }, contentAlignment = Alignment.Center) {
        MeanIcon(if (delta > 0) "plus" else "minus", if (delta > 0) "增加" else "减少")
    }
}

/** 078. Each glyph owns a fixed slot, including when a carry changes several places. */
@Composable
private fun TypeSample() {
    val p = meanPalette()
    val motion = motionEnabled()
    var value by rememberSaveable { mutableIntStateOf(1298) }
    var preview by remember { mutableStateOf<Int?>(null) }
    val total = preview ?: value
    val change: (Int) -> Unit = { value = (value + it).coerceIn(0, 9999) }
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "示例字数 $total" }
        .pointerInput(Unit) {
            var distance = 0f
            detectVerticalDragGestures(onDragStart = { distance = 0f; preview = value },
                onVerticalDrag = { event, dy ->
                    event.consume(); distance -= dy
                    preview = (value + (distance / 9.dp.toPx()).roundToInt()).coerceIn(0, 9999)
                }, onDragCancel = { preview = null }, onDragEnd = { value = preview ?: value; preview = null })
        }, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        for (digit in total.toString().padStart(4, '0')) {
            Box(Modifier.weight(1f, fill = false).widthIn(max = 54.dp).fillMaxWidth().height(69.dp)
                .clip(RoundedCornerShape(13.dp)).background(p.ink).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                if (motion) {
                    AnimatedContent(digit, transitionSpec = {
                        val forward = (targetState - initialState + 10) % 10 <= 5
                        val direction = if (forward) 1 else -1
                        (slideInVertically(tween(175)) { direction * it } + fadeIn(tween(150))) togetherWith
                            (slideOutVertically(tween(155)) { -direction * it } + fadeOut(tween(155)))
                    }, label = "type digit") { n ->
                        Text(n.toString(), color = p.milk, fontFamily = mathFont(), fontSize = 38.sp)
                    }
                } else Text(digit.toString(), color = p.milk, fontFamily = mathFont(), fontSize = 38.sp)
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(p.milk.copy(alpha = .13f)))
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        TypeStep(-1, change); MeanButton("归零", { value = 0 }, primary = false); TypeStep(1, change)
    }
}

/** 079. A session-only paper tray with a separate draft and an explicit discard action. */
@Composable
private fun PaperTraySample() {
    val p = meanPalette()
    val motion = motionEnabled()
    val notes = remember { mutableStateListOf("等桂花再开，\n记得给远方的人寄一封信。") }
    val focus = remember { FocusRequester() }
    var index by remember { mutableIntStateOf(-1) }
    var draft by remember { mutableStateOf("") }
    var discard by remember { mutableStateOf(false) }
    var lift by remember { mutableFloatStateOf(0f) }
    val dirty = draft != notes.getOrNull(index).orEmpty()
    fun open(n: Int) { index = n; draft = notes.getOrNull(n).orEmpty(); discard = false }
    fun close() { if (dirty) discard = true else open(-1) }
    BackHandler(index >= 0) { if (discard) discard = false else close() }
    if (index < 0) {
        Box(Modifier.fillMaxWidth().height(130.dp), contentAlignment = Alignment.BottomCenter) {
            repeat(3) { n ->
                val shape = RoundedCornerShape(14.dp)
                Box(Modifier.fillMaxWidth(.72f).height((87 + n * 5).dp)
                    .graphicsLayer { rotationZ = (n - 2) * 3.1f; if (motion && n == 2) translationY = -lift }
                    .shadow(3.dp, shape).clip(shape).background(p.paper)) {
                    if (n == 2) {
                        Row(Modifier.fillMaxWidth().height(52.dp).pointerInput(Unit) {
                            detectVerticalDragGestures(onDragStart = { lift = 0f },
                                onVerticalDrag = { e, dy -> e.consume(); lift = (lift - dy).coerceIn(0f, 40.dp.toPx()) },
                                onDragEnd = { if (lift > 21.dp.toPx()) open(notes.size); lift = 0f },
                                onDragCancel = { lift = 0f })
                        }.clickable(role = Role.Button, onClickLabel = "抽出新便签") { open(notes.size) },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Text("随手笺", color = p.ink, fontFamily = song(), fontSize = 18.sp)
                            MeanIcon("prev", null, Modifier.graphicsLayer { rotationZ = 90f })
                        }
                    }
                }
            }
            Text("拾 遗", modifier = Modifier.fillMaxWidth(.9f).background(
                Brush.horizontalGradient(listOf(lerp(p.paper, p.sun, .22f), lerp(p.paper, p.green, .28f))),
                RoundedCornerShape(6.dp, 6.dp, 18.dp, 18.dp)).padding(vertical = 14.dp),
                color = p.ink, fontFamily = song(), fontSize = 17.sp, textAlign = TextAlign.Center)
        }
        MeanButton("翻看旧笺 · ${notes.size}", { open(notes.lastIndex) }, primary = false)
    } else {
        val fresh = index == notes.size
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (fresh) "新笺" else "${index + 1} / ${notes.size}", color = p.muted, modifier = Modifier.weight(1f))
            Text("${draft.length} / 120", fontSize = 12.sp, color = p.muted)
            IconAction("close", "收回纸张", ::close)
        }
        BasicTextField(draft, { if (it.length <= 120) draft = it },
            Modifier.fillMaxWidth().background(p.paper, RoundedCornerShape(15.dp)).padding(14.dp)
                .focusRequester(focus).semantics { contentDescription = "便签文字" },
            enabled = !discard, minLines = 3, maxLines = 5, cursorBrush = SolidColor(p.ink),
            textStyle = TextStyle(color = p.ink, fontFamily = song(), fontSize = 17.sp, lineHeight = 28.sp),
            decorationBox = { field -> Box { if (draft.isEmpty()) Text("此刻想到……", color = p.muted, fontFamily = song(), fontSize = 17.sp); field() } })
        LaunchedEffect(index) { if (fresh) focus.requestFocus() }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (discard) {
                MeanButton("舍弃改动", { open(-1) }, Modifier.weight(1f), primary = false)
                MeanButton("继续写", { discard = false }, Modifier.weight(1f))
            } else {
                if (!fresh && !dirty && index > 0) IconAction("prev", "上一张", { open(index - 1) })
                if (!fresh && !dirty && index < notes.lastIndex) IconAction("next", "下一张", { open(index + 1) })
                Spacer(Modifier.weight(1f))
                MeanButton("收好", {
                    if (fresh) notes.add(draft.trim()) else notes[index] = draft.trim()
                    open(-1)
                }, enabled = draft.isNotBlank())
            }
        }
    }
    Text("便签仅在本次演示中保留", fontSize = 12.sp, color = p.muted)
}

/** 080. Use the same anchor for the jade base and the hand-cut imprint. */
@Composable
private fun SealSample() {
    val p = meanPalette()
    val motion = motionEnabled()
    val touch = remember { MutableInteractionSource() }
    val held by touch.collectIsPressedAsState()
    var strikes by rememberSaveable { mutableIntStateOf(0) }
    var stamped by rememberSaveable { mutableStateOf(false) }
    val raised = remember { Animatable(0f) }
    var landing by remember { mutableStateOf(false) }
    val seal = remember { outline("M5 27 L4 9 Q4 3 11 4 L63 3 Q69 4 68 11 L69 62 Q68 69 61 68 L11 69 Q4 68 5 62 L4 30 M12 60 L12 12 H31 V29 H13 M14 20 H30 M60 61 V12 H41 V29 H59 M43 20 H59 M23 34 L28 39 M49 34 L44 39 M25 40 H48 V50 H25 Z M32 50 Q31 61 20 61 M40 50 V60 H52 V56") }
    val jade = remember { outline("M20 92 Q21 81 32 78 C39 73 39 53 27 45 C11 29 23 8 47 8 C72 8 86 29 67 46 C56 56 56 72 64 78 Q75 82 76 92 Z") }
    val red = Color(0xffb5402c)
    LaunchedEffect(held, strikes, motion) {
        if (!motion) {
            if (landing) stamped = true
            landing = false; raised.snapTo(0f); return@LaunchedEffect
        }
        when {
            held -> raised.animateTo(1f, spring(.76f, 370f))
            landing -> {
                raised.animateTo(-1f, tween(122))
                stamped = true; landing = false
                raised.animateTo(0f, spring(.63f, 310f))
            }
            else -> raised.animateTo(0f, spring(.81f, 300f))
        }
    }
    val shape = RoundedCornerShape(17.dp)
    Box(Modifier.fillMaxWidth().height(198.dp).clip(shape).background(p.paper)
        .clickable(touch, null, enabled = !landing, role = Role.Button, onClickLabel = if (stamped) "重新落印" else "盖章") {
            landing = true; strikes++
        }.semantics { stateDescription = if (stamped) "已盖章" else "待盖章" }) {
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.55f).padding(start = 17.dp)) {
            Text("今日读毕", color = p.ink, fontFamily = song(), fontSize = 21.sp)
            Spacer(Modifier.height(10.dp))
            Text("《山居秋暝》", color = p.muted, fontFamily = song(), fontSize = 16.sp)
            Spacer(Modifier.height(13.dp))
            Text("明月松间照，\n清泉石上流。", color = p.ink, fontFamily = song(), fontSize = 16.sp, lineHeight = 26.sp)
        }
        Canvas(Modifier.align(Alignment.CenterEnd).fillMaxWidth(.45f).fillMaxHeight()) {
            illustrate(120f, 198f) {
                val h = raised.value.coerceIn(-1f, 1.3f)
                val bottom = 121f - 35f * h
                if (stamped) {
                    translate(24f, 128f) {
                        scale(.78f, .78f, Offset.Zero) {
                            rotate(-4f, Offset(36f, 36f)) {
                                drawPath(seal, if (p.dark) p.sun else red, style = line(3.8f))
                                repeat(72) { i -> drawCircle(p.paper.copy(alpha = .75f), .51f + i % 3 * .16f, Offset((i * 35.12f) % 72f, (i * i * 23.79f) % 72f)) }
                            }
                        }
                    }
                }
                drawOval(Color.Black.copy(alpha = .13f - h * .04f), Offset(21f - h * 2f, 149.5f), Size(62f + h * 4f, 13f))
                translate(4f, bottom - 110f) {
                    val stone = Brush.linearGradient(listOf(Color(0xff779c91), Color(0xfff6f7de), Color(0xffacd3be), Color(0xff689183)), Offset(16f, 0f), Offset(90f, 21f))
                    drawPath(jade, stone); drawPath(jade, Color(0x88456358), style = line(1.1f))
                    drawOval(Color(0xafffffff), Offset(30f, 16f), Size(16f, 6f))
                    drawRoundRect(red, Offset(13f, 101f), Size(70f, 9f), CornerRadius(3f))
                    drawRoundRect(stone, Offset(10f, 85f), Size(76f, 21f), CornerRadius(5f))
                    drawLine(Color(0xb0ffffff), Offset(14f, 87f), Offset(81f, 87f), 1.2f)
                    drawLine(Color(0x80839683), Offset(14f, 100f), Offset(82f, 100f), 1.3f)
                }
            }
        }
    }
    if (stamped) MeanButton("清除印迹", { stamped = false }, primary = false, enabled = !landing)
}

@Composable
private fun IdentitySpec(number: String, title: String, hint: String, sample: @Composable ColumnScope.() -> Unit) {
    val p = meanPalette()
    Glass(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontFamily = song(), fontSize = 20.sp, color = p.ink, modifier = Modifier.weight(1f))
                Text(number, color = p.muted, fontFamily = mathFont(), fontSize = 14.sp)
            }
            sample()
            if (hint.isNotBlank()) Text(hint, color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

/** The lab host owns scrolling. All sample changes stay local to this composition. */
@Composable
fun IdentitySamples() {
    val today = LocalDate.now()
    val examples = remember(today) {
        (0L..730L).associate { i -> today.minusDays(i) to ((i * i * 3 + i * 17 + 11) % 16).toInt().let { if (it < 5) 0 else it - 4 } }
    }
    var output by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        IdentitySpec("034 · 035", "月历与年度热力图", "示例记录 · 点击日期查看当天条数") {
            HeatCalendar(examples, {})
        }
        IdentitySpec("073", "黑白旋转球", "拨动黑白球切换方向") { InkOrb(output, { output = it }) }
        IdentitySpec("074", "曲别针", "拖动换卡，轻点松开") { PaperClipSample() }
        IdentitySpec("075", "小猫助手", "轻点小猫摸摸头") {
            var mode by rememberSaveable { mutableIntStateOf(3) }
            LaunchedEffect(mode) { if (mode == 2) { delay(2600); mode = 0 } }
            DeskCat(mode, Modifier.size(210.dp, 120.dp))
            Segment(listOf("阅读", "写作", "等待", "休息"), mode, { mode = it }, Modifier.fillMaxWidth())
        }
        IdentitySpec("076", "墨水进度瓶", "上下拖动墨面，预览字数") { InkBottleSample() }
        IdentitySpec("077", "昼夜光影", "拖动时刻预览光影") { DaylightSample() }
        IdentitySpec("078", "活字数字", "上下拨动数字，长按加减键连续调整") { TypeSample() }
        IdentitySpec("079", "纸张抽取器", "") { PaperTraySample() }
        IdentitySpec("080", "印章反馈", "按住提章，松手落印") { SealSample() }
    }
}

package dev.mean.app

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val deskVerses = listOf(
    "问渠那得清如许？为有源头活水来。" to "朱熹《观书有感》",
    "纸上得来终觉浅，绝知此事要躬行。" to "陆游《冬夜读书示子聿》",
    "读书破万卷，下笔如有神。" to "杜甫《奉赠韦左丞丈二十二韵》",
    "文章本天成，妙手偶得之。" to "陆游《文章》",
    "我见青山多妩媚，料青山见我应如是。" to "辛弃疾《贺新郎》",
    "行到水穷处，坐看云起时。" to "王维《终南别业》",
    "旧书不厌百回读，熟读深思子自知。" to "苏轼《送安惇秀才失解西归》"
)
private val deskPrompts = listOf("今天，有什么值得再读一遍？", "写下窗外最先传来的声音。", "给一年后的自己留句话。", "今天的新发现，起个什么名字好？")
private val themeNames = listOf("跟随系统", "浅色", "深色")
private val shortDate = DateTimeFormatter.ofPattern("MM.dd")

@Composable
private fun deskDate(): LocalDate {
    val today by produceState(initialValue = LocalDate.now()) {
        while (true) { value = LocalDate.now(); delay(60_000L) }
    }
    return today
}

@Composable
private fun DeskColumn(modifier: Modifier, body: @Composable ColumnScope.(Boolean) -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val compact = maxHeight <= 680.dp || maxWidth <= 350.dp
        Column(Modifier.widthIn(max = 580.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = if (compact) 16.dp else 20.dp)
            .padding(top = if (compact) 12.dp else 22.dp, bottom = 128.dp),
            horizontalAlignment = Alignment.CenterHorizontally) { body(compact) }
    }
}

@Composable
private fun DeskHeading(title: String, large: Boolean = false) {
    Text(title, color = meanPalette().ink, fontFamily = song(), fontSize = if (large) 41.sp else 21.sp,
        lineHeight = if (large) 50.sp else 29.sp, letterSpacing = if (large) 1.2.sp else .35.sp,
        modifier = Modifier.semantics { heading() })
}

@Composable
private fun DetailIcon(path: String, tint: Color, size: Dp = 19.dp) {
    val shape = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(Modifier.size(size)) {
        val s = this.size.width / 24f
        scale(s, s, Offset.Zero) { drawPath(shape, tint, style = Stroke(1.55f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

@Composable
fun DeskPage(
    notes: List<Note>, onWrite: (Note?) -> Unit, onRead: (Note) -> Unit,
    onAgent: () -> Unit, onCollect: () -> Unit, modifier: Modifier = Modifier
) {
    val p = meanPalette()
    val today = deskDate()
    var output by rememberSaveable { mutableStateOf(false) }
    val latest = notes.maxByOrNull { it.updated }
    val reading = notes.asSequence().filter { it.starred }.maxByOrNull { it.updated } ?: latest
    val verse = deskVerses[Math.floorMod(today.toEpochDay(), deskVerses.size.toLong()).toInt()]
    val write: () -> Unit = { onWrite(null) }
    DeskColumn(modifier) { compact ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            DeskHeading("书桌", true)
            Glass(Modifier.size(44.dp), radius = 22.dp) {
                Box(Modifier.fillMaxSize().semantics { contentDescription = "打开 Agent" }
                    .clickable(role = Role.Button, onClick = onAgent), contentAlignment = Alignment.Center) {
                    DetailIcon("M12 4 Q12 12 4 13 Q12 14 12 22 Q13 14 21 13 Q13 12 12 4 Z M19 2 V8 M16 5 H22", p.ink, 21.dp)
                }
            }
        }
        Spacer(Modifier.height(if (compact) 10.dp else 18.dp))
        InkOrb(output, { output = it }, Modifier.widthIn(max = if (compact) 265.dp else 286.dp))
        Spacer(Modifier.height(if (compact) 7.dp else 13.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DeskAction(if (output) "打开快写" else "查看收藏", "arrow", true, if (output) write else onCollect)
            DeskAction(if (output) "查看收藏" else "打开快写", if (output) "bookmark" else "plus", false, if (output) onCollect else write)
        }
        Spacer(Modifier.height(if (compact) 19.dp else 33.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.width(35.dp).height(1.dp).background(p.muted.copy(.28f)))
            Text("一言", color = p.muted, fontSize = 14.sp, lineHeight = 20.sp, fontFamily = song(), letterSpacing = 2.sp)
            Spacer(Modifier.width(35.dp).height(1.dp).background(p.muted.copy(.28f)))
        }
        Spacer(Modifier.height(if (compact) 5.dp else 10.dp))
        Text(verse.first, color = p.ink, fontFamily = song(), fontSize = if (compact) 18.sp else 20.sp,
            lineHeight = if (compact) 28.sp else 33.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(if (compact) 6.dp else 12.dp))
        Text(verse.second, color = p.muted, fontFamily = song(), fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(if (compact) 25.dp else 43.dp))
        DeskDigest(if (output) latest else reading, output, today, onWrite, onRead)
    }
}

@Composable
private fun DeskAction(title: String, icon: String, primary: Boolean, onClick: () -> Unit) {
    val p = meanPalette()
    val tone = if (primary) p.milk else p.muted
    val surface = if (primary) Modifier.shadow(4.dp, CircleShape, false, Color.Black.copy(.16f), Color.Black.copy(.20f))
        .background(p.ink, CircleShape) else Modifier
    Row(Modifier.heightIn(min = 44.dp).gelPress().then(surface).clip(CircleShape)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = if (primary) 20.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(title, color = tone, fontSize = 14.sp, fontWeight = if (primary) FontWeight.Medium else FontWeight.Normal)
        MeanIcon(icon, null, Modifier.size(17.dp), tone)
    }
}

@Composable
private fun DeskDigest(note: Note?, output: Boolean, today: LocalDate, write: (Note?) -> Unit, read: (Note) -> Unit) {
    val p = meanPalette()
    val motion = motionEnabled()
    var index by rememberSaveable(today) { mutableIntStateOf((today.dayOfYear - 1) % deskPrompts.size) }
    val title = when { note == null -> "今日一题"; output -> "继续写作"; note.starred -> "收藏选读"; else -> "文稿选读" }
    val action = when { note == null -> "快写"; output -> "续写"; else -> "阅读" }
    val date = note?.let { Instant.ofEpochMilli(it.updated).atZone(ZoneId.systemDefault()).toLocalDate() } ?: today
    Glass(Modifier.fillMaxWidth(), radius = 28.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(top = 7.dp, bottom = 6.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
                DeskHeading(title)
                Spacer(Modifier.weight(1f))
                Text(date.format(shortDate), fontFamily = mathFont(), fontSize = 16.sp, color = p.muted)
                if (note == null) Box(Modifier.width(38.dp).height(44.dp).clip(CircleShape).gelPress()
                    .semantics { contentDescription = "换个题目" }.clickable(role = Role.Button) { index = (index + 1) % deskPrompts.size },
                    contentAlignment = Alignment.Center) {
                    DetailIcon("M20 10 A8 8 0 1 0 19.5 16 M20 4 V10 H14", p.muted, 17.dp)
                }
            }
            Hairline()
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClickLabel = action) {
                if (note == null || output) write(note) else read(note)
            }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Crossfade(note?.displayTitle ?: deskPrompts[index], Modifier.weight(1f),
                    animationSpec = if (motion) tween(185) else snap(), label = "desk line") { text ->
                    Text(text, color = if (note == null) p.muted else p.ink, fontSize = if (note == null) 13.sp else 17.sp,
                        fontFamily = if (note == null) null else song(), lineHeight = 22.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(action, color = p.muted, fontSize = 13.sp)
                DetailIcon("M5 19 L19 5 M8 5 H19 V16", p.muted, 13.dp)
            }
        }
    }
}

@Composable
private fun Hairline() { Spacer(Modifier.fillMaxWidth().height(1.dp).background(meanPalette().hair)) }

@Composable
fun ProfilePage(
    prefs: Prefs, onPrefs: (Prefs) -> Unit, tasks: List<Task>, views: Map<LocalDate, Int>,
    onDate: (LocalDate) -> Unit, onLab: () -> Unit, modifier: Modifier = Modifier
) {
    val p = meanPalette()
    val today = deskDate()
    val week = List(7) { i -> (views[today.minusDays(6L - i)] ?: 0).coerceAtLeast(0) }
    DeskColumn(modifier) { compact ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            DeskHeading("我的", true)
            SleepingCat(Modifier.size(if (compact) 117.dp else 132.dp, if (compact) 59.dp else 68.dp))
        }
        Spacer(Modifier.height(if (compact) 5.dp else 11.dp))
        ProfileStatistics(today, views, tasks, compact, onDate)
        Spacer(Modifier.height(if (compact) 10.dp else 17.dp))
        Row(Modifier.fillMaxWidth().padding(start = 5.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            DeskHeading("系统设置")
            Row(Modifier.heightIn(min = 44.dp).clip(CircleShape).gelPress().clickable(role = Role.Button, onClick = onLab)
                .padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MeanIcon("flask", null, Modifier.size(17.dp), p.ink)
                Text("控件实验室", color = p.ink, fontSize = 14.sp)
                MeanIcon("next", null, Modifier.size(14.dp), p.muted)
            }
        }
        Spacer(Modifier.height(5.dp))
        ProfileSettings(prefs, onPrefs)
        Spacer(Modifier.height(22.dp))
        Box(Modifier.fillMaxWidth().padding(start = 5.dp, bottom = 10.dp)) { DeskHeading("阅读记录") }
        Glass(Modifier.fillMaxWidth()) { ReadingChart(week, Modifier.padding(16.dp)) }
    }
}

@Composable
private fun ProfileStatistics(today: LocalDate, views: Map<LocalDate, Int>, tasks: List<Task>, compact: Boolean, onDate: (LocalDate) -> Unit) {
    val p = meanPalette()
    val scope = rememberCoroutineScope()
    val motion = motionEnabled()
    val oldest = today.minusDays(364)
    val all = remember(tasks) { tasks.groupingBy { it.day }.eachCount() }
    val done = remember(tasks) { tasks.asSequence().filter { it.done }.groupingBy { it.day }.eachCount() }
    val active = remember(views, done) {
        (views.keys + done.keys).associateWith { d ->
            ((views[d] ?: 0).coerceAtLeast(0).toLong() + (done[d] ?: 0)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
    }
    var monthly by rememberSaveable { mutableStateOf(false) }
    var monthsAgo by rememberSaveable { mutableIntStateOf(0) }
    var metric by rememberSaveable { mutableIntStateOf(0) }
    var help by remember { mutableStateOf(false) }
    val currentMonth = YearMonth.from(today)
    val earliestMonth = YearMonth.from(oldest)
    val month = if (monthly) maxOf(currentMonth.minusMonths(monthsAgo.toLong()), earliestMonth) else null
    val data = when (metric) { 1 -> views; 2 -> done; else -> active }
    fun visible(d: LocalDate) = d >= oldest && d <= today && (month == null || YearMonth.from(d) == month)
    fun days(records: Map<LocalDate,Int>) = records.count { (d, n) -> visible(d) && n > 0 }
    fun total(records: Map<LocalDate,Int>) = records.entries.sumOf { (d, n) -> if (visible(d)) n.coerceAtLeast(0).toLong() else 0L }
    val title = if (month == null) listOf("活跃记录", "阅读文稿", "完成待办")[metric] + " · ${days(data)} 天"
        else "${month.year} 年 ${month.monthValue} 月"
    val weeks = rememberLazyListState(initialFirstVisibleItemIndex = 52)
    fun shift(direction: Int) {
        if (monthly) {
            monthsAgo = if (direction == 0) 0 else (monthsAgo - direction).coerceIn(0, 12)
        } else {
            val distance = (weeks.layoutInfo.visibleItemsInfo.size - 2).coerceAtLeast(1)
            val target = if (direction == 0) 52 else (weeks.firstVisibleItemIndex + direction * distance).coerceIn(0, 52)
            scope.launch { if (motion) weeks.animateScrollToItem(target) else weeks.scrollToItem(target) }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 5.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        DeskHeading("使用统计")
        Box(Modifier.size(39.dp).clip(CircleShape).gelPress().semantics { contentDescription = "统计说明" }
            .clickable(role = Role.Button) { help = true }, contentAlignment = Alignment.Center) {
            DetailIcon("M12 3 A9 9 0 1 0 12 21 A9 9 0 1 0 12 3 Z M12 11 V16 M12 8 V8.2", p.muted, 18.dp)
        }
        Spacer(Modifier.weight(1f))
        Segment(listOf("近一年", "按月"), if (monthly) 1 else 0, { monthly = it == 1 }, Modifier.width(if (compact) 122.dp else 132.dp).height(38.dp))
    }
    Spacer(Modifier.height(6.dp))
    Glass(Modifier.fillMaxWidth(), radius = 27.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp).padding(top = 6.dp, bottom = if (compact) 12.dp else 17.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RangeArrow(false, if (month == null) weeks.canScrollBackward else month > YearMonth.from(oldest)) { shift(-1) }
                Text(title, fontSize = 17.sp, fontFamily = song(), color = p.ink, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(CircleShape).gelPress().clickable(onClickLabel = "回到今天") { shift(0) }.padding(vertical = 7.dp))
                RangeArrow(true, if (month == null) weeks.canScrollForward else monthsAgo > 0) { shift(1) }
            }
            Spacer(Modifier.height(if (compact) 3.dp else 8.dp))
            HeatCalendar(data, onDate, today, month, weeks, compact)
            Row(Modifier.fillMaxWidth().padding(vertical = if (compact) 9.dp else 14.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Segment(listOf("活跃", "浏览", "待办"), metric, { metric = it }, Modifier.width(if (compact) 141.dp else 154.dp).height(38.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("少", color = p.muted, fontSize = 11.sp)
                    for (n in listOf(0, 1, 3, 6, 10)) Spacer(Modifier.size(if (compact) 8.dp else 10.dp).background(heatTint(n, p), RoundedCornerShape(3.dp)))
                    Text("多", color = p.muted, fontSize = 11.sp)
                }
            }
            Hairline()
            Spacer(Modifier.height(if (compact) 8.dp else 13.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StatNumber("活跃天数", days(active).toLong(), "天")
                Spacer(Modifier.width(1.dp).height(52.dp).background(p.hair))
                StatNumber("阅读文稿", total(views), "次")
                Spacer(Modifier.width(1.dp).height(52.dp).background(p.hair))
                StatNumber("完成待办", total(done), "/ ${total(all)}")
            }
        }
    }
    if (help) ProfileDialog("使用统计", { help = false }) {
        Text("近一年显示截至今天的 365 天，每列从周一到周日。左右滑动查看往月，点日期回到当天的日池。", color = p.ink, lineHeight = 25.sp)
        Text("活跃记录合计打开文稿的次数和完成的待办数。待办按安排日期统计。颜色越深，记录越多。", color = p.ink, lineHeight = 25.sp)
    }
}

@Composable
private fun RangeArrow(right: Boolean, enabled: Boolean, action: () -> Unit) {
    val p = meanPalette()
    Box(Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = action), contentAlignment = Alignment.Center) {
        MeanIcon(if (right) "next" else "prev", if (right) "向后查看" else "向前查看", Modifier.size(16.dp), if (enabled) p.ink else p.muted.copy(.38f))
    }
}

@Composable
private fun RowScope.StatNumber(label: String, number: Long, unit: String) {
    val p = meanPalette()
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (number < 10000L) Rolling(number.toInt()) else Text(number.toString(), fontFamily = mathFont(), fontSize = 17.sp, color = p.ink)
            Text(unit, color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
        }
        Text(label, color = p.muted, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun ProfileSettings(prefs: Prefs, onPrefs: (Prefs) -> Unit) {
    val p = meanPalette()
    var editing by rememberSaveable { mutableIntStateOf(0) }
    val theme = prefs.theme.coerceIn(0, 2)
    Glass(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
            PreferenceRow("外观", themeNames[theme], "M12 2 A10 10 0 1 0 12 22 A10 10 0 1 0 12 2 Z M12 2 V22 M15 6 V18 M18 9 V15") { editing = 1 }
            Hairline()
            PreferenceRow("阅读字号", if (prefs.fontSize == 18) "标准" else prefs.fontSize.toString(),
                "M3 19 L9 4 L15 19 M5 14 H13 M17 12 Q22 10 22 15 V19 M22 15 Q15 14 17 18 Q19 20 22 18") { editing = 2 }
            Hairline()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DetailIcon("M2 8 H9 M1 12 H7 M4 16 H10 M10 12 A6 6 0 1 0 22 12 A6 6 0 1 0 10 12", p.muted, 21.dp)
                MeanToggle(prefs.reduce, "减少动态效果", { onPrefs(prefs.copy(reduce = it)) })
            }
        }
    }
    if (editing == 1) ProfileDialog("外观", { editing = 0 }) {
        Segment(themeNames, theme, { onPrefs(prefs.copy(theme = it)); editing = 0 }, Modifier.fillMaxWidth())
    }
    if (editing == 2) ProfileDialog("阅读字号", { editing = 0 }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconAction("minus", "减小字号", { if (prefs.fontSize > 14) onPrefs(prefs.copy(fontSize = prefs.fontSize - 1)) })
            Rolling(prefs.fontSize)
            IconAction("plus", "增大字号", { if (prefs.fontSize < 32) onPrefs(prefs.copy(fontSize = prefs.fontSize + 1)) })
        }
        Text("风把书翻到我喜欢的那一页。", modifier = Modifier.fillMaxWidth().background(p.hair, RoundedCornerShape(16.dp)).padding(15.dp),
            fontFamily = song(), fontSize = prefs.fontSize.sp, color = p.ink, lineHeight = (prefs.fontSize * 1.65f).sp)
        MeanButton("恢复标准", { onPrefs(prefs.copy(fontSize = 18)) }, primary = false, enabled = prefs.fontSize != 18)
    }
}

@Composable
private fun PreferenceRow(title: String, value: String, path: String, action: () -> Unit) {
    val p = meanPalette()
    Row(Modifier.fillMaxWidth().heightIn(min = 53.dp).clickable(role = Role.Button, onClick = action),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DetailIcon(path, p.muted, 21.dp)
        Text(title, color = p.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, color = p.muted, fontSize = 14.sp)
        MeanIcon("next", null, Modifier.size(15.dp), p.muted)
    }
}

@Composable
private fun ProfileDialog(title: String, close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val p = meanPalette()
    Dialog(onDismissRequest = close) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(27.dp)).background(p.paper).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 19.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                DeskHeading(title)
                IconAction("close", "关闭", close)
            }
            body()
        }
    }
}

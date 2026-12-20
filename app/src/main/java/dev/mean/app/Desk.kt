package dev.mean.app

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDate

private val deskVerses = listOf(
    "问渠那得清如许？为有源头活水来。" to "朱熹《观书有感》",
    "纸上得来终觉浅，绝知此事要躬行。" to "陆游《冬夜读书示子聿》",
    "读书破万卷，下笔如有神。" to "杜甫《奉赠韦左丞丈二十二韵》",
    "文章本天成，妙手偶得之。" to "陆游《文章》",
    "我见青山多妩媚，料青山见我应如是。" to "辛弃疾《贺新郎》",
    "行到水穷处，坐看云起时。" to "王维《终南别业》",
    "旧书不厌百回读，熟读深思子自知。" to "苏轼《送安惇秀才失解西归》"
)

// Keep the seven-day window and local verse current if the page stays open overnight.
@Composable
private fun deskDate(): LocalDate {
    val today by produceState(initialValue = LocalDate.now()) {
        while (true) {
            value = LocalDate.now()
            delay(60_000L)
        }
    }
    return today
}

@Composable
private fun DeskColumn(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 128.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 580.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

@Composable
private fun DeskHeading(title: String, large: Boolean = false) {
    Text(title, color = meanPalette().ink, fontFamily = song(), fontSize = if (large) 43.sp else 22.sp,
        lineHeight = if (large) 54.sp else 32.sp, modifier = Modifier.semantics { heading() })
}

@Composable
fun DeskPage(
    notes: List<Note>,
    onWrite: (Note?) -> Unit,
    onRead: (Note) -> Unit,
    onAgent: () -> Unit,
    onCollect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = meanPalette()
    val animated = motionEnabled()
    val today = deskDate()
    var output by rememberSaveable { mutableStateOf(false) }
    val latest = notes.maxByOrNull { it.updated }
    val reading = notes.asSequence().filter { it.starred }.maxByOrNull { it.updated } ?: latest
    val verse = deskVerses[Math.floorMod(today.toEpochDay(), deskVerses.size.toLong()).toInt()]
    DeskColumn(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            DeskHeading("书桌", large = true)
            MeanButton("打开 Agent", onAgent, primary = false)
        }
        Spacer(Modifier.height(24.dp))
        InkOrb(output, { output = it }, Modifier.widthIn(max = 390.dp))
        Spacer(Modifier.height(15.dp))
        // One stable touch target. Changing the face never leaves the old action clickable.
        MeanButton(if (output) "打开快写" else "查看收藏", {
            if (output) onWrite(null) else onCollect()
        }, Modifier.widthIn(min = 144.dp))
        Spacer(Modifier.height(34.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            Spacer(Modifier.width(32.dp).height(1.dp).background(p.hair))
            Text("一言", color = p.muted, fontSize = 14.sp, fontFamily = song(), letterSpacing = 2.sp)
            Spacer(Modifier.width(32.dp).height(1.dp).background(p.hair))
        }
        Spacer(Modifier.height(10.dp))
        Text(verse.first, color = p.ink, fontFamily = song(), fontSize = 21.sp, lineHeight = 34.sp,
            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp))
        Spacer(Modifier.height(8.dp))
        Text(verse.second, color = p.muted, fontFamily = song(), fontSize = 14.sp, textAlign = TextAlign.Center)
        if (latest != null && reading != null) {
            Spacer(Modifier.height(32.dp))
            val item = if (output) latest else reading
            val action = if (output) "继续写作" else "打开阅读"
            Glass(Modifier.fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = action) {
                    if (output) onWrite(item) else onRead(item)
                }.padding(horizontal = 19.dp, vertical = 17.dp)) {
                    Crossfade(output, animationSpec = if (animated) tween(190) else snap(), label = "desk preview") { writing ->
                        val note = if (writing) latest else reading
                        val label = when {
                            writing -> "继续写作"
                            note.starred -> "收藏选读"
                            else -> "文稿选读"
                        }
                        DeskPreview(note, label, writing)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeskPreview(note: Note, label: String, writing: Boolean) {
    val p = meanPalette()
    val title = note.displayTitle
    // Clip before normalizing whitespace. A long manuscript should not be relaid out here.
    val excerpt = remember(note.body, note.title, title) {
        val text = note.body.take(360).trimStart()
        val repeated = note.title.isBlank() || text.substringBefore('\n').trimEnd() == title
        (if (repeated) text.removePrefix(title) else text).trimStart().replace(Regex("\\s+"), " ")
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            MeanIcon(if (writing) "pen" else if (note.starred) "bookmark" else "book", null,
                Modifier.size(18.dp), tint = if (writing) p.sun else p.green)
            Text(label, color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            MeanIcon("arrow", null, Modifier.size(19.dp), tint = p.muted)
        }
        Text(title, color = p.ink, fontFamily = song(), fontSize = 22.sp, lineHeight = 30.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (excerpt.isNotBlank()) Text(excerpt, color = p.muted, fontSize = 15.sp, lineHeight = 24.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ProfilePage(
    prefs: Prefs,
    onPrefs: (Prefs) -> Unit,
    tasks: List<Task>,
    views: Map<LocalDate, Int>,
    onDate: (LocalDate) -> Unit,
    onLab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val today = deskDate()
    val counts = tasks.asSequence().filter { it.done }.groupingBy { it.day }.eachCount()
    val week = List(7) { i -> (views[today.minusDays((6 - i).toLong())] ?: 0).coerceAtLeast(0) }
    DeskColumn(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            DeskHeading("我的", large = true)
            SleepingCat(Modifier.weight(1f, fill = false).widthIn(max = 148.dp))
        }
        Spacer(Modifier.height(18.dp))
        LabEntrance(onLab)
        ProfileSection("完成待办") {
            HeatCalendar(counts = counts, onPick = onDate)
        }
        ProfileSection("阅读记录") {
            ReadingChart(week)
        }
        ProfileSection("偏好设置") {
            ProfileSettings(prefs, onPrefs)
        }
    }
}

@Composable
private fun ProfileSection(title: String, body: @Composable () -> Unit) {
    Spacer(Modifier.height(23.dp))
    Box(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 10.dp)) { DeskHeading(title) }
    Glass(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp)) { body() }
    }
}

@Composable
private fun LabEntrance(onLab: () -> Unit) {
    val p = meanPalette()
    val flask = remember { PathParser().parsePathString(
        "M8 3 H16 M10 3 V9 L4 18 Q2 21 6 21 H18 Q22 21 20 18 L14 9 V3 M7 14 Q10 12 12 14 Q14 16 17 14"
    ).toPath() }
    Glass(Modifier.fillMaxWidth(), radius = 24.dp) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onLab)
            .padding(horizontal = 17.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).background(p.green.copy(alpha = .13f), CircleShape), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(23.dp)) {
                    val s = size.width / 24f
                    scale(s, s, Offset.Zero) {
                        drawPath(flask, p.ink, style = Stroke(1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawCircle(p.green, 1.3f, Offset(10f, 17f))
                    }
                }
            }
            Text("控件实验室", color = p.ink, fontFamily = song(), fontSize = 19.sp, modifier = Modifier.weight(1f))
            MeanIcon("arrow", null, tint = p.muted)
        }
    }
}

@Composable
private fun ProfileSettings(prefs: Prefs, onPrefs: (Prefs) -> Unit) {
    val p = meanPalette()
    Text("外观", color = p.ink, fontSize = 17.sp, fontFamily = song())
    Spacer(Modifier.height(10.dp))
    Segment(listOf("跟随系统", "浅色", "深色"), prefs.theme.coerceIn(0, 2), { choice ->
        if (choice != prefs.theme) onPrefs(prefs.copy(theme = choice))
    }, Modifier.fillMaxWidth())
    PrefDivider()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("阅读字号", fontFamily = song(), fontSize = 17.sp, color = p.ink, modifier = Modifier.weight(1f))
        TypeSizeStep("minus", "减小字号", prefs.fontSize > 14) { onPrefs(prefs.copy(fontSize = prefs.fontSize - 1)) }
        Box(Modifier.width(43.dp).semantics { contentDescription = "字号 ${prefs.fontSize}" }, contentAlignment = Alignment.Center) {
            Rolling(prefs.fontSize)
        }
        TypeSizeStep("plus", "增大字号", prefs.fontSize < 32) { onPrefs(prefs.copy(fontSize = prefs.fontSize + 1)) }
    }
    Spacer(Modifier.height(6.dp))
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.hair.copy(alpha = .07f)).padding(14.dp)) {
        Text("风把书翻到我喜欢的那一页。", color = p.ink, fontFamily = song(),
            fontSize = prefs.fontSize.sp, lineHeight = (prefs.fontSize * 1.65f).sp)
    }
    PrefDivider()
    MeanToggle(prefs.reduce, "减少动态效果", { onPrefs(prefs.copy(reduce = it)) })
}

@Composable
private fun TypeSizeStep(icon: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val p = meanPalette()
    Box(Modifier.size(44.dp).clip(CircleShape).then(if (enabled) Modifier.gelPress() else Modifier)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        MeanIcon(icon, label, tint = if (enabled) p.ink else p.muted.copy(alpha = .36f))
    }
}

@Composable
private fun PrefDivider() {
    Spacer(Modifier.padding(top = 15.dp, bottom = 9.dp).fillMaxWidth().height(1.dp).background(meanPalette().hair))
}

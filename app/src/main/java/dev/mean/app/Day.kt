package dev.mean.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading as markHeading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private fun twoDigits(day: Int) = day.toString().padStart(2, '0')
private fun weekName(day: LocalDate) = "星期${"一二三四五六日"[day.dayOfWeek.value - 1]}"
private fun shortDate(day: LocalDate) = "${day.monthValue}月${day.dayOfMonth}日"

/** Keep a single clock for the date, today's needle and new-task defaults. */
@Composable
private fun rememberDayClock(): State<LocalDateTime> {
    val focused = LocalWindowInfo.current.isWindowFocused
    val clock = remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(focused) {
        while (focused) {
            val now = LocalDateTime.now()
            clock.value = now
            val elapsed = now.second * 1_000L + now.nano / 1_000_000L
            delay(60_000L - elapsed + 12L)
        }
    }
    return clock
}

@Composable
fun DayPage(
    date: LocalDate,
    onDate: (LocalDate) -> Unit,
    tasks: List<Task>,
    notes: List<Note>,
    onPut: (Long?, LocalDate, Int, String, Boolean) -> Unit,
    onRemove: (Long) -> Unit,
    onWrite: (Note?) -> Unit,
    onRead: (Note) -> Unit,
    onAgent: () -> Unit,
    modifier: Modifier = Modifier,
    onGallery: (() -> Unit)? = null
) {
    val clock by rememberDayClock()
    val today = clock.toLocalDate()
    val nowMinute = if (date == today) clock.hour * 60 + clock.minute else null
    val dayTasks = remember(tasks, date) {
        tasks.filter { it.day == date }.sortedWith(compareBy<Task> { it.minute }.thenBy { it.id })
    }
    val starred = remember(notes) { notes.filter { it.starred && it.id >= 0L } }
    val latest = notes.firstOrNull { it.id >= 0L }
    val recent = starred.ifEmpty { sampleNotes }.take(3)
    val reading = starred.firstOrNull() ?: latest
        ?: sampleNotes.firstOrNull { it.id == -5L } ?: sampleNotes.firstOrNull()
    var weekly by rememberSaveable { mutableStateOf(false) }
    var editorMinute by rememberSaveable { mutableStateOf<Int?>(null) }
    var editorId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editorDay by rememberSaveable { mutableLongStateOf(date.toEpochDay()) }
    var lastToday by remember { mutableLongStateOf(today.toEpochDay()) }
    // Follow midnight only when the user is still looking at today, never move an open draft.
    LaunchedEffect(today) {
        if (lastToday != today.toEpochDay() && date.toEpochDay() == lastToday && editorMinute == null) onDate(today)
        lastToday = today.toEpochDay()
    }
    fun openEditor(minute: Int, id: Long? = null) {
        editorDay = date.toEpochDay()
        editorId = id
        editorMinute = minute
    }
    fun closeEditor() { editorMinute = null; editorId = null }

    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val narrow = maxWidth < 360.dp
        val paired = maxWidth >= 620.dp && LocalDensity.current.fontScale <= 1.3f
        val side = if (narrow) 15.dp else 20.dp
        LazyColumn(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = side, end = side, top = if (narrow) 24.dp else 26.dp, bottom = 128.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "date") {
                DateHeading(date, weekly, { weekly = !weekly }, onDate, today)
            }
            item(key = "timeline") {
                val motion = motionEnabled()
                AnimatedContent(
                    targetState = weekly,
                    transitionSpec = {
                        val ms = if (motion) 225 else 0
                        fadeIn(tween(ms)) togetherWith fadeOut(tween(ms / 2))
                    }, label = "day-week axis"
                ) { showWeek ->
                    if (showWeek) {
                        WeekRuler(date, tasks, onPick = { chosen -> onDate(chosen); weekly = false })
                    } else {
                        key(date) { DayRuler(dayTasks, nowMinute, onAdd = { openEditor(it) }) }
                    }
                }
            }
            item(key = "agenda") {
                DayAgenda(dayTasks,
                    add = {
                        // Round forward to a quarter-hour without silently changing the selected day.
                        openEditor(nowMinute?.let { ((it + 14) / 15 * 15).coerceAtMost(1425) } ?: 9 * 60)
                    },
                    edit = { openEditor(it.minute, it.id) },
                    check = { task, done -> onPut(task.id, task.day, task.minute, task.title, done) })
            }
            if (recent.isNotEmpty()) {
                item(key = "recent-saves") { DayBookmarks(recent, onRead, onGallery) }
            }
            item(key = "folios") {
                val write: @Composable (Modifier) -> Unit = { cardModifier ->
                    DayFolio(latest, writing = true, open = { onWrite(latest) },
                        newDraft = { onWrite(null) }, modifier = cardModifier)
                }
                val read: @Composable (Modifier) -> Unit = { cardModifier ->
                    DayFolio(reading, writing = false,
                        open = { if (reading == null) onAgent() else onRead(reading) },
                        newDraft = null, modifier = cardModifier)
                }
                if (paired) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        write(Modifier.weight(1f).fillMaxHeight())
                        read(Modifier.weight(1f).fillMaxHeight())
                    }
                } else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    write(Modifier.fillMaxWidth())
                    read(Modifier.fillMaxWidth())
                }
            }
        }
    }

    val minute = editorMinute
    if (minute != null) {
        val id = editorId
        val original = tasks.firstOrNull { it.id == id }
        // A record disappearing while the form is open must never be reinserted as a new task.
        if (id == null || original != null) {
            TaskSheet(
                source = original, initialDay = LocalDate.ofEpochDay(editorDay), initialMinute = minute,
                onCancel = ::closeEditor,
                onSave = { day, time, title, done ->
                    closeEditor()
                    onPut(id, day, time, title, done)
                    if (day != date) onDate(day)
                },
                onDelete = { closeEditor(); if (id != null) onRemove(id) }
            )
        } else LaunchedEffect(id) { closeEditor() }
    }
}

@Composable
private fun DateHeading(date: LocalDate, weekly: Boolean, toggle: () -> Unit, onDate: (LocalDate) -> Unit, today: LocalDate) {
    val p = meanPalette()
    val motion = motionEnabled()
    val family = mathFont()
    val step = if (weekly) 7L else 1L
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val narrow = maxWidth < 318.dp
        // Reserve the control at the trailing edge. The date and weekday always share one line.
        val pill = if (narrow) 90.dp else 98.dp
        val headerScale = fontScale.coerceAtMost(1.13f) / fontScale
        val available = (maxWidth.value - pill.value - 76f) / 2.4f
        val dateSize = minOf(available, if (narrow) 35f else if (maxWidth < 540.dp) 46f else 60f)
            .coerceAtLeast(23f)
        val size = (dateSize / fontScale).sp
        val tilt by animateFloatAsState(if (weekly) -90f else 90f, tween(if (motion) 240 else 0), label = "week disclosure")
        Row(Modifier.fillMaxWidth().heightIn(min = if (narrow) 42.dp else 50.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clearAndSetSemantics { markHeading(); contentDescription = shortDate(date) },
                verticalAlignment = Alignment.CenterVertically) {
                val style = TextStyle(color = p.ink, fontSize = size, fontFamily = family,
                    fontWeight = FontWeight.Bold, lineHeight = size * 1.04f)
                val numbers = twoDigits(date.monthValue) + "." + twoDigits(date.dayOfMonth)
                numbers.forEach { digit ->
                    if (digit == '.') Text(".", style = style, color = p.sun, maxLines = 1)
                    else if (!motion) Text(digit.toString(), style = style, maxLines = 1)
                    else AnimatedContent(targetState = digit, transitionSpec = {
                        val sign = if (targetState > initialState) 1 else -1
                        (slideInVertically(tween(210)) { it * sign } + fadeIn(tween(150))) togetherWith
                            (slideOutVertically(tween(180)) { -it * sign } + fadeOut(tween(145)))
                    }, label = "date digit") { c -> Text(c.toString(), style = style, maxLines = 1) }
                }
            }
            Spacer(Modifier.width(if (narrow) 6.dp else 9.dp))
            Box(Modifier.weight(1f),contentAlignment=Alignment.CenterStart) {
                Column(Modifier.heightIn(min=42.dp).clip(RoundedCornerShape(12.dp)).gelPress()
                    .semantics { stateDescription = if (weekly) "周视图" else "日视图" }
                    .clickable(role = Role.Button, onClickLabel = if (weekly) "切换日视图" else "切换周视图", onClick = toggle),
                    verticalArrangement = Arrangement.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(weekName(date), color=p.ink, fontWeight=FontWeight.SemiBold,
                            fontSize=((if(narrow) 12 else 14) * headerScale).sp, lineHeight=(19*headerScale).sp,maxLines=1)
                        Spacer(Modifier.width(4.dp))
                        MeanIcon("next",null,Modifier.size(13.dp).rotate(tilt),p.muted)
                    }
                    Text("${date.year} 年", color=p.muted, fontSize=(11*headerScale).sp, lineHeight=(16*headerScale).sp, maxLines=1)
                }
            }
            Box(Modifier.width(pill).height(44.dp),contentAlignment=Alignment.Center) {
                Box(Modifier.fillMaxWidth().height(38.dp).shadow(7.dp,CircleShape,false,Color.Black.copy(.06f),Color.Black.copy(.07f))
                    .background(p.wash,CircleShape).border(1.dp,Color.White.copy(if(p.dark) .16f else .8f),CircleShape))
                Row(Modifier.fillMaxSize(),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).fillMaxHeight().gelPress().clip(CircleShape)
                        .clickable(role=Role.Button) { onDate(date.minusDays(step)) },contentAlignment=Alignment.Center) {
                        MeanIcon("prev",if(weekly) "上一周" else "前一天",Modifier.size(17.dp))
                    }
                    Box(Modifier.width(33.dp).fillMaxHeight().gelPress().clip(CircleShape)
                        .clickable(role = Role.Button) { onDate(today) },contentAlignment=Alignment.Center) {
                        Text("今天", color=p.ink, fontSize=(13*headerScale).sp,fontWeight=FontWeight.Medium,maxLines=1)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().gelPress().clip(CircleShape)
                        .clickable(role=Role.Button) { onDate(date.plusDays(step)) },contentAlignment=Alignment.Center) {
                        MeanIcon("next",if(weekly) "下一周" else "后一天",Modifier.size(17.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayAgenda(tasks: List<Task>, add: () -> Unit, edit: (Task) -> Unit, check: (Task, Boolean) -> Unit) {
    val p = meanPalette()
    Glass(Modifier.fillMaxWidth(), radius = 25.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min=44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("当日安排", fontSize = 18.sp, lineHeight=25.sp, color = p.ink, fontFamily = song(), modifier = Modifier.weight(1f).semantics { markHeading() })
                if (tasks.isNotEmpty()) {
                    val done = tasks.count { it.done }
                    Text("$done / ${tasks.size}", color = p.muted, fontFamily = mathFont(), fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 5.dp).clearAndSetSemantics { contentDescription = "已完成 $done 项，共 ${tasks.size} 项" })
                }
                Box(Modifier.heightIn(min=44.dp).gelPress().clickable(role=Role.Button,onClickLabel="添加待办",onClick=add),contentAlignment=Alignment.Center) {
                    Row(Modifier.heightIn(min=32.dp).shadow(5.dp,CircleShape,false,Color.Black.copy(.05f),Color.Black.copy(.07f))
                        .background(p.wash,CircleShape).border(1.dp,Color.White.copy(if(p.dark).14f else .88f),CircleShape)
                        .padding(horizontal=11.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        MeanIcon("plus", null, Modifier.size(15.dp))
                        Text("待办", color = p.ink, fontSize = 12.sp,lineHeight=17.sp,fontWeight=FontWeight.Medium)
                    }
                }
            }
            if (tasks.isEmpty()) {
                Row(Modifier.fillMaxWidth().heightIn(min=40.dp).padding(bottom=4.dp),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    EmptyPlanArt()
                    Text("这天还没有安排", color = p.muted, fontFamily = song(), fontSize = 16.sp,lineHeight=23.sp)
                }
            }
            tasks.forEach { task -> key(task.id) {
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(p.hair))
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button, onClickLabel = "编辑待办") { edit(task) }
                        .heightIn(min = 54.dp).padding(vertical = 8.dp, horizontal = 2.dp).alpha(if (task.done) .52f else 1f),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        val mark = when { task.minute < 720 -> p.blue; task.minute < 1080 -> p.green; else -> p.sun }
                        Box(Modifier.size(8.dp).background(mark, CircleShape))
                        Text(task.time, fontFamily = mathFont(), fontSize = 15.sp, color = p.ink, maxLines = 1)
                        Text(task.title, Modifier.weight(1f).padding(start = 4.dp), fontFamily = song(), color = p.ink,
                            fontSize = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 25.sp,
                            textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None)
                    }
                    MeanCheck(task.done, task.title) { check(task, it) }
                }
            } }
        }
    }
}

@Composable
private fun EmptyPlanArt() {
    val p = meanPalette()
    val outline = remember { Path().apply {
        moveTo(2f,30f); quadraticBezierTo(19f,25f,34f,29f); cubicTo(48f,33f,69f,29f,90f,28f)
        moveTo(27f,34f); lineTo(55f,34f); moveTo(37f,27f); lineTo(14f,12f); lineTo(73f,4f)
        lineTo(50f,30f); lineTo(43f,24f); lineTo(37f,27f); lineTo(37f,18f); lineTo(73f,4f); lineTo(43f,24f)
        moveTo(5f,19f); lineTo(16f,22f); moveTo(6f,10f); lineTo(9f,10f)
    } }
    val wing = remember { Path().apply {
        moveTo(37f,18f);lineTo(73f,4f);lineTo(44f,23f);lineTo(37f,27f);close()
    } }
    Canvas(Modifier.size(65.dp,27.dp)) {
        scale(size.width / 94, size.height / 38, Offset.Zero) {
            val ink = p.ink.copy(alpha=.8f)
            drawPath(wing,ink)
            drawPath(outline,ink,style=Stroke(width=1.35f,cap=StrokeCap.Round,join=StrokeJoin.Round))
        }
    }
}

@Composable
private fun DayBookmarks(notes: List<Note>, onRead: (Note) -> Unit, onGallery: (() -> Unit)?) {
    val p = meanPalette()
    Glass(Modifier.fillMaxWidth(),radius=25.dp) {
        Column(Modifier.padding(horizontal=17.dp,vertical=7.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min=42.dp).clip(RoundedCornerShape(12.dp)).gelPress()
                .clickable(role=Role.Button, onClickLabel=if(onGallery!=null) "打开收藏" else "查看最近一条收藏") {
                    if (onGallery != null) onGallery() else notes.firstOrNull()?.let(onRead)
                },verticalAlignment=Alignment.CenterVertically) {
                Text("最近收藏",Modifier.semantics { markHeading() },fontFamily=song(),fontSize=18.sp,lineHeight=25.sp,color=p.ink)
                if(notes.isNotEmpty() && notes.all { it.id < 0L }) {
                    Spacer(Modifier.width(12.dp))
                    Text("内置示例",color=p.muted.copy(alpha=.78f),fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f))
                } else Spacer(Modifier.weight(1f))
                MeanIcon("next",null,Modifier.size(18.dp),p.muted)
            }
            notes.forEachIndexed { i, note ->
                if (i != 0) Spacer(Modifier.fillMaxWidth().height(1.dp).background(p.hair))
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clip(RoundedCornerShape(9.dp)).clickable(role=Role.Button) { onRead(note) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DayEntryIcon(note.id)
                    Text(note.displayTitle, Modifier.weight(1f), color=p.ink, fontFamily=song(), fontSize=16.sp, maxLines=1, overflow=TextOverflow.Ellipsis)
                    val day = Instant.ofEpochMilli(note.updated).atZone(ZoneId.systemDefault()).toLocalDate()
                    Text("${twoDigits(day.monthValue)} / ${twoDigits(day.dayOfMonth)}", color=p.muted,fontSize=12.sp,maxLines=1)
                }
            }
        }
    }
}

@Composable
private fun DayEntryIcon(id: Long) {
    val p = meanPalette()
    if (id !in -3L..-1L) {
        MeanIcon("bookmark", null, Modifier.size(18.dp), p.muted)
        return
    }
    val glyph = remember(id) { Path().apply {
        when (id) {
            -1L -> {
                addRoundRect(RoundRect(Rect(3f,3f,21f,21f),CornerRadius(4f)))
                moveTo(3f,16f);lineTo(8f,11f);lineTo(14f,17f);lineTo(17f,14f);lineTo(21f,18f)
                addOval(Rect(14f,7f,16.5f,9.5f))
            }
            -2L -> {
                moveTo(4f,8f);lineTo(4f,5f);lineTo(20f,5f);lineTo(20f,8f)
                moveTo(12f,5f);lineTo(12f,20f);moveTo(8f,20f);lineTo(16f,20f)
            }
            else -> {
                moveTo(6f,13f);cubicTo(6f,5f,18f,5f,18f,13f)
                moveTo(2f,13f);lineTo(22f,13f);moveTo(6f,17f);lineTo(18f,17f)
                moveTo(9f,21f);lineTo(15f,21f);moveTo(12f,3f);lineTo(12f,4f)
            }
        }
    } }
    Canvas(Modifier.size(18.dp)) {
        scale(size.width/24f, size.height/24f, Offset.Zero) {
            drawPath(glyph,p.muted,style=Stroke(1.7f,cap=StrokeCap.Round,join=StrokeJoin.Round))
        }
    }
}

@Composable
private fun DayFolio(note: Note?, writing: Boolean, open: () -> Unit, newDraft: (() -> Unit)?, modifier: Modifier) {
    val p=meanPalette()
    val heading = if (writing) "接着写" else "接着读"
    val title = note?.displayTitle ?: if (writing) "写下第一句话" else "找点灵感"
    val action = when {
        note == null && writing -> "开始写作"
        note == null -> "和 AI 对话"
        writing -> "继续写作"
        else -> "继续阅读"
    }
    val excerpt = remember(note) {
        val body = note?.body.orEmpty().trimStart()
        val text = if (note != null && note.title.isBlank()) body.substringAfter('\n', "").trimStart() else body
        text.take(180).lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    }
    Box(modifier) {
        Glass(Modifier.fillMaxWidth(), radius=25.dp) {
            Column(Modifier.fillMaxWidth().heightIn(min=147.dp).folioPaper(writing,p)
                .padding(start=18.dp,end=16.dp,top=5.dp,bottom=8.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min=44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(heading, Modifier.weight(1f).padding(start=if(writing) 22.dp else 0.dp).semantics { markHeading() },
                        color=p.muted,fontFamily=song(),fontSize=17.sp,lineHeight=24.sp)
                    if(note!=null && writing && newDraft!=null) IconAction("plus","新建文稿",newDraft)
                    if(!writing) Box(Modifier.size(44.dp).clip(CircleShape).gelPress().clickable(role=Role.Button,onClick=open),
                        contentAlignment=Alignment.CenterEnd) { MeanIcon("next",action,Modifier.size(18.dp),p.muted) }
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role=Role.Button,onClickLabel=action,onClick=open)
                    .padding(end=6.dp)) {
                    Text(title,fontFamily=song(),fontSize=24.sp,lineHeight=32.sp,color=p.ink,maxLines=2,overflow=TextOverflow.Ellipsis)
                    if(excerpt.isNotBlank()) Text(excerpt,Modifier.padding(top=5.dp),fontFamily=song(),fontSize=15.sp,lineHeight=25.sp,color=p.muted,maxLines=2,overflow=TextOverflow.Ellipsis)
                    else Spacer(Modifier.height(19.dp))
                    Row(Modifier.heightIn(min=39.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                        Text(action,fontSize=13.sp,color=p.muted)
                        MeanIcon("arrow",null,Modifier.size(16.dp),p.ink.copy(alpha=.82f))
                    }
                }
            }
        }
        if (writing) FolioWire(Modifier.offset(x=18.dp,y=(-10).dp).rotate(22f))
    }
}

private fun Modifier.folioPaper(writing: Boolean, p: MeanPalette): Modifier = drawWithCache {
    val tint = if(writing) Color(0xFFE4B876) else Color(0xFF79AEA2)
    val light = Brush.radialGradient(
        listOf(tint.copy(alpha=if(p.dark) .15f else .19f),tint.copy(alpha=.065f),Color.Transparent),
        center=Offset(size.width*.93f,size.height*1.14f),radius=size.width*.83f)
    val fold = 20.dp.toPx()
    val corner = Path().apply {
        moveTo(size.width-fold,size.height)
        quadraticBezierTo(size.width-fold*.51f,size.height-fold*.32f,size.width-fold*.66f,size.height-fold*.67f)
        quadraticBezierTo(size.width-fold*.39f,size.height-fold*.48f,size.width,size.height-fold)
        lineTo(size.width,size.height);close()
    }
    val crease = Brush.linearGradient(listOf(p.ink.copy(alpha=.1f),p.paper.copy(alpha=.85f)),
        Offset(size.width-fold*.7f,size.height-fold*.7f),Offset(size.width,size.height))
    onDrawBehind {
        drawRect(light)
        drawPath(corner,crease)
    }
}

@Composable
private fun FolioWire(modifier: Modifier = Modifier) {
    val p = meanPalette()
    val wire = remember { Path().apply {
        moveTo(2f,13f); lineTo(2f,9f); cubicTo(2f,0f,15.5f,0f,15.5f,9f); lineTo(15.5f,37f)
        cubicTo(15.5f,44.5f,4.25f,44.5f,4.25f,37f); lineTo(4.25f,13f)
        cubicTo(4.25f,8.5f,11f,8.5f,11f,13f); lineTo(11f,33f)
    } }
    Canvas(modifier.size(17.dp,45.dp)) {
        scale(size.width/18f,size.height/48f,Offset.Zero) {
            translate(1f,1.7f) { drawPath(wire,Color.Black.copy(alpha=.16f),style=Stroke(3f,cap=StrokeCap.Round)) }
            drawPath(wire,if(p.dark) p.muted else Color(0xFF73807C),style=Stroke(2.5f,cap=StrokeCap.Round))
            translate(-.3f,-.3f) { drawPath(wire,Color.White.copy(alpha=if(p.dark).44f else .86f),style=Stroke(1f,cap=StrokeCap.Round)) }
        }
    }
}

@Composable
private fun TaskSheet(
    source: Task?, initialDay: LocalDate, initialMinute: Int,
    onCancel: () -> Unit,
    onSave: (LocalDate, Int, String, Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val p = meanPalette()
    val motion = motionEnabled()
    var title by rememberSaveable(source?.id) { mutableStateOf(source?.title.orEmpty()) }
    var minute by rememberSaveable(source?.id) { mutableIntStateOf(initialMinute) }
    var epoch by rememberSaveable(source?.id) { mutableLongStateOf(initialDay.toEpochDay()) }
    val day = LocalDate.ofEpochDay(epoch)
    var confirming by rememberSaveable { mutableStateOf(false) }
    var wheel by rememberSaveable { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    val valid = title.isNotBlank() && !submitted
    val enter = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(motion) {
        if (!motion) enter.snapTo(1f)
        else enter.animateTo(1f, tween(330, easing = CubicBezierEasing(.19f,.78f,.22f,1f)))
    }
    fun submit() {
        if (!valid || submitted) return
        submitted = true
        onSave(day, minute, title.trim(), source?.done ?: false)
    }
    if (confirming && source != null) {
        ConfirmLayer(
            title = "删除待办？",
            detail = "${shortDate(source.day)} ${source.time} 的「${source.title}」将被删除，无法恢复。",
            confirm = "删除",
            onConfirm = onDelete,
            onDismiss = { confirming = false }
        )
        return
    }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val focus = LocalFocusManager.current
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.padding(horizontal=16.dp, vertical=26.dp).widthIn(max=460.dp).fillMaxWidth()
            .graphicsLayer {
                alpha = enter.value
                translationY = (1 - enter.value) * 22.dp.toPx()
                scaleX = .94f + .06f * enter.value
                scaleY = scaleX
                transformOrigin = TransformOrigin(.5f,.85f)
            }) {
            for (layer in 2 downTo 1) {
                Box(Modifier.matchParentSize().padding(horizontal=(layer * 10).dp).graphicsLayer {
                    val progress = enter.value * enter.value
                    translationY = (-9 * layer).dp.toPx() * progress
                    rotationZ = (if (layer == 2) -2.2f else 1.4f) * progress
                    transformOrigin = TransformOrigin(.5f, 0f)
                    scaleY = .9f
                }.background(p.paper,shape).background(p.muted.copy(alpha=.09f*layer),shape).border(1.dp,p.hair,shape))
            }
            Column(Modifier.fillMaxWidth().clip(shape).background(p.paper).border(1.dp,p.hair,shape)
                .verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                    Text(if(source==null) "添加待办" else "编辑待办",Modifier.weight(1f).semantics { markHeading() },
                        fontFamily=song(),fontSize=23.sp,lineHeight=30.sp,color=p.ink)
                    if (source != null) IconAction("trash", "删除待办", { focus.clearFocus(); confirming = true })
                }
                val focusTitle = remember { FocusRequester() }
                BasicTextField(
                    value=title, onValueChange={ if(it.length<=90 || it.length<title.length) title=it },
                    textStyle=TextStyle(fontFamily=song(),fontSize=18.sp,color=p.ink), singleLine=true,
                    modifier=Modifier.fillMaxWidth().focusRequester(focusTitle).clip(RoundedCornerShape(17.dp)).background(p.hair)
                        .semantics { contentDescription="待办内容" }.padding(horizontal=14.dp,vertical=14.dp),
                    keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),
                    keyboardActions=KeyboardActions(onDone={submit()}),
                    cursorBrush=SolidColor(p.sun),
                    decorationBox={ inner ->
                        Box {
                            if(title.isEmpty()) Text("有什么安排？",fontFamily=song(),fontSize=18.sp,color=p.muted)
                            inner()
                        }
                    }
                )
                LaunchedEffect(focusTitle) {
                    if (source == null && !wheel) focusTitle.requestFocus()
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                    IconAction("prev","前一天",{epoch--})
                    Box(Modifier.weight(1f).heightIn(min=44.dp).clip(CircleShape).gelPress()
                        .clickable(onClickLabel="回到今天"){epoch=LocalDate.now().toEpochDay()},contentAlignment=Alignment.Center) {
                        Text("${day.year}年${shortDate(day)}",fontFamily=song(),fontSize=16.sp,color=p.ink)
                    }
                    IconAction("next","后一天",{epoch++})
                }
                Row(Modifier.fillMaxWidth().heightIn(min=46.dp).clip(RoundedCornerShape(16.dp)).background(p.hair)
                    .clickable(role=Role.Button,onClickLabel=if(wheel)"收起时间选择" else "调整时间") {
                        focus.clearFocus();wheel=!wheel
                    }.padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("时间",Modifier.weight(1f),fontSize=16.sp,color=p.muted,fontFamily=song())
                    Text(clockTime(minute),fontFamily=mathFont(),fontSize=21.sp,color=p.ink)
                    Spacer(Modifier.width(7.dp))
                    MeanIcon("next",null,Modifier.size(16.dp).rotate(if(wheel)-90f else 90f),p.muted)
                }
                if(wheel) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        EditorNumberWheel(0..23,minute/60,{hour->minute=hour*60+minute%60},Modifier.weight(1f).semantics{contentDescription="小时"})
                        Text(":",fontFamily=mathFont(),fontSize=25.sp,color=p.muted)
                        EditorNumberWheel(0..59,minute%60,{minutes->minute=minute/60*60+minutes},Modifier.weight(1f).semantics{contentDescription="分钟"})
                    }
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    MeanButton("取消",onCancel,Modifier.weight(1f),primary=false)
                    MeanButton(if (source==null) "添加" else "保存",::submit,Modifier.weight(1f),enabled=valid)
                }
            }
        }
    }
}

package dev.mean.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val readerDate = DateTimeFormatter.ofPattern("yyyy.MM.dd").withZone(ZoneId.systemDefault())
private data class ReaderSection(val title: String, val start: Int)
private data class MarginMemo(val start: Int, val end: Int, val body: String)

// Offsets are in the unmodified UTF-16 string passed to BasicTextField, including CRLFs.
private fun readerSections(body: String): List<ReaderSection> {
    val headings = mutableListOf<ReaderSection>()
    val blocks = mutableListOf<ReaderSection>()
    val heading = Regex("^(?:#{1,6}\\s+|第[一二三四五六七八九十百千零〇两0-9]+[章节卷部回])")
    var offset = 0
    var newBlock = true
    for (line in body.splitToSequence('\n')) {
        val title = line.trim()
        if (title.isNotEmpty()) {
            val section = ReaderSection(title.take(40), offset)
            if (newBlock) blocks += section
            if (heading.containsMatchIn(title)) headings += section
        }
        newBlock = title.isEmpty()
        offset += line.length + 1
    }
    if (headings.isEmpty()) return blocks
    if (blocks.firstOrNull()?.start != headings.first().start) headings.add(0, ReaderSection("开篇", 0))
    return headings
}

@Composable
private fun ReaderRibbon(starred: Boolean, onStar: () -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val reach by animateFloatAsState(
        if (starred) 1f else .76f, tween(if (motionEnabled()) 250 else 0), label = "bookmark length"
    )
    val name = if (starred) "取消收藏" else "收藏笔记"
    Box(
        modifier.size(46.dp, 48.dp).gelPress().clickable(role = Role.Button, onClickLabel = name, onClick = onStar)
            .semantics { contentDescription = name; stateDescription = if (starred) "已收藏" else "未收藏" },
        contentAlignment = Alignment.TopCenter
    ) {
        Canvas(Modifier.size(23.dp, 40.dp)) {
            val h = size.height * reach
            val path = Path().apply {
                moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, h)
                lineTo(size.width / 2, h - 7.dp.toPx()); lineTo(0f, h); close()
            }
            drawPath(path, if (starred) p.sun else lerp(p.paper, p.muted, .17f))
            drawPath(path, if (starred) p.sun else p.muted.copy(alpha = .55f), style = Stroke(1.dp.toPx()))
            if (starred) drawLine(p.paper, Offset(size.width * .25f, h * .23f), Offset(size.width * .75f, h * .23f), 1.5.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun ReadingRuler(scroll: ScrollState, markers: List<Float>, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Job?>(null) }
    val max = scroll.maxValue
    if (max <= 0 || max == Int.MAX_VALUE) return
    val value = (scroll.value.toFloat() / max).coerceIn(0f, 1f)
    val label = "${(value * 100).roundToInt()}%"
    fun seek(fraction: Float) {
        pending?.cancel()
        pending = scope.launch { scroll.scrollTo((fraction.coerceIn(0f, 1f) * max).roundToInt()) }
    }
    val latestSeek by rememberUpdatedState<(Float) -> Unit>({ seek(it) })
    Row(modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(
            Modifier.weight(1f).height(48.dp)
                .semantics {
                    contentDescription = "阅读进度"
                    progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                    setProgress { seek(it); true }
                }
                .pointerInput(Unit) {
                    detectTapGestures { latestSeek(it.x / size.width.coerceAtLeast(1)) }
                }
                .pointerInput(scroll) {
                    var start = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { start = scroll.value.toFloat() / scroll.maxValue.coerceAtLeast(1) },
                        onDragCancel = { latestSeek(start) }
                    ) { change, _ ->
                        change.consume()
                        latestSeek(change.position.x / size.width.coerceAtLeast(1))
                    }
                }
        ) {
            val x = value * size.width
            val count = (size.width / 7.dp.toPx()).roundToInt().coerceIn(8, 120)
            for (i in 0..count) {
                val dx = size.width * i / count
                val h = if (i % 5 == 0) 7.dp.toPx() else 4.dp.toPx()
                drawLine(if (dx < x) p.green else p.muted.copy(alpha = .4f), Offset(dx, center.y - h), Offset(dx, center.y + h), 1.5.dp.toPx(), StrokeCap.Round)
            }
            markers.forEach { drawCircle(p.sun, 2.dp.toPx(), Offset(size.width * it, center.y - 11.dp.toPx())) }
            drawLine(p.ink, Offset(x, center.y - 11.dp.toPx()), Offset(x, center.y + 11.dp.toPx()), 5.dp.toPx(), StrokeCap.Round)
        }
        Spacer(Modifier.width(15.dp))
        Text(label, color = p.ink, fontFamily = mathFont(), fontSize = 16.sp, modifier = Modifier.widthIn(min = 43.dp))
    }
}

/** Full, bounded reading surface. The host owns the record, navigation and favorite state. */
@Composable
fun ReadingPaper(
    note: Note,
    fontSize: Int,
    onStar: () -> Unit,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    key(note.id) {
        val p = meanPalette()
        val scope = rememberCoroutineScope()
        val motion = motionEnabled()
        val scroll = rememberScrollState()
        var immersive by rememberSaveable { mutableStateOf(false) }
        var settings by rememberSaveable { mutableStateOf(false) }
        var outline by remember { mutableStateOf(false) }
        var face by rememberSaveable { mutableIntStateOf(0) }
        var tint by rememberSaveable { mutableIntStateOf(0) }
        var spacing by rememberSaveable { mutableIntStateOf(1) }
        var points by rememberSaveable(fontSize) { mutableIntStateOf(fontSize.coerceIn(14, 32)) }
        val paper = when (tint) {
            1 -> lerp(p.paper, p.green, if (p.dark) .13f else .09f)
            2 -> lerp(p.paper, p.sun, if (p.dark) .12f else .08f)
            else -> p.paper
        }
        val sections = remember(note.body) { readerSections(note.body) }
        var layout by remember(note.body) { mutableStateOf<TextLayoutResult?>(null) }
        var bodyTop by remember { mutableIntStateOf(0) }
        var selection by remember(note.body) { mutableStateOf(TextRange.Zero) }
        val memos = remember(note.body) { mutableStateListOf<MarginMemo>() }
        var editing by remember(note.body) { mutableStateOf<MarginMemo?>(null) }
        val clipboard = LocalClipboardManager.current
        val annotated = buildAnnotatedString {
            append(note.body)
            memos.forEach { addStyle(SpanStyle(background = p.sun.copy(alpha = .20f)), it.start, it.end) }
        }
        val range = selection
        val selected = if (range.collapsed) "" else note.body.substring(range.min, range.max)
        fun jump(offset: Int) {
            val textLayout = layout ?: return
            val line = textLayout.getLineForOffset(offset.coerceIn(0, note.body.length))
            val y = (bodyTop + textLayout.getLineTop(line)).roundToInt().coerceIn(0, scroll.maxValue)
            outline = false
            scope.launch { if (motion) scroll.animateScrollTo(y) else scroll.scrollTo(y) }
        }
        fun leave() {
            when {
                editing != null -> editing = null
                outline -> outline = false
                settings -> settings = false
                !selection.collapsed -> selection = TextRange(selection.max)
                immersive -> immersive = false
                else -> onBack()
            }
        }
        BackHandler { leave() }
        Column(modifier.fillMaxSize().background(paper), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 780.dp).fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction("back", "返回", { leave() })
                    Text(if (immersive) note.displayTitle else if(note.id<0) "示例" else "阅读", color = p.ink, fontSize = 18.sp, fontFamily = song(), maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (!immersive) {
                    IconAction("book", "目录与批注", { outline = true })
                    IconAction("settings", "阅读排版", { settings = !settings })
                    IconAction("pen", if(note.id<0) "复制并编辑" else "编辑笔记", onEdit)
                    ReaderRibbon(note.starred, onStar)
                }
                IconAction(if (immersive) "close" else "expand", if (immersive) "退出专注阅读" else "专注阅读", {
                    settings = false; immersive = !immersive
                })
            }
            Column(
                Modifier.widthIn(max = 760.dp).fillMaxWidth().weight(1f).verticalScroll(scroll)
                    .padding(start = 23.dp, end = 23.dp, top = 24.dp, bottom = 72.dp)
            ) {
                sampleCover(note.id)?.let { cover ->
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(cover), null,
                        Modifier.fillMaxWidth().aspectRatio(1.56f).clip(RoundedCornerShape(20.dp)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    Spacer(Modifier.height(22.dp))
                }
                SelectionContainer {
                    Text(note.displayTitle, color = p.ink, fontFamily = song(), fontSize = 32.sp, lineHeight = 44.sp)
                }
                Text("${readerDate.format(Instant.ofEpochMilli(note.updated))}   ·   ${note.body.codePointCount(0, note.body.length)} 字",
                    color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 9.dp, bottom = 26.dp))
                if (note.body.isBlank()) {
                    Text("还没有正文", color = p.muted, fontFamily = song(), fontSize = 20.sp)
                    Spacer(Modifier.height(14.dp)); MeanButton("开始写作", onEdit)
                } else {
                    BasicTextField(
                        value = TextFieldValue(annotated, selection),
                        onValueChange = { if (it.text == note.body) selection = it.selection },
                        readOnly = true,
                        modifier = Modifier.fillMaxWidth().onGloballyPositioned { bodyTop = it.positionInParent().y.roundToInt() },
                        textStyle = TextStyle(
                            color = p.ink, fontFamily = if (face == 0) song() else FontFamily.SansSerif,
                            fontSize = points.sp, lineHeight = (points * listOf(1.55f, 1.8f, 2.05f)[spacing]).sp
                        ),
                        cursorBrush = SolidColor(p.ink), onTextLayout = { layout = it }
                    )
                }
                if (memos.isNotEmpty()) {
                    Spacer(Modifier.height(32.dp))
                    Text("页边批注 · 本次阅读", color = p.muted, fontSize = 13.sp)
                    memos.sortedBy { it.start }.forEach { memo ->
                        Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(p.wash)
                            .clickable { editing = memo }.padding(14.dp)) {
                            Text(note.body.substring(memo.start, memo.end), color = p.muted, fontFamily = song(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(memo.body, color = p.ink, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }
            if (selected.isNotBlank()) {
                Row(Modifier.widthIn(max = 740.dp).fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(selected, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    MeanButton("复制", { clipboard.setText(AnnotatedString(selected)); selection = TextRange(range.max) }, primary = false)
                    Spacer(Modifier.width(6.dp))
                    MeanButton("批注", { editing = memos.find { it.start == range.min && it.end == range.max } ?: MarginMemo(range.min, range.max, "") })
                    IconAction("close", "取消选择", { selection = TextRange(range.max) })
                }
            }
            val marks = remember(layout, sections, bodyTop, scroll.maxValue) {
                val lines = layout
                if (lines == null || scroll.maxValue <= 0) emptyList() else sections.take(100).map { part ->
                    ((bodyTop + lines.getLineTop(lines.getLineForOffset(part.start))) / scroll.maxValue).coerceIn(0f, 1f)
                }.distinct()
            }
            ReadingRuler(scroll, marks, Modifier.widthIn(max = 760.dp))
        }
        if (settings) {
            Dialog(onDismissRequest = { settings = false }) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(paper).verticalScroll(rememberScrollState()).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("阅读排版", fontFamily = song(), fontSize = 24.sp, color = p.ink, modifier = Modifier.weight(1f))
                        IconAction("close", "关闭排版", { settings = false })
                    }
                    Text(note.body.trim().take(66).ifBlank { note.displayTitle }, color = p.ink,
                        fontFamily = if (face == 0) song() else FontFamily.SansSerif, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        fontSize = points.sp, lineHeight = (points * listOf(1.55f, 1.8f, 2.05f)[spacing]).sp)
                    Segment(listOf("宋体", "黑体"), face, { face = it }, Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("字号  $points", color = p.ink, modifier = Modifier.weight(1f))
                        MeanButton("小", { points-- }, primary = false, enabled = points > 14)
                        Spacer(Modifier.width(8.dp)); MeanButton("大", { points++ }, primary = false, enabled = points < 32)
                    }
                    Segment(listOf("紧凑", "标准", "舒展"), spacing, { spacing = it }, Modifier.fillMaxWidth())
                    Segment(listOf("素纸", "竹青", "暖杏"), tint, { tint = it }, Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MeanButton("还原", { points = fontSize.coerceIn(14, 32); face = 0; tint = 0; spacing = 1 }, Modifier.weight(1f), primary = false)
                        MeanButton("完成", { settings = false }, Modifier.weight(1f))
                    }
                }
            }
        }
        if (outline) {
            Dialog(onDismissRequest = { outline = false }) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(paper).padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("目录与批注", color = p.ink, fontFamily = song(), fontSize = 24.sp, modifier = Modifier.weight(1f))
                        IconAction("close", "关闭目录", { outline = false })
                    }
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        Text("回到开头", color = p.green, modifier = Modifier.fillMaxWidth().clickable {
                            outline = false; scope.launch { scroll.scrollTo(0) }
                        }.padding(vertical = 13.dp))
                        memos.forEach { memo ->
                            Text("批注 · ${memo.body}", color = p.sun, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().clickable { jump(memo.start) }.padding(vertical = 12.dp))
                        }
                        sections.forEachIndexed { i, section ->
                            Text("${i + 1}　${section.title}", color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().clickable { jump(section.start) }.padding(vertical = 13.dp))
                        }
                    }
                }
            }
        }
        editing?.let { memo ->
            var draft by remember(memo) { mutableStateOf(memo.body) }
            AlertDialog(
                onDismissRequest = { editing = null }, containerColor = paper,
                title = { Text("本次阅读的批注", color = p.ink, fontFamily = song()) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(note.body.substring(memo.start, memo.end), color = p.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        OutlinedTextField(draft, { draft = it }, label = { Text("写下想法") }, minLines = 2, maxLines = 5)
                        Text("退出阅读后清空，原文保持不变。", color = p.muted, fontSize = 13.sp)
                        if (memo in memos) MeanButton("移除批注", { memos.remove(memo); editing = null }, primary = false)
                    }
                },
                dismissButton = { MeanButton("取消", { editing = null }, primary = false) },
                confirmButton = { MeanButton("记下", {
                    memos.remove(memo); memos.add(memo.copy(body = draft.trim())); selection = TextRange(memo.end); editing = null
                }, enabled = draft.isNotBlank()) }
            )
        }
    }
}

/** Intended for an existing LazyColumn item. No nested vertical scrolling. */
@Composable
fun NoteShelf(
    notes: List<Note>,
    onOpen: (Note) -> Unit,
    onStar: (Note) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = meanPalette()
    var style by rememberSaveable { mutableIntStateOf(0) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var ids by remember { mutableStateOf(emptySet<Long>()) }
    val picked = notes.filter { it.id in ids }
    val remove = picked.isNotEmpty() && picked.all { it.starred }
    fun cancel() { ids = emptySet(); selecting = false }
    BackHandler(enabled = selecting) { cancel() }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (notes.isEmpty()) {
            Glass(Modifier.fillMaxWidth()) {
                PaperScene(0, Modifier.fillMaxWidth().height(112.dp))
                Text("这里还没有笔记", color = p.muted, fontFamily = song(), fontSize = 18.sp, modifier = Modifier.padding(18.dp))
            }
            return@Column
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Segment(listOf("纸片", "列表", "卡片"), style, { style = it }, Modifier.weight(1f))
            MeanButton(if (selecting) "取消" else "选择", { if (selecting) cancel() else selecting = true }, primary = false)
        }
        if (selecting) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("已选 ${picked.size}", color = p.muted, fontSize = 14.sp)
                MeanButton(if (picked.size == notes.size) "取消全选" else "全选", {
                    ids = if (picked.size == notes.size) emptySet() else notes.map { it.id }.toSet()
                }, primary = false)
                MeanButton(if (remove) "取消收藏" else "加入收藏", {
                    val targets = picked.filter { it.starred == remove }
                    cancel(); targets.forEach(onStar)
                }, enabled = picked.isNotEmpty())
            }
        }
        val open: (Note) -> Unit = { n ->
            if (selecting) {
                ids = if (n.id in ids) ids - n.id else ids + n.id
            } else onOpen(n)
        }
        if (style == 0) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 5.dp, vertical = 9.dp)) {
                items(notes, key = { it.id }) { note ->
                    ShelfLeaf(note, style, selecting, note.id in ids, { open(note) }, { onStar(note) }, Modifier.width(194.dp).height(230.dp))
                }
            }
        } else if (style == 1) {
            notes.forEach { note -> key(note.id) {
                ShelfLeaf(note, style, selecting, note.id in ids, { open(note) }, { onStar(note) }, Modifier.fillMaxWidth())
            } }
        } else {
            notes.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { note -> key(note.id) {
                        ShelfLeaf(note, style, selecting, note.id in ids, { open(note) }, { onStar(note) }, Modifier.weight(1f))
                    } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ShelfLeaf(note: Note, style: Int, selecting: Boolean, picked: Boolean, open: () -> Unit, star: () -> Unit, modifier: Modifier) {
    val p = meanPalette()
    val shape = RoundedCornerShape(if (style == 1) 16.dp else 22.dp)
    val hue = if (note.id % 2L == 0L) p.green else p.sun
    val paper = lerp(p.paper, hue, if (style == 0) .11f else .035f)
    val name = if (selecting) (if (picked) "取消选择" else "选择") else "打开笔记"
    val excerpt = note.body.trim().replace('\n', ' ').take(200)
    Box(modifier.clip(shape).background(paper).border(if (picked) 2.dp else 1.dp, if (picked) p.ink else p.hair, shape)
        .gelPress().clickable(onClickLabel = name, role = Role.Button, onClick = open)
        .semantics { if (selecting) stateDescription = if (picked) "已选" else "未选" }) {
        Column(Modifier.fillMaxWidth()) {
            if (style == 0) PaperScene((note.id % 3).toInt(), Modifier.fillMaxWidth().height(70.dp))
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (style == 2) Spacer(Modifier.height(22.dp))
                Text(note.displayTitle, modifier = Modifier.padding(end = if (style == 1) 34.dp else 0.dp), color = p.ink,
                    fontFamily = song(), fontSize = 20.sp, lineHeight = 27.sp, maxLines = if (style == 1) 1 else 2, overflow = TextOverflow.Ellipsis)
                if (excerpt.isNotEmpty()) Text(excerpt, color = p.muted, fontSize = 15.sp, fontFamily = song(), lineHeight = 23.sp,
                    maxLines = when (style) { 0 -> 2; 1 -> 1; else -> 4 }, overflow = TextOverflow.Ellipsis)
                Text(readerDate.format(Instant.ofEpochMilli(note.updated)), fontFamily = mathFont(), fontSize = 13.sp, color = p.muted)
            }
        }
        if (selecting) {
            Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(26.dp).clip(CircleShape).background(if (picked) p.ink else p.paper)
                .border(1.dp, p.muted, CircleShape), contentAlignment = Alignment.Center) {
                if (picked) MeanIcon("check", null, Modifier.size(17.dp), p.milk)
            }
        } else ReaderRibbon(note.starred, star, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun PaperScene(index: Int, modifier: Modifier = Modifier) {
    val p = meanPalette()
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val phase = Math.floorMod(index, 3)
        val key = listOf(p.green, p.blue, p.sun)[phase]
        drawRect(Brush.verticalGradient(listOf(lerp(p.paper, key, .26f), p.paper)))
        val sunX = w * listOf(.73f, .28f, .56f)[phase]
        drawCircle(p.sun.copy(alpha = .8f), h * .11f, Offset(sunX, h * .31f))
        for (level in 0..2) {
            val ridge = Path().apply {
                moveTo(0f, h)
                val base = .45f + level * .13f
                lineTo(0f, h * base)
                for (i in 0..10) {
                    val delta = ((i * 7 + phase * 3 + level * 4) % 9) * .018f
                    lineTo(w * i / 10, h * (base - delta + (if (i in 4..6) .12f else 0f)))
                }
                lineTo(w, h); close()
            }
            drawPath(ridge, lerp(p.paper, key, .22f + .17f * level))
        }
        drawRect(lerp(p.paper, key, .17f), Offset(0f, h * .73f), androidx.compose.ui.geometry.Size(w, h * .27f))
        for (i in 0..5) {
            val y = h * (.76f + i * .037f); val half = w * (.045f - i * .005f)
            drawLine(p.paper, Offset(sunX - half, y), Offset(sunX + half, y), 1.dp.toPx(), StrokeCap.Round)
        }
        val gull = Path().apply {
            moveTo(w * .39f, h * .23f)
            quadraticBezierTo(w * .415f, h * .21f, w * .43f, h * .26f)
            quadraticBezierTo(w * .452f, h * .20f, w * .47f, h * .21f)
        }
        drawPath(gull, p.ink.copy(alpha = .7f), style = Stroke(1.3.dp.toPx(), cap = StrokeCap.Round))
    }
}

private data class ReaderPlate(val name: String, val passage: String, val question: String, val answer: String)

private val plates = listOf(
    ReaderPlate("苇岸", "渡船靠岸时，芦苇也跟着点了一次头。", "哪一个动作让芦苇像人一样？", "点头。把人的动作写给芦苇，是拟人。"),
    ReaderPlate("远岫", "暮色把群山叠成一封没有寄出的信。", "这里把什么比作了信？", "层层叠叠的群山。暮色让它们像折起的信纸。"),
    ReaderPlate("余晖", "水面只剩一线金光，岸边的灯却一盏盏亮了。", "一句话里，哪两处光线此消彼长？", "水上的余晖逐渐消失，岸边的灯火陆续亮起。")
)

/** Lab state is deliberately isolated from the user's note shelf. */
@Composable
fun ReaderSamples() {
    val p = meanPalette()
    var index by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableStateOf(false) }
    var marked by rememberSaveable { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    var viewer by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val current = plates[index]
    fun turn(to: Int) {
        index = Math.floorMod(to, plates.size)
        selected = false; marked = false; copied = false
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("翻页与摘录", color = p.ink, fontSize = 23.sp, fontFamily = song())
        ReaderStack(index, { turn(it) }, { viewer = true })
        Glass(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("摘自《${current.name}》", color = p.muted, fontSize = 13.sp)
                SelectionContainer {
                    Text(current.passage, fontFamily = song(), fontSize = 19.sp, lineHeight = 31.sp, color = p.ink,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (marked) p.sun.copy(alpha = .18f) else Color.Transparent).padding(5.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeanButton(if (marked) "取消标记" else "标记", { marked = !marked }, Modifier.weight(1f), primary = false)
                    MeanButton(if (copied) "已复制" else "复制摘录", {
                        clipboard.setText(AnnotatedString("${current.passage}\n——《${current.name}》")); copied = true
                    }, Modifier.weight(1f))
                }
            }
        }
        Text("知识翻转卡", color = p.ink, fontSize = 23.sp, fontFamily = song())
        val angle by animateFloatAsState(if (selected) 180f else 0f, tween(if (motionEnabled()) 390 else 0), label = "review flip")
        val answerSide = angle >= 90f
        Column(Modifier.fillMaxWidth().graphicsLayer {
            cameraDistance = 14 * density
            rotationY = if (answerSide) angle - 180f else angle
        }.clip(RoundedCornerShape(24.dp)).background(if (answerSide) lerp(p.paper, p.green, .11f) else p.paper)
            .gelPress().clickable(role = Role.Button, onClickLabel = if (selected) "查看问题" else "查看答案") { selected = !selected }
            .padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (answerSide) "答" else "问", color = p.muted, fontFamily = song(), fontSize = 23.sp)
            Box(Modifier.heightIn(min = 105.dp), contentAlignment = Alignment.Center) {
                Text(if (answerSide) current.answer else current.question, color = p.ink, fontSize = 20.sp, lineHeight = 32.sp, fontFamily = song())
            }
            Text(if (answerSide) "轻点回到问题" else "轻点查看答案", color = p.muted, fontSize = 13.sp)
        }
        Text("收藏夹与分类", color = p.ink, fontSize = 23.sp, fontFamily = song())
        ReaderFolder(index, { turn(it) }, { viewer = true })
    }
    if (viewer) {
        Dialog(onDismissRequest = { viewer = false }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(p.paper).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(current.name, color = p.ink, fontSize = 24.sp, fontFamily = song(), modifier = Modifier.weight(1f))
                    IconAction("close", "关闭预览", { viewer = false })
                }
                Box(Modifier.weight(1f, fill = false)) {
                    key(index) { ReaderIllustration(index) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconAction("prev", "上一幅", { turn(index - 1) })
                    Text("${index + 1} / ${plates.size}", color = p.muted, fontFamily = mathFont(), fontSize = 16.sp)
                    IconAction("next", "下一幅", { turn(index + 1) })
                }
                SelectionContainer { Text(current.passage, color = p.ink, fontFamily = song(), fontSize = 17.sp, lineHeight = 27.sp) }
            }
        }
    }
}

@Composable
private fun ReaderStack(index: Int, onTurn: (Int) -> Unit, onOpen: () -> Unit) {
    val p = meanPalette()
    val moving = motionEnabled()
    var distance by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val latestTurn by rememberUpdatedState(onTurn)
    val tilt by animateFloatAsState(if (moving) distance else 0f, tween(if (dragging || !moving) 0 else 220), label = "page hinge")
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(top = 13.dp, start = 7.dp, end = 7.dp)) {
            val behind = Math.floorMod(index + if (distance > 0f) -1 else 1, plates.size)
            Box(Modifier.matchParentSize().graphicsLayer { rotationZ = -2.6f; translationY = -9.dp.toPx() }
                .clip(RoundedCornerShape(22.dp)).background(lerp(p.paper, p.sun, .15f)))
            Box(Modifier.matchParentSize().graphicsLayer { rotationZ = 1.6f; translationY = -5.dp.toPx() }
                .clip(RoundedCornerShape(22.dp)).background(lerp(p.paper, p.green, .14f)), contentAlignment = Alignment.Center) {
                Text(plates[behind].name, color = p.ink, fontFamily = song(), fontSize = 24.sp)
            }
            Column(Modifier.fillMaxWidth().graphicsLayer {
                transformOrigin = TransformOrigin(if (tilt <= 0f) 0f else 1f, .5f)
                cameraDistance = 14 * density
                rotationY = tilt * 78f
            }.clip(RoundedCornerShape(22.dp)).background(p.paper)
                .pointerInput(index) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragging = true },
                        onDragCancel = { dragging = false; distance = 0f },
                        onDragEnd = {
                            val step = if (distance < -.27f) 1 else if (distance > .27f) -1 else 0
                            dragging = false; distance = 0f
                            if (step != 0) latestTurn(index + step)
                        }
                    ) { change, dx ->
                        change.consume(); distance = (distance + dx / size.width.coerceAtLeast(1)).coerceIn(-1f, 1f)
                    }
                }.clickable(role = Role.Button, onClickLabel = "预览插画与原文", onClick = onOpen)) {
                PaperScene(index, Modifier.fillMaxWidth().height(152.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(plates[index].name, color = p.ink, fontSize = 24.sp, fontFamily = song(), modifier = Modifier.weight(1f))
                    MeanIcon("expand", "预览插画")
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconAction("prev", "上一页", { onTurn(index - 1) })
            Text("${index + 1} / ${plates.size}", color = p.muted, fontSize = 17.sp, fontFamily = mathFont())
            IconAction("next", "下一页", { onTurn(index + 1) })
        }
    }
}

@Composable
private fun ReaderIllustration(index: Int) {
    val p = meanPalette()
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    fun toggle() { zoom = if (zoom > 1f) 1f else 2.2f; pan = Offset.Zero }
    Box(Modifier.fillMaxWidth().heightIn(min = 94.dp, max = 370.dp).aspectRatio(.97f).clip(RoundedCornerShape(17.dp))
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { toggle() }) }
        .pointerInput(Unit) {
            detectTransformGestures { centroid, delta, factor, _ ->
                val z = (zoom * factor).coerceIn(1f, 4f)
                val center = Offset(size.width / 2f, size.height / 2f)
                val shift = pan + delta + (centroid - center - pan) * (1f - z / zoom)
                val maxX = center.x * (z - 1f); val maxY = center.y * (z - 1f)
                pan = Offset(shift.x.coerceIn(-maxX, maxX), shift.y.coerceIn(-maxY, maxY)); zoom = z
            }
        }) {
        PaperScene(index, Modifier.matchParentSize().graphicsLayer {
            scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y
        }.semantics { contentDescription = "${plates[index].name}，山与水的插画" })
        Text(if (zoom > 1f) "还原" else "放大", color = p.ink, fontSize = 14.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(9.dp).clip(CircleShape).background(p.paper.copy(alpha = .91f))
                .clickable(role = Role.Button) { toggle() }.padding(horizontal = 16.dp, vertical = 12.dp))
    }
}

@Composable
private fun ReaderFolder(index: Int, onTurn: (Int) -> Unit, onOpen: () -> Unit) {
    val p = meanPalette()
    val moving = motionEnabled()
    var expanded by rememberSaveable { mutableStateOf(false) }
    val spread by animateFloatAsState(if (expanded) 1f else 0f, tween(if (moving) 320 else 0), label = "folder fan")
    val labels = listOf("风景", "摘录", "待读")
    val categories = remember { mutableStateListOf(0, 1, 2) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    var destination by remember { mutableIntStateOf(-1) }
    var width by remember { mutableIntStateOf(1) }
    Glass(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).gelPress().clickable(role = Role.Button) { expanded = !expanded }
                .padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                MeanIcon("folder", null); Spacer(Modifier.width(8.dp))
                Text("湖边来信 · 3 幅", color = p.ink, fontFamily = song(), fontSize = 19.sp, modifier = Modifier.weight(1f))
                Text(if (expanded) "收起" else "展开", color = p.muted, fontSize = 14.sp)
            }
            Box(Modifier.fillMaxWidth().height(110.dp).onSizeChanged { width = it.width }, contentAlignment = Alignment.Center) {
                for (i in plates.indices.sortedBy { it == index }) {
                    key(i) {
                        val tilt = i - 1
                        Column(Modifier.fillMaxWidth(.31f).graphicsLayer {
                            translationX = tilt * width * (.046f + .29f * spread)
                            translationY = if (i == index && expanded) -6.dp.toPx() else 0f
                            rotationZ = tilt * (9f - 9f * spread)
                        }.clip(RoundedCornerShape(13.dp)).background(p.paper)
                            .border(if (i == index) 2.dp else 1.dp, if (i == index) p.ink else p.hair, RoundedCornerShape(13.dp))
                            .clickable(role = Role.Button) { if (!expanded) expanded = true else if (index == i) onOpen() else onTurn(i) }
                            .padding(5.dp)) {
                            PaperScene(i, Modifier.fillMaxWidth().height(57.dp).clip(RoundedCornerShape(9.dp)))
                            Text(plates[i].name, fontFamily = song(), color = p.ink, fontSize = 15.sp, modifier = Modifier.padding(4.dp))
                        }
                    }
                }
            }
            if (expanded) {
                Text("拖动标签归类，也可直接点选。", fontSize = 13.sp, color = p.muted)
                Box(Modifier.fillMaxWidth().height(46.dp), contentAlignment = Alignment.Center) {
                    val chosen = categories[index]
                    Text("${plates[index].name} · ${labels[chosen]}", color = p.milk, fontSize = 14.sp,
                        modifier = Modifier.graphicsLayer {
                            if (moving) { translationX = drag.x; translationY = drag.y }
                        }.clip(CircleShape).background(p.ink).pointerInput(index, width) {
                            val rowStep = 56.dp.toPx()
                            detectDragGestures(
                                onDragCancel = { drag = Offset.Zero; destination = -1 },
                                onDragEnd = {
                                    if (destination in labels.indices) categories[index] = destination
                                    drag = Offset.Zero; destination = -1
                                }
                            ) { change, amount ->
                                change.consume(); drag += amount
                                val x = drag.x + width / 2f
                                destination = if (abs(drag.y - rowStep) <= 27.dp.toPx() && x in 0f..width.toFloat())
                                    (x / width.coerceAtLeast(1) * 3).toInt().coerceIn(0, 2) else -1
                            }
                        }.padding(horizontal = 15.dp, vertical = 12.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    labels.forEachIndexed { i, label ->
                        val chosen = categories[index] == i
                        Box(Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(17.dp))
                            .background(if (destination == i) p.green else if (chosen) p.ink else p.wash)
                            .gelPress().clickable(role = Role.Button) { categories[index] = i }
                            .semantics { stateDescription = if (chosen) "已归入" else "未归入" }, contentAlignment = Alignment.Center) {
                            Text(label, fontSize = 14.sp, color = if (chosen || destination == i) p.milk else p.ink)
                        }
                    }
                }
            }
        }
    }
}

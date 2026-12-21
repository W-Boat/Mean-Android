package dev.mean.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.provider.OpenableColumns
import android.view.DragEvent
import android.view.Gravity
import android.widget.TextView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private fun letters(text: String): Int {
    var count = 0
    var i = 0
    while (i < text.length) {
        val c = text.codePointAt(i)
        if (!Character.isWhitespace(c)) count++
        i += Character.charCount(c)
    }
    return count
}

private fun atEnd(text: String) = TextFieldValue(text, TextRange(text.length))

/** 025–026. Suggestions are derived solely from the supplied local titles. */
@Composable
fun ManuscriptSearch(options: List<String>, onChoose: (String) -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    var expanded by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val focus = remember { FocusRequester() }
    val matches = remember(options, query.text) { options.filter { it.contains(query.text.trim(), ignoreCase = true) }.take(5) }
    fun choose(value: String) { query = atEnd(value); expanded = false; onChoose(value) }
    BackHandler(enabled = expanded) { expanded = false }
    Glass(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction("search", "查找文稿", { expanded = true })
            if (expanded) {
                BasicTextField(query, { query = it }, Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "查找文稿" },
                    singleLine = true, textStyle = TextStyle(color = p.ink, fontSize = 16.sp), cursorBrush = SolidColor(p.ink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { if (query.composition == null && query.text.isNotBlank()) choose(query.text.trim()) }))
                IconAction("close", if (query.text.isBlank()) "收起搜索" else "清空", {
                    if (query.text.isEmpty()) expanded = false else query = TextFieldValue()
                })
                LaunchedEffect(Unit) { focus.requestFocus() }
            } else Text(query.text.ifBlank { "查找文稿" }, color = p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).clickable { expanded = true }.padding(vertical = 12.dp))
        }
        if (expanded && query.composition == null) {
            if (matches.isEmpty()) Text("没有匹配的文稿", color = p.muted, modifier = Modifier.padding(16.dp))
            matches.forEach { item ->
                Text(item, fontFamily = song(), fontSize = 18.sp, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().gelPress().clickable { choose(item) }.padding(horizontal = 20.dp, vertical = 12.dp))
            }
        }
    }
}

/** 027. Do not split punctuation while the IME is still composing. */
@Composable
fun ManuscriptTags(tags: List<String>, onTags: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    var entry by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val p = meanPalette()
    fun add(value: TextFieldValue) {
        if (value.composition != null) return
        val names = value.text.split(',', '，', '\n').map { it.trim().trimStart('#') }.filter(String::isNotEmpty)
        if (names.isNotEmpty()) onTags((tags + names).distinct())
        entry = TextFieldValue()
    }
    Column(modifier) {
        InkStrip {
            tags.forEach { tag ->
                key(tag) {
                    Row(Modifier.padding(end = 6.dp).clip(RoundedCornerShape(22.dp)).background(p.wash).padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(tag, fontSize = 14.sp, color = p.ink)
                        IconAction("close", "移除标签 $tag", { onTags(tags - tag) })
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            GrowingInput(entry, { next ->
                entry = next
                if (next.text.lastOrNull()?.let { it == ',' || it == '，' || it == '\n' } == true && next.composition == null) add(next)
            }, "输入标签，逗号分隔", Modifier.weight(1f), 2)
            IconAction("plus", "添加标签", { add(entry) })
        }
    }
}

/** 030. Two empty cells let the first and last values reach the same centre line. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EditorNumberWheel(range: IntRange, value: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (range.isEmpty()) return
    val p = meanPalette()
    val state = rememberLazyListState(initialFirstVisibleItemIndex = value.coerceIn(range) - range.first)
    val latest by rememberUpdatedState(onSelect)
    val selected by rememberUpdatedState(value)
    val scope = rememberCoroutineScope()
    val animate = motionEnabled()
    fun centre(index: Int) {
        scope.launch {
            val target = index.coerceIn(0, range.last - range.first)
            if (animate) state.animateScrollToItem(target) else state.scrollToItem(target)
            if (selected != range.first + target) latest(range.first + target)
        }
    }
    LaunchedEffect(state, range) {
        snapshotFlow { state.isScrollInProgress }.collect { moving ->
            if (!moving) {
                val item = (range.first + state.firstVisibleItemIndex).coerceIn(range)
                if (item != selected) latest(item)
            }
        }
    }
    LaunchedEffect(value, range) {
        if (!state.isScrollInProgress && state.firstVisibleItemIndex != value - range.first) state.scrollToItem(value.coerceIn(range) - range.first)
    }
    Box(modifier.width(98.dp).height(132.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(18.dp)).background(p.wash))
        LazyColumn(Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) false else when (e.key) {
                Key.DirectionUp -> { centre(state.firstVisibleItemIndex - 1); true }
                Key.DirectionDown -> { centre(state.firstVisibleItemIndex + 1); true }
                else -> false
            }
        }.focusable(), state = state, flingBehavior = rememberSnapFlingBehavior(lazyListState = state)) {
            items(range.last - range.first + 3) { index ->
                val number = range.first + index - 1
                val picked = number == value
                Box(Modifier.fillMaxWidth().height(44.dp).clickable(enabled = number in range) { centre(index - 1) },
                    contentAlignment = Alignment.Center) {
                    if (number in range) Text("$number", color = if (picked) p.ink else p.muted, fontFamily = mathFont(), fontSize = if (picked) 23.sp else 18.sp)
                }
            }
        }
    }
}

private fun Context.hostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.hostActivity()
    else -> null
}

private data class TextClip(val name: String, val content: String)

private fun readEditorFile(context: Context, uri: Uri): TextClip {
    require(uri.scheme == "content")
    val resolver = context.contentResolver
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    } ?: "本机文稿"
    val type = resolver.getType(uri).orEmpty()
    require(type.startsWith("text/") || name.endsWith(".md", true) || name.endsWith(".txt", true))
    val bytes = ByteArray(128 * 1024 + 1)
    var total = 0
    resolver.openInputStream(uri)?.use { stream ->
        while (total < bytes.size) {
            val n = stream.read(bytes, total, bytes.size - total)
            if (n <= 0) break
            total += n
        }
    }
    require(total in 1 until bytes.size)
    val data = String(bytes, 0, total, Charsets.UTF_8).removePrefix("\uFEFF").replace("\r\n", "\n")
    require(data.isNotBlank() && '\u0000' !in data && '\uFFFD' !in data)
    return TextClip(name, data)
}

/** 031 / 083. A local preview, never an upload. Drop permissions live only through the read. */
@Composable
fun LocalTextTray(onInsert: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val p = meanPalette()
    val scope = rememberCoroutineScope()
    val clips = remember { mutableStateListOf<TextClip>() }
    var loading by remember { mutableStateOf(false) }
    var hovering by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    fun load(uri: Uri, release: () -> Unit = {}) {
        if (loading) { release(); return }
        error = false; loading = true
        scope.launch {
            try {
                val clip = withContext(Dispatchers.IO) { readEditorFile(context, uri) }
                if (!clips.contains(clip)) clips.add(clip)
            } catch (ex: CancellationException) { throw ex }
            catch (_: Exception) { error = true }
            finally { release(); loading = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) load(uri) }
    Column(modifier.fillMaxWidth()) {
        AndroidView(factory = { TextView(it).apply { gravity = Gravity.CENTER; textSize = 15f; isFocusable = true } },
            modifier = Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(18.dp)).background(if (hovering) p.hair else p.wash),
            update = { node ->
                node.text = when { loading -> "正在读取…"; hovering -> "松开以预览"; else -> "选择或拖入文本文件" }
                node.setTextColor(p.ink.toArgb())
                node.setOnClickListener { if (!loading) picker.launch(arrayOf("text/*", "text/markdown")) }
                node.setOnDragListener { _, event ->
                    when (event.action) {
                        DragEvent.ACTION_DRAG_STARTED -> !loading
                        DragEvent.ACTION_DRAG_ENTERED -> { hovering = true; true }
                        DragEvent.ACTION_DRAG_ENDED, DragEvent.ACTION_DRAG_EXITED -> { hovering = false; true }
                        DragEvent.ACTION_DROP -> {
                            hovering = false
                            val item = event.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)
                            val uri = item?.uri
                            if (uri != null) {
                                val grant = context.hostActivity()?.requestDragAndDropPermissions(event)
                                load(uri) { grant?.release() }
                            } else {
                                val text = item?.text?.toString().orEmpty()
                                if (text.isBlank() || text.length > 131072) error = true else clips.add(TextClip("拖入的文字", text))
                            }
                            true
                        }
                        else -> true
                    }
                }
            })
        Text(if (error) "未能读取，请选择 128 KiB 内的 UTF-8 文本。" else "本机预览 · 仅插入所选文字，原件不变", fontSize = 12.sp,
            color = if (error) p.sun else p.muted, modifier = Modifier.padding(vertical = 8.dp))
        clips.toList().forEach { clip ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(clip.name, fontSize = 14.sp, color = p.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                InkLabel("插入", { onInsert(clip.content) })
                IconAction("close", "移除 ${clip.name}", { clips.remove(clip) })
            }
            FoldedPassage(clip.content)
        }
    }
}

/** 084. The expand button has its own row, outside selectable text. */
@Composable
fun FoldedPassage(text: String, modifier: Modifier = Modifier) {
    var open by remember(text) { mutableStateOf(false) }
    var clipped by remember(text) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Text(text, color = meanPalette().ink, fontFamily = song(), fontSize = 17.sp, lineHeight = 26.sp,
            maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!open) clipped = it.hasVisualOverflow })
        if (open || clipped) InkLabel(if (open) "收起" else "展开全文 · ${letters(text)} 字", { open = !open })
    }
}

/** 032 / 087. No microphone access and no background transcription. */
@Composable
fun OfflinePhrase(onInsert: (String) -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val phrases = listOf("帮我梳理这段文字的主线。", "保留原意，把它改成更自然的口吻。", "整理成三条可以执行的建议。")
    var index by rememberSaveable { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    val phase = if (playing && motionEnabled()) {
        val cycle = rememberInfiniteTransition(label = "sample")
        cycle.animateFloat(0f, 6.283185f, infiniteRepeatable(tween(1050, easing = LinearEasing)), label = "wave").value
    } else 0f
    LaunchedEffect(playing) { if (playing) { delay(2800); playing = false } }
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkLabel(if (playing) "暂停示例" else "示例声波", { playing = !playing })
            Canvas(Modifier.weight(1f).height(34.dp)) {
                for (i in 0..17) {
                    val x = (i + .5f) * size.width / 18
                    val h = (3f + 10f * kotlin.math.abs(kotlin.math.sin(i * .69f + phase))).dp.toPx()
                    drawLine(if (playing) p.green else p.muted, Offset(x, center.y - h), Offset(x, center.y + h), 2.dp.toPx())
                }
            }
        }
        Text(phrases[index], color = p.ink, fontFamily = song(), fontSize = 18.sp, modifier = Modifier.padding(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("不使用麦克风", color = p.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            InkLabel("换一句", { index = (index + 1) % phrases.size })
            InkLabel("插入", { onInsert(phrases[index]) }, active = true)
        }
    }
}
/** 085. Source material is supplied by the host, and is inserted only after confirmation. */
@Composable
fun QuoteChooser(sources: List<String>, onInsert: (String) -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    var selected by remember(sources) { mutableStateOf(emptySet<Int>()) }
    Column(modifier.fillMaxWidth()) {
        if (sources.isEmpty()) Text("选中输入框中的一句话，或先存一份草稿。", color = p.muted, fontSize = 14.sp)
        sources.forEachIndexed { i, item ->
            MeanToggle(i in selected, item.take(42).replace('\n', ' ')) { yes -> selected = if (yes) selected + i else selected - i }
        }
        if (sources.isNotEmpty()) MeanButton("插入引用 · ${selected.size}", {
            val quotes = sources.filterIndexed { i, _ -> i in selected }.joinToString("\n\n") { source ->
                source.lines().joinToString("\n") { "> $it" }
            }
            onInsert(quotes + "\n\n")
        }, enabled = selected.isNotEmpty())
    }
}

/** 086. Commands only edit the draft. */
@Composable
fun PromptCommands(onInsert: (String) -> Unit, modifier: Modifier = Modifier) {
    val options = listOf("提炼" to "提炼这段话的核心观点，保留重要数字。", "润色" to "请保留我的语气，删去重复表达。",
        "续写" to "沿用前文的叙述视角，续写下一段。", "提纲" to "根据下面的材料列一份分层提纲。",
        "复习" to "把关键概念整理成一问一答的复习卡。")
    Column(modifier.fillMaxWidth()) {
        options.forEach { (label, command) ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).gelPress().clickable { onInsert(command) }
                .padding(horizontal = 8.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("/$label", color = meanPalette().ink, fontSize = 15.sp, modifier = Modifier.width(63.dp))
                Text(command, fontSize = 13.sp, color = meanPalette().muted, modifier = Modifier.weight(1f))
            }
        }
    }
}

private data class PromptEntry(val value: TextFieldValue, val queued: Boolean)

/** 088. Local, session-only queue. Picking an item swaps the current draft back into the tray. */
@Composable
private fun DraftTray(entries: List<PromptEntry>, canStore: Boolean, onStore: (Boolean) -> Unit,
                      onPick: (Int) -> Unit, onRemove: (Int) -> Unit) {
    val p = meanPalette()
    Row(verticalAlignment = Alignment.CenterVertically) {
        InkLabel("存为草稿", { onStore(false) }, canStore)
        InkLabel("加入待发", { onStore(true) }, canStore)
    }
    Text("仅本次对话保留，取回后手动发送。", fontSize = 12.sp, color = p.muted, modifier = Modifier.padding(horizontal = 8.dp))
    entries.forEachIndexed { index, entry ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (entry.queued) "待发" else "草稿", fontSize = 12.sp, color = if (entry.queued) p.green else p.muted,
                modifier = Modifier.padding(horizontal = 8.dp))
            Text(entry.value.text, color = p.ink, fontFamily = song(), fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).gelPress().clickable { onPick(index) }.padding(vertical = 12.dp))
            InkLabel("取回", { onPick(index) })
            IconAction("close", "移除第 ${index + 1} 条", { onRemove(index) })
        }
    }
}

private enum class PromptPane(val title: String) {
    Closed(""), Add("添加内容"), Mode("消息模式"), Effort("回答详略"), Search("本地查找"),
    Commands("写作指令"), Files("文本附件"), Paste("粘贴预览"), Quotes("引用"), Phrase("离线试句"), Tray("草稿与待发")
}

private val penPaths = mapOf(
    "picture" to "M4,5 H20 V19 H4 Z M4,15 L8,10 L13,16 L16,13 L20,17 M16,9 H16.2",
    "focus" to "M4,9 V5 Q4,4 5,4 H9 M15,4 H19 Q20,4 20,5 V9 M4,15 V19 Q4,20 5,20 H9 M15,20 H19 Q20,20 20,19 V15 M8,12 H16",
    "shrink" to "M9,4 V9 H4 M15,4 V9 H20 M9,20 V15 H4 M15,20 V15 H20",
    "done" to "M16.5,5 A9,9 0,1 0,21 13 M8,11 L12,15 L21,5",
    "copy" to "M9,9 H21 V21 H9 Z M5,15 H3 V3 H15 V5",
    "quote" to "M10,6 Q4,7 4,14 V17 H10 V11 H5 M20,6 Q14,7 14,14 V17 H20 V11 H15",
    "code" to "M7,7 L2,12 L7,17 M17,7 L22,12 L17,17 M14,4 L10,20",
    "bold" to "M6,5 H13 A3.5,3.5 0,0 1,13 12 H8 M8,5 V19 M6,19 H14 A3.5,3.5 0,0 0,14 12 H13",
    "italic" to "M11,5 H18 M6,19 H13 M14,5 L10,19",
    "strike" to "M17,7 C16,3 6,3 7,7 Q7,10 11,11 M16,14 C20,19 9,22 6,17 M3,12 H21",
    "up" to "M12,21 V3 M5,10 L12,3 L19,10",
    "down" to "M5,9 L12,16 L19,9",
    "outline" to "M4,6 H4.2 M9,6 H21 M4,12 H4.2 M9,12 H21 M4,18 H4.2 M9,18 H21"
)

@Composable
private fun PenGlyph(name: String, tint: Color, edge: Dp = 20.dp) {
    val data = penPaths[name]
    if (data == null) {
        MeanIcon(name, null, Modifier.size(edge), tint)
    } else {
        val shape = remember(data) { PathParser().parsePathString(data).toPath() }
        Canvas(Modifier.size(edge)) {
            scale(size.width / 24f, size.height / 24f, Offset.Zero) {
                drawPath(shape, tint, style = Stroke(if (name == "bold") 2.75f else 1.65f,
                    cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
private fun PenAction(name: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                      enabled: Boolean = true, tint: Color = meanPalette().ink, width: Dp = 44.dp,
                      edge: Dp = 20.dp, active: Boolean = false) {
    Box(modifier.size(width, 44.dp).clip(RoundedCornerShape(24.dp))
        .background(if (active) tint.copy(alpha = .08f) else Color.Transparent)
        .then(if (enabled) Modifier.gelPress() else Modifier).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        PenGlyph(name, if (enabled) tint else tint.copy(alpha = .32f), edge)
    }
}

@Composable
private fun PromptLevel(level: Int, enabled: Boolean, onClick: () -> Unit) {
    val p = meanPalette()
    val strength by animateFloatAsState((level + 1).toFloat(), tween(if (motionEnabled()) 195 else 0), label = "answer-detail")
    val label = listOf("低", "中", "高")[level]
    Row(Modifier.size(48.dp, 44.dp).clip(RoundedCornerShape(22.dp)).gelPress().clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = "回答详略，$label" }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(16.dp)) {
            for (i in 0..2) {
                val x = (2 + 5 * i).dp.toPx()
                val y = (13 - 5 * i).dp.toPx()
                drawLine(p.ink.copy(alpha = .14f + .86f * (strength - i).coerceIn(0f, 1f)), Offset(x, 14.dp.toPx()),
                    Offset(x, y), 3.dp.toPx(), StrokeCap.Round)
            }
        }
        Spacer(Modifier.width(3.dp)); Text(label, color = p.muted, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun PromptLookup(current: String, entries: List<PromptEntry>, select: (TextRange) -> Unit, take: (String) -> Unit) {
    var needle by rememberSaveable { mutableStateOf("") }
    val p = meanPalette()
    SearchBox(needle, { needle = it }, "查找当前文字和草稿")
    val key = needle.trim()
    if (key.isNotEmpty()) {
        val matches = remember(current, key) { Regex(Regex.escape(key), RegexOption.IGNORE_CASE).findAll(current).take(12).map { it.range }.toList() }
        val pending = entries.filter { it.value.text.contains(key, ignoreCase = true) }
        if (matches.isEmpty() && pending.isEmpty()) Text("没有找到相关文字", color = p.muted, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
        matches.forEach { range ->
            val before = current.substring((range.first - 8).coerceAtLeast(0), range.first)
            val after = current.substring(range.last + 1, (range.last + 24).coerceAtMost(current.length))
            Text(buildAnnotatedString {
                append(before); withStyle(SpanStyle(background = p.sun.copy(alpha = .15f))) { append(current.substring(range)) }; append(after)
            }, color = p.ink, fontFamily = song(), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().gelPress().clickable { select(TextRange(range.first, range.last + 1)) }.padding(12.dp))
        }
        pending.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.value.text, color = p.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                InkLabel("引用", { take(item.value.text) })
            }
        }
    }
}

/** 081 / 082. Compact and full-window editing share one TextFieldValue and the same explicit send callback. */
@Composable
fun PromptComposer(text: String, onText: (String) -> Unit, onSend: () -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val clipboard = LocalClipboardManager.current
    var entry by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(atEnd(text)) }
    var full by rememberSaveable { mutableStateOf(false) }
    var pane by remember { mutableStateOf(PromptPane.Closed) }
    var paste by remember { mutableStateOf("") }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var level by rememberSaveable { mutableIntStateOf(1) }
    val modes = listOf("自动", "写作", "整理")
    val modeHints = listOf("问问 Mean", "想写点什么？", "放入需要整理的材料…")
    val instructions = listOf("请简要回答。", "请说明重点，并举一个例子。", "请展开说明，分步骤列出依据和建议。")
    val entries = remember { mutableStateListOf<PromptEntry>() }
    val focus = remember { FocusRequester() }
    var request by remember { mutableIntStateOf(0) }
    val count = remember(entry.text) { letters(entry.text) }
    val canEdit = entry.composition == null
    val sendable = canEdit && entry.text.isNotBlank() && text == entry.text
    fun update(next: TextFieldValue) {
        val changed = entry.text != next.text
        entry = next
        if (changed) onText(next.text)
    }
    fun closePane() { pane = PromptPane.Closed; paste = "" }
    fun collapse() {
        when (pane) {
            PromptPane.Files, PromptPane.Paste, PromptPane.Quotes, PromptPane.Phrase, PromptPane.Tray, PromptPane.Commands -> {
                paste = ""; pane = PromptPane.Add
            }
            else -> closePane()
        }
    }
    fun panel(next: PromptPane) {
        if (entry.composition != null) return
        if (pane == next) { closePane(); return }
        paste = if (next == PromptPane.Paste) clipboard.getText()?.text.orEmpty() else ""
        pane = next
    }
    fun expand(next: Boolean) { if (entry.composition == null) { closePane(); full = next; request++ } }
    fun insert(content: String) {
        if (entry.composition != null || content.isBlank()) return
        val cursor = entry.selection.max
        val position = entry.copy(selection = TextRange(cursor))
        val gap = if (cursor > 0 && entry.text[cursor - 1] != '\n') "\n" else ""
        update(position.splice(gap + content)); closePane(); request++
    }
    fun send() {
        if (entry.composition != null || entry.text.isBlank() || entry.text != text) return
        closePane(); if (full) full = false
        onSend()
    }
    LaunchedEffect(text) { if (text != entry.text) entry = atEnd(text) }
    BackHandler(enabled = !full && pane != PromptPane.Closed) { collapse() }
    val input: @Composable (Modifier) -> Unit = { inputModifier ->
        GrowingInput(entry, { next ->
            update(next)
            if (next.composition == null && next.text == "/") pane = PromptPane.Commands
        }, modeHints[mode], inputModifier.focusRequester(focus).onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && e.key == Key.Enter && (e.isCtrlPressed || e.isMetaPressed) && sendable) {
                send(); true
            } else false
        }, if (full) Int.MAX_VALUE else if (pane != PromptPane.Closed) 2 else 5)
        LaunchedEffect(request, full) { if (request > 0 || full) focus.requestFocus() }
    }
    val tools: @Composable () -> Unit = {
        if (pane != PromptPane.Closed) {
            Column(Modifier.fillMaxWidth().heightIn(max = if (full) 236.dp else 172.dp).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (pane in listOf(PromptPane.Files, PromptPane.Paste, PromptPane.Quotes, PromptPane.Phrase, PromptPane.Tray, PromptPane.Commands)) {
                        PenAction("prev", "回到添加内容", { collapse() }, width = 32.dp, edge = 17.dp)
                    }
                    Text(pane.title, color = p.ink, fontSize = 19.sp, fontFamily = song(), modifier = Modifier.weight(1f))
                    PenAction("close", "收起${pane.title}", { closePane() }, tint = p.muted, edge = 17.dp)
                }
                when (pane) {
                    PromptPane.Add -> {
                        val actions = listOf(PromptPane.Files, PromptPane.Paste, PromptPane.Quotes, PromptPane.Commands, PromptPane.Phrase, PromptPane.Tray)
                        val names = listOf("附件", "粘贴", "引用", "指令", "试句", if (entries.isEmpty()) "草稿" else "草稿 ${entries.size}")
                        val icons = listOf("folder", "copy", "quote", "pen", "book", "outline")
                        repeat(2) { r ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                repeat(3) { c ->
                                    val i = r * 3 + c
                                    Row(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp)).gelPress()
                                        .clickable(enabled = canEdit, role = Role.Button) { panel(actions[i]) }, verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center) {
                                        PenGlyph(icons[i], p.muted, 17.dp); Spacer(Modifier.width(5.dp))
                                        Text(names[i], fontSize = 14.sp, color = p.ink, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                    PromptPane.Mode -> {
                        Segment(modes, mode, { mode = it }, Modifier.fillMaxWidth())
                        val suggestions = listOf(listOf("提炼要点", "列出下一步"), listOf("润色这段话", "按原文风格续写"), listOf("整理为提纲", "按主题归类"))
                        InkStrip { suggestions[mode].forEach { hint -> InkLabel(hint, { insert("$hint：\n") }) } }
                    }
                    PromptPane.Effort -> {
                        Segment(listOf("简短", "适中", "详细"), level, { level = it }, Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(instructions[level], color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(end = 5.dp))
                            InkLabel("插入要求", { insert(instructions[level]) }, canEdit)
                        }
                    }
                    PromptPane.Search -> PromptLookup(entry.text, entries, { range ->
                        if (entry.composition == null) { update(entry.copy(selection = range)); closePane(); request++ }
                    }, { insert(it.lines().joinToString("\n") { line -> "> $line" }) })
                    PromptPane.Commands -> PromptCommands({ command ->
                        if (entry.text == "/") { update(atEnd(command + "\n")); closePane(); request++ }
                        else insert(command + "\n")
                    })
                    PromptPane.Files -> LocalTextTray({ insert(it) })
                    PromptPane.Paste -> if (paste.isBlank()) Text("剪贴板中没有可粘贴的文字。", color = p.muted, fontSize = 14.sp)
                        else { FoldedPassage(paste); InkLabel("插入文字", { insert(paste) }) }
                    PromptPane.Quotes -> {
                        val excerpt = entry.text.substring(entry.selection.min, entry.selection.max)
                        val sources = (listOf(excerpt) + entries.map { it.value.text }).filter(String::isNotBlank).distinct()
                        QuoteChooser(sources, { insert(it) })
                    }
                    PromptPane.Phrase -> OfflinePhrase({ insert(it) })
                    PromptPane.Tray -> DraftTray(entries, canEdit && entry.text.isNotBlank(), { queued ->
                        if (entry.composition == null && entry.text.isNotBlank()) {
                            if (entries.none { it.queued == queued && it.value.text == entry.text }) entries.add(PromptEntry(entry.plain(), queued))
                            if (queued) update(TextFieldValue())
                        }
                    }, { i ->
                        if (entry.composition == null && i in entries.indices) {
                            val picked = entries.removeAt(i)
                            if (entry.text.isNotBlank() && entry.text != picked.value.text && entries.none { it.value.text == entry.text }) {
                                entries.add(PromptEntry(entry.plain(), false))
                            }
                            update(picked.value); closePane(); request++
                        }
                    }, { i -> if (i in entries.indices) entries.removeAt(i) })
                    PromptPane.Closed -> Unit
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                PenAction(if (pane == PromptPane.Add) "close" else "plus", "添加内容", { panel(PromptPane.Add) },
                    enabled = canEdit, width = 42.dp, edge = 21.dp, active = pane == PromptPane.Add)
                if (entries.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 4.dp).size(6.dp)
                    .background(p.sun, RoundedCornerShape(3.dp)))
            }
            Row(Modifier.height(34.dp).width(66.dp).clip(RoundedCornerShape(20.dp)).background(p.ink.copy(alpha = .055f))
                .gelPress().clickable(enabled = canEdit, role = Role.Button) { panel(PromptPane.Mode) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Text(modes[mode], fontWeight = FontWeight.Medium, fontSize = 13.sp, color = p.ink, maxLines = 1)
                Spacer(Modifier.width(6.dp)); Box(Modifier.rotate(if (pane == PromptPane.Mode) 180f else 0f)) { PenGlyph("down", p.muted, 13.dp) }
            }
            PenAction("search", "本地查找", { panel(PromptPane.Search) }, enabled = canEdit, width = 40.dp, tint = p.muted, edge = 18.dp, active = pane == PromptPane.Search)
            Spacer(Modifier.weight(1f))
            PromptLevel(level, canEdit, { panel(PromptPane.Effort) })
            if (!full) PenAction("expand", "全屏输入", { expand(true) }, enabled = canEdit, tint = p.muted, width = 38.dp, edge = 18.dp)
            val buttonFill = if (sendable) p.ink else p.ink.copy(alpha = .085f)
            Box(Modifier.size(40.dp, 44.dp).clip(RoundedCornerShape(22.dp)).gelPress()
                .semantics { contentDescription = "发送" }.clickable(enabled = sendable, role = Role.Button) { send() }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(38.dp).background(buttonFill, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
                    PenGlyph("up", if (sendable) p.milk else p.muted, 21.dp)
                }
            }
        }
    }
    if (full) {
        Dialog(onDismissRequest = { if (pane != PromptPane.Closed) collapse() else expand(false) },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
            Column(Modifier.fillMaxSize().background(p.bg).imePadding().padding(horizontal = 18.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconAction("back", "收回长文", { expand(false) })
                    Text("长文输入", fontSize = 22.sp, fontFamily = song(), color = p.ink, modifier = Modifier.weight(1f))
                    Text("$count 字", fontSize = 13.sp, color = p.muted)
                }
                input(Modifier.weight(1f).fillMaxWidth())
                tools()
            }
        }
    } else {
        val rim = RoundedCornerShape(25.dp)
        Glass(modifier.fillMaxWidth().border(1.dp, Color.White.copy(alpha = if (p.dark) .08f else .68f), rim), radius = 25.dp) {
            Column(Modifier.then(if (motionEnabled()) Modifier.animateContentSize(tween(180)) else Modifier)
                .padding(start = 9.dp, end = 10.dp, top = 7.dp, bottom = 7.dp)) {
                input(Modifier.fillMaxWidth().padding(horizontal = 9.dp))
                if (count >= 100) Text("$count 字", color = p.muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.End))
                tools()
            }
        }
    }
}

private fun TextFieldValue.plain() = copy(composition = null)
private fun TextFieldValue.splice(s: String, end: String? = null): TextFieldValue {
    val a = selection.min
    val b = selection.max
    val inside = if (end != null) text.substring(a, b) else ""
    val strip = end != null && a >= s.length && text.startsWith(s, a - s.length) && text.startsWith(end, b)
    val result = if (strip) text.removeRange(b, b + end!!.length).removeRange(a - s.length, a)
        else text.replaceRange(a, b, s + inside + end.orEmpty())
    val cursor = if (strip) a - s.length else a + s.length
    return TextFieldValue(result, TextRange(cursor, cursor + inside.length))
}

private fun TextFieldValue.lineStart() = text.substring(0, selection.min).lastIndexOf('\n') + 1
private fun TextFieldValue.prefix(prefix: String): TextFieldValue {
    val start = lineStart()
    val stop = text.indexOf('\n', (selection.max - 1).coerceAtLeast(selection.min)).let { if (it < 0) text.length else it }
    val lines = text.substring(start, stop).split('\n')
    val remove = lines.all { it.startsWith(prefix) }
    val replaceHeading = prefix.startsWith('#')
    val pattern = Regex("^#{1,6}\\s+")
    val changed = lines.map { line ->
        when {
            remove -> line.drop(prefix.length)
            replaceHeading -> prefix + line.replaceFirst(pattern, "")
            else -> prefix + line
        }
    }
    val block = changed.joinToString("\n")
    val a = (selection.min + changed.first().length - lines.first().length).coerceAtLeast(start)
    val b = (selection.max + block.length - (stop - start)).coerceAtLeast(a)
    return TextFieldValue(text.replaceRange(start, stop, block), TextRange(a, b))
}

private data class PaperState(val title: TextFieldValue, val body: TextFieldValue) {
    fun clean() = PaperState(title.plain(), body.plain())
    fun sameText(other: PaperState) = title.text == other.title.text && body.text == other.body.text
    val composing get() = title.composition != null || body.composition != null
}

/** An IME pre-edit and its final commit form one undo unit. Selection moves never enter history. */
private class PaperHistory {
    val past = mutableStateListOf<PaperState>()
    val future = mutableStateListOf<PaperState>()
    private var pending: PaperState? = null
    private var lastAt = 0L
    private var lastField = -1
    private var lastEnd = -1

    fun clear() {
        past.clear(); future.clear(); pending = null; lastField = -1
    }
    private fun push(before: PaperState) {
        if (past.lastOrNull()?.sameText(before) != true) past.add(before.clean())
        if (past.size > 64) past.removeAt(0)
        future.clear()
    }
    fun edit(before: PaperState, next: PaperState, field: Int) {
        if (next.composing) {
            if (pending == null) pending = before.clean()
            return
        }
        val origin = pending
        pending = null
        if (origin != null) {
            if (!origin.sameText(next)) push(origin)
            lastField = -1
            return
        }
        if (before.sameText(next)) {
            if (before.body.selection != next.body.selection || before.title.selection != next.title.selection) lastField = -1
            return
        }
        val a = if (field == 0) before.title else before.body
        val b = if (field == 0) next.title else next.body
        val now = android.os.SystemClock.uptimeMillis()
        val typed = field >= 0 && a.selection.collapsed && b.selection.collapsed && b.text.length == a.text.length + 1 &&
            b.selection.start == a.selection.start + 1 && b.text.getOrNull(a.selection.start) != '\n'
        if (!(typed && lastField == field && now - lastAt < 650 && lastEnd == a.selection.start)) push(before)
        lastField = if (typed) field else -1
        lastAt = now; lastEnd = b.selection.end
    }
    fun step(current: PaperState, forward: Boolean): PaperState? {
        val take = if (forward) future else past
        if (current.composing || take.isEmpty()) return null
        lastField = -1
        (if (forward) past else future).add(current.clean())
        return take.removeAt(take.lastIndex)
    }
}

@Composable
private fun InkLabel(label: String, action: () -> Unit, enabled: Boolean = true, active: Boolean = false) {
    val p = meanPalette()
    Text(label, color = when { !enabled -> p.muted.copy(alpha = .45f); active -> p.milk; else -> p.ink },
        fontSize = 14.sp, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(22.dp))
            .background(if (active) p.ink else p.wash.copy(alpha = 0f)).gelPress()
            .clickable(enabled = enabled, role = Role.Button, onClick = action).padding(horizontal = 12.dp, vertical = 12.dp))
}

@Composable
private fun InkStrip(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, content = content)
}

/** 028. Keep the caller's TextFieldValue so selection, IME spans and composing text survive a size change. */
@Composable
fun GrowingInput(value: TextFieldValue, onValue: (TextFieldValue) -> Unit, hint: String,
                 modifier: Modifier = Modifier, maxLines: Int = 6, readOnly: Boolean = false) {
    val p = meanPalette()
    BasicTextField(value, onValue, modifier = modifier.semantics { contentDescription = hint }, readOnly = readOnly,
        textStyle = TextStyle(color = p.ink, fontSize = 16.sp, lineHeight = 26.sp), maxLines = maxLines.coerceAtLeast(1),
        cursorBrush = SolidColor(p.ink), decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                if (value.text.isEmpty()) Text(hint, color = p.muted, fontSize = 16.sp, lineHeight = 26.sp)
                inner()
            }
        })
}

/** 029. The native handles and clipboard menu stay available independently of the format strip. */
@Composable
fun SelectionTools(value: TextFieldValue, onValue: (TextFieldValue) -> Unit, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    val canEdit = value.composition == null
    InkStrip(modifier) {
        if (!value.selection.collapsed) {
            InkLabel("复制", { clipboard.setText(AnnotatedString(value.text.substring(value.selection.min, value.selection.max))) })
        }
        for ((name, mark) in listOf("粗体" to "**", "斜体" to "*", "删除线" to "~~", "代码" to "`")) {
            InkLabel(name, { onValue(value.splice(mark, mark)) }, canEdit)
        }
        InkLabel("引号", { onValue(value.splice("「", "」")) }, canEdit)
        InkLabel("链接", {
            val result = value.splice("[", "](https://)")
            val cursor = result.selection.max + 2
            onValue(if (result.text.startsWith("https://", cursor)) result.copy(selection = TextRange(cursor, cursor + 8)) else result)
        }, canEdit)
        for ((name, mark) in listOf("标题" to "# ", "小标题" to "## ", "引用" to "> ", "列表" to "- ", "待办" to "- [ ] ")) {
            InkLabel(name, { onValue(value.prefix(mark)) }, canEdit)
        }
    }
}

/** 055. Only the host can report durable storage. */
@Composable
fun SaveIndicator(saved: Boolean, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val motion = motionEnabled()
    val alpha = if (!saved && motion) {
        val cycle = rememberInfiniteTransition(label = "inking")
        cycle.animateFloat(.32f, 1f, infiniteRepeatable(tween(620), RepeatMode.Reverse), label = "ink").value
    } else 1f
    Row(modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (saved) MeanIcon("check", null, Modifier.size(16.dp), p.green)
        else Canvas(Modifier.size(16.dp)) {
            for (i in -1..1) drawCircle(p.sun.copy(alpha = alpha), 1.5.dp.toPx(), Offset(center.x + i * 5.dp.toPx(), center.y))
        }
        Text(if (saved) "已保存" else "尚未保存", fontSize = 12.sp, color = p.muted)
    }
}

/** 052. Tick spacing is independent of the width of the live counters. */
@Composable
fun WritingRuler(count: Int, minutes: Int, target: Int, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val fraction = (count.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f)
    val progress by animateFloatAsState(fraction, tween(if (motionEnabled()) 220 else 0), label = "writing-progress")
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$count", fontSize = 24.sp, fontFamily = mathFont(), color = p.ink)
            Text(" / $target 字", color = p.muted, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text("$minutes 分钟", color = p.muted, fontSize = 13.sp)
        }
        Canvas(Modifier.fillMaxWidth().height(32.dp).progressSemantics(fraction)) {
            for (i in 0..40) {
                val x = 2.dp.toPx() + (size.width - 4.dp.toPx()) * i / 40f
                val h = (if (i % 10 == 0) 20 else if (i % 5 == 0) 14 else 8).dp.toPx()
                drawLine(if (progress > 0f && i / 40f <= progress) p.green else p.hair,
                    Offset(x, center.y - h / 2), Offset(x, center.y + h / 2), 2.dp.toPx())
            }
        }
    }
}

/** 054. Reorder nonempty lines only. The original blank-line spacing is retained. */
@Composable
fun ParagraphRail(value: TextFieldValue, onApply: (TextFieldValue) -> Unit, onCancel: () -> Unit) {
    val p = meanPalette()
    val lines = remember(value.text) { value.text.split('\n') }
    val slots = remember(lines) { lines.indices.filter { lines[it].isNotBlank() } }
    var order by remember(lines) { mutableStateOf(slots) }
    var active by remember { mutableIntStateOf(-1) }
    var delta by remember { mutableFloatStateOf(0f) }
    val step = with(LocalDensity.current) { 64.dp.toPx() }
    val target = if (active < 0) -1 else (active + (delta / step).roundToInt()).coerceIn(0, order.lastIndex)
    fun move(from: Int, to: Int) {
        if (from !in order.indices || to !in order.indices || from == to) return
        val updated = order.toMutableList()
        val line = updated.removeAt(from); updated.add(to, line); order = updated
    }
    fun release() { active = -1; delta = 0f }
    Column(Modifier.fillMaxWidth().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("整理段落", fontFamily = song(), fontSize = 21.sp, color = p.ink, modifier = Modifier.weight(1f))
            InkLabel("取消", onCancel)
            InkLabel("完成", {
                val output = lines.toMutableList()
                slots.forEachIndexed { i, slot -> output[slot] = lines[order[i]] }
                val oldLine = value.text.take(value.selection.min).count { it == '\n' }
                val moved = order.indexOf(oldLine)
                val newLine = if (moved >= 0) slots[moved] else oldLine
                val cursor = output.take(newLine).sumOf { it.length + 1 } + value.selection.min - value.lineStart()
                onApply(TextFieldValue(output.joinToString("\n"), TextRange(cursor)))
            }, enabled = slots != order && active < 0, active = slots != order)
        }
        if (slots.size < 2) Text("分成两段后就能调整顺序。", color = p.muted, modifier = Modifier.padding(10.dp))
        else LazyColumn(Modifier.heightIn(max = 248.dp)) {
            items(order.size, key = { order[it] }) { i ->
                val slot = order[i]
                Row(Modifier.fillMaxWidth().height(64.dp).padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(15.dp)).background(if (i == target) p.wash else p.paper),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).semantics { contentDescription = "长按拖动第 ${i + 1} 段" }
                        .pointerInput(order, i) {
                            detectDragGesturesAfterLongPress(onDragStart = { active = i; delta = 0f },
                                onDragCancel = { release() }, onDragEnd = {
                                    val dest = (i + (delta / step).roundToInt()).coerceIn(0, order.lastIndex)
                                    release(); move(i, dest)
                                }, onDrag = { change, offset -> change.consume(); delta += offset.y })
                        }, contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(18.dp)) {
                            for (x in 0..1) for (y in 0..2) drawCircle(if (i == active) p.sun else p.muted,
                                1.45.dp.toPx(), Offset(size.width * (.32f + x * .36f), size.height * (.18f + y * .32f)))
                        }
                    }
                    Text(lines[slot], color = p.ink, fontFamily = song(), fontSize = 16.sp, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    InkLabel("上移", { move(i, i - 1) }, i > 0)
                    InkLabel("下移", { move(i, i + 1) }, i < order.lastIndex)
                }
            }
        }
    }
}

/** 056. Preview first. The parent decides whether to restore and how to save it. */
@Composable
fun VersionRibbon(versions: List<String>, onRestore: (Int) -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    if (versions.isEmpty()) return
    var choice by remember(versions) { mutableIntStateOf(versions.lastIndex) }
    val at = choice.coerceIn(versions.indices)
    val marker by animateFloatAsState(at.toFloat(), tween(if (motionEnabled()) 210 else 0), label = "version-position")
    Column(modifier.fillMaxWidth()) {
        InkStrip(Modifier.fillMaxWidth()) {
            Column {
                Row {
                    versions.indices.forEach { i ->
                        Box(Modifier.width(60.dp).height(44.dp).gelPress().clickable { choice = i }, contentAlignment = Alignment.Center) {
                            Text(if (i == versions.lastIndex) "当前" else "第 ${i+1} 版", fontSize = 13.sp, color = if (i == at) p.ink else p.muted)
                        }
                    }
                }
                Box(Modifier.width((60 * versions.size).dp).height(2.dp).background(p.hair)) {
                    Box(Modifier.offset(x = (marker * 60 + 6).dp).size(48.dp, 2.dp).background(p.sun))
                }
            }
        }
        Text(versions[at].ifEmpty { "空白稿" }, fontFamily = song(), color = p.ink, lineHeight = 25.sp, fontSize = 17.sp,
            modifier = Modifier.fillMaxWidth().heightIn(max = 140.dp).verticalScroll(rememberScrollState()).padding(vertical = 12.dp))
        MeanButton("恢复此版", { onRestore(at) }, enabled = at != versions.lastIndex)
    }
}

/** 051. Folding the slip preserves the current value and caret. */
@Composable
fun JotSlip(text: String, onText: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(atEnd(text)) }
    val focus = remember { FocusRequester() }
    val p = meanPalette()
    LaunchedEffect(text) { if (text != field.text) field = atEnd(text) }
    BackHandler(enabled = open) { open = false }
    Glass(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            if (open) {
                GrowingInput(field, { next ->
                    val changed = field.text != next.text
                    field = next
                    if (changed) onText(next.text)
                }, "随手记一句…", Modifier.fillMaxWidth().focusRequester(focus), maxLines = 7)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${letters(field.text)} 字", color = p.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    InkLabel("收起", { open = false }, field.composition == null)
                }
                LaunchedEffect(Unit) { focus.requestFocus() }
            } else {
                Row(Modifier.fillMaxWidth().gelPress().clickable { open = true }.heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(field.text.ifBlank { "记下灵感" }, color = p.ink, fontFamily = song(), maxLines = 3,
                        fontSize = 18.sp, lineHeight = 28.sp, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    MeanIcon("pen", "继续编辑", tint = p.muted)
                }
            }
        }
    }
}

@Composable
private fun EditorSampleTitle(number: String, title: String) {
    val p = meanPalette()
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(number, fontFamily = mathFont(), fontSize = 15.sp, color = p.muted, modifier = Modifier.padding(end = 10.dp))
        Text(title, fontFamily = song(), color = p.ink, fontSize = 21.sp, lineHeight = 28.sp)
    }
}

/** Inline specimens, with no parent scrolling or navigation assumptions. */
@Composable
fun EditorSamples() {
    val p = meanPalette()
    val samples = remember { listOf("渡口来信", "旧船票上的字", "早班渡船", "雾里的小镇") }
    var selected by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf(listOf("随笔", "清晨")) }
    var note by remember { mutableStateOf("河面很静，只有第一班船在等人。") }
    var sample by remember { mutableStateOf(TextFieldValue("选中这一句试试格式。", TextRange(0, 6))) }
    var size by remember { mutableIntStateOf(18) }
    var card by remember { mutableStateOf(atEnd("巷口，桂花落了一地。\n一辆旧单车从石桥上驶过。\n书店刚刚打开第一扇门。")) }
    var copied by remember { mutableStateOf(note) }
    var compact by remember { mutableStateOf(false) }
    var arranging by remember { mutableStateOf(true) }
    var prompt by remember { mutableStateOf("") }
    var lastPrompt by remember { mutableStateOf("") }
    var minutes by remember { mutableIntStateOf(0) }
    val versions = remember { mutableStateListOf("天还没亮，渡口起雾了。", "第一班渡船还没来。\n卖早点的人推车走过石阶。", note) }
    LaunchedEffect(note) {
        if (note != copied) {
            delay(800)
            copied = note
            if (versions.lastOrNull() != note) {
                versions.add(note)
                if (versions.size > 5) versions.removeAt(0)
            }
        }
    }
    LaunchedEffect(Unit) { while (true) { delay(60_000); minutes++ } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EditorSampleTitle("025 · 026", "文稿搜索与建议")
        ManuscriptSearch(samples, { selected = it })
        if (selected.isNotEmpty()) Text("已选择 · $selected", color = p.muted, fontSize = 13.sp)
        EditorSampleTitle("027", "标签")
        ManuscriptTags(tags, { tags = it })
        EditorSampleTitle("028 · 029", "多行输入与选区格式")
        GrowingInput(sample, { sample = it }, "写一句话", Modifier.fillMaxWidth())
        SelectionTools(sample, { sample = it })
        EditorSampleTitle("030", "字号滚轮")
        Row(verticalAlignment = Alignment.CenterVertically) {
            EditorNumberWheel(14..30, size, { size = it })
            Text("风把清晨吹到岸边。", fontSize = size.sp, lineHeight = (size * 1.6f).sp, color = p.ink,
                fontFamily = song(), modifier = Modifier.weight(1f).padding(start = 16.dp))
        }
        EditorSampleTitle("031 · 083", "文本文件与附件托盘")
        LocalTextTray({ prompt = listOf(prompt, it).filter(String::isNotBlank).joinToString("\n") })
        EditorSampleTitle("032 · 087", "离线试句")
        OfflinePhrase({ prompt = listOf(prompt, it).filter(String::isNotBlank).joinToString("\n") })
        EditorSampleTitle("051 · 052 · 055", "灵感与写作统计")
        JotSlip(note, { note = it })
        WritingRuler(letters(note), minutes, 180)
        Row(verticalAlignment = Alignment.CenterVertically) {
            SaveIndicator(note == copied)
            Text("仅在本次示例中保留", fontSize = 12.sp, color = p.muted, modifier = Modifier.padding(start = 10.dp))
        }
        EditorSampleTitle("053 · 054", "专注和段落顺序")
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!compact) Text("${letters(card.text)} 字", color = p.muted, fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            if (!compact && !arranging) InkLabel("整理段落", { arranging = true })
            InkLabel(if (compact) "退出专注" else "专注写作", { compact = !compact })
        }
        GrowingInput(card, { card = it }, "按回车分段", Modifier.fillMaxWidth(), if (compact) 12 else 5)
        if (!compact && arranging) Glass(Modifier.fillMaxWidth()) {
            ParagraphRail(card, { card = it; arranging = false }, { arranging = false })
        }
        EditorSampleTitle("056", "灵感的历史版本")
        VersionRibbon(versions.toList(), { i -> note = versions[i] })
        EditorSampleTitle("081 · 082 · 086 · 088", "长文、指令与待发队列")
        Text("示例发送仅在下方预览，不会联网。", color = p.muted, fontSize = 13.sp)
        PromptComposer(prompt, { prompt = it }, { lastPrompt = prompt; prompt = "" })
        EditorSampleTitle("084", "长文折叠")
        FoldedPassage(lastPrompt.ifBlank { versions.joinToString("\n\n") })
        EditorSampleTitle("085", "选择引用")
        QuoteChooser(versions.toList(), { prompt = listOf(prompt, it).filter(String::isNotBlank).joinToString("\n") })
    }
}

private fun Modifier.writerPaper(paper: Color, dark: Boolean) = background(paper).drawWithCache {
    val radius = size.width.coerceIn(290.dp.toPx(), 570.dp.toPx()) * .84f
    val warm = Brush.radialGradient(listOf(Color(0xFFF4B574).copy(alpha = if (dark) .11f else .18f), Color.Transparent),
        Offset(0f, -42.dp.toPx()), radius)
    val cool = Brush.radialGradient(listOf(Color(0xFF92D5C6).copy(alpha = if (dark) .10f else .21f), Color.Transparent),
        Offset(size.width, -34.dp.toPx()), radius)
    onDrawBehind { drawRect(warm); drawRect(cool) }
}

private val writerDates = DateTimeFormatter.ofPattern("yyyy 年 M 月 d 日")

@Composable
private fun ManuscriptMeta(value: TextFieldValue, count: Int, saved: Boolean, blank: Boolean, openHistory: () -> Unit) {
    val p = meanPalette()
    val date = remember { LocalDate.now().format(writerDates) }
    val countLabel = if (value.selection.collapsed) "$count 字" else "选中 ${letters(value.text.substring(value.selection.min, value.selection.max))} 字"
    val tone = if (p.dark) p.muted else Color(0xFF696E76)
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$date  ·  $countLabel", color = tone, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 2,
            modifier = Modifier.weight(1f).padding(end = 4.dp))
        Row(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(18.dp)).gelPress().clickable(role = Role.Button,
            onClickLabel = "编辑记录", onClick = openHistory).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PenGlyph(if (saved) "done" else "more", if (saved) tone else p.sun, 16.dp)
            Text(when { !saved -> "尚未保存"; blank -> "本机草稿"; else -> "已存本机" }, color = tone, fontSize = 12.sp)
        }
    }
}

/** The popup uses measured caret positions in its scroll viewport, not character estimates. */
@Composable
private fun ManuscriptSelection(value: TextFieldValue, layout: TextLayoutResult, origin: Offset,
                                onEdit: (TextFieldValue) -> Unit) {
    val clipboard = LocalClipboardManager.current
    val p = meanPalette()
    if (layout.layoutInput.text.text != value.text || value.selection.collapsed) return
    val first = layout.getCursorRect(value.selection.min)
    val last = layout.getCursorRect(value.selection.max)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val top = origin.y + first.top
        val bottom = origin.y + last.bottom
        if (bottom < 0 || top > constraints.maxHeight) return@BoxWithConstraints
        val width = minOf(264.dp, maxWidth - 12.dp)
        val density = LocalDensity.current
        val bar = with(density) { width.toPx() }
        val h = with(density) { 52.dp.toPx() }
        val gap = with(density) { 9.dp.toPx() }
        val anchor = origin.x + if (first.top == last.top) (first.left + last.left) / 2f else first.left
        val x = (anchor - bar / 2f).coerceIn(gap, (constraints.maxWidth - bar - gap).coerceAtLeast(gap))
        val y = (if (top >= h + gap) top - h - gap else bottom + gap).coerceIn(0f, (constraints.maxHeight - h).coerceAtLeast(0f))
        val shape = RoundedCornerShape(26.dp)
        Glass(Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.width(width)
            .background(p.paper.copy(alpha = .94f), shape), 26.dp) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val edge = (width - 12.dp) / 6
                PenAction("bold", "粗体", { onEdit(value.splice("**", "**")) }, width = edge)
                PenAction("italic", "斜体", { onEdit(value.splice("*", "*")) }, width = edge)
                PenAction("strike", "删除线", { onEdit(value.splice("~~", "~~")) }, width = edge)
                PenAction("quote", "引用", { onEdit(value.prefix("> ")) }, width = edge)
                PenAction("code", "行内代码", { onEdit(value.splice("`", "`")) }, width = edge)
                PenAction("copy", "复制选区", { clipboard.setText(AnnotatedString(value.text.substring(value.selection.min, value.selection.max))) }, width = edge)
            }
        }
    }
}

@Composable
private fun ManuscriptKeys(value: TextFieldValue, canUndo: Boolean, canRedo: Boolean, enabled: Boolean,
                           undo: () -> Unit, redo: () -> Unit, open: (String) -> Unit, edit: (TextFieldValue) -> Unit) {
    val p = meanPalette()
    val marks = remember { listOf("，", "。", "「」", "；", "？", "！", "、", "：", "《》", "（）", "“”", "‘’", "——", "……", "·", "【】", "『』") }
    val shell = RoundedCornerShape(28.dp)
    Glass(Modifier.widthIn(max = 690.dp).fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)
        .shadow(9.dp, shell, false, Color.Black.copy(alpha = .05f), Color.Black.copy(alpha = .08f))
        .background(p.paper.copy(alpha = .55f), shell), radius = 28.dp) {
        Row(Modifier.fillMaxWidth().height(53.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            PenAction("picture", "插入图片链接", { open("picture") }, enabled = enabled, width = 42.dp, edge = 19.dp)
            PenAction("undo", "撤销", undo, enabled = enabled && canUndo, width = 42.dp, edge = 19.dp)
            Box(Modifier.width(1.dp).height(39.dp).background(p.hair))
            InkStrip(Modifier.weight(1f)) {
                marks.forEach { mark ->
                    Box(Modifier.size(39.dp, 44.dp).clip(RoundedCornerShape(20.dp)).gelPress()
                        .clickable(enabled = enabled, role = Role.Button) {
                            edit(if (mark.length == 2 && mark[0] != mark[1]) value.splice(mark.take(1), mark.takeLast(1)) else value.splice(mark))
                        }, contentAlignment = Alignment.Center) {
                        Text(mark, fontSize = 16.sp, fontFamily = song(), color = p.ink, maxLines = 1)
                    }
                }
            }
            PenAction("redo", "重做", redo, enabled = enabled && canRedo, width = 42.dp, edge = 19.dp)
            PenAction("more", "更多工具", { open("marks") }, enabled = enabled, width = 42.dp, edge = 19.dp)
        }
    }
}

private val inlineMarkup = Regex("""(\*\*|~~|`|\*)(.+?)\1|(!?)\[([^\]]+)]\(([^)]+)\)""")

/** Only style local text. Never load remote media or execute markup in a manuscript. */
private fun renderedDraft(text: String, ink: Color, muted: Color, accent: Color, base: Int) = buildAnnotatedString {
    var fenced = false
    text.lineSequence().forEachIndexed { index, line ->
        if (line.startsWith("```")) { fenced = !fenced; return@forEachIndexed }
        if (index != 0) append('\n')
        if (fenced) {
            withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = (base * .86f).sp)) { append(line) }
            return@forEachIndexed
        }
        val level = line.takeWhile { it == '#' }.length.takeIf { it in 1..6 && line.getOrNull(it) == ' ' } ?: 0
        val quote = line.startsWith("> ")
        val content = when {
            level > 0 -> line.drop(level + 1)
            quote -> "│  " + line.drop(2)
            line.startsWith("- ") -> "•  " + line.drop(2)
            else -> line
        }
        withStyle(SpanStyle(color = if (quote) muted else ink,
            fontSize = (base * when (level) { 1 -> 1.46f; 2 -> 1.27f; 3 -> 1.14f; else -> 1f }).sp,
            fontWeight = if (level > 0) FontWeight.Bold else FontWeight.Normal)) {
            var cursor = 0
            for (match in inlineMarkup.findAll(content)) {
                append(content.substring(cursor, match.range.first))
                val groups = match.groupValues
                val style = when (groups[1]) {
                    "**" -> SpanStyle(fontWeight = FontWeight.Bold)
                    "*" -> SpanStyle(fontStyle = FontStyle.Italic)
                    "~~" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                    "`" -> SpanStyle(fontFamily = FontFamily.Monospace, background = muted.copy(alpha = .10f))
                    else -> SpanStyle(color = accent, textDecoration = TextDecoration.Underline)
                }
                withStyle(style) { append(if (groups[1].isNotEmpty()) groups[2] else if (groups[3] == "!") "［${groups[4]}］" else groups[4]) }
                cursor = match.range.last + 1
            }
            append(content.substring(cursor))
        }
    }
}

@Composable
private fun WriterOptions(size: Int, changeSize: (Int) -> Unit, face: Int, changeFace: (Int) -> Unit,
                          spacing: Int, changeSpacing: (Int) -> Unit, tint: Int, changeTint: (Int) -> Unit,
                          breathing: Boolean, changeBreathing: (Boolean) -> Unit, style: TextStyle, paper: Color, sample: String) {
    val p = meanPalette()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(sample.take(100).replace("\n\n", "\n").ifBlank { "这个给月亮。\n她又把小的那个擦大了一点。" },
            style = style, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().background(paper, RoundedCornerShape(16.dp)).padding(14.dp))
        Segment(listOf("宋体", "系统黑体"), face, changeFace, Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("字号", color = p.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
            PenAction("minus", "缩小字号", { changeSize(size - 1) }, enabled = size > 14)
            Text(size.toString(), fontSize = 20.sp, fontFamily = mathFont(), color = p.ink)
            PenAction("plus", "放大字号", { changeSize(size + 1) }, enabled = size < 32)
        }
        Text("行距", color = p.muted, fontSize = 13.sp)
        Segment(listOf("紧凑", "舒展", "宽松"), spacing, changeSpacing, Modifier.fillMaxWidth())
        Text("纸面", color = p.muted, fontSize = 13.sp)
        Segment(listOf("原色", "暖纸", "青灰"), tint, changeTint, Modifier.fillMaxWidth())
        MeanToggle(breathing, "呼吸光标", changeBreathing)
    }
}

/** 053. The screen owner supplies the manuscript identity with key(note.id). */
@Composable
fun WritingPad(title: String, body: String, onTitle: (String) -> Unit, onBody: (String) -> Unit,
               fontSize: Int, saved: Boolean, onStar: () -> Unit, starred: Boolean,
               onExport: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier,
               onLibrary: (() -> Unit)? = null) {
    val p = meanPalette()
    var heading by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(atEnd(title)) }
    var draft by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(atEnd(body)) }
    val history = remember { PaperHistory() }
    val bodyFocus = remember { FocusRequester() }
    var immersed by rememberSaveable { mutableStateOf(false) }
    var tools by remember { mutableStateOf("") }
    var bodyActive by remember { mutableStateOf(false) }
    val count = remember(draft.text) { letters(draft.text) }
    val manager = LocalFocusManager.current
    val editorScroll = rememberScrollState()
    val readerScroll = rememberScrollState()
    var anchorFraction by rememberSaveable { mutableFloatStateOf(0f) }
    var restoreAnchor by remember { mutableStateOf(false) }
    var previewStart by remember { mutableIntStateOf(0) }
    var wasImeVisible by remember { mutableStateOf(false) }
    var preview by rememberSaveable { mutableStateOf(false) }
    var size by rememberSaveable(fontSize) { mutableIntStateOf(fontSize.coerceIn(14, 32)) }
    var face by rememberSaveable { mutableIntStateOf(0) }
    var spacing by rememberSaveable { mutableIntStateOf(1) }
    var tint by rememberSaveable { mutableIntStateOf(0) }
    var breathing by rememberSaveable { mutableStateOf(true) }
    var previousTool by remember { mutableStateOf("") }
    var viewport by remember { mutableStateOf(Offset.Zero) }
    var fieldOrigin by remember { mutableStateOf(Offset.Zero) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val paper = when (tint) {
        1 -> if (p.dark) Color(0xFF302B27) else Color(0xFFFFFAEF)
        2 -> if (p.dark) Color(0xFF1B2828) else Color(0xFFE9F0EE)
        else -> if (p.dark) Color(0xFF212226) else Color.White
    }
    val bodyStyle = TextStyle(color = p.ink, fontFamily = if (face == 0) song() else FontFamily.SansSerif,
        fontWeight = if (face == 0) FontWeight.Bold else FontWeight.Normal,
        fontSize = size.sp, lineHeight = (size * listOf(1.5f, 1.75f, 2f)[spacing]).sp, letterSpacing = (size * .036f).sp)
    val titleStyle = TextStyle(color = p.ink, fontFamily = song(), fontSize = 34.sp, lineHeight = 46.sp, letterSpacing = .8.sp)
    val motion = motionEnabled()
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val composing = heading.composition != null || draft.composition != null
    fun snapshot() = PaperState(heading, draft)
    fun change(next: PaperState, field: Int = -1, record: Boolean = true) {
        val old = snapshot()
        if (record) history.edit(old, next, field)
        heading = next.title; draft = next.body
        if (old.title.text != heading.text) onTitle(heading.text)
        if (old.body.text != draft.text) onBody(draft.text)
    }
    fun step(redo: Boolean) {
        history.step(snapshot(), redo)?.let { change(it, record = false) }
    }
    fun editBody(value: TextFieldValue) {
        if (!composing && !preview) { change(snapshot().copy(body = value)); tools = ""; previousTool = ""; bodyFocus.requestFocus() }
    }
    fun showTool(which: String) {
        if (composing) return
        previousTool = if (tools == "more" || tools == "marks") tools else ""
        tools = which
        manager.clearFocus()
    }
    fun togglePreview() {
        if (composing) return
        val source = if (preview) readerScroll else editorScroll
        restoreAnchor = !preview || source.value != previewStart
        anchorFraction = source.value.toFloat() / source.maxValue.coerceAtLeast(1)
        manager.clearFocus(); tools = ""; previousTool = ""; preview = !preview
    }
    fun leave() {
        when {
            tools.isNotEmpty() -> { tools = previousTool; previousTool = "" }
            preview -> togglePreview()
            !draft.selection.collapsed && bodyActive -> draft = draft.copy(selection = TextRange(draft.selection.end))
            immersed -> immersed = false
            else -> onBack()
        }
    }
    LaunchedEffect(title, body) {
        if (title != heading.text || body != draft.text) {
            history.clear(); tools = ""
            if (title != heading.text) heading = atEnd(title)
            if (body != draft.text) draft = atEnd(body)
        }
    }
    BackHandler { leave() }
    LaunchedEffect(preview) {
        if (restoreAnchor) {
            withFrameNanos { }
            val target = if (preview) readerScroll else editorScroll
            target.scrollTo((anchorFraction * target.maxValue).roundToInt().coerceIn(0, target.maxValue))
            if (preview) previewStart = target.value
            restoreAnchor = false
        }
    }
    LaunchedEffect(keyboard, preview) {
        val closed = wasImeVisible && !keyboard
        wasImeVisible = keyboard
        if (closed && !preview && editorScroll.canScrollBackward) {
            withFrameNanos { }
            val measured = layout
            if (measured != null && measured.lineCount <= 6) editorScroll.scrollTo(0)
        }
    }
    Column(modifier.fillMaxSize().writerPaper(paper, p.dark).imePadding().onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown || composing) false
        else if (e.key == Key.Escape) { leave(); true }
        else if (!(e.isCtrlPressed || e.isMetaPressed)) false
        else if (e.key == Key.Enter) { togglePreview(); true }
        else if (preview) false
        else when (e.key) {
            Key.Z -> { step(e.isShiftPressed); true }
            Key.Y -> { step(true); true }
            Key.B -> { if (bodyActive) editBody(draft.splice("**", "**")); bodyActive }
            Key.I -> { if (bodyActive) editBody(draft.splice("*", "*")); bodyActive }
            else -> false
        }
    }, horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val small = maxWidth < 360.dp
            val hit = if (small) 38.dp else 44.dp
            Row(Modifier.fillMaxWidth().height(if (keyboard) 47.dp else 62.dp).padding(horizontal = if (small) 5.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (immersed && !preview) {
                    Spacer(Modifier.weight(1f))
                    PenAction("shrink", "退出专注", { immersed = false }, tint = p.muted)
                } else {
                    PenAction("back", if (preview) "返回正文" else "返回", { leave() }, width = hit)
                    if (preview) {
                        Text("阅读", fontFamily = song(), fontSize = 18.sp, color = p.ink, modifier = Modifier.weight(1f))
                        PenAction("settings", "阅读排版", { showTool("settings") }, width = hit)
                        PenAction("pen", "继续写作", { togglePreview() }, width = hit)
                    } else {
                        Row(Modifier.width(if (small) 72.dp else 80.dp).height(44.dp).clip(RoundedCornerShape(22.dp))
                            .gelPress().clickable(role = Role.Button) {
                                if (onLibrary != null) { manager.clearFocus(); onLibrary() } else showTool("more")
                            }.padding(horizontal = if (small) 3.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PenGlyph("folder", p.ink, 20.dp); Spacer(Modifier.width(6.dp))
                            Text("文稿", fontSize = if (small) 16.sp else 17.sp, fontFamily = song(), color = p.ink, maxLines = 1)
                        }
                        Spacer(Modifier.weight(1f))
                        PenAction("bookmark", if (starred) "取消收藏" else "收藏文稿", onStar,
                            tint = if (starred) p.sun else p.muted, width = hit, edge = 18.dp, active = starred)
                        PenAction("focus", "专注写作", { immersed = true; bodyFocus.requestFocus() }, width = hit, enabled = !composing)
                        PenAction("book", "阅读当前稿", { togglePreview() }, width = hit, enabled = !composing)
                        PenAction("settings", "写作设置", { showTool("settings") }, width = hit, enabled = !composing)
                        PenAction("more", "文稿操作", { showTool("more") }, width = hit, enabled = !composing)
                    }
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { viewport = it.positionInRoot() },
            contentAlignment = Alignment.TopCenter) {
            val inset = if (maxWidth < 360.dp) 18.dp else 24.dp
            val top = when {
                immersed && !preview -> maxHeight * .27f
                maxHeight < 310.dp -> 8.dp
                maxHeight < 460.dp -> 23.dp
                else -> (maxHeight * .11f).coerceIn(34.dp, 100.dp)
            }
            val titleGap = if (maxHeight < 340.dp) 8.dp else 29.dp
            val minBody = (maxHeight - top - if (immersed) 35.dp else 168.dp).coerceAtLeast(42.dp)
            if (preview) {
                val rendered = remember(draft.text, p, size) { renderedDraft(draft.text, p.ink, p.muted, p.blue, size) }
                SelectionContainer {
                    Column(Modifier.widthIn(max = 740.dp).fillMaxWidth().verticalScroll(readerScroll)
                        .padding(horizontal = inset).padding(top = top, bottom = 84.dp)) {
                        if (heading.text.isNotBlank()) {
                            Text(heading.text, style = titleStyle); Spacer(Modifier.height(28.dp))
                        }
                        if (draft.text.isBlank()) Text("还没有正文。", style = bodyStyle, color = p.muted)
                        else Text(rendered, style = bodyStyle)
                    }
                }
            } else {
                val hasSelection = bodyActive && !draft.selection.collapsed && !composing
                val showPen = !composing && draft.selection.collapsed && (bodyActive || draft.text.isEmpty() && heading.text.isEmpty())
                val veil = if (showPen && breathing && motion) {
                    rememberInfiniteTransition(label = "writer-caret").animateFloat(.94f, .27f,
                        infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "ink-alpha")
                } else null
                val transformation = remember(draft.selection, hasSelection, immersed, composing, p, paper) {
                    VisualTransformation { source ->
                        val a = draft.selection.min.coerceIn(0, source.length)
                        val b = draft.selection.max.coerceIn(a, source.length)
                        val painted = when {
                            hasSelection && a < b -> buildAnnotatedString {
                                append(source); addStyle(SpanStyle(color = paper, background = p.ink), a, b)
                            }
                            immersed && !composing && a == b -> buildAnnotatedString {
                                append(source)
                                val start = source.text.substring(0, a).lastIndexOf('\n') + 1
                                val end = source.text.indexOf('\n', b).let { if (it < 0) source.length else it }
                                val dim = SpanStyle(color = p.ink.copy(alpha = .38f))
                                if (start > 0) addStyle(dim, 0, start)
                                if (end < source.length) addStyle(dim, end, source.length)
                            }
                            else -> source
                        }
                        TransformedText(painted, OffsetMapping.Identity)
                    }
                }
                Column(Modifier.widthIn(max = 740.dp).fillMaxWidth().fillMaxHeight().verticalScroll(editorScroll)
                    .padding(horizontal = inset).padding(top = top, bottom = if (keyboard) 12.dp else 34.dp)) {
                    if (!immersed) {
                        BasicTextField(heading, { change(snapshot().copy(title = it), 0) }, singleLine = true,
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "文稿标题" },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { bodyFocus.requestFocus() }),
                            textStyle = titleStyle, cursorBrush = SolidColor(p.ink), decorationBox = { inner ->
                                Box(Modifier.fillMaxWidth().heightIn(min = 46.dp), contentAlignment = Alignment.CenterStart) {
                                    if (heading.text.isEmpty()) Text("标题", style = titleStyle, color = p.ink.copy(alpha = .44f))
                                    inner()
                                }
                            })
                        ManuscriptMeta(draft, count, saved, draft.text.isBlank() && heading.text.isBlank()) { showTool("versions") }
                        Spacer(Modifier.height(titleGap))
                    }
                    CompositionLocalProvider(LocalTextSelectionColors provides TextSelectionColors(p.ink, Color.Transparent)) {
                        BasicTextField(draft, { change(snapshot().copy(body = it), 1) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = minBody).focusRequester(bodyFocus)
                                .onFocusChanged { bodyActive = it.isFocused }.semantics { contentDescription = "正文" },
                            textStyle = bodyStyle, visualTransformation = transformation, onTextLayout = { layout = it },
                            cursorBrush = SolidColor(if (showPen) Color.Transparent else p.ink), decorationBox = { inner ->
                                Box(Modifier.fillMaxWidth().onGloballyPositioned { fieldOrigin = it.positionInRoot() }
                                    .drawWithContent {
                                        drawContent()
                                        val measured = layout
                                        if (showPen && measured != null && measured.layoutInput.text.text == draft.text) {
                                            val rect = measured.getCursorRect(draft.selection.end)
                                            val height = minOf(rect.height, bodyStyle.fontSize.toPx() * 1.08f)
                                            val thick = 2.5.dp.toPx()
                                            val point = Offset((rect.left - thick / 2).coerceAtLeast(0f), rect.center.y - height / 2)
                                            drawRoundRect(p.ink.copy(alpha = veil?.value ?: .94f), point, Size(thick, height),
                                                CornerRadius(thick), style = Stroke(.8.dp.toPx()))
                                        }
                                    }) {
                                    if (draft.text.isEmpty()) Text("写下第一句话…", color = p.ink.copy(alpha = .36f), style = bodyStyle)
                                    inner()
                                }
                            })
                    }
                }
                if (hasSelection && tools.isEmpty()) layout?.let { measured ->
                    ManuscriptSelection(draft, measured, fieldOrigin - viewport, { editBody(it) })
                }
            }
        }
        if (!immersed && !preview) ManuscriptKeys(draft, history.past.isNotEmpty(), history.future.isNotEmpty(), !composing,
            { step(false) }, { step(true) }, { showTool(it) }, { editBody(it) })
    }
    if (tools.isNotEmpty()) {
        Dialog(onDismissRequest = { leave() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().imePadding().padding(horizontal = 10.dp, vertical = 12.dp), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null) { leave() })
                Glass(Modifier.widthIn(max = 500.dp).fillMaxWidth().background(p.paper, RoundedCornerShape(28.dp)), radius = 28.dp) {
                    if (tools == "paragraphs") ParagraphRail(draft, { editBody(it) }, { leave() })
                    else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val label = when (tools) {
                                "versions" -> "本次编辑记录"
                                "settings" -> if (preview) "阅读排版" else "写作设置"
                                "picture" -> "插入图片链接"
                                "marks" -> "书写工具"
                                else -> "文稿操作"
                            }
                            Text(label, fontFamily = song(), fontSize = 26.sp, color = p.ink, modifier = Modifier.weight(1f))
                            PenAction("close", "收起面板", { leave() })
                        }
                        when (tools) {
                            "versions" -> {
                                val records = history.past.takeLast(6) + snapshot().clean()
                                if (records.size == 1) Text("编辑后可以在这里对照和恢复。", color = p.muted, fontSize = 14.sp)
                                else VersionRibbon(records.map { listOf(it.title.text, it.body.text).filter(String::isNotEmpty).joinToString("\n") }, { i ->
                                    if (!composing) { change(records[i]); tools = ""; previousTool = "" }
                                })
                            }
                            "settings" -> WriterOptions(size, { size = it }, face, { face = it }, spacing, { spacing = it },
                                tint, { tint = it }, breathing, { breathing = it }, bodyStyle, paper, draft.text)
                            "picture" -> {
                                var label by remember { mutableStateOf(draft.text.substring(draft.selection.min, draft.selection.max).take(100)) }
                                var link by remember { mutableStateOf("") }
                                val uri = remember(link) { Uri.parse(link.trim()) }
                                SearchBox(label, { label = it }, "图片说明")
                                SearchBox(link, { link = it }, "https:// 图片地址")
                                Text("只插入 Markdown 链接，不下载图片。", color = p.muted, fontSize = 13.sp)
                                MeanButton("插入链接", {
                                    val alt = label.ifBlank { "图片" }.replace("]", "\\]").replace("[", "\\[")
                                    val url = link.trim().replace("(", "%28").replace(")", "%29").replace(" ", "%20")
                                    editBody(draft.splice("![$alt]($url)"))
                                }, enabled = (uri.scheme == "https" || uri.scheme == "http") && !uri.host.isNullOrBlank())
                            }
                            else -> {
                                if (tools == "marks") {
                                    SelectionTools(draft, { editBody(it) }, Modifier.fillMaxWidth())
                                    InkStrip { for (n in 1..6) InkLabel("H$n", { editBody(draft.prefix("#".repeat(n) + " ")) }) }
                                }
                                val menu = if (tools == "marks") listOf("outline" to "整理段落", "settings" to "写作设置", "book" to "预览文稿")
                                    else listOf("bookmark" to if (starred) "取消收藏" else "收藏文稿", "outline" to "整理段落", "undo" to "本次编辑记录", "download" to "导出文稿")
                                menu.forEach { (name, label) ->
                                    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).gelPress().clickable(role = Role.Button) {
                                        when (name) {
                                            "outline" -> showTool("paragraphs")
                                            "settings" -> showTool("settings")
                                            "undo" -> showTool("versions")
                                            "book" -> togglePreview()
                                            "bookmark" -> { tools = ""; onStar() }
                                            "download" -> { tools = ""; onExport() }
                                        }
                                    }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        PenGlyph(name, p.ink, 19.dp); Spacer(Modifier.width(13.dp))
                                        Text(label, color = p.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                        PenGlyph("next", p.muted, 15.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

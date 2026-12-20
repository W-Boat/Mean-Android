package dev.mean.app

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/** One dialog window and a single focusable page. Back sheets only paint the paper edges. */
@Composable
fun ConfirmLayer(
    title: String,
    detail: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = meanPalette()
    val motion = motionEnabled()
    val phase = remember { Animatable(if (motion) 0f else 1f) }
    val latestConfirm by rememberUpdatedState(onConfirm)
    val latestDismiss by rememberUpdatedState(onDismiss)
    var decision by remember { mutableStateOf<Boolean?>(null) }
    fun finish(accepted: Boolean) {
        if (decision == null) decision = accepted
    }
    LaunchedEffect(decision) {
        val accepted = decision
        val target = if (accepted == null) 1f else 0f
        if (motion) phase.animateTo(target, tween(if (accepted == null) 340 else 175))
        else phase.snapTo(target)
        if (accepted != null) {
            if (accepted) latestConfirm() else latestDismiss()
        }
    }
    Dialog(onDismissRequest = { finish(false) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.padding(horizontal = 20.dp, vertical = 30.dp).widthIn(max = 460.dp).fillMaxWidth()
            .graphicsLayer {
                val p = phase.value
                alpha = p
                translationY = 24.dp.toPx() * (1f - p)
                scaleX = .94f + .06f * p
                scaleY = scaleX
                transformOrigin = TransformOrigin(.5f, .82f)
            }) {
            val shape = RoundedCornerShape(28.dp)
            for (layer in 2 downTo 1) {
                Box(Modifier.matchParentSize().padding(horizontal = (9 * layer).dp)
                    .graphicsLayer {
                        val p = phase.value * phase.value
                        translationY = (-9 * layer).dp.toPx() * p
                        rotationZ = (if (layer == 2) -2.2f else 1.45f) * p
                        scaleY = 1f - .05f * layer
                        transformOrigin = TransformOrigin(.5f, 0f)
                    }.shadow(5.dp, shape).background(colors.paper, shape)
                    .background(colors.muted.copy(alpha = .09f * layer), shape).border(1.dp, colors.hair, shape))
            }
            Column(Modifier.fillMaxWidth().shadow(12.dp, shape).clip(shape).background(colors.paper)
                .border(1.dp, colors.hair, shape).verticalScroll(rememberScrollState()).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(title, fontFamily = song(), fontSize = 24.sp, lineHeight = 32.sp, color = colors.ink,
                    modifier = Modifier.semantics { heading() })
                Text(detail, fontFamily = song(), fontSize = 17.sp, lineHeight = 28.sp, color = colors.muted)
                Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeanButton("取消", { finish(false) }, Modifier.weight(1f), primary = false, enabled = decision == null)
                    MeanButton(confirm, { finish(true) }, Modifier.weight(1f), enabled = decision == null)
                }
            }
        }
    }
}

/** The host provides scrolling. Demo state, gestures and timers are local to this composition. */
@Composable
fun FeedbackSamples() {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FeedbackExample("017", "叠页弹窗") { LetterExample() }
        FeedbackExample("018", "可拖动半屏面板") { SheetExample() }
        FeedbackExample("019", "确认气泡") { BookmarkExample() }
        FeedbackExample("020", "动态提示") { ToastExample() }
        FeedbackExample("021", "顶部通知") { NoticeExample() }
        FeedbackExample("022", "长按菜单") { ContextExample() }
        FeedbackExample("023", "进度气泡") { ImportExample() }
        FeedbackExample("024", "撤销操作") { UndoExample() }
        FeedbackExample("037", "环形时间选择") { DialExample() }
        FeedbackExample("038", "专注计时") { TimerExample(true) }
        FeedbackExample("039", "倒计时") { TimerExample(false) }
        FeedbackExample("065", "果冻加载球") { LoadingExample() }
        FeedbackExample("066", "骨架屏") { SkeletonExample() }
        FeedbackExample("067", "下拉刷新") { RefreshExample() }
        FeedbackExample("068", "环形进度") { ProgressExample() }
        FeedbackExample("069", "空状态") { EmptyExample() }
        FeedbackExample("070", "网络异常") { RetryExample() }
        FeedbackExample("071", "成功反馈") { SuccessExample() }
        FeedbackExample("072", "错误反馈") { ErrorExample() }
    }
}

@Composable
private fun FeedbackExample(number: String, name: String, content: @Composable ColumnScope.() -> Unit) {
    val c = meanPalette()
    Glass(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(number, color = c.muted, fontFamily = mathFont(), fontSize = 14.sp)
                Text(name, fontFamily = song(), fontSize = 19.sp, color = c.ink, modifier = Modifier.semantics { heading() })
            }
            content()
        }
    }
}

@Composable
private fun FeedbackNote(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, fontSize = 14.sp, color = meanPalette().muted, lineHeight = 21.sp)
}

@Composable
private fun LetterExample() {
    var page by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf(false) }
    val titles = listOf("湖畔来信", "暮色", "归途")
    val letters = listOf("第一班渡船还没有来，岸上的人也不急。水面平得像一张没有写过字的纸。", "日落时分，山和影子之间只剩一条窄窄的光。", "鞋子带着远方的泥土，走回这条熟悉的街。")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconAction("prev", "上一封", { page = (page + 2) % 3 })
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            MeanButton("拆阅 · ${titles[page]}", { open = true })
        }
        IconAction("next", "下一封", { page = (page + 1) % 3 })
    }
    if (open) key(page) { ConfirmLayer(titles[page], letters[page], "下一封", { page = (page + 1) % 3 }, { open = false }) }
}

@Composable
private fun SheetExample() {
    val c = meanPalette()
    val motion = motionEnabled()
    val density = LocalDensity.current
    val maxDrag = with(density) { 140.dp.toPx() }
    var stop by remember { mutableStateOf(1) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val target = (2 - stop) * 70f
    val slide by animateFloatAsState(drag ?: target, if (!motion || drag != null) snap() else spring(.77f, 370f), label = "半屏吸附")
    val selectedStop by rememberUpdatedState(stop)
    val currentSlide by rememberUpdatedState(slide)
    Box(Modifier.fillMaxWidth().height(226.dp).clip(RoundedCornerShape(22.dp))
        .background(Brush.linearGradient(listOf(c.blue.copy(.26f), c.paper, c.green.copy(.32f))))) {
        Canvas(Modifier.matchParentSize()) {
            repeat(3) { i ->
                val y = size.height * (.26f + i * .115f)
                val ridge = Path().apply {
                    moveTo(0f, y)
                    cubicTo(size.width * .31f, y - 110f, size.width * .63f, y + 116f, size.width, y - 23f)
                    lineTo(size.width, size.height); lineTo(0f, size.height); close()
                }
                drawPath(ridge, c.green.copy(alpha = .09f + i * .065f))
            }
        }
        FeedbackNote("清晨　·　湖畔", Modifier.padding(14.dp))
        val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        Column(Modifier.fillMaxSize().offset { androidx.compose.ui.unit.IntOffset(0, (8f + (drag ?: slide)).dp.roundToPx()) }
            .graphicsLayer { scaleX = if (motion && drag != null) 1f - .04f * abs((drag ?: target) - target) / 140f else 1f }
            .clip(shape).background(c.paper.copy(alpha = .94f)).padding(horizontal = 16.dp)) {
            Box(Modifier.fillMaxWidth().height(44.dp)
                .semantics { contentDescription = "面板高度"; stateDescription = listOf("收起", "半屏", "展开")[stop] }
                .pointerInput(maxDrag) {
                    var origin = 0f
                    var dy = 0f
                    detectVerticalDragGestures(
                        onDragStart = { origin = currentSlide; dy = 0f; drag = origin },
                        onDragCancel = { drag = null },
                        onDragEnd = {
                            val p = drag ?: origin
                            stop = if (abs(p - (2 - selectedStop) * 70f) < 40f) selectedStop else (2 - (p / 70f).roundToInt()).coerceIn(0, 2)
                            drag = null
                        }
                    ) { change, delta ->
                        change.consume(); dy += delta
                        val raw = origin + dy / maxDrag * 140f
                        val inBounds = raw.coerceIn(0f, 140f)
                        drag = inBounds + 11f * tanh((raw - inBounds) / 22f)
                    }
                }.clickable(onClickLabel = "切换高度") { stop = (stop + 1) % 3 }, contentAlignment = Alignment.Center) {
                Box(Modifier.width(if (drag != null) 58.dp else 38.dp).height(4.dp).background(c.muted.copy(.5f), CircleShape))
            }
            AnimatedContent(drag != null, transitionSpec = { fadeIn(tween(if (motion) 170 else 0)) togetherWith fadeOut(tween(if (motion) 90 else 0)) }, label = "面板正文") { moving ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (moving) LoadingLines() else {
                        Text("湖畔来信", fontFamily = song(), fontSize = 20.sp, color = c.ink)
                        FeedbackNote("清晨　·　晴　·　八月")
                        Text("风把书翻到我喜欢的那一页，又替我读了一遍。傍晚到了，记得给自己留一盏灯。", fontFamily = song(), fontSize = 16.sp, lineHeight = 26.sp, color = c.ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkExample() {
    var saved by remember { mutableStateOf(true) }
    var open by remember { mutableStateOf(false) }
    val gap = with(LocalDensity.current) { 54.dp.roundToPx() }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("向光生长", Modifier.weight(1f), fontFamily = song(), fontSize = 19.sp, color = meanPalette().ink)
        Box {
            MeanButton(if (saved) "移出收藏" else "重新收藏", { if (saved) open = true else saved = true }, primary = !saved)
            if (open) Popup(alignment = Alignment.BottomEnd, offset = IntOffset(0, -gap),
                properties = PopupProperties(focusable = true), onDismissRequest = { open = false }) {
                Glass(Modifier.width(252.dp).background(meanPalette().paper, RoundedCornerShape(22.dp)), 22.dp) {
                    Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("移出收藏夹？", fontFamily = song(), color = meanPalette().ink, fontSize = 18.sp)
                        FeedbackNote("原笔记会保留在书桌里。")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeanButton("保留", { open = false }, Modifier.weight(1f), primary = false)
                            MeanButton("移出", { open = false; saved = false }, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToastExample() {
    val c = meanPalette()
    val motion = motionEnabled()
    val messages = listOf("已收藏", "保存失败，请重试", "已移出收藏夹")
    var index by remember { mutableStateOf(0) }
    var visible by remember { mutableStateOf(false) }
    var ticket by remember { mutableIntStateOf(0) }
    LaunchedEffect(ticket) { if (visible) { delay(2200); visible = false } }
    Box(Modifier.fillMaxWidth().height(58.dp), contentAlignment = Alignment.Center) {
        androidx.compose.animation.AnimatedVisibility(visible = visible,
            enter = fadeIn(tween(if (motion) 175 else 0)) + slideInVertically(tween(if (motion) 240 else 0)) { it / 3 },
            exit = fadeOut(tween(if (motion) 160 else 0))) {
            Glass(radius = 30.dp) {
                Row(Modifier.animateContentSize(tween(if (motion) 235 else 0)).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MeanIcon(listOf("check", "close", "folder")[index], null, Modifier.size(17.dp))
                    Text(messages[index], Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fontSize = 14.sp, color = c.ink)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("成功", "失败", "移除").forEachIndexed { i, text ->
            MeanButton(text, { index = i; visible = true; ticket++ }, Modifier.weight(1f), primary = visible && index == i)
        }
    }
}

@Composable
private fun NoticeExample() {
    val c = meanPalette()
    val motion = motionEnabled()
    var visible by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var dy by remember { mutableFloatStateOf(0f) }
    val cutoff = with(LocalDensity.current) { 34.dp.toPx() }
    val y by animateFloatAsState(dy, if (!motion || dy != 0f) snap() else spring(.82f, 365f), label = "来信位置")
    val duration = if (motion) 290 else 0
    BackHandler(visible) { visible = false }
    Box(Modifier.fillMaxWidth().clipToBounds(), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(visible, enter = slideInVertically(tween(duration)) { -it } + fadeIn(tween(duration)),
            exit = slideOutVertically(tween(duration)) { -it } + fadeOut(tween(duration))) {
            Glass(Modifier.fillMaxWidth().graphicsLayer { translationY = if (dy == 0f) y else dy }) {
                Row(Modifier.fillMaxWidth().pointerInput(cutoff) {
                    detectVerticalDragGestures(onDragCancel = { dy = 0f }, onDragEnd = {
                        if (dy < -cutoff) visible = false
                        dy = 0f
                    }) { e, amount -> e.consume(); dy = (dy + amount).coerceIn(-cutoff * 2.5f, cutoff / 3f) }
                }.clickable { expanded = !expanded }.padding(start = 15.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    MeanIcon("book", null)
                    Text("有一封新来信", Modifier.weight(1f), fontFamily = song(), fontSize = 17.sp, color = c.ink)
                    IconAction("close", "收起来信", { visible = false })
                }
                androidx.compose.animation.AnimatedVisibility(expanded, enter = expandVertically(tween(duration)) + fadeIn(tween(duration)),
                    exit = shrinkVertically(tween(duration)) + fadeOut(tween(duration))) {
                    Text("雾散的时候，渡船刚好靠岸。沿着岸边那条小路走，就能看见我。", Modifier.padding(16.dp),
                        fontSize = 16.sp, lineHeight = 26.sp, fontFamily = song(), color = c.ink)
                }
            }
        }
    }
    MeanButton(if (visible) "收起" else "接收来信", { if (!visible) expanded = false; visible = !visible })
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContextExample() {
    val c = meanPalette()
    var open by remember { mutableStateOf(false) }
    var liked by remember { mutableStateOf(false) }
    var cover by remember { mutableStateOf(false) }
    val lifted by animateFloatAsState(if (open) 1f else 0f, if (motionEnabled()) spring(.81f, 285f) else snap(), label = "提起画片")
    Box(Modifier.fillMaxWidth().padding(5.dp)) {
        val shape = RoundedCornerShape(21.dp)
        Box(Modifier.fillMaxWidth().height(129.dp).graphicsLayer {
            translationY = -6.dp.toPx() * lifted; rotationZ = -2f * lifted; shadowElevation = 13.dp.toPx() * lifted
            this.shape = shape
        }.clip(shape).background(Brush.verticalGradient(listOf(c.blue.copy(.32f), c.green.copy(.24f), c.paper)))
            .combinedClickable(onClick = { open = true }, onLongClickLabel = "展开菜单", onLongClick = { open = true })) {
            Canvas(Modifier.matchParentSize()) {
                val w = size.width; val h = size.height
                drawCircle(c.sun.copy(.72f), h * .16f, Offset(.69f * w, .36f * h))
                repeat(3) { i ->
                    val base = h * (.49f + .1f * i)
                    val path = Path().apply {
                        moveTo(0f, base); cubicTo(w * .3f, base - h * .54f, w * .65f, base + h * .52f, w, base - h * .28f)
                        lineTo(w, h); lineTo(0f, h); close()
                    }
                    drawPath(path, c.green.copy(.12f + .05f * i))
                }
            }
            IconAction("more", "相片菜单", { open = true }, Modifier.align(Alignment.TopEnd))
            Text((if (liked) "喜欢 · " else "") + (if (cover) "影集封面" else "山间薄雾"),
                Modifier.align(Alignment.BottomStart).padding(15.dp), fontFamily = song(), fontSize = 20.sp, color = c.ink)
        }
        if (open) Popup(alignment = Alignment.CenterEnd, onDismissRequest = { open = false }, properties = PopupProperties(focusable = true)) {
            Glass(Modifier.width(155.dp).background(c.paper, RoundedCornerShape(22.dp)), 22.dp) {
                listOf(if (liked) "取消喜欢" else "喜欢", if (cover) "取消封面" else "设为封面", "取消").forEachIndexed { i, label ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).gelPress().clickable {
                        if (i == 0) liked = !liked
                        if (i == 1) cover = !cover
                        open = false
                    }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MeanIcon(listOf("bookmark", "book", "close")[i], null, Modifier.size(17.dp))
                        Text(label, fontSize = 14.sp, color = c.ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportExample() {
    val c = meanPalette()
    val motion = motionEnabled()
    var running by remember { mutableStateOf(false) }
    var step by remember { mutableIntStateOf(0) }
    val progress by animateFloatAsState(step / 5f, if (motion) spring(.71f, 270f) else snap(), label = "纸页进度")
    LaunchedEffect(running) {
        if (running) {
            repeat(5) { delay(460); step++ }
            delay(330); running = false
        }
    }
    Box(Modifier.widthIn(max = 240.dp).fillMaxWidth().height(146.dp)) {
        Box(Modifier.fillMaxWidth().height(136.dp).clipToBounds(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.width(155.dp).padding(top = 10.dp).graphicsLayer {
                translationY = progress * 132.dp.toPx()
                val bite = if (motion) sin(progress * PI * 5).toFloat() else 0f
                rotationZ = if (running) bite * 2f else -3f
                scaleX = 1 - .065f * abs(bite); scaleY = 1 + bite * .05f
            }.shadow(4.dp, RoundedCornerShape(13.dp)).background(c.paper).padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MeanIcon("folder", null, Modifier.size(27.dp), c.sun)
                Text("街巷声音采集表", fontFamily = song(), color = c.ink, fontSize = 17.sp)
                FeedbackNote("PDF · 78 KB")
            }
            if (step == 5 && !running) MeanIcon("check", "示例已导入", Modifier.align(Alignment.Center).size(42.dp), c.green)
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(16.dp).graphicsLayer {
            scaleY = if (motion) 1f + abs(sin(progress * PI * 5)).toFloat() * .34f else 1f
        }.clip(CircleShape).background(c.paper).padding(4.dp)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(c.green, CircleShape))
        }
    }
    MeanButton(if (running) "取消导入 · ${step * 20}%" else if (step == 5) "再次导入" else "导入示例", {
        step = 0; running = !running
    })
}

@Composable
private fun UndoExample() {
    val c = meanPalette()
    var removed by remember { mutableStateOf(false) }
    var expired by remember { mutableStateOf(false) }
    val motion = motionEnabled()
    val time = remember { Animatable(1f) }
    LaunchedEffect(removed) {
        time.snapTo(1f)
        if (removed) {
            val line = if (motion) launch { time.animateTo(0f, tween(5000, easing = LinearEasing)) } else null
            // The undo window must not depend on Android's animation duration scale.
            delay(5000)
            line?.cancel()
            if (removed) expired = true
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (removed) "已移除《暮色》" else "暮色", Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, fontSize = 18.sp, fontFamily = song(), color = c.ink)
        if (expired) MeanButton("恢复示例", { removed = false; expired = false }, primary = false)
        else if (removed) MeanButton("撤销", { removed = false; expired = false })
        else IconAction("trash", "移除暮色", { removed = true })
    }
    if (removed && !expired) Box(Modifier.fillMaxWidth(time.value).height(2.dp).background(c.green, CircleShape))
}

private fun clockText(seconds: Int): String = (seconds / 60).toString().padStart(2, '0') + ":" + (seconds % 60).toString().padStart(2, '0')

/** Stable digit cells leave punctuation still even when the minute rolls over. */
@Composable
private fun FeedbackDigits(value: String, numberSize: Int = 30) {
    val c = meanPalette()
    val motion = motionEnabled()
    val font = mathFont()
    Row(Modifier.clearAndSetSemantics { contentDescription = value }, verticalAlignment = Alignment.CenterVertically) {
        value.forEach { character ->
            if (character.isDigit()) {
                AnimatedContent(character, transitionSpec = {
                    val direction = if ((targetState - initialState + 10) % 10 in 1..5) 1 else -1
                    val ms = if (motion) 210 else 0
                    ((slideInVertically(tween(ms)) { direction * it } + fadeIn(tween(ms))) togetherWith
                        (slideOutVertically(tween(ms)) { -direction * it } + fadeOut(tween(ms))))
                        .using(SizeTransform(clip = true) { _, _ -> snap() })
                }, label = "数字滚动") { digit ->
                    Text(digit.toString(), color = c.ink, fontSize = numberSize.sp, fontFamily = font)
                }
            } else Text(character.toString(), color = c.ink, fontSize = numberSize.sp, fontFamily = font)
        }
    }
}

@Composable
private fun DialExample() {
    val c = meanPalette()
    var unit by remember { mutableIntStateOf(0) }
    var minutes by remember { mutableIntStateOf(8 * 60 + 30) }
    val turns = if (unit == 0) 24 else 60
    val part = if (unit == 0) minutes / 60 else minutes % 60
    val increment = if (unit == 0) 60 else 1
    fun step(d: Int) { minutes = Math.floorMod(minutes + d * increment, 1440) }
    Segment(listOf("小时", "分钟"), unit, { unit = it }, Modifier.fillMaxWidth())
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        IconAction("minus", "前移一格", { step(-1) })
        Box(Modifier.weight(1f, fill = false).size(166.dp).aspectRatio(1f).semantics {
            contentDescription = if (unit == 0) "小时" else "分钟"
            stateDescription = clockText(minutes)
            progressBarRangeInfo = ProgressBarRangeInfo(part.toFloat(), 0f..(turns - 1).toFloat(), turns - 2)
            setProgress { requested -> step(requested.roundToInt().coerceIn(0, turns - 1) - part); true }
        }.pointerInput(unit) {
            val centerPoint = Offset(size.width / 2f, size.height / 2f)
            var last = 0f
            var sum = 0f
            var origin = 0
            fun angle(p: Offset) = atan2(p.y - centerPoint.y, p.x - centerPoint.x)
            detectDragGestures(
                onDragStart = { p -> origin = minutes; last = angle(p); sum = 0f },
                onDragCancel = { minutes = origin },
                onDrag = { change, _ ->
                    change.consume()
                    val next = angle(change.position)
                    sum += atan2(sin(next - last), cos(next - last))
                    last = next
                    val moved = (sum * turns / (2 * PI)).roundToInt()
                    minutes = Math.floorMod(origin + moved * increment, 1440)
                }
            )
        }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val r = size.minDimension * .46f
                fun point(i: Int, radius: Float): Offset {
                    val a = i * 2 * PI / turns
                    return center + Offset(sin(a).toFloat() * radius, -cos(a).toFloat() * radius)
                }
                drawCircle(c.paper, r)
                drawCircle(c.hair, r, style = Stroke(1.dp.toPx()))
                repeat(turns) { i ->
                    val bold = i % (if (unit == 0) 3 else 5) == 0
                    drawLine(if (bold) c.muted else c.hair, point(i, r * .94f), point(i, r * (if (bold) .79f else .86f)),
                        (if (bold) 2.dp else 1.5.dp).toPx(), StrokeCap.Round)
                }
                val cursor = point(part, r * .88f)
                drawCircle(c.sun.copy(.14f), 11.dp.toPx(), cursor)
                drawCircle(c.sun, 6.dp.toPx(), cursor)
            }
            FeedbackDigits(clockText(minutes), 25)
        }
        IconAction("plus", "后移一格", { step(1) })
    }
}

@Composable
private fun FeedbackRing(progress: Float, label: String, content: @Composable () -> Unit) {
    val c = meanPalette()
    val p = progress.coerceIn(0f, 1f)
    Box(Modifier.size(144.dp).semantics(mergeDescendants = true) {
        contentDescription = label
        progressBarRangeInfo = ProgressBarRangeInfo(p, 0f..1f)
    }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val edge = 9.dp.toPx(); val radius = size.minDimension / 2 - edge
            val path = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(c.hair, radius, style = path)
            drawArc(c.green, -90f, 360 * p, false, center - Offset(radius, radius), Size(radius * 2, radius * 2), style = path)
            val theta = p * 2 * PI
            val tip = center + Offset(sin(theta).toFloat() * radius, -cos(theta).toFloat() * radius)
            drawCircle(c.paper, 7.dp.toPx(), tip); drawCircle(c.green, 4.5.dp.toPx(), tip)
        }
        content()
    }
}

@Composable
private fun TimerExample(focus: Boolean) {
    val choices = listOf(15, 25, 45)
    var preset by remember { mutableIntStateOf(1) }
    var duration by remember { mutableIntStateOf(if (focus) 1500 else 90) }
    var left by remember { mutableLongStateOf(duration * 1000L) }
    var deadline by remember { mutableLongStateOf(0L) }
    val running = deadline > 0L
    val displayed = ((left + 999L) / 1000).toInt()
    fun reset(seconds: Int) {
        deadline = 0L
        duration = seconds.coerceIn(1, 5999)
        left = duration * 1000L
    }
    LaunchedEffect(deadline) {
        val end = deadline
        if (end == 0L) return@LaunchedEffect
        while (end == deadline) {
            left = (end - SystemClock.elapsedRealtime()).coerceAtLeast(0)
            if (left == 0L) { deadline = 0L; break }
            delay(minOf(200L, left))
        }
    }
    if (focus) Segment(choices.map { "$it 分钟" }, preset, { preset = it; reset(choices[it] * 60) }, Modifier.fillMaxWidth())
    FeedbackRing(left / (duration * 1000f), if (focus) "专注剩余" else "倒计时剩余") {
        FeedbackDigits(clockText(displayed), 31)
    }
    if (!focus && !running) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(60 to "分", 1 to "秒").forEach { (step, name) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconAction("minus", "减一$name", { reset(displayed - step) })
                    FeedbackNote(name)
                    IconAction("plus", "加一$name", { reset(displayed + step) })
                }
            }
        }
    }
    val label = when { running -> "暂停"; left == 0L -> "重新开始"; left < duration * 1000L -> "继续"; else -> "开始" }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MeanButton("重置", { reset(duration) }, Modifier.weight(1f), primary = false)
        MeanButton(label, {
            if (running) {
                left = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                deadline = 0L
            } else {
                if (left == 0L) left = duration * 1000L
                deadline = SystemClock.elapsedRealtime() + left
            }
        }, Modifier.weight(1f))
    }
}

@Composable
private fun LoadingExample() {
    val c = meanPalette()
    val motion = motionEnabled()
    var running by remember { mutableStateOf(false) }
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(running, motion) {
        pulse.snapTo(0f)
        if (running && motion) {
            repeat(3) { pulse.snapTo(0f); pulse.animateTo(1f, tween(1020, easing = LinearEasing)) }
            running = false
        } else if (running) { delay(3060); running = false }
    }
    Canvas(Modifier.size(145.dp, 64.dp).semantics { contentDescription = if (running) "加载中" else "已停止" }) {
        val phase = pulse.value * 2 * PI
        val gap = cos(phase).toFloat() * 27.dp.toPx()
        val pressure = 1 - abs(cos(phase).toFloat())
        val r = 14.dp.toPx()
        val left = center + Offset(gap, 0f); val right = center - Offset(gap, 0f)
        if (pressure > .24f) drawLine(c.ink, left, right, r * 1.65f * pressure, StrokeCap.Round)
        drawCircle(c.ink, r + pressure * 2.dp.toPx(), left)
        drawCircle(c.paper, r, right); drawCircle(c.ink, r, right, style = Stroke(1.5.dp.toPx()))
        drawCircle(c.paper.copy(.55f), r * .14f, left - Offset(r * .32f, r * .35f))
    }
    MeanButton(if (running) "停止" else "演示加载", { running = !running }, primary = !running)
}

@Composable
private fun LoadingLines(modifier: Modifier = Modifier) {
    val c = meanPalette()
    val motion = motionEnabled()
    val sweep = remember { Animatable(-.25f) }
    LaunchedEffect(motion) {
        if (motion) repeat(3) { sweep.snapTo(-.25f); sweep.animateTo(1.25f, tween(850, easing = LinearEasing)) }
    }
    Canvas(modifier.fillMaxWidth().height(76.dp).semantics { contentDescription = "加载中" }) {
        val x = size.width * sweep.value
        val tone = c.ink.copy(alpha = .09f)
        val shimmer = Brush.horizontalGradient(listOf(tone, c.ink.copy(.19f), tone), x - size.width * .25f, x + size.width * .25f)
        listOf(.49f, .92f, .73f).forEachIndexed { i, portion ->
            val y = (12 + i * 26).dp.toPx()
            drawLine(shimmer, Offset(6.dp.toPx(), y), Offset(size.width * portion, y), 10.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun SkeletonExample() {
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(loading) { if (loading) { delay(2250); loading = false } }
    Box(Modifier.fillMaxWidth().heightIn(min = 76.dp)) {
        if (loading) LoadingLines() else Column(Modifier.fillMaxWidth()) {
            Text("水边的清晨", fontSize = 18.sp, lineHeight = 25.sp, color = meanPalette().ink, fontFamily = song())
            Text("山影轻轻晃了一下，原来是岸边有人解开了船绳。", fontFamily = song(), color = meanPalette().muted, fontSize = 16.sp, lineHeight = 25.sp)
        }
    }
    MeanButton(if (loading) "取消" else "重新加载", { loading = !loading }, primary = false)
}

@Composable
private fun RefreshExample() {
    val c = meanPalette()
    val motion = motionEnabled()
    val threshold = with(LocalDensity.current) { 48.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    var waiting by remember { mutableStateOf(false) }
    var index by remember { mutableIntStateOf(0) }
    val poetry = listOf("行到水穷处，坐看云起时。", "月出惊山鸟，时鸣春涧中。", "空山新雨后，天气晚来秋。")
    val pull by animateFloatAsState(drag, if (motion && drag == 0f) spring(.79f, 340f) else snap(), label = "下拉回位")
    LaunchedEffect(waiting) { if (waiting) { delay(1450); index = (index + 1) % poetry.size; waiting = false } }
    Box(Modifier.fillMaxWidth().height(122.dp).clip(RoundedCornerShape(20.dp)).background(c.wash)
        .pointerInput(waiting, threshold) {
            if (!waiting) detectVerticalDragGestures(onDragCancel = { drag = 0f }, onDragEnd = {
                if (drag >= threshold) waiting = true
                drag = 0f
            }) { e, amount ->
                e.consume(); drag = (drag + amount).coerceIn(0f, threshold * 1.35f)
            }
        }, contentAlignment = Alignment.Center) {
        if (waiting) LoadingLines(Modifier.padding(horizontal = 22.dp)) else {
            if (drag > 0f) FeedbackNote(if (drag >= threshold) "松手换一句" else "继续下拉", Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
            Text(poetry[index], Modifier.padding(12.dp).graphicsLayer { translationY = (if (drag > 0f) drag else pull) * .52f },
                color = c.ink, fontFamily = song(), fontSize = 18.sp, textAlign = TextAlign.Center)
        }
    }
    MeanButton(if (waiting) "取消" else "换一句", { waiting = !waiting }, primary = false)
}

@Composable
private fun ProgressExample() {
    val motion = motionEnabled()
    var count by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (active) {
            while (count < 100) { delay(105); count = (count + 3).coerceAtMost(100) }
            active = false
        }
    }
    val shown by animateFloatAsState(count / 100f, if (motion) tween(110, easing = LinearEasing) else snap(), label = "进度线")
    FeedbackRing(shown, "演示进度") { FeedbackDigits("$count%", 28) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MeanButton("重置", { active = false; count = 0 }, Modifier.weight(1f), primary = false)
        MeanButton(if (active) "暂停" else if (count in 1..99) "继续" else "演示进度", {
            if (count == 100) count = 0
            active = !active
        }, Modifier.weight(1f))
    }
}

@Composable
private fun EmptyExample() {
    val c = meanPalette()
    var added by remember { mutableStateOf(false) }
    if (!added) {
        Canvas(Modifier.size(155.dp, 84.dp)) {
            val k = size.width / 155f
            val outline = Stroke(1.8f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawCircle(c.sun.copy(.67f), 18 * k, Offset(109 * k, 24 * k))
            val book = Path().apply {
                moveTo(12*k, 53*k); lineTo(69*k, 49*k); lineTo(85*k, 59*k); lineTo(137*k, 53*k)
                lineTo(129*k, 74*k); lineTo(80*k, 78*k); lineTo(16*k, 73*k); close()
            }
            drawPath(book, c.paper); drawPath(book, c.ink, style = outline)
            val cat = Path().apply {
                moveTo(39*k, 60*k); quadraticBezierTo(39*k, 31*k, 66*k, 38*k)
                lineTo(67*k, 17*k); lineTo(81*k, 29*k); lineTo(95*k, 29*k); lineTo(106*k, 16*k)
                quadraticBezierTo(115*k, 49*k, 99*k, 58*k); quadraticBezierTo(75*k, 66*k, 39*k, 60*k); close()
            }
            drawPath(cat, c.paper); drawPath(cat, c.ink, style = outline)
            drawCircle(c.ink, 2*k, Offset(79*k, 42*k)); drawCircle(c.ink, 2*k, Offset(96*k, 42*k))
            val mouth = Path().apply { moveTo(84*k, 47*k); quadraticBezierTo(88*k, 52*k, 92*k, 47*k) }
            drawPath(mouth, c.ink, style = outline)
            drawLine(c.ink, Offset(27*k, 67*k), Offset(66*k, 70*k), 1.6f*k, StrokeCap.Round)
            drawLine(c.ink, Offset(123*k, 64*k), Offset(93*k, 68*k), 1.6f*k, StrokeCap.Round)
        }
        FeedbackNote("还没有收藏的摘句")
    } else Text("小楼一夜听春雨，深巷明朝卖杏花。", fontFamily = song(), fontSize = 19.sp, lineHeight = 30.sp, color = c.ink)
    MeanButton(if (added) "移除示例" else "添加示例摘句", { added = !added }, primary = !added)
}

@Composable
private fun RetryExample() {
    var state by remember { mutableIntStateOf(0) }
    LaunchedEffect(state) { if (state == 1) { delay(1200); state = 2 } }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MeanIcon(if (state == 2) "check" else "download", null)
        Text(listOf("模拟离线，未能载入简报。", "正在重试…", "示例连接已恢复")[state],
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, fontSize = 15.sp, color = meanPalette().ink)
        MeanButton(listOf("重试", "取消", "模拟离线")[state], { state = if (state == 0) 1 else 0 }, primary = state == 0)
    }
}

@Composable
private fun SuccessExample() {
    val c = meanPalette()
    val motion = motionEnabled()
    val progress = remember { Animatable(0f) }
    var accepted by remember { mutableStateOf(false) }
    LaunchedEffect(accepted, motion) {
        val target = if (accepted) 1f else 0f
        if (motion) progress.animateTo(target, tween(290, easing = FastOutSlowInEasing)) else progress.snapTo(target)
    }
    Row(Modifier.clip(CircleShape).background(c.ink).gelPress().clickable { accepted = !accepted }
        .padding(horizontal = 21.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(19.dp)) {
            val f = progress.value
            val a = Offset(size.width * .1f, size.height * .5f)
            val b = Offset(size.width * .39f, size.height * .78f)
            val end = Offset(size.width * .91f, size.height * .18f)
            val w = 2.dp.toPx()
            if (f > 0) drawLine(c.milk, a, a + (b - a) * (f * 3).coerceAtMost(1f), w, StrokeCap.Round)
            if (f > 1f / 3) drawLine(c.milk, b, b + (end - b) * ((f * 3 - 1) / 2), w, StrokeCap.Round)
            if (f < 1f) drawCircle(c.milk.copy(alpha = (1 - f).coerceIn(0f, 1f)), size.width * .35f, style = Stroke(w * .7f))
        }
        Text(if (accepted) "已完成" else "标记完成", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = c.milk, fontSize = 14.sp)
    }
}

@Composable
private fun ErrorExample() {
    val c = meanPalette()
    val motion = motionEnabled()
    var text by remember { mutableStateOf("31") }
    var status by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    var attempts by remember { mutableIntStateOf(0) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(attempts, invalid) {
        shake.snapTo(0f)
        if (invalid && motion) for (x in listOf(-4f, 3f, -2f, 1f, 0f)) shake.animateTo(x, tween(48))
    }
    FeedbackNote("输入书签页码，范围为 1 至 30。")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(16.dp)
        BasicTextField(value = text, onValueChange = {
            text = it.take(6); invalid = false; status = ""
        }, modifier = Modifier.weight(1f).graphicsLayer { translationX = shake.value.dp.toPx() }
            .semantics { contentDescription = "书签页码"; if (invalid) error(status) }
            .background(c.paper, shape).border(1.dp, if (invalid) c.sun else c.hair, shape).padding(12.dp),
            textStyle = TextStyle(fontFamily = mathFont(), fontSize = 20.sp, color = c.ink), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), cursorBrush = SolidColor(c.ink))
        MeanButton("定位", {
            val page = text.toIntOrNull() ?: 0
            invalid = page !in 1..30
            status = if (invalid) "未找到该页，请输入 1 至 30。" else "已选中第 $page 页"
            attempts++
        })
    }
    if (status.isNotEmpty()) Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = if (invalid) c.sun else c.green, fontSize = 14.sp)
}

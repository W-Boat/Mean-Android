package dev.mean.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

// All material stays on the device. The request selects a prepared exercise and is
// kept verbatim as the brief. No model, file access, or background work is implied.
private data class RunSource(val title: String, val location: String, val excerpt: String)
private data class RunPassage(val heading: String, val text: String, val source: Int? = null)
private data class RunExercise(
    val title: String,
    val sources: List<RunSource>,
    val outline: List<RunPassage>,
    val questions: List<RunPassage>
)

private val streetExercise = RunExercise(
    "从西门到车站",
    listOf(
        RunSource("走访手记", "第 14 页", "上早课的日子，她总要绕到西门坐车。下雨时，还得先去宿舍借伞。"),
        RunSource("访谈摘录", "第 2 段", "小林说，那天在站台遇到了同学。后来两人约好，下回还坐这一班。")
    ),
    listOf(
        RunPassage("先走一遍那条路", "从一次具体的早课问起。请她从出宿舍讲到上车，路过什么地方，在哪儿停了一下。把借伞留作下雨时的追问。", 0),
        RunPassage("再把镜头留在站台", "换到小林的叙述，问那天是谁先开口，又是怎样约好下一次同行的。两份材料没有说明他们是不是同一位受访者。", 1),
        RunPassage("最后留一个空位", "约好了以后，他们真的又一起坐过车吗？等下一次访谈再填上答案。")
    ),
    listOf(
        RunPassage("问路线", "还记得最近一次赶早课吗？从关上宿舍门开始，能不能带我再走一次？", 0),
        RunPassage("问相遇", "在站台遇到同学时，你们先聊了什么？是谁提议下次一起走的？", 1),
        RunPassage("问变化", "从那以后，等车的这几分钟有什么不一样？如果想不起变化，也可以说说最近一次独自等车的情形。")
    )
)

private val windowExercise = RunExercise(
    "窗边空着的椅子",
    listOf(
        RunSource("页边摘记", "第 2 页", "窗边空出一把椅子。太阳斜过去，椅背的影子就落到了地上。"),
        RunSource("阅读札记", "第 5 页", "第二遍读到这里，我在‘空出’两个字后停了一会儿。")
    ),
    listOf(
        RunPassage("从一个动词读起", "把“空出”换成“有”，读一遍。椅子仍然在那里，原先坐着的那个人却像是从句子里消失了。", 0),
        RunPassage("把停顿也记下来", "第二次读时停住的地方，正好是那个动词。先把读者的停顿写在页边，和作者写下的东西分开。", 1),
        RunPassage("留给下一页", "还可以顺着光线读下去。下一次写到影子时，它会落在什么地方？")
    ),
    listOf(
        RunPassage("看得见什么", "先不说这段话让你想起谁。你能从句子里画出椅子、窗户和影子的位置吗？", 0),
        RunPassage("为什么停住", "那两个字让你想到的是一个人刚离开，还是一把椅子终于可以坐了？哪种读法能在原文里找到依据？", 1),
        RunPassage("接着写一句", "让时间再往前走一刻钟。只写眼前发生的变化，试着不直接说出心情。")
    )
)

private fun exerciseFor(prompt: String): RunExercise =
    if (listOf("访谈", "通勤", "走访", "车站").any { it in prompt }) streetExercise else windowExercise

private enum class RunPhase(val label: String) {
    Ready("待开始"), Active("进行中"), Paused("已暂停"), Failed("待重试"),
    Stopped("已停止"), Done("已完成")
}

private val runPlan = listOf("读入两条摘录", "并行核对出处", "编排回答")
private const val FirstRead = 12
private const val FirstProof = 20
private const val BothProofs = 28
private const val StartWriting = 35

private fun runStage(tick: Int, phase: RunPhase) = when {
    phase == RunPhase.Done -> 3
    tick >= BothProofs -> 2
    tick >= FirstRead -> 1
    else -> 0
}

@Composable
private fun RunReveal(visible: Boolean, content: @Composable () -> Unit) {
    if (motionEnabled()) {
        AnimatedVisibility(
            visible = visible,
            enter = expandVertically(tween(255), expandFrom = Alignment.Top) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(220), shrinkTowards = Alignment.Top) + fadeOut(tween(130))
        ) { content() }
    } else if (visible) content()
}

@Composable
private fun RunCaption(text: String, modifier: Modifier = Modifier, alert: Boolean = false) {
    val p = meanPalette()
    Text(text, modifier, color = if (alert) p.sun else p.muted, fontSize = 13.sp, lineHeight = 20.sp)
}

@Composable
private fun RunInk(text: String, modifier: Modifier = Modifier, size: Int = 17) {
    Text(text, modifier, color = meanPalette().ink, fontFamily = song(), fontSize = size.sp,
        lineHeight = (size * 1.75f).sp)
}

@Composable
private fun RunLink(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(13.dp)).gelPress().clickable(role = Role.Button, onClick = onClick)
        .sizeIn(minWidth = 44.dp, minHeight = 44.dp).padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
        Text(text, color = meanPalette().ink, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun RunChevron(open: Boolean) {
    val angle by animateFloatAsState(if (open) 90f else 0f,
        if (motionEnabled()) tween(220) else snap(), label = "Disclosure")
    MeanIcon("next", null, Modifier.size(16.dp).graphicsLayer { rotationZ = angle }, meanPalette().muted)
}

private fun Modifier.runDisclosure(open: Boolean, change: () -> Unit) =
    semantics { stateDescription = if (open) "已展开" else "已收起" }
        .clip(RoundedCornerShape(12.dp)).gelPress()
        .clickable(role = Role.Button, onClickLabel = if (open) "收起" else "展开", onClick = change)
        .heightIn(min = 46.dp)

// 089. A highlight moves only on an observed checkpoint. Pausing leaves a still, readable mark.
@Composable
private fun RunOrb(phase: RunPhase, step: Int) {
    val p = meanPalette()
    val fraction by animateFloatAsState(when (phase) {
        RunPhase.Ready -> 0f
        RunPhase.Done -> 1f
        else -> .2f + step * .21f
    }, if (motionEnabled()) tween(320) else snap(), label = "Run orb")
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2
            drawCircle(Brush.radialGradient(listOf(p.ink.copy(alpha = .74f), p.ink),
                Offset(radius * .52f, radius * .46f), radius * 1.76f))
            if (phase == RunPhase.Active || phase == RunPhase.Ready) {
                drawCircle(Brush.radialGradient(listOf(p.milk, p.milk.copy(alpha = .48f)),
                    Offset(radius * .68f, radius * .6f), radius),
                    radius * (.87f - fraction * .42f), Offset(radius * (.94f - fraction * .27f), radius * .9f))
            } else if (phase == RunPhase.Paused) {
                for (side in listOf(-1f, 1f)) {
                    val x = center.x + side * radius * .2f
                    drawLine(p.milk, Offset(x, radius * .68f), Offset(x, radius * 1.32f), 1.7.dp.toPx(), StrokeCap.Round)
                }
            } else if (phase == RunPhase.Failed) {
                drawLine(p.milk, Offset(radius, radius * .52f), Offset(radius, radius * 1.04f), 1.7.dp.toPx(), StrokeCap.Round)
                drawCircle(p.milk, 1.dp.toPx(), Offset(radius, radius * 1.4f))
            }
        }
        if (phase == RunPhase.Done || phase == RunPhase.Stopped) {
            MeanIcon(if (phase == RunPhase.Done) "check" else "close", null, Modifier.size(15.dp), p.milk)
        }
    }
}

// 090 / 098. The header and receipt keep their identity when the running step changes.
@Composable
private fun RunSummary(phase: RunPhase, stage: Int, open: Boolean, onToggle: () -> Unit) {
    val p = meanPalette()
    Row(Modifier.fillMaxWidth().runDisclosure(open, onToggle).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        RunOrb(phase, stage)
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(when (phase) {
                RunPhase.Ready -> "执行计划"
                RunPhase.Done -> "已整理两条摘录"
                RunPhase.Stopped -> "保留执行记录"
                else -> runPlan[stage]
            }, color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
            RunCaption("本地演示 · ${phase.label}", alert = phase == RunPhase.Failed)
        }
        Text("$stage / 3", color = p.muted, fontFamily = mathFont(), fontSize = 15.sp)
        RunChevron(open)
    }
}

// 091. Draw on each row so a growing connector follows changes in the open receipt's height.
@Composable
private fun RunCheckpoint(index: Int, stage: Int, phase: RunPhase, open: Boolean,
                          onToggle: () -> Unit, content: @Composable () -> Unit) {
    val p = meanPalette()
    val complete = index < stage
    val now = index == stage && phase != RunPhase.Ready
    val progress by animateFloatAsState(if (complete) 1f else 0f,
        if (motionEnabled()) tween(320) else snap(), label = "Completed step")
    Column(Modifier.fillMaxWidth().drawBehind {
        val anchor = Offset(12.dp.toPx(), 23.dp.toPx())
        val r = 8.dp.toPx()
        if (index < runPlan.lastIndex) {
            val from = anchor + Offset(0f, r)
            val to = anchor + Offset(0f, size.height - r)
            drawLine(p.hair, from, to, 1.dp.toPx())
            drawLine(p.ink, from, from + (to - from) * progress, 1.2.dp.toPx(), StrokeCap.Round)
        }
        val color = if (now && phase == RunPhase.Failed) p.sun else p.ink
        drawCircle(if (now || complete) color else p.hair, r, anchor, style = Stroke(1.2.dp.toPx()))
        if (now || progress > 0f) drawCircle(color, r * (.35f + .65f * progress), anchor)
        if (progress > 0f) {
            val a = anchor + Offset(-.5f * r, 0f)
            val b = anchor + Offset(-.13f * r, .38f * r)
            val c = anchor + Offset(.52f * r, -.4f * r)
            drawLine(p.milk, a, a + (b - a) * (progress * 2.5f).coerceAtMost(1f), 1.55.dp.toPx(), StrokeCap.Round)
            if (progress > .4f) drawLine(p.milk, b, b + (c - b) * ((progress - .4f) / .6f), 1.55.dp.toPx(), StrokeCap.Round)
        }
    }) {
        Row(Modifier.fillMaxWidth().runDisclosure(open, onToggle).padding(start = 34.dp, end = 3.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(runPlan[index], Modifier.weight(1f), color = if (complete || now) p.ink else p.muted,
                fontSize = 14.sp, lineHeight = 21.sp, fontWeight = if (now) FontWeight.Medium else FontWeight.Normal)
            RunCaption(when { complete -> "完成"; now -> phase.label; else -> "待处理" }, alert = now && phase == RunPhase.Failed)
            RunChevron(open)
        }
        RunReveal(open) {
            Column(Modifier.fillMaxWidth().padding(start = 34.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) { content() }
        }
    }
}

// 095 / 100. The citation and the execution log read from the same immutable excerpt.
@Composable
private fun RunCitation(source: RunSource, index: Int, open: Boolean, onToggle: () -> Unit) {
    val p = meanPalette()
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().runDisclosure(open, onToggle).padding(horizontal = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.background(if (open) p.ink else p.wash, RoundedCornerShape(6.dp, 10.dp, 10.dp, 3.dp))
            .sizeIn(minWidth = 29.dp, minHeight = 29.dp), contentAlignment = Alignment.Center) {
            Text("0${index + 1}", color = if (open) p.milk else p.ink, fontFamily = mathFont(), fontSize = 14.sp)
        }
        Text(source.title, Modifier.weight(1f), color = p.ink, fontSize = 14.sp, lineHeight = 20.sp)
        RunCaption(source.location)
        RunChevron(open)
    }
    RunReveal(open) {
        Column(Modifier.fillMaxWidth().background(p.wash, RoundedCornerShape(5.dp, 18.dp, 18.dp, 15.dp))
            .padding(start = 13.dp, top = 10.dp, end = 10.dp)) {
            SelectionContainer { RunInk(source.excerpt, size = 16) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RunCaption("内置摘录", Modifier.weight(1f))
                RunLink(if (copied) "已复制" else "复制原句") {
                    clipboard.setText(AnnotatedString(source.excerpt)); copied = true
                }
            }
        }
    }
}

// 092 / 093 / 094. Each tool receipt exposes its input, and only results already reached.
@Composable
private fun RunPlan(exercise: RunExercise, tick: Int, phase: RunPhase, onInspect: () -> Unit) {
    val stage = runStage(tick, phase)
    var active by rememberSaveable { mutableIntStateOf(-1) }
    var source by rememberSaveable { mutableIntStateOf(-1) }
    val selected = if (active == -1) stage else active
    runPlan.indices.forEach { index ->
        RunCheckpoint(index, stage, phase, selected == index, {
            onInspect(); active = if (selected == index) -2 else index
        }) {
            when (index) {
                0 -> {
                    RunCaption(if (tick >= FirstRead) "读入结果 · 两条内置原句" else "输入 · 两条内置原句")
                    exercise.sources.forEachIndexed { i, ref ->
                        RunCitation(ref, i, source == i) {
                            onInspect(); active = 0; source = if (source == i) -1 else i
                        }
                    }
                }
                1 -> exercise.sources.forEachIndexed { i, ref ->
                    val checked = tick >= if (i == 0) FirstProof else BothProofs
                    val failed = i == 1 && phase == RunPhase.Failed
                    Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        MeanIcon(if (checked) "check" else "book", null, Modifier.size(16.dp),
                            if (failed) meanPalette().sun else meanPalette().muted)
                        RunCaption(ref.title, Modifier.weight(1f))
                        RunCaption(when {
                            checked -> "已核对"
                            failed -> "位置缺失"
                            stage < 1 -> "待核对"
                            phase == RunPhase.Active -> "核对中"
                            else -> phase.label
                        }, alert = failed)
                    }
                }
                else -> RunCaption(when {
                    phase == RunPhase.Done -> "已保留两条出处。可在回答中查看原句。"
                    tick >= StartWriting -> "正在分段显示本地样例。"
                    else -> "将原句与追问分开编排，保留出处。"
                })
            }
        }
    }
    if (active != -1 && phase == RunPhase.Active) RunLink("跟随当前步骤") { active = -1 }
}

// 096. Editing pauses the current checkpoint. Cancelling leaves the old brief intact.
@Composable
private fun RunSupplement(initial: String, onCancel: () -> Unit, onApply: (String) -> Unit) {
    val p = meanPalette()
    var draft by rememberSaveable(initial) { mutableStateOf(initial) }
    BackHandler(onBack = onCancel)
    Column(Modifier.fillMaxWidth().background(p.wash, RoundedCornerShape(16.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RunCaption("补充会附在新文稿末尾")
        BasicTextField(value = draft, onValueChange = { if (it.length <= 240) draft = it },
            modifier = Modifier.fillMaxWidth().background(p.paper, RoundedCornerShape(10.dp))
                .semantics { contentDescription = "补充要求，最多 240 字" }.padding(11.dp),
            minLines = 2, maxLines = 5, textStyle = TextStyle(color = p.ink, fontSize = 16.sp, lineHeight = 24.sp),
            cursorBrush = SolidColor(p.ink), decorationBox = { inner ->
                Box { if (draft.isEmpty()) RunCaption("想再问一句什么？"); inner() }
            })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MeanButton("取消", onCancel, Modifier.weight(1f), primary = false)
            MeanButton(if (initial.isNotEmpty() && draft.isBlank()) "移除补充" else "记下补充",
                { onApply(draft.trim()) }, Modifier.weight(1f), enabled = initial.isNotBlank() || draft.isNotBlank())
        }
    }
}

private fun RunExercise.passages(branch: Int) = if (branch == 0) outline else questions

private fun RunExercise.document(branch: Int, prompt: String, supplement: String): String = buildString {
    append(title).append(if (branch == 0) " · 提纲" else " · 追问")
    append("\n\n本地演示 · 内置摘录")
    if (prompt.isNotBlank()) append("\n题记　").append(prompt)
    for (section in passages(branch)) {
        append("\n\n").append(section.heading).append('\n').append(section.text)
        section.source?.let { append("〔").append(it + 1).append("〕") }
    }
    append("\n\n原句与出处")
    sources.forEachIndexed { index, source ->
        append("\n〔").append(index + 1).append("〕").append(source.title)
            .append(" · ").append(source.location).append('\n').append(source.excerpt)
    }
    if (supplement.isNotBlank()) append("\n\n我的补充\n").append(supplement)
}

// 099. Stream only the built-in Chinese passages. The user's brief is never sliced into chunks.
@Composable
private fun RunProse(exercise: RunExercise, branch: Int, visible: Int, supplement: String,
                     openSource: Int, onSource: (Int) -> Unit, size: Int = 17) {
    val p = meanPalette()
    val passages = exercise.passages(branch)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(15.dp)) {
        Text(exercise.title, Modifier.semantics { heading() }, color = p.ink, fontFamily = song(),
            fontSize = (size + 7).sp, lineHeight = (size + 16).sp)
        passages.forEachIndexed { i, passage ->
            val offset = passages.take(i).sumOf { it.text.length }
            val shown = (visible - offset).coerceIn(0, passage.text.length)
            if (shown > 0) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("0${i + 1}", color = p.muted, fontFamily = mathFont(), fontSize = (size - 1).sp)
                        Text(passage.heading, Modifier.weight(1f).semantics { heading() }, color = p.ink,
                            fontSize = (size + 2).sp, fontFamily = song(), lineHeight = (size + 11).sp)
                    }
                    SelectionContainer { RunInk(passage.text.take(shown), size = size) }
                    val id = passage.source
                    if (id != null && shown == passage.text.length) {
                        RunCitation(exercise.sources[id], id, openSource == id) {
                            onSource(if (openSource == id) -1 else id)
                        }
                    }
                }
            }
        }
        if (supplement.isNotBlank() && visible >= passages.sumOf { it.text.length }) {
            Column(Modifier.fillMaxWidth().background(p.wash, RoundedCornerShape(15.dp)).padding(13.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                RunCaption("我的补充")
                SelectionContainer { RunInk(supplement, size = size) }
            }
        }
    }
}

// 103 / 104. The document review, including exactly what will be sent to the host,
// shares a sheet with the reader. Its scroll position is independent of the conversation.
@Composable
private fun RunFolio(exercise: RunExercise, branch: Int, document: String, supplement: String,
                     preview: Boolean, initialOffset: Int, onDismiss: (Int) -> Unit,
                     onConfirm: (() -> Unit)?) {
    val p = meanPalette()
    val scroll = rememberScrollState(initial = initialOffset)
    var source by rememberSaveable { mutableIntStateOf(-1) }
    var large by rememberSaveable { mutableStateOf(false) }
    val percent by remember(scroll) { derivedStateOf {
        when (val maximum = scroll.maxValue) {
            Int.MAX_VALUE -> 0
            0 -> 100
            else -> (scroll.value * 100f / maximum).toInt().coerceIn(0, 100)
        }
    } }
    Dialog(onDismissRequest = {
        if (!preview && source >= 0) source = -1 else onDismiss(scroll.value)
    }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(14.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight(.94f)
                .clip(RoundedCornerShape(26.dp)).background(p.paper).padding(horizontal = 18.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (preview) "新文稿预览" else "阅读", Modifier.weight(1f), color = p.ink,
                        fontFamily = song(), fontSize = 21.sp, lineHeight = 29.sp)
                    Text("$percent%", color = p.muted, fontFamily = mathFont(), fontSize = 15.sp)
                    RunLink(if (large) "标准" else "大字") { large = !large }
                    IconAction("close", "关闭", { onDismiss(scroll.value) })
                }
                Canvas(Modifier.fillMaxWidth().height(2.dp)) {
                    drawLine(p.hair, Offset.Zero, Offset(size.width, 0f), size.height)
                    drawLine(p.ink, Offset.Zero, Offset(size.width * percent / 100f, 0f), size.height)
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(vertical = 12.dp)) {
                    if (preview) {
                        SelectionContainer { RunInk(document, size = if (large) 21 else 17) }
                    } else {
                        RunProse(exercise, branch, Int.MAX_VALUE, supplement, source, { source = it },
                            size = if (large) 21 else 17)
                    }
                }
                if (preview && onConfirm != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MeanButton("取消", { onDismiss(scroll.value) }, Modifier.weight(1f), primary = false)
                        MeanButton("存为新文稿", onConfirm, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

// 101 / 102. The alternatives never replace each other. Each owns its read position,
// open citation and submission flag; no effect invokes the save callback on restoration.
@Composable
private fun RunAnswer(exercise: RunExercise, prompt: String, supplement: String,
                      visible: Int, complete: Boolean, onSave: ((String) -> Unit)?) {
    var branch by rememberSaveable { mutableIntStateOf(0) }
    val memory = rememberSaveableStateHolder()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (complete) {
            RunCaption("本地样例 · 两种编排")
            Segment(listOf("按提纲", "按追问"), branch, { branch = it }, Modifier.fillMaxWidth())
        } else RunCaption("本地样例 · 提纲")
        val choice = if (complete) branch else 0
        memory.SaveableStateProvider(choice) {
            var source by rememberSaveable { mutableIntStateOf(-1) }
            var offset by rememberSaveable { mutableIntStateOf(0) }
            var submitted by rememberSaveable { mutableStateOf(false) }
            var sheet by rememberSaveable { mutableIntStateOf(0) }
            var message by remember { mutableStateOf("") }
            val clipboard = LocalClipboardManager.current
            val document = remember(exercise, choice, prompt, supplement) {
                exercise.document(choice, prompt, supplement)
            }
            BackHandler(enabled = sheet == 0 && source >= 0) { source = -1 }
            RunProse(exercise, choice, if (complete) Int.MAX_VALUE else visible, supplement, source, { source = it })
            if (complete) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    RunLink("复制全文") {
                        clipboard.setText(AnnotatedString(document)); message = "已复制正文和出处"
                    }
                    RunLink("阅读") { sheet = 1 }
                    Spacer(Modifier.weight(1f))
                    if (onSave != null) {
                        MeanButton(if (submitted) "已提交" else "存为新稿", { sheet = 2 }, enabled = !submitted)
                    } else RunLink("预览文稿") { sheet = 2 }
                }
                if (message.isNotEmpty()) RunCaption(message,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (sheet != 0) {
                    val preview = sheet == 2
                    val save: (() -> Unit)? = if (onSave == null || submitted) null else {
                        {
                            if (!submitted && sheet == 2) {
                                submitted = true
                                sheet = 0
                                try {
                                    onSave(document)
                                } catch (_: Exception) {
                                    submitted = false
                                    message = "未能保存，请重试或复制全文。"
                                }
                            }
                        }
                    }
                    RunFolio(exercise, choice, document, supplement, preview, if (preview) 0 else offset,
                        onDismiss = { if (!preview) offset = it; sheet = 0 }, onConfirm = save)
                }
            }
        }
    }
}

// 097. Failure is only injected into the labelled lab exercise, once per attempt.
// One cancellable clock owns both the ledger and the answer. The saved tick is the
// checkpoint; a retry continues from it, never re-reading a completed source.
@Composable
private fun RunSession(prompt: String, exercise: RunExercise, onSave: ((String) -> Unit)?,
                       modifier: Modifier = Modifier, practice: Boolean = false) {
    var phase by rememberSaveable { mutableStateOf(if (practice) RunPhase.Ready else RunPhase.Active) }
    var tick by rememberSaveable { mutableIntStateOf(0) }
    var expanded by rememberSaveable { mutableStateOf(true) }
    var inspected by rememberSaveable { mutableStateOf(false) }
    var handled by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var supplement by rememberSaveable { mutableStateOf("") }
    var written by rememberSaveable { mutableIntStateOf(0) }
    val total = remember(exercise) { exercise.outline.sumOf { it.text.length } }
    val motion = motionEnabled()
    val holder = rememberSaveableStateHolder()
    val stage = runStage(tick, phase)
    LaunchedEffect(phase, motion) {
        while (phase == RunPhase.Active) {
            delay(if (tick < StartWriting) 135L else 48L)
            if (phase != RunPhase.Active) break
            if (tick < StartWriting) {
                tick++
                if (practice && tick == FirstProof && !handled) {
                    handled = true
                    phase = RunPhase.Failed
                }
            } else {
                written = if (motion) (written + 4).coerceAtMost(total) else total
                if (written == total) {
                    phase = RunPhase.Done
                    if (!inspected) expanded = false
                }
            }
        }
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Glass(Modifier.fillMaxWidth(), radius = 22.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RunSummary(phase, stage, expanded) { inspected = true; expanded = !expanded }
                RunReveal(expanded) {
                    holder.SaveableStateProvider("plan") {
                        Column(Modifier.fillMaxWidth()) {
                            Text(prompt.ifBlank { exercise.title }, Modifier.padding(horizontal = 5.dp, vertical = 6.dp),
                                color = meanPalette().muted, fontSize = 14.sp, lineHeight = 21.sp,
                                maxLines = 3, overflow = TextOverflow.Ellipsis)
                            RunPlan(exercise, tick, phase) { inspected = true }
                        }
                    }
                }
                if (phase == RunPhase.Failed) RunCaption("演示故障 · 第二条摘录缺少页码，第一条已保留。重试将恢复样例页码。",
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }, alert = true)
                if (phase == RunPhase.Stopped) RunCaption("停在第 ${stage + 1} 步。重试会从这里继续。")
                if (supplement.isNotEmpty() && !editing && phase != RunPhase.Done) {
                    RunCaption("我的补充 · $supplement")
                }
                if (editing) {
                    RunSupplement(supplement, { editing = false }) { supplement = it; editing = false }
                } else when (phase) {
                    RunPhase.Ready -> MeanButton("开始故障演练", { phase = RunPhase.Active }, Modifier.fillMaxWidth())
                    RunPhase.Active, RunPhase.Paused -> {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            RunLink("补充") { phase = RunPhase.Paused; editing = true }
                            RunLink("停止") { phase = RunPhase.Stopped }
                            Spacer(Modifier.weight(1f))
                            if (phase == RunPhase.Active) MeanButton("暂停", { phase = RunPhase.Paused }, primary = false)
                            else MeanButton("继续", { phase = RunPhase.Active })
                        }
                    }
                    RunPhase.Failed, RunPhase.Stopped -> {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (phase == RunPhase.Failed) RunLink("停止") { phase = RunPhase.Stopped }
                            Spacer(Modifier.weight(1f))
                            MeanButton("重试本步", { phase = RunPhase.Active })
                        }
                    }
                    RunPhase.Done -> if (practice) {
                        RunLink("重看演练") {
                            phase = RunPhase.Ready; tick = 0; written = 0; inspected = false
                            expanded = true; handled = false; supplement = ""
                        }
                    }
                }
            }
        }
        if (written > 0) RunAnswer(exercise, prompt, supplement, written, phase == RunPhase.Done, onSave)
    }
}

/** Local, self-contained execution record. Only a confirmed document leaves the component. */
@Composable
fun AgentRun(prompt: String, onSave: (String) -> Unit, modifier: Modifier = Modifier) {
    key(prompt) {
        RunSession(prompt, remember(prompt) { exerciseFor(prompt) }, onSave, modifier)
    }
}

/** 089–104. Embedded specimens, with no page, navigation, or connection to personal storage. */
@Composable
fun RunSamples() {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        RunCaption("089–098　执行与恢复")
        RunSession("把走访手记和访谈摘录排成提纲。", streetExercise, null, practice = true)
        RunCaption("099–104　回答与阅读 · 仅预览")
        RunAnswer(windowExercise, "怎样给一篇短文留一张阅读卡？", "", Int.MAX_VALUE, true, null)
    }
}

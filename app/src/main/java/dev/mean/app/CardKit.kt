package dev.mean.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val cardCorner = RoundedCornerShape(15.dp)

/** A scroll-free group for the component gallery. It owns no navigation or production data. */
@Composable
fun CardSamples() {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SampleSheet("107 · 108", "一周的阅读时刻") {
            CardDetail("示例记录 · 点选日期，或横向滑动查看读数")
            ReadingChart(listOf(18, 32, 24, 42, 35, 56, 41),
                listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日"), "分钟")
        }
        InterviewBuilder()
        ReadingPlanSample()
        EvidenceSample()
        StudySample()
        CorrectionSample()
        SafeLayoutSample()
        GrantSample()
        ImportRecoverySample()
    }
}

private data class InterviewPreset(val name: String, val use: String, val opening: String)

@Composable
private fun InterviewBuilder() {
    val routes = remember {
        listOf(
            InterviewPreset("按主题", "适合把不同人的记忆放在一起读", "先按地点、人物和时间分组，再对照不同叙述。"),
            InterviewPreset("按受访者", "适合保留每个人的讲述顺序", "每位受访者单独成节，依次记录相遇、经过和感受。")
        )
    }
    var route by rememberSaveable { mutableIntStateOf(0) }
    var topic by rememberSaveable { mutableStateOf("上学路上的人") }
    var extra by rememberSaveable { mutableStateOf(true) }
    var stage by rememberSaveable { mutableIntStateOf(0) }
    var result by rememberSaveable { mutableStateOf("") }
    val selected = routes[route]
    val plan = buildString {
        appendLine("《${topic.trim()}》 · ${selected.name}")
        appendLine(selected.opening)
        appendLine("开场　能说说你最近一次想起「${topic.trim()}」时的情形吗？")
        if (extra) appendLine("追问　当时还有谁在场？哪一句话让你记到现在？")
        append("核对　标明原句出处，把转述和观察分开。")
    }
    SampleSheet("105 · 106 · 109 · 115", "访谈提纲") {
        CardDetail(listOf("1 / 3　选择编排", "2 / 3　填写主题", "3 / 3　确认提纲", "已生成 · 本页示例")[stage])
        when (stage) {
            0 -> {
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    routes.forEachIndexed { i, item ->
                        CardOption(item.name, route == i, { route = i }, item.use)
                    }
                }
                CardParagraph(selected.opening)
                MeanButton("继续", { stage = 1 }, Modifier.fillMaxWidth())
            }
            1 -> {
                CardEdit(topic, "访谈主题") { topic = it }
                if (topic.isBlank() || topic.length > 60) CardMessage("请填写 1 至 60 个字符的主题。", true)
                MeanToggle(extra, "单列追问", { extra = it })
                CardPair("上一步", { stage = 0 }, "预览", { stage = 2 }, topic.isNotBlank() && topic.length <= 60)
            }
            2 -> {
                CardParagraph(plan)
                CardPair("修改", { stage = 1 }, "生成提纲", { result = plan; stage = 3 })
            }
            else -> {
                SelectionContainer { CardParagraph(result) }
                MeanButton("重新编排", { stage = 0 }, Modifier.fillMaxWidth(), primary = false)
            }
        }
        if (stage < 3 && result.isNotEmpty()) {
            MeanButton("返回上次成稿", { stage = 3 }, Modifier.fillMaxWidth(), primary = false)
        }
    }
}

private fun planClock(minute: Int): String = String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60)

private data class BusyPeriod(val name: String, val from: Int, val to: Int) {
    fun overlap(start: Int, end: Int) = (minOf(end, to) - maxOf(start, from)).coerceAtLeast(0)
}

@Composable
internal fun ReadingPlanSample() {
    val p = meanPalette()
    val busy = remember { listOf(BusyPeriod("读材料", 540, 585), BusyPeriod("讨论提纲", 645, 690)) }
    val lengths = listOf(15, 25, 45)
    var start by rememberSaveable { mutableIntStateOf(580) }
    var duration by rememberSaveable { mutableIntStateOf(1) }
    var acceptedStart by rememberSaveable { mutableIntStateOf(-1) }
    var acceptedLength by rememberSaveable { mutableIntStateOf(0) }
    var preview by remember { mutableStateOf(false) }
    var feedback by rememberSaveable { mutableStateOf("") }
    val length = lengths[duration]
    val end = start + length
    val overlaps = busy.filter { it.overlap(start, end) > 0 }
    val current = acceptedStart == start && acceptedLength == length
    fun change(minute: Int) {
        start = minute.coerceIn(480, 720 - lengths[duration])
        preview = false
        feedback = ""
    }
    fun available(minute: Int) = busy.none { it.overlap(minute, minute + length) > 0 }
    fun interval(at: Int, len: Int) = "${planClock(at)} – ${planClock(at + len)}"
    BackHandler(enabled = preview) { preview = false }
    SampleSheet("110 · 118", "给摘录留一段时间") {
        CardDetail("上午 08:00 至 12:00 · 仅调整示例，不写日历")
        val scheduled = BusyPeriod("整理摘录", start, end)
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            (busy + scheduled).sortedBy { it.from }.forEach { item ->
                val pending = item == scheduled
                Row(Modifier.fillMaxWidth().clip(cardCorner)
                    .background(if (pending) p.paper else p.wash.copy(alpha = 0f))
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(interval(item.from, item.to - item.from), fontFamily = mathFont(),
                        color = if (pending) p.ink else p.muted, fontSize = 16.sp)
                    Text(item.name, Modifier.weight(1f), color = p.ink, fontSize = 14.sp)
                    if (pending && overlaps.isNotEmpty()) CardDetail("冲突", notice = true)
                }
            }
        }
        if (preview) {
            CardParagraph("确定把整理摘录安排在 ${interval(start, length)}？")
            CardPair("返回调整", { preview = false }, "确认安排", {
                acceptedStart = start; acceptedLength = length; preview = false
                feedback = "已加入示例安排。"
            }, overlaps.isEmpty())
        } else if (current) {
            CardMessage(feedback.ifEmpty { "已加入示例安排。" })
            MeanButton("撤销安排", {
                acceptedStart = -1; acceptedLength = 0; feedback = "已撤销，原有两项安排保留。"
            }, Modifier.fillMaxWidth(), primary = false)
        } else {
            Segment(lengths.map { "$it 分钟" }, duration, { duration = it; change(start) }, Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                IconAction("minus", "提前 5 分钟", { change(start - 5) })
                Text(planClock(start), fontFamily = mathFont(), fontSize = 26.sp, color = p.ink)
                IconAction("plus", "推迟 5 分钟", { change(start + 5) })
            }
            if (overlaps.isNotEmpty()) {
                CardMessage(overlaps.joinToString("，") { "与「${it.name}」重叠 ${it.overlap(start, end)} 分钟" }, true)
                val earlier = (start - 5 downTo 480 step 5).firstOrNull { available(it) }
                val later = (start + 5..720 - length step 5).firstOrNull { available(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (earlier != null) MeanButton("提前 ${planClock(earlier)}", { change(earlier) }, Modifier.weight(1f), primary = false)
                    if (later != null) MeanButton("顺延 ${planClock(later)}", { change(later) }, Modifier.weight(1f), primary = false)
                }
            } else {
                CardMessage(feedback.ifEmpty { "${interval(start, length)} 没有冲突。" })
                MeanButton("预览安排", { preview = true }, Modifier.fillMaxWidth())
            }
        }
    }
}

private data class CardSource(val title: String, val position: String, val excerpt: String)

private val interviewSources = listOf(
    CardSource("田野笔记", "第 14 页", "谈话一开始，受访者先描述了往返工作地点的那段路。"),
    CardSource("访谈摘录", "第 2 段", "原计划追问通勤时间，后来话题转向了沿途遇见的人。"),
    CardSource("整理手记", "第 5 段", "回听到提问后的停顿，我才注意到她在回忆站台旁那家早点铺。")
)

@Composable
private fun EvidenceSample() {
    val p = meanPalette()
    var query by rememberSaveable { mutableStateOf("") }
    var opened by rememberSaveable { mutableIntStateOf(-1) }
    var first by rememberSaveable { mutableIntStateOf(-1) }
    var second by rememberSaveable { mutableIntStateOf(-1) }
    var comparing by rememberSaveable { mutableStateOf(false) }
    val tokens = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    val results = interviewSources.indices.filter { i ->
        val source = interviewSources[i]
        tokens.all { term -> "${source.title} ${source.position} ${source.excerpt}".contains(term, true) }
    }
    BackHandler(enabled = comparing) { comparing = false }
    SampleSheet("111", "对照两段原文") {
        if (comparing) {
            listOf(first, second).forEach { index ->
                val source = interviewSources[index]
                Column(Modifier.fillMaxWidth().background(p.paper, cardCorner).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    CardDetail("${source.title} · ${source.position}")
                    SelectionContainer { CardParagraph(source.excerpt) }
                }
            }
            MeanButton("返回资料", { comparing = false }, Modifier.fillMaxWidth(), primary = false)
        } else {
            CardEdit(query, "查找标题、位置或原句") { query = it }
            if (results.isEmpty()) {
                CardMessage("没有匹配的示例摘录。")
                MeanButton("清空查找", { query = "" }, Modifier.fillMaxWidth(), primary = false)
            }
            results.forEach { index ->
                val source = interviewSources[index]
                val chosen = index == first || index == second
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth().clip(cardCorner).gelPress().clickable(role = Role.Button) {
                        opened = if (opened == index) -1 else index
                    }.heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
                        CardParagraph(source.title, Modifier.weight(1f))
                        CardDetail(source.position)
                        MeanIcon(if (opened == index) "minus" else "plus", if (opened == index) "收起原句" else "查看原句",
                            Modifier.padding(start = 10.dp).size(17.dp))
                    }
                    if (opened == index) CardParagraph(source.excerpt, Modifier.background(p.wash, cardCorner).padding(12.dp))
                    if (chosen || second < 0) {
                        MeanToggle(chosen, "对照${source.title}") { add ->
                            if (add && !chosen) {
                                if (first < 0) first = index else if (second < 0) second = index
                            } else if (!add && chosen) {
                                if (first == index) first = second
                                second = -1
                            }
                        }
                    }
                }
            }
            val picked = listOf(first, second).filter { it >= 0 }
            if (picked.isNotEmpty()) CardDetail("已选　" + picked.joinToString("、") { interviewSources[it].title })
            CardPair("清除选择", { first = -1; second = -1 }, "原句对照", { comparing = true }, picked.size == 2)
        }
    }
}

@Composable
private fun SampleSheet(
    ids: String,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = meanPalette()
    Glass(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, Modifier.weight(1f).semantics { heading() }, color = palette.ink,
                    fontFamily = song(), fontSize = 22.sp, lineHeight = 30.sp)
                Text(ids, color = palette.muted, fontFamily = mathFont(), fontSize = 13.sp)
            }
            content()
        }
    }
}

@Composable
private fun CardDetail(text: String, modifier: Modifier = Modifier, notice: Boolean = false) {
    val palette = meanPalette()
    Text(text, modifier, color = if (notice) palette.sun else palette.muted,
        fontSize = 13.sp, lineHeight = 20.sp)
}

@Composable
private fun CardMessage(text: String, warning: Boolean = false) {
    CardDetail(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, warning)
}

@Composable
private fun CardParagraph(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = meanPalette().ink, fontFamily = song(),
        fontSize = 17.sp, lineHeight = 28.sp)
}

@Composable
private fun CardEdit(value: String, label: String, onValue: (String) -> Unit) {
    val p = meanPalette()
    OutlinedTextField(
        value = value, onValueChange = onValue, label = { Text(label) }, singleLine = true,
        modifier = Modifier.fillMaxWidth(), shape = cardCorner,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = p.ink, unfocusedTextColor = p.ink, cursorColor = p.ink,
            focusedBorderColor = p.ink, unfocusedBorderColor = p.hair,
            focusedLabelColor = p.ink, unfocusedLabelColor = p.muted,
            focusedContainerColor = p.paper, unfocusedContainerColor = p.paper
        )
    )
}

@Composable
private fun CardPair(
    secondary: String, onSecondary: () -> Unit,
    primary: String, onPrimary: () -> Unit, enabled: Boolean = true
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MeanButton(secondary, onSecondary, Modifier.weight(1f), primary = false)
        MeanButton(primary, onPrimary, Modifier.weight(1f), enabled = enabled)
    }
}

@Composable
private fun CardOption(label: String, selected: Boolean, onSelect: () -> Unit, detail: String = "") {
    val p = meanPalette()
    Row(
        Modifier.fillMaxWidth().clip(cardCorner).background(if (selected) p.paper else p.wash)
            .border(1.dp, if (selected) p.ink else p.hair, cardCorner).gelPress()
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = p.ink, fontSize = 15.sp, lineHeight = 22.sp)
            if (detail.isNotEmpty()) CardDetail(detail)
        }
        if (selected) MeanIcon("check", null, Modifier.size(18.dp))
    }
}

private fun cardDateLabels(): List<String> {
    val today = LocalDate.now()
    val format = DateTimeFormatter.ofPattern("M/d", Locale.CHINA)
    return List(7) { today.minusDays(6L - it).format(format) }
}

private data class CardQuestion(
    val source: Int,
    val prompt: String,
    val choices: List<String>,
    val key: Int,
    val explanation: String
)

private val reviewQuestions = listOf(
    CardQuestion(0, "受访者先谈到了什么？",
        listOf("通勤所花的时间", "往返工作地点的路", "每天接送她的人"), 1,
        "原句交代了路线，没有说明具体用时。"),
    CardQuestion(1, "顺着新话题，下一句适合问什么？",
        listOf("路上很拥挤吧？", "你每天几点出门？", "上次碰到那个人时发生了什么？"), 2,
        "从一次具体的相遇问起，能听到人物和事情的细节。"),
    CardQuestion(2, "哪项属于整理者的观察？",
        listOf("提问之后出现了停顿", "受访者讨厌那家店", "受访者每天都在那里吃早饭"), 0,
        "停顿可以在录音中核对。喜好和频率仍需追问。")
)

@Composable
internal fun StudySample() {
    val p = meanPalette()
    var page by rememberSaveable { mutableIntStateOf(0) }
    // A non-negative entry is a checked answer. Unsubmitted picks remain editable per page.
    var picks by rememberSaveable { mutableStateOf(IntArray(reviewQuestions.size) { -1 }) }
    var answers by rememberSaveable { mutableStateOf(IntArray(reviewQuestions.size) { -1 }) }
    val item = reviewQuestions[page]
    val source = interviewSources[item.source]
    val settled = answers[page] >= 0
    val right = answers.indices.count { answers[it] == reviewQuestions[it].key }
    val next = answers.indexOfFirst { it < 0 }
    val complete = next == -1
    SampleSheet("112", "读完再答") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CardDetail("第 ${page + 1} / ${reviewQuestions.size} 题", Modifier.weight(1f))
            CardDetail("已核对 ${answers.count { it >= 0 }} 题 · 答对 $right 题")
        }
        Segment(reviewQuestions.indices.map { "第 ${it + 1} 题" }, page, { page = it }, Modifier.fillMaxWidth())
        Column(Modifier.fillMaxWidth().background(p.paper, cardCorner).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CardParagraph(source.excerpt)
            CardDetail("${source.title} · ${source.position}")
        }
        CardParagraph(item.prompt)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item.choices.forEachIndexed { i, choice ->
                val letter = ('A' + i).toString()
                if (!settled) {
                    CardOption("$letter　$choice", picks[page] == i, {
                        picks = picks.copyOf().also { it[page] = i }
                    })
                } else {
                    val marker = when {
                        i == item.key && answers[page] == i -> "答对"
                        i == item.key -> "正确选项"
                        answers[page] == i -> "你的选择"
                        else -> ""
                    }
                    Row(Modifier.fillMaxWidth().background(if (i == item.key) p.paper else p.wash, cardCorner)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("$letter　$choice", Modifier.weight(1f), color = p.ink, fontSize = 15.sp, lineHeight = 22.sp)
                        if (marker.isNotEmpty()) CardDetail(marker, notice = i != item.key)
                    }
                }
            }
        }
        if (!settled) {
            MeanButton("核对答案", { answers = answers.copyOf().also { it[page] = picks[page] } },
                Modifier.fillMaxWidth(), enabled = picks[page] >= 0)
        } else {
            CardMessage((if (answers[page] == item.key) "答对了。" else "选 ${'A' + item.key}。") + item.explanation)
            val nextLabel = when {
                !complete -> "下一题"
                right == answers.size -> "再练一次"
                else -> "重练错题"
            }
            CardPair("重答本题", {
                answers = answers.copyOf().also { it[page] = -1 }
                picks = picks.copyOf().also { it[page] = -1 }
            }, nextLabel, {
                if (!complete) page = next else {
                    val retry = IntArray(answers.size) { i ->
                        if (right < answers.size && answers[i] == reviewQuestions[i].key) answers[i] else -1
                    }
                    picks = retry.copyOf(); answers = retry; page = retry.indexOfFirst { it < 0 }
                }
            })
        }
    }
}

@Composable
private fun CorrectionSample() {
    val edits = remember {
        listOf(
            "街口有很多人。" to "雨停后，街口的长椅渐渐坐满了人。",
            "我们聊到很晚。" to "店家收招牌的时候，我们才起身。",
            "这次访谈很有意义。" to "再见面时，我想问问他们是怎么认识新邻居的。"
        )
    }
    var accepted by rememberSaveable { mutableStateOf(BooleanArray(edits.size)) }
    var read by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = read) { read = false }
    SampleSheet("113", "把这段话写具体") {
        CardDetail("已采用 ${accepted.count { it }} / ${edits.size} 处 · 仅改示例副本")
        if (read) {
            val draft = edits.mapIndexed { i, pair -> if (accepted[i]) pair.second else pair.first }.joinToString("")
            SelectionContainer { CardParagraph(draft) }
            MeanButton("返回逐句对照", { read = false }, Modifier.fillMaxWidth(), primary = false)
        } else {
            edits.forEachIndexed { i, pair ->
                Column(Modifier.fillMaxWidth().background(meanPalette().wash, cardCorner).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    CardDetail("原文　${pair.first}")
                    CardParagraph(pair.second)
                    MeanToggle(accepted[i], "采用第 ${i + 1} 句", { checked ->
                        accepted = accepted.copyOf().also { it[i] = checked }
                    })
                }
            }
            CardPair("撤回全部", { accepted = BooleanArray(edits.size) }, "查看合并稿", { read = true })
        }
    }
}

@Composable
internal fun SafeLayoutSample() {
    val p = meanPalette()
    val original = "<h2>窗边的回声</h2>\n<p>她停了几秒，才说是厨房里掀锅盖的声音。</p>\n<blockquote>那一刻，窗外的雨刚好停了。</blockquote>"
    var draft by rememberSaveable { mutableStateOf(original) }
    var applied by rememberSaveable { mutableStateOf(original) }
    var saved by rememberSaveable { mutableStateOf("") }
    var previous by rememberSaveable { mutableStateOf("") }
    var notice by rememberSaveable { mutableStateOf("") }
    var problem by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    // This is a line-based display format. No HTML parser, URI handling or script execution.
    val block = remember { Regex("""<(h2|p|blockquote)>([^<>]+)</\1>""") }
    val lines = draft.lineSequence().map { it.trim() }.toList()
    val bad = lines.indexOfFirst { line ->
        line.isNotEmpty() && block.matchEntire(line)?.groupValues?.get(2)?.isNotBlank() != true
    }
    BackHandler(enabled = editing) { editing = false }
    SampleSheet("114 · 116", "摘录排版与快照") {
        Column(Modifier.fillMaxWidth().background(p.paper, cardCorner).padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            applied.lineSequence().forEach { line ->
                val parts = block.matchEntire(line.trim())?.groupValues
                if (parts != null) {
                    when (parts[1]) {
                        "h2" -> Text(parts[2], color = p.ink, fontFamily = song(), fontSize = 23.sp, lineHeight = 32.sp)
                        "blockquote" -> Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.width(2.dp).fillMaxHeight().background(p.sun))
                            CardParagraph(parts[2], Modifier.weight(1f))
                        }
                        else -> CardParagraph(parts[2])
                    }
                }
            }
        }
        if (notice.isNotEmpty()) CardMessage(notice, problem)
        if (editing) {
            CardDetail("每行可写一组 h2、p 或 blockquote 标签。只排文字，不支持属性或嵌套。")
            OutlinedTextField(
                value = draft, onValueChange = { draft = it; problem = false; notice = "" },
                modifier = Modifier.fillMaxWidth(), shape = cardCorner,
                label = { Text("排版片段") }, minLines = 4, maxLines = 7, isError = problem,
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = p.ink, unfocusedTextColor = p.ink,
                    focusedBorderColor = p.ink, unfocusedBorderColor = p.hair, cursorColor = p.ink,
                    errorTextColor = p.ink, errorBorderColor = p.sun)
            )
            CardPair("取消修改", { draft = applied; editing = false; problem = false; notice = "" },
                "应用排版", {
                    problem = true
                    when {
                        draft.isBlank() || draft.length > 2400 -> notice = "请填写 1 至 2400 个字符。原预览已保留。"
                        bad >= 0 -> notice = "第 ${bad + 1} 行格式不支持。请检查标签，原预览已保留。"
                        else -> {
                            previous = applied; applied = draft; editing = false
                            problem = false; notice = "已应用排版。"
                        }
                    }
                })
        } else {
            if (draft != applied) CardDetail("待应用的改动仍在编辑器中。")
            CardPair(if (draft != applied) "继续编辑" else "编辑片段", { editing = true; notice = "" },
                "留存此版", { saved = applied; problem = false; notice = "当前预览已留存在本卡。" }, saved != applied)
            if (draft == applied && saved.isNotEmpty() && saved != applied) {
                MeanButton("恢复留存版", {
                    previous = applied; applied = saved; draft = applied; notice = "已恢复，可撤销。"; problem = false
                }, Modifier.fillMaxWidth(), primary = false)
            }
            if (draft == applied && previous.isNotEmpty() && previous != applied) {
                MeanButton("撤销本次修改", {
                    applied = previous; draft = applied; previous = ""; notice = "已恢复修改前的排版。"; problem = false
                }, Modifier.fillMaxWidth(), primary = false)
            }
        }
    }
}

@Composable
private fun GrantSample() {
    // Never save a grant across activity recreation. This controls one in-memory sample only.
    var allowed by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    BackHandler(enabled = open) { open = false }
    SampleSheet("117 · 119", if (allowed) "本次授权" else "允许查看访谈摘录？") {
        Column(Modifier.fillMaxWidth().background(meanPalette().paper, cardCorner).padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CardParagraph("访谈摘录 · 第 2 段")
            CardDetail("用途　对照访谈提纲")
            CardDetail("范围　仅供本卡试读，不访问设备文件")
            CardDetail("期限　离开本卡后失效，可随时撤销")
        }
        if (allowed && open) CardParagraph(interviewSources[1].excerpt)
        if (notice.isNotEmpty()) CardMessage(notice)
        if (allowed) {
            CardPair("撤销授权", {
                open = false; allowed = false; notice = "已撤销，摘录已收起。"
            }, if (open) "收起原句" else "试读原句", { open = !open })
        } else {
            CardPair("拒绝", { notice = "已拒绝，未开启试读。" }, "本次允许", {
                allowed = true; notice = "已允许试读这一段内置文字。"
            })
        }
    }
}

@Composable
private fun ImportRecoverySample() {
    var source by rememberSaveable { mutableStateOf("18，32，待补，42，35，56，41") }
    var lastGood by rememberSaveable { mutableStateOf(intArrayOf(18, 32, 24, 42, 35, 56, 41)) }
    var notice by rememberSaveable { mutableStateOf("第 3 天缺少读数，仍显示上次图表。") }
    var failed by rememberSaveable { mutableStateOf(true) }
    fun applyValues() {
        val parts = source.split(',', '，').map { it.trim().toIntOrNull() }
        val invalid = parts.indexOfFirst { it == null || it !in 0..1440 }
        failed = true
        when {
            parts.size != 7 -> notice = "需要 7 个读数，目前有 ${parts.size} 个。上次图表已保留。"
            invalid >= 0 -> notice = "第 ${invalid + 1} 天须为 0 至 1440 的整数。上次图表已保留。"
            else -> {
                lastGood = parts.filterNotNull().toIntArray()
                failed = false; notice = "已更新示例图表。"
            }
        }
    }
    SampleSheet("120", "修复缺失的阅读记录") {
        CardDetail("依次填写周一至周日的分钟数，逗号分隔。")
        CardEdit(source, "一周读数") { source = it; notice = "" }
        if (notice.isNotEmpty()) CardMessage(notice, failed)
        CardPair("恢复上次", {
            source = lastGood.joinToString("，"); failed = false; notice = "已恢复上次读数。"
        }, "重新绘制", { applyValues() })
        ReadingChart(lastGood.toList(), listOf("一", "二", "三", "四", "五", "六", "日"), "分钟")
    }
}

/** Chronological series ending today. Missing days are distinct from recorded zeroes. */
@Composable
fun ReadingChart(values: List<Int>, modifier: Modifier = Modifier) {
    ReadingChart(values, cardDateLabels(), "次", modifier)
}

/** Labels run from oldest to newest. Use the same unit for every value. */
@Composable
fun ReadingChart(values: List<Int>, labels: List<String>, unit: String, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val recent = values.takeLast(7)
    val first = 7 - recent.size
    val days = List(7) { i -> labels.getOrNull(labels.size - 7 + i) ?: "第${i + 1}天" }
    val actual = List(7) { i -> recent.getOrNull(i - first)?.coerceAtLeast(0)?.toLong() }
    val total = actual.filterNotNull().sum()
    var style by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableIntStateOf(6) }
    var base by rememberSaveable { mutableIntStateOf(-1) }
    var preview by remember { mutableIntStateOf(-1) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    val day = if (preview in first..6) preview else selected.coerceIn(first.coerceAtMost(6), 6)
    val series = if (style == 2) {
        var running = 0L
        actual.map { item -> item?.let { running += it; running } }
    } else actual
    val value = series[day]
    val reference = series.getOrNull(base)
    val maxValue = series.filterNotNull().maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val motion = motionEnabled()
    val bars by animateFloatAsState(
        targetValue = if (style == 1) 1f else 0f,
        animationSpec = tween(if (motion) 210 else 0), label = "reading chart style"
    )
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                CardDetail(if (recent.isEmpty()) "最近七天" else "${recent.size} 天合计 · $unit")
                Text(if (recent.isEmpty()) "—" else total.toString(), color = p.ink,
                    fontFamily = mathFont(), fontSize = 34.sp, lineHeight = 40.sp)
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                CardDetail(days[day] + if (style == 2) " 累计" else " 当日")
                Text(value?.let { "$it $unit" } ?: "暂无记录", color = p.ink, fontSize = 17.sp)
            }
        }
        Segment(listOf("走势", "柱形", "累计"), style, { style = it }, Modifier.fillMaxWidth())
        // Each column is a separate keyboard/TalkBack target. A horizontal drag previews a point
        // without consuming vertical list scrolling, and commits only on release.
        Box(Modifier.fillMaxWidth().height(164.dp).pointerInput(first, style) {
            fun pick(x: Float): Int = if (first > 6) -1 else
                (x * 7f / size.width.coerceAtLeast(1)).toInt().coerceIn(first, 6)
            try {
                detectHorizontalDragGestures(
                    onDragStart = { preview = pick(it.x) },
                    onDragEnd = { if (preview in first..6) selected = preview; preview = -1 },
                    onDragCancel = { preview = -1 },
                    onHorizontalDrag = { change, _ -> preview = pick(change.position.x); change.consume() }
                )
            } finally { preview = -1 }
        }) {
            Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                val step = size.width / 7f
                val floor = size.height - 6.dp.toPx()
                val height = floor - 10.dp.toPx()
                fun x(i: Int) = step * (i + .5f)
                fun y(v: Long) = floor - height * (v.toDouble() / maxValue).toFloat()
                for (i in 0..3) {
                    val rowY = floor - height * i / 3f
                    drawLine(p.hair, Offset(0f, rowY), Offset(size.width, rowY), 1.dp.toPx())
                }
                if (value == null) return@Canvas
                val path = Path()
                val fill = Path().apply { moveTo(x(first), floor) }
                for (i in first..6) {
                    val v = series[i] ?: continue
                    val px = x(i)
                    val py = y(v)
                    if (i == first) path.moveTo(px, py) else path.lineTo(px, py)
                    fill.lineTo(px, py)
                    if (bars > 0f && v > 0L) {
                        val w = step * .54f
                        drawRoundRect(if (day == i) p.ink else p.muted, Offset(px - w / 2f, py),
                            Size(w, floor - py), CornerRadius(4.dp.toPx()), alpha = bars * if (day == i) 1f else .5f)
                    }
                }
                fill.lineTo(x(6), floor); fill.close()
                if (bars < 1f) {
                    drawPath(fill, Brush.verticalGradient(listOf(p.green.copy(alpha = .18f), p.green.copy(alpha = 0f))), alpha = 1f - bars)
                    drawPath(path, p.ink, alpha = 1f - bars, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                if (reference != null) {
                    drawLine(p.sun, Offset(0f, y(reference)), Offset(size.width, y(reference)), 1.dp.toPx())
                    drawCircle(p.sun, 3.dp.toPx(), Offset(x(base), y(reference)))
                }
                drawLine(p.muted, Offset(x(day), y(value)), Offset(x(day), floor), 1.dp.toPx())
                val point = Offset(x(day), y(value))
                drawCircle(p.ink, 5.dp.toPx(), point)
                drawCircle(p.paper, 3.dp.toPx(), point)
            }
            Row(Modifier.fillMaxSize().selectableGroup()) {
                days.forEachIndexed { i, label ->
                    val v = series[i]
                    val chosen = day == i && v != null
                    Box(Modifier.weight(1f).fillMaxHeight().semantics {
                        contentDescription = "$label，" + (v?.let { "${if (style == 2) "累计" else "当日"}$it $unit" } ?: "无记录")
                    }.selectable(chosen, enabled = v != null, role = Role.RadioButton) { selected = i },
                        contentAlignment = Alignment.BottomCenter) {
                        Text(label, Modifier.clip(RoundedCornerShape(10.dp))
                            .background(if (chosen) p.ink else p.paper.copy(alpha = 0f))
                            .padding(horizontal = 2.dp, vertical = 5.dp), textAlign = TextAlign.Center,
                            fontSize = 12.sp, lineHeight = 15.sp, color = if (chosen) p.milk else p.muted)
                    }
                }
            }
        }
        if (value == null) {
            CardDetail("有记录后，这里会按日期显示变化。")
        } else {
            if (reference != null) {
                val delta = value - reference
                CardMessage(if (day == base) "已选 ${days[base]}，点另一天对比。" else
                    "比 ${days[base]} " + when {
                        delta == 0L -> "持平"
                        delta > 0L -> "多 $delta $unit"
                        else -> "少 ${abs(delta)} $unit"
                    })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MeanButton(if (reference == null) "设为基准" else "取消对比",
                    { base = if (reference == null) day else -1 }, Modifier.weight(1f), primary = false, enabled = recent.size > 1)
                MeanButton(if (expanded) "收起明细" else "查看明细", { expanded = !expanded },
                    Modifier.weight(1f), primary = false)
            }
            if (expanded) {
                Segment(listOf("日期", "从高到低", "从低到高"), sort, { sort = it }, Modifier.fillMaxWidth())
                val rows = (first..6).toList()
                val sorted = when (sort) {
                    1 -> rows.sortedByDescending { series[it] }
                    2 -> rows.sortedBy { series[it] }
                    else -> rows
                }
                sorted.forEach { i ->
                    Row(Modifier.fillMaxWidth().clip(cardCorner).background(if (i == day) p.wash else p.wash.copy(alpha = 0f))
                        .gelPress().clickable(role = Role.Button) { selected = i }
                        .heightIn(min = 44.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        CardDetail(days[i], Modifier.weight(1f))
                        if (i == base) CardDetail("基准  ")
                        Text((if (style == 2) "累计 " else "") + "${series[i]} $unit", color = p.ink, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

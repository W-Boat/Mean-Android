package dev.mean.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class ShelfKind(val label: String, val mark: String) {
    All("全部", "tiles"), Texts("文本", "text"), Links("链接", "link"), Pictures("图片", "photo"),
    Stories("故事", "book"), Notes("笔记", "note"), Liked("已收藏", "bookmark")
}

private val galleryDay = DateTimeFormatter.ofPattern("MM.dd").withZone(ZoneId.systemDefault())
private val addressInText = Regex("https?://[^\\s，。、《》]+", RegexOption.IGNORE_CASE)
private fun Note.galleryDate() = galleryDay.format(Instant.ofEpochMilli(updated))
private fun Note.galleryKind() = when (id) {
    -1L, -3L, -6L, -7L, -8L -> ShelfKind.Pictures
    -2L -> ShelfKind.Texts
    -5L -> ShelfKind.Stories
    else -> if (addressInText.containsMatchIn(body)) ShelfKind.Links else ShelfKind.Notes
}

private fun filteredGallery(
    all: List<Note>, category: ShelfKind, query: String, onlyPersonal: Boolean, onlyLiked: Boolean, order: Int
): List<Note> {
    val terms = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    val matches = all.filter { n ->
        val kind = n.galleryKind()
        val inCategory = when (category) {
            ShelfKind.All -> true
            ShelfKind.Liked -> n.starred
            ShelfKind.Texts -> kind == ShelfKind.Texts || n.id >= 0L
            ShelfKind.Notes -> kind == ShelfKind.Notes || n.id >= 0L
            else -> kind == category
        }
        inCategory && (!onlyPersonal || n.id >= 0L) && (!onlyLiked || n.starred) && terms.all { term ->
            n.displayTitle.contains(term, ignoreCase = true) || n.body.contains(term, ignoreCase = true) || kind.label.contains(term)
        }
    }
    val personal = matches.filter { it.id >= 0L }
    val stock = matches.filter { it.id < 0L }
    val byTitle = compareBy<Note> { it.displayTitle }.thenByDescending { it.updated }
    return when (order) {
        1 -> personal.sortedBy { it.updated } + stock.sortedBy { it.updated }
        2 -> personal.sortedWith(byTitle) + stock.sortedWith(byTitle)
        else -> personal.sortedByDescending { it.updated } + stock.sortedByDescending { it.id }
    }
}

/** A single scroll owner for the header, adaptive masonry feed and compact list. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun GalleryPage(
    notes: List<Note>,
    open: (Note) -> Unit,
    star: (Long) -> Unit,
    add: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = meanPalette()
    val motion = motionEnabled()
    val grid = rememberLazyStaggeredGridState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var list by rememberSaveable { mutableStateOf(false) }
    var personal by rememberSaveable { mutableStateOf(false) }
    var favorites by rememberSaveable { mutableStateOf(false) }
    var order by rememberSaveable { mutableIntStateOf(0) }
    var category by rememberSaveable { mutableStateOf(ShelfKind.All) }
    var selection by remember { mutableStateOf<Set<Long>?>(null) }
    val records = (notes + sampleNotes).distinctBy { it.id }
    val shown = remember(records, query, category, personal, favorites, order) {
        filteredGallery(records, category, query, personal, favorites, order)
    }
    val chosen = shown.filter { selection?.contains(it.id) == true }
    val filtered = personal || favorites || order != 0
    val sampleCount = shown.count { it.id < 0L }
    val info = when {
        sampleCount == 0 -> ""
        sampleCount == shown.size -> "内置示例"
        else -> "含示例"
    }
    fun collapseSearch() { focus.clearFocus(); searching = false; query = "" }
    fun top() { scope.launch { grid.scrollToItem(0) } }
    fun select(note: Note) {
        val before = selection.orEmpty()
        selection = if (note.id in before) before - note.id else before + note.id
    }
    fun reset() {
        collapseSearch(); filtering = false; personal = false; favorites = false; order = 0
        expanded = false; category = ShelfKind.All; selection = null; top()
    }
    fun toggleSearch() {
        if (searching) collapseSearch() else { filtering = false; expanded = false; searching = true }
    }
    fun beginSelection() {
        filtering = false; expanded = false; focus.clearFocus(); selection = emptySet()
    }
    BackHandler(selection != null || expanded || filtering || searching || category != ShelfKind.All) {
        when {
            selection != null -> selection = null
            expanded -> expanded = false
            filtering -> filtering = false
            searching -> collapseSearch()
            else -> { category = ShelfKind.All; top() }
        }
    }
    BoxWithConstraints(modifier.imePadding()) {
        val narrow = maxWidth <= 360.dp
        val side = if (narrow) 12.dp else 18.dp
        val space = if (narrow) 10.dp else 12.dp
        val full = list || maxWidth < 290.dp
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(if (full) 1 else if (maxWidth >= 620.dp) 3 else 2),
            state = grid,
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(space),
            verticalItemSpacing = space,
            contentPadding = PaddingValues(start = side, end = side, top = 20.dp, bottom = if (selection != null) 204.dp else 124.dp)
        ) {
            item(key = "gallery-head", span = StaggeredGridItemSpan.FullLine) {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("收藏", fontFamily = song(), fontSize = if (narrow) 38.sp else 42.sp,
                            letterSpacing = 1.sp, color = p.ink, maxLines = 1)
                        Column(Modifier.weight(1f).padding(start = 7.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(shown.size.toString(), color = p.muted, fontSize = 19.sp, lineHeight = 20.sp, fontFamily = mathFont(), maxLines = 1)
                            if (info.isNotBlank()) Text(info, color = p.muted, fontSize = if(narrow) 11.sp else 12.sp, lineHeight = 15.sp, maxLines = 1)
                        }
                        Glass(radius = 26.dp) {
                            Row(Modifier.padding(horizontal = 3.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                                GalleryTool("search", if (searching) "收起搜索" else "搜索收藏", searching, ::toggleSearch)
                                GalleryTool("adjust", "筛选与排序", filtering || filtered, {
                                    focus.clearFocus(); expanded = false; filtering = !filtering
                                })
                                Spacer(Modifier.width(1.dp).height(16.dp).background(p.hair))
                                GalleryTool(if (list) "tiles" else "list", if (list) "卡片视图" else "列表视图", false, {
                                    list = !list; top()
                                })
                            }
                        }
                    }
                    GalleryReveal(searching) {
                        GallerySearch(query, { query = it; selection = null; top() }, ::collapseSearch)
                    }
                    GalleryReveal(filtering) {
                        Glass(Modifier.fillMaxWidth().padding(top = 12.dp), radius = 22.dp) {
                            Column(Modifier.padding(horizontal = 15.dp, vertical = 10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("筛选与排序", fontFamily = song(), color = p.ink, fontSize = 20.sp, modifier = Modifier.weight(1f))
                                    Text("重置", fontSize = 14.sp, color = p.muted, modifier = Modifier.clickable {
                                        personal = false; favorites = false; order = 0; category = ShelfKind.All; selection = null
                                    }.padding(10.dp))
                                    IconAction("close", "关闭筛选", { filtering = false })
                                }
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf("最近更新", "最早更新", "按标题").forEachIndexed { i, title ->
                                        GalleryPill(title, null, order == i) { order = i; top() }
                                    }
                                }
                                MeanToggle(personal, "只看我的文稿") { personal = it; selection = null; top() }
                                MeanToggle(favorites, "只看已收藏") { favorites = it; selection = null; top() }
                                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    MeanButton("多选", ::beginSelection, Modifier.weight(1f), primary = false, enabled = shown.isNotEmpty())
                                    MeanButton("新建文稿", { filtering = false; add() }, Modifier.weight(1.4f))
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(15.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        val pick: (ShelfKind) -> Unit = {
                            category = it; expanded = false; filtering = false; selection = null; focus.clearFocus(); top()
                        }
                        val kinds = ShelfKind.entries
                        if (expanded) {
                            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                kinds.forEach { kind -> GalleryPill(kind.label, kind.mark, category == kind) { pick(kind) } }
                            }
                        } else {
                            // Keep the active category reachable even after choosing a chip in the expanded strip.
                            val strip = rememberScrollState()
                            val requester = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                            Row(Modifier.weight(1f).horizontalScroll(strip), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                kinds.forEach { kind ->
                                    val m = if (kind == category) Modifier.bringIntoViewRequester(requester) else Modifier
                                    GalleryPill(kind.label, kind.mark, category == kind, m) { pick(kind) }
                                }
                            }
                            LaunchedEffect(category) {
                                if (category == ShelfKind.All) strip.scrollTo(0) else requester.bringIntoView()
                            }
                        }
                        Spacer(Modifier.width(3.dp))
                        val angle by animateFloatAsState(if (expanded) 180f else 0f, tween(if (motion) 240 else 0), label = "gallery categories")
                        Glass(radius = 24.dp) {
                            Box(Modifier.size(42.dp).clickable(role = Role.Button) { expanded = !expanded; filtering = false; focus.clearFocus() }
                                .semantics { contentDescription = if (expanded) "收起类型" else "展开全部类型" }, contentAlignment = Alignment.Center) {
                                MeanIcon("next", null, Modifier.size(16.dp).rotate(90f + angle))
                            }
                        }
                    }
                    if (filtered && !filtering) {
                        Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(listOfNotNull(if (personal) "我的文稿" else null, if (favorites) "已收藏" else null,
                                when (order) { 1 -> "最早更新"; 2 -> "按标题"; else -> null }).joinToString(" · "),
                                color = p.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text("重置", color = p.ink, fontSize = 13.sp, modifier = Modifier.clickable { personal = false; favorites = false; order = 0 }
                                .padding(horizontal = 10.dp, vertical = 11.dp))
                        }
                    }
                    Spacer(Modifier.height(if (narrow) 9.dp else 7.dp))
                }
            }
            if (shown.isEmpty()) {
                item(key = "gallery-empty", span = StaggeredGridItemSpan.FullLine) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        MeanIcon(if (query.isBlank()) "folder" else "search", null, Modifier.size(35.dp), p.muted)
                        Text(if (query.isNotBlank()) "没有匹配的收藏" else "这里还没有收藏", color = p.muted, fontFamily = song(), fontSize = 21.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MeanButton("查看全部", ::reset, primary = false)
                            MeanButton("新建文稿", add)
                        }
                    }
                }
            }
            items(shown, key = { it.id }, contentType = { if (full) "list" else it.galleryKind().name }) { note ->
                GalleryItem(note, narrow, full, selection != null, selection?.contains(note.id) == true,
                    { if (selection == null) open(note) else select(note) },
                    { focus.clearFocus(); select(note) }, { star(note.id) })
            }
            item(key = "gallery-tail", span = StaggeredGridItemSpan.FullLine) {
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (sampleCount > 0) "含 $sampleCount 条内置示例" else "${shown.size} 篇文稿", color = p.muted,
                        fontSize = 13.sp, modifier = Modifier.weight(1f))
                    IconAction("pen", "新建文稿", add)
                    if (shown.isNotEmpty()) MeanButton("多选", ::beginSelection, primary = false)
                }
            }
        }
        if (shown.isNotEmpty()) GalleryRail(grid, shown, Modifier.align(Alignment.CenterEnd))
        if (selection != null) {
            val remove = chosen.isNotEmpty() && chosen.all { it.starred }
            val all = chosen.size == shown.size && chosen.isNotEmpty()
            Glass(Modifier.align(Alignment.BottomCenter).padding(bottom = 103.dp, start = 10.dp, end = 10.dp), radius = 26.dp) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("已选 ${chosen.size}", color = p.ink, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 10.dp))
                    Text(if (all) "取消全选" else "全选", color = p.ink, fontSize = 14.sp,
                        modifier = Modifier.clickable { selection = if (all) emptySet() else shown.map { it.id }.toSet() }.padding(12.dp))
                    MeanButton(if (remove) "取消收藏" else "加入收藏", {
                        val ids = chosen.filter { it.starred == remove }.map { it.id }
                        selection = null; ids.forEach(star)
                    }, enabled = chosen.isNotEmpty())
                    IconAction("close", "退出多选", { selection = null })
                }
            }
        }
    }
}

@Composable
private fun GalleryReveal(show: Boolean, content: @Composable () -> Unit) {
    val animate = motionEnabled()
    AnimatedVisibility(show,
        enter = if (animate) expandVertically(tween(225), expandFrom = Alignment.Top) + fadeIn(tween(180)) else EnterTransition.None,
        exit = if (animate) shrinkVertically(tween(180), shrinkTowards = Alignment.Top) + fadeOut(tween(125)) else ExitTransition.None
    ) { content() }
}

@Composable
private fun GallerySearch(query: String, change: (String) -> Unit, dismiss: () -> Unit) {
    val p = meanPalette()
    val input = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    Glass(Modifier.fillMaxWidth().padding(top = 12.dp), radius = 25.dp) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 5.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            MeanIcon("search", null, Modifier.size(18.dp), p.muted)
            Spacer(Modifier.width(9.dp))
            BasicTextField(value = query, onValueChange = change,
                modifier = Modifier.weight(1f).focusRequester(input).semantics { contentDescription = "搜标题或正文" },
                singleLine = true, cursorBrush = SolidColor(p.ink), textStyle = TextStyle(fontSize = 16.sp, color = p.ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                decorationBox = { inner -> Box { if (query.isEmpty()) Text("搜标题或正文", fontSize = 15.sp, color = p.muted); inner() } })
            if (query.isNotEmpty()) IconAction("close", "清空搜索", { change(""); input.requestFocus() })
            Text("取消", color = p.muted, fontSize = 14.sp, modifier = Modifier.clip(CircleShape).clickable(onClick = dismiss).padding(12.dp))
        }
    }
    LaunchedEffect(Unit) { input.requestFocus() }
}

@Composable
private fun GalleryTool(mark: String, label: String, active: Boolean, run: () -> Unit) {
    val p = meanPalette()
    Box(Modifier.size(44.dp).gelPress().clip(CircleShape).background(if (active) p.wash else Color.Transparent)
        .clickable(role = Role.Button, onClick = run).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        GalleryMark(mark, p.ink, 20.dp)
    }
}

@Composable
private fun GalleryPill(label: String, mark: String?, active: Boolean, modifier: Modifier = Modifier, run: () -> Unit) {
    val p = meanPalette()
    val tone = if (active) p.milk else p.muted
    Row(modifier.heightIn(min = 40.dp).gelPress().clip(CircleShape).background(if (active) p.ink else Color.Transparent)
        .clickable(role = Role.Button, onClick = run).semantics { if (active) stateDescription = "已选" }
        .padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (mark != null) GalleryMark(mark, tone, 15.dp)
        Text(label, color = tone, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun GalleryMark(name: String, tint: Color, dimension: Dp = 15.dp) {
    val vector = when (name) {
        "tiles" -> "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z"
        "text" -> "M4 8V5h16v3M12 5v15m-4 0h8"
        "list" -> "M4 5h1m4 0h11M4 12h1m4 0h11M4 19h1m4 0h11"
        "photo" -> "M7 3h10q4 0 4 4v10q0 4-4 4H7q-4 0-4-4V7q0-4 4-4ZM3 16l5-5 6 6 3-3 4 4M15 8a1 1 0 1 0 2 0 1 1 0 1 0-2 0"
        "link" -> "M9 14l6-6m-5 1 4-4a4 4 0 0 1 6 6l-3 3m-3 1-4 4a4 4 0 0 1-6-6l3-3"
        "note" -> "M13 4H7Q3 4 3 8v9q0 4 4 4h9q4 0 4-4v-5M9 12 18 3q1-1 3 1 1 1 0 2l-9 9-4 1z"
        "adjust" -> "M3 7h5m5 0h8M3 17h9m5 0h4M8 7a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0M12 17a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0"
        else -> null
    }
    if (vector == null) { MeanIcon(name, null, Modifier.size(dimension), tint); return }
    val path = remember(vector) { PathParser().parsePathString(vector).toPath() }
    Canvas(Modifier.size(dimension)) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            drawPath(path, tint, style = Stroke(1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryItem(
    note: Note, narrow: Boolean, list: Boolean, selecting: Boolean, checked: Boolean,
    onOpen: () -> Unit, onPick: () -> Unit, onStar: () -> Unit
) {
    val p = meanPalette()
    val shape = RoundedCornerShape(if (list) 17.dp else 22.dp)
    val cover = sampleCover(note.id)
    val fullBleed = !list && (note.id == -1L || note.id == -7L || note.id == -8L)
    val tint = when {
        list || fullBleed -> Color.Transparent
        note.id == -2L -> if (p.dark) Color(0x30765330) else Color(0x54F3DEBE)
        cover == null -> if (p.dark) Color(0x52405C50) else Color(0x75D5E4D8)
        else -> Color.Transparent
    }
    val surface = if (p.dark) Color(0x95363732) else Color(0x7DFFFFFF)
    val rim = if (p.dark) Color(0x18FFFFFF) else Color(0xCFFFFFFF)
    val favoriteLabel = if (note.starred) "取消收藏" else "加入收藏"
    val inset = if (narrow) 12.dp else 15.dp
    val titleSize = if (narrow) 17 else 19
    Box(Modifier.fillMaxWidth()
        .shadow(5.dp, shape, false, Color(0x112F2216), Color(0x192F2216))
        .clip(shape).background(surface).background(Brush.linearGradient(listOf(tint, Color.Transparent)))
        .border(if (checked) 2.dp else 1.dp, if (checked) p.ink else if (fullBleed) Color(0x66FFFFFF) else rim, shape)
        .combinedClickable(
            role = Role.Button,
            onClickLabel = if (selecting) (if (checked) "取消选择" else "选择") else "打开笔记",
            onLongClickLabel = if (selecting) "切换选择" else "进入多选",
            onLongClick = onPick, onClick = onOpen
        ).semantics {
            if (selecting) stateDescription = if (checked) "已选择" else "未选择"
            else customActions = listOf(CustomAccessibilityAction(favoriteLabel) { onStar(); true })
        }) {
        when {
            list -> GalleryListRow(note, cover, inset)
            fullBleed && cover != null -> {
                Box(Modifier.fillMaxWidth().aspectRatio(if (note.id == -1L) .91f else 1.1f)) {
                    Image(painterResource(cover), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                    Spacer(Modifier.matchParentSize().background(Brush.verticalGradient(
                        0f to Color.Transparent, .43f to Color.Transparent, 1f to Color(0xA30D1C20))))
                    Column(Modifier.align(Alignment.BottomStart).padding(inset), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        GalleryTitle(note, titleSize, Color.White)
                        GalleryCaption("photo", note.galleryDate(), Color.White, numeric = true)
                    }
                }
            }
            note.id == -2L -> {
                Column(Modifier.fillMaxWidth().padding(horizontal = inset, vertical = 17.dp)) {
                    GalleryQuoteMark(if (p.dark) Color(0xFFDBA577) else Color(0xFFA47750))
                    Text(note.body.substringBefore("\n\n"), fontFamily = song(), color = p.ink,
                        fontSize = if (narrow) 16.sp else 17.8.sp, lineHeight = if (narrow) 26.5.sp else 29.5.sp,
                        letterSpacing = .25.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(12.dp))
                    Text("— " + note.body.substringAfterLast('\n').trimStart('—', ' '), color = p.muted,
                        fontFamily = song(), fontSize = 14.sp, lineHeight = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            note.id == -5L && cover != null -> {
                Column {
                    Box(Modifier.fillMaxWidth().aspectRatio(1.16f)) {
                        Image(painterResource(cover), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                        Spacer(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color(0x861E1D18), Color(0x401B1B19)))))
                        GalleryCaption("book", "故事", Color.White, modifier = Modifier.align(Alignment.TopStart).padding(inset))
                        Box(Modifier.align(Alignment.BottomStart).padding(inset)) { GalleryTitle(note, titleSize, Color.White) }
                    }
                    Text(note.body.substringBefore('\n'), color = p.muted, fontFamily = song(), fontSize = 15.sp,
                        lineHeight = 24.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = inset, end = inset, top = 10.dp, bottom = inset))
                }
            }
            cover != null -> {
                Column(Modifier.fillMaxWidth()) {
                    Image(painterResource(cover), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.padding(5.dp).fillMaxWidth().aspectRatio(if (note.id == -3L) 1.3f else 1.55f).clip(RoundedCornerShape(17.dp)))
                    Column(Modifier.padding(start = inset, end = inset, top = 6.dp, bottom = inset)) {
                        GalleryTitle(note, titleSize, p.ink)
                        if (note.id != -3L) {
                            Spacer(Modifier.height(6.dp))
                            GalleryCaption("photo", note.galleryDate(), p.muted, numeric = true)
                        }
                    }
                }
            }
            else -> {
                val kind = note.galleryKind()
                Column(Modifier.fillMaxWidth().padding(inset)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        GalleryCaption(kind.mark, if (note.id >= 0L && kind == ShelfKind.Notes) "文稿" else kind.label, p.green, modifier = Modifier.weight(1f))
                        if (!selecting && !note.starred) Text(note.galleryDate(), color = p.muted, fontFamily = mathFont(), fontSize = 13.sp, maxLines = 1)
                    }
                    Spacer(Modifier.height(12.dp))
                    GalleryTitle(note, titleSize, p.ink)
                    val copy = remember(note.body, note.title) {
                        (if (note.title.isBlank()) note.body.trimStart().substringAfter('\n', "") else note.body)
                            .trim().take(200).replace(Regex("\\n\\s*\\n"), "\n")
                    }
                    if (copy.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(copy, color = p.muted, fontFamily = song(), fontSize = 15.sp, lineHeight = 24.5.sp,
                            maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (selecting) {
            Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(40.dp).clip(CircleShape).background(p.paper)) {
                MeanCheck(checked, "选择${note.displayTitle}") { onPick() }
            }
        } else if (note.starred || list) {
            Box(Modifier.align(if (list) Alignment.CenterEnd else Alignment.TopEnd).size(44.dp)
                .gelPress().clip(CircleShape).clickable(role = Role.Button, onClick = onStar), contentAlignment = Alignment.Center) {
                Box(Modifier.size(29.dp).clip(CircleShape).background(if (list) Color.Transparent else p.paper), contentAlignment = Alignment.Center) {
                    MeanIcon("bookmark", favoriteLabel, Modifier.size(17.dp), if (note.starred) p.sun else p.muted)
                }
            }
        }
    }
}

@Composable
private fun GalleryListRow(note: Note, cover: Int?, inset: Dp) {
    val p = meanPalette()
    Row(Modifier.fillMaxWidth().padding(start = inset, end = 46.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Box(Modifier.size(49.dp).clip(RoundedCornerShape(14.dp)).background(p.hair), contentAlignment = Alignment.Center) {
            if (cover != null) Image(painterResource(cover), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            else GalleryMark(note.galleryKind().mark, p.ink, 20.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(note.displayTitle, color = p.ink, fontFamily = song(), fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val prefix = if (note.id < 0L) "示例" else note.galleryDate()
            Text("$prefix　${note.body.trimStart().take(70).substringBefore('\n')}", color = p.muted, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun GalleryTitle(note: Note, points: Int, ink: Color) {
    Text(note.displayTitle, color = ink, fontFamily = song(), fontSize = points.sp, lineHeight = (points * 1.38f).sp,
        letterSpacing = .35.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun GalleryCaption(mark: String, text: String, ink: Color, numeric: Boolean = false, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        GalleryMark(mark, ink, 15.dp)
        Text(text, color = ink, fontFamily = if (numeric) mathFont() else null, fontSize = if (numeric) 13.sp else 12.sp,
            lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun GalleryQuoteMark(ink: Color) {
    val mark = remember { PathParser().parsePathString("M7 4Q1 7 1 12Q1 17 5 17Q8 17 8 14Q8 11 4 11Q4 8 8 6ZM16 4Q10 7 10 12Q10 17 14 17Q17 17 17 14Q17 11 13 11Q13 8 17 6Z").toPath() }
    Canvas(Modifier.size(17.dp, 24.dp)) { scale(size.width / 18f, size.width / 18f, Offset.Zero) { drawPath(mark, ink) } }
}

/** Position is derived from actual visible rows. Dragging uses one stable rail coordinate system. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryRail(state: LazyStaggeredGridState, notes: List<Note>, modifier: Modifier = Modifier) {
    if (notes.isEmpty() || (!state.canScrollForward && !state.canScrollBackward)) return
    val p = meanPalette()
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    var held by remember { mutableStateOf<Float?>(null) }
    var start by remember { mutableFloatStateOf(0f) }
    val fraction by remember(state, notes.size) {
        derivedStateOf {
            when {
                !state.canScrollBackward -> 0f
                !state.canScrollForward -> 1f
                else -> {
                    val info = state.layoutInfo
                    val visible = info.visibleItemsInfo
                    val first = state.firstVisibleItemIndex
                    val row = visible.firstOrNull { it.index == first }
                    val subrow = state.firstVisibleItemScrollOffset.toFloat() / (row?.size?.height ?: 1).coerceAtLeast(1)
                    val slots = (info.totalItemsCount - visible.size + 1).coerceAtLeast(1)
                    ((first + subrow) / slots).coerceIn(0f, 1f)
                }
            }
        }
    }
    fun seek(position: Float) {
        val index = ((notes.size + 1) * position.coerceIn(0f, 1f)).roundToInt()
        job?.cancel()
        job = scope.launch { state.scrollToItem(index) }
    }
    val lastSeek by rememberUpdatedState<(Float) -> Unit>({ seek(it) })
    BoxWithConstraints(modifier.fillMaxHeight().padding(top = 68.dp, bottom = 116.dp)) {
        val travel = with(LocalDensity.current) { (maxHeight - 52.dp).toPx().coerceAtLeast(1f) }
        val at = held ?: fraction
        val index = (at * notes.lastIndex).roundToInt().coerceIn(0, notes.lastIndex)
        Row(Modifier.offset { IntOffset(0, (travel * at).roundToInt()) }, verticalAlignment = Alignment.CenterVertically) {
            if (held != null) {
                Text("${notes[index].galleryDate()}　${index + 1} / ${notes.size}", color = p.milk, fontFamily = mathFont(), fontSize = 15.sp,
                    modifier = Modifier.padding(end = 6.dp).clip(CircleShape).background(p.ink).padding(horizontal = 14.dp, vertical = 9.dp))
            }
            Box(Modifier.width(24.dp).height(52.dp).semantics {
                contentDescription = "拖动浏览收藏"
                progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f)
                setProgress { seek(it); true }
            }.pointerInput(state, travel) {
                detectVerticalDragGestures(
                    onDragStart = { start = fraction; held = start },
                    onDragEnd = { held = null },
                    onDragCancel = { held = null; lastSeek(start) }
                ) { change, dy ->
                    change.consume()
                    val next = ((held ?: start) + dy / travel).coerceIn(0f, 1f)
                    held = next; lastSeek(next)
                }
            }, contentAlignment = Alignment.CenterEnd) {
                val shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
                Box(Modifier.width(if (held == null) 17.dp else 24.dp).height(50.dp)
                    .shadow(5.dp, shape, false, Color(0x16000000), Color(0x1C000000))
                    .clip(shape).background(p.paper.copy(alpha = .82f)).border(1.dp, p.hair, shape), contentAlignment = Alignment.Center) {
                    Spacer(Modifier.width(2.dp).height(18.dp).background(p.muted.copy(alpha = .65f), CircleShape))
                }
            }
        }
    }
}

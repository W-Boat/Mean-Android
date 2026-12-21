package dev.mean.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.*

private val dockLabels = listOf("日池", "收藏", "书桌", "我的")
private fun cosineWeight(u: Float) = if (abs(u) >= 1f) 0f else .5f + .5f * cos(PI.toFloat() * u)
private fun resistance(x: Float, limit: Float, distance: Float) = sign(x) * limit * (1f - exp(-abs(x) / distance))
private fun Float.bounded() = coerceIn(0f, 3f)
private fun minuteText(value: Int) = (value / 60).toString().padStart(2, '0') + ":" + (value % 60).toString().padStart(2, '0')

// Integrate in dp and seconds, independently of screen density and refresh rate.
private class DockSpring {
    var x = 0f
    var v = 0f
    fun reset() { x = 0f; v = 0f }
    fun follow(goal: Float, speed: Float, dt: Float) {
        v = 0f
        x += (goal - x) * (1f - exp(-speed * dt))
        if (abs(goal - x) < .005f) x = goal
    }
    fun advance(goal: Float, k: Float, damping: Float, dt: Float) {
        repeat(6) {
            v += ((goal - x) * k - damping * v) * dt / 6f
            x += v * dt / 6f
        }
        if (abs(x - goal) + abs(v) < .001f) { x = goal; v = 0f }
    }
}

private class DockMotion(initial: Int, val cell: Float, val animate: Boolean, val scope: CoroutineScope) {
    // Only the draw pass observes revision. The four hit targets never move.
    var revision by mutableIntStateOf(0)
        private set
    var active = initial
    var leaving = initial
    var x = initial.toFloat()
    var contact = 0f
    var bias = 0f
    var pressed = false
    var dragging = false
    val dent = DockSpring()
    val compression = DockSpring()
    val horizontal = DockSpring()
    val vertical = DockSpring()
    private var goalX = 0f
    private var goalY = 0f
    private var origin = Offset.Zero
    private var originalExcess = 0f
    private var grab = 0f
    private var from = x
    private var target = x
    private var elapsed = 0f
    private var duration = 0f
    private var hold = 0f
    private var lead = 0f
    private var running = false
    private fun raw(px: Float) = (px - 6f) / cell - .5f
    fun index(px: Float) = raw(px).bounded().roundToInt()

    fun press(point: Offset) {
        pressed = true
        dragging = false
        origin = point
        contact = point.x.coerceIn(6f, cell * 4 + 6f)
        bias = ((point.y - 30f) / 22f).coerceIn(-1f, 1f)
        originalExcess = (raw(point.x) - raw(point.x).bounded()) * cell
        duration = 0f
        elapsed = 0f
        hold = .078f
        target = x
        dent.v = max(dent.v, 17f)
        compression.v = max(compression.v, 14f * (1 - compression.x))
        wake()
    }
    fun move(point: Offset) {
        if (!dragging && (point - origin).getDistance() <= 3f) return
        val value = raw(point.x)
        target = value.bounded()
        if (!dragging) {
            grab = if (abs(x - target) < .25f) 0f else x - target
            dragging = true
        }
        contact = point.x.coerceIn(6f, cell * 4 + 6f)
        val over = (value - target) * cell
        val extra = over - sign(over) * min(abs(over), max(0f, sign(over) * originalExcess))
        val dy = point.y - origin.y
        goalX = resistance(extra, if (extra < 0) 21f else 26f, 24f)
        goalY = resistance(dy, if (dy < 0) 38f else 28f, 42f)
        if (!animate || grab == 0f) x = target
        wake()
    }
    fun settle(next: Int, cancel: Boolean = false) {
        if (cancel) hold = 0f
        leaving = active
        active = next
        target = next.toFloat()
        pressed = false
        from = x
        lead = if (dragging) 0f else max(0f, hold - .016f)
        duration = when {
            abs(target - x) < .001f -> 0f
            dragging -> .16f
            else -> (.194f + .058f * abs(target - x)) / 1.3f
        }
        elapsed = 0f
        dragging = false
        goalX = 0f
        goalY = 0f
        wake()
    }
    private fun tick(dt: Float): Boolean {
        hold = if (dragging) 0f else max(0f, hold - dt)
        val loaded = pressed || hold > 0f
        val squash = loaded || elapsed < duration
        if (loaded) dent.advance(1f, 1740f, 74f, dt) else dent.advance(0f, 246f, 20f, dt)
        if (squash) compression.advance(1f, 2100f, 78f, dt) else compression.advance(0f, 365f, 21f, dt)
        if (dragging) {
            grab *= exp(-55f * dt)
            if (abs(grab) < .001f) grab = 0f
            x = (target + grab).bounded()
        } else if (!pressed && duration > 0f) {
            elapsed = min(duration, elapsed + max(0f, dt - lead))
            lead = max(0f, lead - dt)
            val u = elapsed / duration
            x = from + (target - from) * u * u * (3f - 2f * u)
        } else if (!pressed) x = target
        if (pressed) {
            horizontal.follow(goalX, 56f, dt)
            vertical.follow(goalY, 44f, dt)
        } else {
            horizontal.advance(0f, 285f, 19f, dt)
            vertical.advance(0f, 250f, 18f, dt)
        }
        val rest = if (pressed) 1f else 0f
        return hold > 0f || elapsed < duration || (dragging && grab != 0f) ||
            dent.x != rest || compression.x != rest || horizontal.x != goalX || vertical.x != goalY ||
            dent.v != 0f || compression.v != 0f || horizontal.v != 0f || vertical.v != 0f
    }
    private fun wake() {
        revision++
        if (!animate) {
            x = target; dent.reset(); compression.reset(); horizontal.reset(); vertical.reset()
            return
        }
        if (running) return
        running = true
        scope.launch {
            try {
                var last = 0L
                do {
                    val frame = withFrameNanos { it }
                    val dt = if (last == 0L) .012f else ((frame - last) / 1e9f).coerceIn(.001f, .034f)
                    last = frame
                    val more = tick(dt)
                    revision++
                } while (more)
            } finally { running = false }
        }
    }
}

// Sample a rest capsule once per width. Both sheen and body use the same deformed curve.
private class DockOutline(private val width: Float) {
    private data class Point(val x: Float, val y: Float, val nx: Float, val ny: Float)
    private val nodes = buildList {
        val count = max(1, ceil((width - 60f) / 8).toInt())
        repeat(2) { side ->
            val sign = if (side == 0) 1f else -1f
            repeat(count) { i ->
                add(Point(width / 2 + sign * (width - 60) * (i.toFloat() / count - .5f), 30 - 29.5f * sign, 0f, sign))
            }
            repeat(14) { i ->
                val angle = (i / 14f + side - .5f) * PI.toFloat()
                val c = cos(angle); val s = sin(angle)
                add(Point(width / 2 + sign * (width / 2 - 30) + 29.5f * c, 30 + 29.5f * s, -c, -s))
            }
        }
    }
    private val points = FloatArray(nodes.size * 2)
    val path = Path()
    fun update(motion: DockMotion, left: Float, right: Float, slope: Float) {
        val radius = min(48f, motion.cell * .75f)
        val lift = motion.vertical.x
        val tension = (left + right) / 21f
        val scaleY = 1 - .075f * tension + abs(lift) * .006f
        nodes.forEachIndexed { i, p ->
            val depth = cosineWeight((p.x - motion.contact) / radius) * (5.9f - motion.bias * p.ny * 3.1f) * motion.dent.x
            val x = p.x + depth * p.nx
            points[i * 2] = x * (1 + (left + right) / width) - left
            points[i * 2 + 1] = 30f + (p.y + depth * p.ny - 30) * scaleY + lift * .53f + slope * (x - width / 2)
        }
        path.reset()
        path.moveTo((points[points.size - 2] + points[0]) / 2, (points.last() + points[1]) / 2)
        for (i in points.indices step 2) {
            val j = (i + 2) % points.size
            path.quadraticBezierTo(points[i], points[i + 1], (points[i] + points[j]) / 2, (points[i + 1] + points[j + 1]) / 2)
        }
        path.close()
    }
}

private class DockGlyph(val body: Path, val detail: Path = Path())
private fun navPath(commands: String): Path = PathParser().parsePathString(commands).toPath()

// The same 28-unit masters are used for the outline and filled copies.
private fun dockGlyphs(): List<DockGlyph> = listOf(
    DockGlyph(Path().apply {
        moveTo(3.9f,12.6f); quadraticBezierTo(3.9f,10.4f,5.5f,9.1f); lineTo(11.5f,4.1f)
        quadraticBezierTo(14f,2f,16.5f,4.1f); lineTo(22.5f,9.1f); quadraticBezierTo(24.1f,10.4f,24.1f,12.6f)
        lineTo(23.7f,20.2f); quadraticBezierTo(23.5f,24.5f,19.2f,24.5f); lineTo(8.8f,24.5f)
        quadraticBezierTo(4.5f,24.5f,4.3f,20.2f); close()
    }, navPath("M11 19.3 Q14 20.8 17 19.3")),
    DockGlyph(navPath("M5.9 8 Q5.9 3.5 10.5 3.5 H17.5 Q22.1 3.5 22.1 8 V22.2 Q22.1 25.4 19.3 23.8 L15.1 21.1 Q14 20.4 12.9 21.1 L8.7 23.8 Q5.9 25.4 5.9 22.2 Z"),
        navPath("M11.4 9.4 H16.6")),
    DockGlyph(navPath("M14 7.2 C11 5.3 8 4.7 4.3 5.2 Q2.6 5.5 2.6 7.2 V20 Q2.6 21.7 4.4 21.5 C7.7 21 10.8 21.6 14 23.3 C17.2 21.6 20.3 21 23.6 21.5 Q25.4 21.7 25.4 20 V7.2 Q25.4 5.5 23.7 5.2 C20 4.7 17 5.3 14 7.2 Z"),
        navPath("M14 7.4 V23")),
    DockGlyph(Path().apply {
        addOval(Rect(8.9f,3.5f,19.1f,13.7f)); moveTo(4.9f,22.2f)
        cubicTo(4.9f,18.7f,9.5f,16.9f,14f,16.9f); cubicTo(18.5f,16.9f,23.1f,18.7f,23.1f,22.2f)
        quadraticBezierTo(23.1f,24.5f,20f,24.5f); lineTo(8f,24.5f); quadraticBezierTo(4.9f,24.5f,4.9f,22.2f); close()
    })
)

// Paint in the same density-independent coordinate system as the deformed silhouette.
// A real blurred backdrop is supplied by the host. Never tint the glyphs with the pane.
private class DockFinish(p: MeanPalette, width: Float, height: Float, val bubble: Boolean = false) {
    private val fog = if (p.dark) Color.Black else Color(0xFF392E22)
    private val shadow = if (p.dark) .065f else .022f
    private val veil = p.paper.copy(alpha = if (p.dark) .82f else .78f)
    private val pane = dockSurface(p, width, height)
    private val edge = dockEdge(p, height)
    private val shine = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = if (p.dark) .052f else .18f), Color.Transparent),
        startY = 0f, endY = 13f
    )
    private val outer = Stroke(if (bubble) 22f else 17f, join = StrokeJoin.Round)
    private val middle = Stroke(10f, join = StrokeJoin.Round)
    private val contact = Stroke(4f, join = StrokeJoin.Round)
    private val inner = Stroke(3.4f, join = StrokeJoin.Round)
    private val rim = Stroke(1f, join = StrokeJoin.Round)

    fun paint(scope: DrawScope, outline: Path) = with(scope) {
        // Keep the soft shadow outside the glass, including when a finger dents its edge.
        clipPath(outline, ClipOp.Difference) {
            translate(0f, 5f) { drawPath(outline, fog, alpha = shadow, style = outer) }
            translate(0f, 3f) { drawPath(outline, fog, alpha = shadow * 1.12f, style = middle) }
            translate(0f, 1.4f) { drawPath(outline, fog, alpha = shadow * 1.24f, style = contact) }
        }
        if (bubble) drawPath(outline, veil)
        drawPath(outline, pane)
        clipPath(outline) { drawPath(outline, shine, style = inner) }
        drawPath(outline, edge, style = rim)
    }
}

private fun dockSurface(p: MeanPalette, w: Float, h: Float) = Brush.linearGradient(
    0f to (if (p.dark) Color(0x85484944) else Color(0x96FFFFFF)),
    .56f to (if (p.dark) Color(0x5730312D) else Color(0x40FFFFFF)),
    1f to (if (p.dark) Color(0x72272825) else Color(0x69F7F6F3)),
    start = Offset(w * .32f, 0f), end = Offset(w * .32f + h * .27f, h)
)

private fun dockEdge(p: MeanPalette, h: Float) = Brush.verticalGradient(
    0f to Color.White.copy(alpha = if (p.dark) .23f else .94f),
    .47f to Color.White.copy(alpha = if (p.dark) .09f else .54f),
    1f to Color.White.copy(alpha = if (p.dark) .15f else .71f), endY = h
)

private fun dockInk(p: MeanPalette) = if (p.dark) Color(0xFFC6C6BD) else Color(0xFF474741)

private fun DrawScope.paintDock(m: DockMotion, shell: DockOutline, glyphs: List<DockGlyph>, colors: MeanPalette,
                                glass: DockFinish, indicator: Brush, line: Stroke) {
    val cell = m.cell
    val pull = m.horizontal.x
    val left = if (m.pressed) max(0f, -pull) else if (m.active == 0) -pull else 0f
    val right = if (m.pressed) max(0f, pull) else if (m.active == 3) pull else 0f
    val y = m.vertical.x
    val slope = y * (m.x - 1.5f) * .57f / (cell * 4 + 12)
    shell.update(m, left, right, slope)
    glass.paint(this, shell.path)
    val local = m.dent.x * max(0f, 1f - abs((m.x + .5f) * cell + 6f - m.contact) / cell)
    val width = min(cell - 2f, 58f) - abs(y) * .12f + min(4f, cell * .065f) * m.compression.x
    val height = (48f - max(0f, 51f - cell) - 6f * (left + right) / 21 + abs(y) * .3f - 10.8f * m.compression.x).coerceAtLeast(12f)
    val start = ((m.x + .5f) * cell - width / 2).coerceIn(0f, cell * 4 - width)
    val mid = 30f + y * .53f + slope * (m.x - 1.5f) * cell - m.bias * local * 2.1f
    drawRoundRect(indicator, Offset(6 + start - left, mid - height / 2), Size(width + left + right, height), CornerRadius(height / 2))
    glyphs.forEachIndexed { i, glyph ->
        val cx = 6 + (i + .5f) * cell
        val w = m.dent.x * cosineWeight((cx - m.contact) / cell)
        val cy = 30 + y * .53f + slope * (i - 1.5f) * cell - m.bias * w * 1.5f
        val tug = when (i) { 0 -> -left; 3 -> right; else -> 0f } * .63f
        val fade = ((width / 2 + 11f - abs(m.x - i) * cell) / 22f).coerceIn(0f, 1f)
        val alpha = if (i == m.active || !m.dragging && i == m.leaving) cosineWeight(1 - fade) else 0f
        val stroke = lerp(dockInk(colors), colors.milk, alpha)
        translate(cx + tug, cy) {
            scale(24f / 28 * (1 + .085f * w), 24f / 28 * (1 - .155f * w), Offset.Zero) {
                translate(-14f,-14f) {
                    if (alpha > 0) drawPath(glyph.body, colors.milk, alpha = alpha)
                    drawPath(glyph.body, stroke, style = line)
                    drawPath(glyph.detail, lerp(stroke, colors.ink, alpha), style = line)
                }
            }
        }
    }
}

private fun dockBrush(p: MeanPalette) = Brush.verticalGradient(listOf(
    p.paper.copy(alpha = .98f), p.paper.copy(alpha = .89f), p.bg.copy(alpha = .95f)
))

@Composable
fun JellyDock(selected: Int, onSelect: (Int) -> Unit, onPlus: () -> Unit, expanded: Boolean, modifier: Modifier = Modifier) {
    val palette = meanPalette()
    val motion = motionEnabled()
    val selectedNow by rememberUpdatedState(selected.coerceIn(0, 3))
    val select by rememberUpdatedState(onSelect)
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val wide = maxWidth >= 467.dp
        val available = if (wide) 420.dp else maxWidth
        val inset = (maxWidth * .05f).coerceIn(16.dp, 24.dp)
        val gap = (maxWidth * .06f).coerceIn(16.dp, 30.dp) + 8.dp
        val track = available - inset - gap - 60.dp
        val cell = ((track.value - 12f) / 4).coerceAtLeast(16f)
        val model = remember(cell, motion) { DockMotion(selectedNow, cell, motion, scope) }
        LaunchedEffect(selected, model) {
            if (model.active != selectedNow) model.settle(selectedNow)
        }
        Row(Modifier.width(available).height(60.dp).padding(start = inset), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(60.dp).drawWithCache {
                val shell = DockOutline(cell * 4 + 12)
                val glyphs = dockGlyphs()
                val glass = DockFinish(palette, cell * 4 + 12, 60f)
                val ink = Brush.verticalGradient(if (palette.dark) listOf(Color(0xFFFFFFFA), Color(0xFFE7E7DF))
                    else listOf(Color(0xFF41423F), Color(0xFF232421), Color(0xFF191A18)), startY = 6f, endY = 54f)
                val line = Stroke(1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                onDrawBehind {
                    model.revision
                    scale(density, density, Offset.Zero) { paintDock(model, shell, glyphs, palette, glass, ink, line) }
                }
            }.pointerInput(model) {
                awaitEachGesture {
                    val first = awaitFirstDown()
                    val start = first.position / density
                    first.consume()
                    model.press(start)
                    try {
                        while (model.pressed) {
                            val event = awaitPointerEvent()
                            val p = event.changes.firstOrNull { it.id == first.id } ?: break
                            if (p.isConsumed || event.changes.any { it.id != first.id && it.pressed }) break
                            val pos = p.position / density
                            p.consume()
                            if (!p.pressed) {
                                val goal = if (!model.dragging || abs(pos.x - start.x) < 4f) model.index(start.x) else model.index(pos.x)
                                model.settle(goal)
                                select(goal)
                                break
                            }
                            model.move(pos)
                        }
                    } finally { if (model.pressed) model.settle(selectedNow, cancel = true) }
                }
            }) {
                Row(Modifier.fillMaxSize().padding(6.dp)) {
                    dockLabels.forEachIndexed { i, name ->
                        var focused by remember { mutableStateOf(false) }
                        val activate = {
                            model.press(Offset(6 + (i + .5f) * cell, 30f))
                            model.settle(i)
                            select(i)
                        }
                        Box(Modifier.weight(1f).fillMaxHeight()
                            .then(if (focused) Modifier.border(1.dp, palette.sun, CircleShape) else Modifier)
                            .semantics {
                                role = Role.Tab
                                contentDescription = name
                                this.selected = i == selectedNow
                                onClick { activate(); true }
                            }.onFocusChanged { focused = it.isFocused }.onKeyEvent { key ->
                                if (key.type == KeyEventType.KeyUp && (key.key == Key.Enter || key.key == Key.Spacebar || key.key == Key.DirectionCenter)) {
                                    activate(); true
                                } else false
                            }.focusable())
                    }
                }
            }
            Spacer(Modifier.width(gap))
            DockPlus(expanded, wide, onPlus)
        }
    }
}

@Composable
private fun DockPlus(expanded: Boolean, round: Boolean, onPlus: () -> Unit) {
    val p = meanPalette()
    val enabled = motionEnabled()
    val open by rememberUpdatedState(onPlus)
    var held by remember { mutableStateOf(false) }
    var pull by remember { mutableStateOf(Offset.Zero) }
    val angle by animateFloatAsState(if (expanded) 45f else 0f, tween(if (enabled) 320 else 0, easing = CubicBezierEasing(.24f,.72f,.32f,1f)), label = "plus")
    val amount by animateFloatAsState(if (held && enabled) 1f else 0f, if (enabled) spring(.72f, 790f) else snap(), label = "plus pressure")
    val displacement by animateOffsetAsStateCompat(if (enabled) pull else Offset.Zero, held || !enabled)
    val shape = if (round) CircleShape else RoundedCornerShape(topStart = 32.dp, bottomStart = 32.dp)
    val density = LocalDensity.current.density
    val surface = remember(p, round, density) { dockSurface(p, 60f * density, (if (round) 60f else 52f) * density) }
    val edge = remember(p, round, density) { dockEdge(p, (if (round) 60f else 52f) * density) }
    Box(Modifier.size(60.dp, if (round) 60.dp else 52.dp)
        .pointerInput(Unit) {
            awaitEachGesture {
                val first = awaitFirstDown()
                first.consume(); held = true
                var moved = false
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pnt = event.changes.firstOrNull { it.id == first.id } ?: break
                        if (pnt.isConsumed || event.changes.any { it.id != first.id && it.pressed }) break
                        val delta = (pnt.position - first.position) / density
                        if (delta.getDistance() > 6f) moved = true
                        pnt.consume()
                        if (!pnt.pressed) { if (!moved) open(); break }
                        pull = Offset(tanh(delta.x / 76f), tanh(delta.y / 76f))
                    }
                } finally { held = false; pull = Offset.Zero }
            }
        }.semantics {
            role = Role.Button
            contentDescription = if (expanded) "收起快捷菜单" else "新建"
            onClick { open(); true }
        }.onKeyEvent { k ->
            if (k.type == KeyEventType.KeyUp && (k.key == Key.Enter || k.key == Key.Spacebar || k.key == Key.DirectionCenter)) { open(); true } else false
        }.focusable()
        .graphicsLayer {
            transformOrigin = if (round) TransformOrigin.Center else TransformOrigin(1f,.5f)
            translationY = displacement.y * 12.dp.toPx()
            rotationZ = -3f * displacement.y
            scaleX = 1f - .032f * amount - .13f * displacement.x - .045f * abs(displacement.y)
            scaleY = 1f - .036f * amount + .09f * abs(displacement.y) + .04f * displacement.x
        }.shadow(8.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = .12f),
            spotColor = if (p.dark) Color(0x70000000) else Color(0x42352B1A))
        .background(surface, shape).border(1.dp, edge, shape)
        .padding(end = if (round) 0.dp else 4.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp).graphicsLayer { rotationZ = angle }) {
            val unit = size.minDimension / 28f
            val radius = unit * 9.3f
            drawLine(dockInk(p), center - Offset(radius, 0f), center + Offset(radius, 0f), 2.15f * unit, StrokeCap.Round)
            drawLine(dockInk(p), center - Offset(0f, radius), center + Offset(0f, radius), 2.15f * unit, StrokeCap.Round)
        }
    }
}

@Composable
private fun animateOffsetAsStateCompat(target: Offset, instant: Boolean): State<Offset> =
    animateValueAsState(target, Offset.VectorConverter, if (instant) snap() else spring(.62f, 340f), label = "release")

private fun taskTint(task: Task, colors: MeanPalette): Color {
    val base = when {
        task.minute < 12 * 60 -> colors.blue
        task.minute < 18 * 60 -> colors.green
        else -> colors.sun
    }
    return if (task.done) base.copy(alpha = .4f) else base
}

@Composable
private fun MinuteBadge(minute: Int, armed: Boolean, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val digits = minuteText(minute)
    val motion = motionEnabled()
    val font = mathFont()
    val transitionMs = if (motion) 108 else 0
    Row(modifier.background(if (armed) p.green else p.ink, CircleShape)
        .padding(horizontal = 8.dp, vertical = 4.dp).clearAndSetSemantics { },
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        digits.forEach { digit ->
            if (digit == ':') Text(":", color = p.milk, fontFamily = font, fontSize = 15.sp, lineHeight = 17.sp)
            else AnimatedContent(targetState = digit, label = "ruler digit", transitionSpec = {
                val direction = if (targetState >= initialState) 1 else -1
                slideInVertically(tween(transitionMs)) { it * direction } togetherWith
                    slideOutVertically(tween(transitionMs)) { -it * direction }
            }) { d -> Text(d.toString(), fontFamily = font, fontSize = 15.sp, lineHeight = 17.sp, color = p.milk) }
        }
    }
}

private fun quarterAt(rawX: Float, width: Int): Int =
    (rawX / width.coerceAtLeast(1) * 96f).roundToInt().coerceIn(0, 95) * 15

/** [tasks] belongs to the displayed day. A null clock hides the resting needle. */
@Composable
fun DayRuler(tasks: List<Task>, nowMinute: Int?, onAdd: (Int) -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val enabled = motionEnabled()
    val haptic = LocalHapticFeedback.current
    val submit by rememberUpdatedState(onAdd)
    val clock = nowMinute?.coerceIn(0, 1439)
    var preview by remember { mutableStateOf<Int?>(null) }
    var contact by remember { mutableFloatStateOf(.5f) }
    var hold by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf(false) }
    var release by remember { mutableIntStateOf(0) }
    var edge by remember { mutableFloatStateOf(0f) }
    var lift by remember { mutableFloatStateOf(0f) }
    var impact by remember { mutableStateOf(false) }
    var pulse by remember { mutableIntStateOf(0) }
    val marks = remember(tasks) { tasks.filter { it.minute in 0..1439 }.groupBy { it.minute / 15 } }
    val projection = preview ?: clock ?: 720
    val pressure by animateFloatAsState(if (enabled && (impact || hold)) 1f else 0f,
        if (!enabled) snap() else if (hold || impact) spring(.87f, 1520f) else spring(.65f, 310f), label = "tick pressure")
    val pull by animateFloatAsState(if (enabled) edge else 0f,
        if (!enabled) snap() else if (hold) spring(.92f,1800f) else spring(.63f,280f),label="edge tension")
    val height by animateFloatAsState(if (enabled) lift else 0f,
        if (!enabled) snap() else if (hold) spring(.9f,1300f) else spring(.66f,260f),label="lift")
    LaunchedEffect(pulse) {
        if (impact) { delay(100); impact = false }
    }
    LaunchedEffect(release, hold) {
        if (!hold && preview != null) { delay(1100); preview = null }
    }
    fun previewMinute(value: Int) {
        preview = value.coerceIn(0, 1425)
        contact = preview!! / 1440f
        release++
    }
    BoxWithConstraints(modifier.fillMaxWidth().height(110.dp)
        .semantics(mergeDescendants = true) {
            contentDescription = "日尺，长按添加待办"
            stateDescription = minuteText(projection)
            progressBarRangeInfo = ProgressBarRangeInfo(projection.coerceAtMost(1425).toFloat(), 0f..1425f, 94)
            setProgress { value -> previewMinute((value / 15f).roundToInt() * 15); true }
            onClick(label = "添加待办") { submit(projection / 15 * 15); true }
        }.onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
            val mm = projection / 15 * 15
            when (e.key) {
                Key.DirectionLeft, Key.DirectionDown -> previewMinute(mm - 15)
                Key.DirectionRight, Key.DirectionUp -> previewMinute(mm + 15)
                Key.Enter, Key.DirectionCenter, Key.Spacebar -> if (e.nativeKeyEvent.repeatCount == 0) submit(mm)
                Key.Escape -> preview = null
                else -> return@onKeyEvent false
            }
            true
        }.focusable().pointerInput(haptic) {
            awaitEachGesture {
                val first = awaitFirstDown()
                val threshold = 10.dp.toPx()
                val width = size.width.coerceAtLeast(1)
                val origin = first.position
                var horizontal = false
                var pending = true
                var accepted = false
                var remaining = 480L
                fun follow(point: Offset) {
                    val x = point.x.coerceIn(0f, width.toFloat())
                    contact = x / width
                    preview = quarterAt(x, width)
                    edge = 14f * tanh((point.x - x) / density / 39f)
                    lift = 9f * tanh((origin.y - point.y) / density / 48f)
                }
                hold = true; impact = true; pulse++
                follow(origin)
                try {
                    while (true) {
                        // The timeout belongs to AwaitPointerEventScope, so a stationary finger can arm the ruler.
                        val event = if (pending) withTimeoutOrNull(remaining) { awaitPointerEvent() } else awaitPointerEvent()
                        if (event == null) {
                            pending = false; armed = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            continue
                        }
                        val change = event.changes.firstOrNull { it.id == first.id } ?: break
                        if (change.isConsumed || event.changes.any { it.id != first.id && it.pressed }) break
                        val delta = change.position - origin
                        if (!armed && !horizontal && delta.getDistance() > threshold) {
                            if (abs(delta.y) >= abs(delta.x)) break
                            horizontal = true; pending = false
                        }
                        if (pending) remaining = (480L - (change.uptimeMillis - first.uptimeMillis)).coerceAtLeast(1L)
                        if (horizontal || armed || !change.pressed) change.consume()
                        follow(change.position)
                        if (!change.pressed) {
                            accepted = true
                            if (armed) submit(quarterAt(change.position.x, width))
                            break
                        }
                    }
                } finally {
                    if (!accepted || armed) preview = null
                    armed = false; edge = 0f; lift = 0f; hold = false; release++
                }
            }
        }) {
        val m = preview ?: clock
        val fraction = (m ?: 0) / 1440f
        Canvas(Modifier.fillMaxSize()) {
            val bottom = size.height - 24.dp.toPx()
            val radius = (size.width * .12f).coerceIn(39.dp.toPx(), 78.dp.toPx())
            val pitch = size.width / 96f
            val tick = (pitch * .52f).coerceIn(1.45.dp.toPx(), 4.5.dp.toPx())
            repeat(96) { i ->
                val entries = marks[i]
                val busy = entries != null
                val hour = i % 4 == 0
                val x = pitch * i + tick / 2
                val u = (x - contact * size.width) / radius
                val w = cosineWeight(u)
                val force = w * pressure
                val gain = if (busy) .035f else if (hour) .94f else 1.95f
                val base = if (busy) 46f else if (hour) 20f else 11f
                val length = base * density * (1 + force * (gain + height * if (busy) .004f else .022f))
                val shift = pull * density * w + u * force * radius * .22f
                val weight = (if (busy) max(tick, 3.dp.toPx()) else tick) * (1 + .16f * force)
                val pos = Offset(x + shift - weight / 2, bottom - length)
                val color = when {
                    entries != null -> taskTint(entries.firstOrNull { !it.done } ?: entries.first(), p)
                    preview == i * 15 -> p.ink
                    else -> p.muted.copy(alpha = if (hour) .6f else .32f)
                }
                drawRoundRect(color, pos, Size(weight,length), CornerRadius(weight / 2))
            }
            if (m != null) {
                val x = fraction * size.width + pull * density
                val color = if (armed) p.green else p.ink
                drawLine(color, Offset(x,(31f-4f*pressure-height*.4f)*density),Offset(x,bottom),1.5.dp.toPx(),StrokeCap.Round)
                drawCircle(color,2.5.dp.toPx(),Offset(x,bottom))
            }
        }
        val font = mathFont()
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
            repeat(9) { i -> Text((i*3).toString().padStart(2,'0'),fontFamily=font,color=p.muted,fontSize=13.sp,maxLines=1) }
        }
        if (m != null) {
            val badgeWidth = 56.dp
            val left = (maxWidth * fraction - badgeWidth / 2).coerceIn(0.dp, maxOf(0.dp,maxWidth-badgeWidth))
            MinuteBadge(m,armed,Modifier.offset(x=left,y=5.dp).width(badgeWidth).graphicsLayer {
                translationX = pull * density * .38f
                translationY = (-4f * pressure - height * .4f) * density
                scaleX = 1 + .045f * pressure + abs(pull) * .003f
                scaleY = 1 + .035f * pressure - abs(pull) * .003f
            })
        }
    }
}

@Composable
fun WeekRuler(date: LocalDate, tasks: List<Task>, onPick: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val first = date.minusDays(date.dayOfWeek.value - 1L)
    val days = remember(first, tasks) {
        val groups = tasks.groupBy { it.day }
        List(7) { i ->
            val d = first.plusDays(i.toLong())
            d to groups[d].orEmpty().sortedBy { it.minute }
        }
    }
    val today = LocalDate.now()
    val maxCount = days.maxOf { it.second.size }.coerceAtLeast(3)
    Row(modifier.fillMaxWidth().heightIn(min=110.dp), horizontalArrangement=Arrangement.spacedBy(2.dp)) {
        days.forEachIndexed { i, (d, items) ->
            val active = date == d
            val fill = if (active) p.paper.copy(alpha=.79f) else Color.Transparent
            val progress by animateFloatAsState(if (active) 1f else 0f, tween(if (motionEnabled()) 195 else 0), label="day emphasis")
            Column(Modifier.weight(1f).clip(RoundedCornerShape(21.dp)).background(fill)
                .semantics(mergeDescendants = true) { selected = active; contentDescription = "${d.monthValue}月${d.dayOfMonth}日，${items.size}项安排，已完成${items.count { it.done }}项" }
                .gelPress().clickable(role=Role.Button) { onPick(d) }.padding(vertical=7.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Canvas(Modifier.fillMaxWidth(.6f).height(48.dp)) {
                    val gap = min(2.dp.toPx(),size.height / maxCount * .15f)
                    val block = (size.height + gap) / maxCount - gap
                    val width = min(size.width, 36.dp.toPx()) * (.94f + .06f * progress)
                    if (items.isEmpty()) drawRoundRect(p.hair,Offset((size.width-width)/2,size.height-3.dp.toPx()),Size(width,3.dp.toPx()),CornerRadius(2.dp.toPx()))
                    items.forEachIndexed { j, task ->
                        val y = size.height - block - j * (block + gap)
                        drawRoundRect(taskTint(task,p),Offset((size.width-width)/2,y),Size(width,block),CornerRadius(min(6.dp.toPx(),block/2)))
                    }
                }
                Text("周${"一二三四五六日"[i]}",fontSize=12.sp,color=if(active)p.ink else p.muted,maxLines=1)
                Text(d.dayOfMonth.toString().padStart(2,'0'),fontFamily=mathFont(),fontSize=17.sp,color=if(d==today)p.sun else p.ink)
            }
        }
    }
}

/** Hand-drawn shortcut artwork in the original 88 × 68 coordinate system. */
@Composable
private fun ShortcutSketch(writing: Boolean, p: MeanPalette) {
    Spacer(Modifier.size(51.dp, 39.dp).drawWithCache {
        val filled = if (writing) listOf(
            navPath("M14 55 L21 16 L61 13 L63 54 Q63 57 59 57 L17 59 Z"),
            navPath("M12 54 Q10 53 12 49 L20 14 Q20 12 23 12 L62 10 L57 44 L47 53 Z"),
            navPath("M56 47 V6 Q61 2 66 6 L65 47 L60 57 Z"),
            navPath("M56 14 V6 Q61 2 66 6 V14 Z M58 51 H63 L60 57 Z")
        ) else listOf(
            navPath("M12 53 L8 21 Q7 16 11 16 L29 13 L37 19 L67 16 Q71 15 71 20 L73 52 Z"),
            navPath("M21 43 L19 16 L56 8 L62 45 Z"),
            navPath("M29 41 L32 6 L57 8 L66 18 L64 43 Z"),
            navPath("M14 56 Q13 55 14 51 L19 34 Q20 30 23 30 L77 28 Q81 28 79 33 L72 54 Q71 57 67 57 L19 59 Q15 59 14 56 Z")
        )
        val marks = if (writing) navPath("M47 53 L48 43 L57 44 M27 17 L29 8 M35 16 L37 7 M43 16 L45 6 M21 27 L39 26 M20 34 L31 33 M17 46 Q22 39 23 43 Q24 47 29 42 L33 43 M23 62 H52 M69 48 Q74 51 79 48 M70 54 L75 57")
            else navPath("M57 9 L56 18 H65 M39 19 L49 20 M38 25 L56 26 M14 62 L44 61 M61 60 H69 M71 12 L75 7 M75 18 L81 16")
        val detail = if (writing) navPath("M56 46 L60 44 L65 46 M60 18 V43")
            else navPath("M40 34 L54 34 L53 49 L47 45 L40 49 Z")
        val stroke = Stroke(2.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val unit = min(size.width / 88f, size.height / 68f)
        onDrawBehind {
            scale(unit, unit, Offset.Zero) {
                drawPath(filled[0], p.ink)
                drawPath(filled[1], p.paper); drawPath(filled[1], p.ink, style = stroke)
                if (writing) {
                    drawPath(marks, p.ink, style = stroke)
                    rotate(38f, Offset(61f, 30f)) {
                        drawPath(filled[2], p.paper); drawPath(filled[2], p.ink, style = stroke)
                        drawPath(filled[3], p.ink); drawPath(detail, p.ink, style = stroke)
                    }
                } else {
                    drawPath(filled[2], p.paper); drawPath(filled[2], p.ink, style = stroke)
                    drawPath(marks, p.ink, style = stroke)
                    drawPath(filled[3], p.paper); drawPath(filled[3], p.ink, style = stroke)
                    drawPath(detail, p.ink, style = stroke)
                }
            }
        }
    })
}

@Composable
fun QuickBubble(onWrite: () -> Unit, onCollect: () -> Unit, onAgent: () -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val motion = motionEnabled()
    val appear = remember { Animatable(if (motion) 0f else 1f) }
    val tile = RoundedCornerShape(17.dp)
    val pane = remember(p) {
        Brush.linearGradient(listOf(p.milk.copy(alpha = .76f), p.milk.copy(alpha = .54f)))
    }
    val innerEdge = Color.White.copy(alpha = if (p.dark) .09f else .65f)
    LaunchedEffect(motion) {
        if (motion) appear.animateTo(1f, tween(360, easing = CubicBezierEasing(.18f,.72f,.26f,1f))) else appear.snapTo(1f)
    }
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        val wide = maxWidth >= 467.dp
        val available = if (wide) 420.dp else maxWidth
        Row(Modifier.width(available).padding(end = if (wide) 8.dp else 10.dp, start = 10.dp), horizontalArrangement = Arrangement.End) {
            Column(Modifier.widthIn(max = 278.dp).fillMaxWidth().graphicsLayer {
                transformOrigin = TransformOrigin(1f - 22.dp.toPx() / size.width.coerceAtLeast(1f), 1f + 39.dp.toPx() / size.height.coerceAtLeast(1f))
                scaleX = .06f + .94f * appear.value; scaleY = .065f + .935f * appear.value
                alpha = (appear.value * 3).coerceIn(0f,1f)
            }.drawWithCache {
                val path = Path()
                val w = size.width / density; val h = size.height / density - 11f
                val r = min(w / 5,25f)
                path.moveTo(r,0f); path.lineTo(w-r,0f); path.quadraticBezierTo(w,0f,w,r); path.lineTo(w,h-30f)
                path.quadraticBezierTo(w,h-10,w-15,h-4); path.cubicTo(w-20,h-2,w-19,h+11,w-22,h+11)
                path.cubicTo(w-25,h+11,w-30,h,w-40,h);path.lineTo(r,h);path.quadraticBezierTo(0f,h,0f,h-r)
                path.lineTo(0f,r);path.quadraticBezierTo(0f,0f,r,0f);path.close()
                val glass = DockFinish(p, w, h, bubble = true)
                onDrawBehind {
                    scale(density,density, Offset.Zero) {
                        drawPath(path, p.bg.copy(alpha = .94f))
                        glass.paint(this, path)
                    }
                }
            }.padding(start=8.dp,end=8.dp,top=8.dp,bottom=19.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().heightIn(min = 58.dp).gelPress().clip(tile)
                    .background(pane).border(1.dp, innerEdge, tile)) {
                    // Keep the cat decorative. The full-width text action above it owns taps and focus.
                    SleepingCat(Modifier.align(Alignment.CenterEnd).padding(end = 35.dp)
                        .size(83.dp, 47.dp).focusProperties { canFocus = false }.clearAndSetSemantics { })
                    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).align(Alignment.Center)
                        .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onAgent)
                        .padding(start = 15.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("和 AI 对话", color = p.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(89.dp))
                        MeanIcon("arrow", null, Modifier.size(17.dp), tint = p.muted)
                    }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    listOf("收藏" to onCollect, "随手记" to onWrite).forEachIndexed { index, (label, action) ->
                        Column(Modifier.weight(1f).heightIn(min = 78.dp).gelPress().clip(tile)
                            .background(pane).border(1.dp, innerEdge, tile)
                            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = action)
                            .padding(horizontal = 6.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            ShortcutSketch(index == 1, p)
                            Text(label, color = p.ink, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

// 009–016. The host owns navigation and all persistent data.
@Composable
fun FloatingNavTools(marked: Boolean, saved: Boolean, onMark: () -> Unit, onSave: () -> Unit,
                     onUndo: () -> Unit, modifier: Modifier = Modifier) {
    val motion = motionEnabled()
    Glass(modifier, 28.dp) {
        Row(Modifier.padding(4.dp).then(if (motion) Modifier.animateContentSize() else Modifier),
            verticalAlignment = Alignment.CenterVertically) {
            IconAction(if (marked) "check" else "pen", if (marked) "取消标记" else "标记", onMark)
            if (marked || saved) IconAction("undo", "撤销最近一步", onUndo)
            IconAction(if (saved) "folder" else "bookmark", if (saved) "移出收藏" else "加入收藏", onSave)
        }
    }
}

@Composable
fun FoldingNavBar(label: String, folded: Boolean, onToggle: () -> Unit, onPrevious: () -> Unit,
                  onNext: () -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    val motion = motionEnabled()
    Glass(modifier, 26.dp) {
        Row(Modifier.padding(4.dp).then(if (motion) Modifier.animateContentSize() else Modifier),
            verticalAlignment = Alignment.CenterVertically) {
            if (!folded) IconAction("prev", "上一节", onPrevious)
            Box(Modifier.clip(CircleShape).background(p.ink)
                .semantics { stateDescription = if (folded) "已收起" else "已展开" }
                .clickable(onClickLabel = if (folded) "展开" else "收起", onClick = onToggle)
                .heightIn(min = 42.dp).widthIn(max = 132.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                Text(label, fontFamily = song(), color = p.milk, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!folded) IconAction("next", "下一节", onNext)
        }
    }
}

// Wait for horizontal intent before consuming motion, preserving a surrounding vertical list.
private fun Modifier.navigationDrag(enabled: Boolean, edgeOnly: Boolean = false, canStart: (Float) -> Boolean = { true },
                                    onDrag: (Float, Float) -> Unit,
                                    onFinish: (Float, Float, Float, Boolean) -> Unit) =
    pointerInput(enabled, edgeOnly) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false)
            if (edgeOnly && first.position.x > 24.dp.toPx()) return@awaitEachGesture
            if (!canStart(first.position.x / density)) return@awaitEachGesture
            var dragging = false
            var committed = false
            var dx = 0f
            var lastMs = first.uptimeMillis
            var speed = 0f
            val width = size.width.toFloat().coerceAtLeast(1f)
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val move = event.changes.firstOrNull { it.id == first.id } ?: break
                    if (event.changes.any { it.id != first.id && it.pressed } || move.isConsumed) break
                    val delta = move.position - first.position
                    if (!dragging && delta.getDistance() > 6.dp.toPx()) {
                        if (abs(delta.y) > abs(delta.x) || edgeOnly && delta.x <= 0f) break
                        dragging = true
                    }
                    if (dragging) {
                        val elapsed = (move.uptimeMillis - lastMs).coerceAtLeast(1).toFloat()
                        if (move.pressed || elapsed > 80) speed = (delta.x - dx) / elapsed / density
                        lastMs = move.uptimeMillis
                        dx = delta.x
                        move.consume()
                        onDrag(dx, width)
                    }
                    if (!move.pressed) { committed = true; break }
                }
            } finally { if (dragging) onFinish(dx, width, speed, !committed) }
        }
    }

@Composable
fun EdgeNavDrawer(isOpen: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier,
                  content: @Composable ColumnScope.() -> Unit) {
    val p = meanPalette()
    val motion = motionEnabled()
    val change by rememberUpdatedState(onChange)
    val current by rememberUpdatedState(isOpen)
    var drag by remember { mutableStateOf<Float?>(null) }
    val fraction by animateFloatAsState(drag ?: if (isOpen) 1f else 0f,
        if (motion && drag == null) spring(.78f,370f) else snap(), label = "drawer")
    BoxWithConstraints(modifier.clip(RoundedCornerShape(18.dp))) {
        val paneWidth = minOf(240.dp, maxWidth * .72f)
        val panePx = with(LocalDensity.current) { paneWidth.toPx().coerceAtLeast(1f) }
        val actualWidth by rememberUpdatedState(panePx)
        if (isOpen) Box(Modifier.matchParentSize().background(p.ink.copy(alpha=.09f))
            .clickable(onClickLabel="收起目录") { change(false) })
        Row(Modifier.fillMaxHeight()
            .navigationDrag(true, canStart = { current || it <= 42f },
                onDrag = { dx, _ -> drag = ((if (current) 1f else 0f) + dx / actualWidth).coerceIn(0f,1f) },
                onFinish = { _, _, _, cancelled ->
                    val destination = (drag ?: 0f) >= if (current) .42f else .58f
                    drag = null
                    if (!cancelled && destination != current) change(destination)
                }).offset { IntOffset(((fraction - 1f) * panePx).roundToInt(),0) }, verticalAlignment = Alignment.CenterVertically) {
            val shape = RoundedCornerShape(topEnd=22.dp,bottomEnd=22.dp)
            Box(Modifier.width(paneWidth).fillMaxHeight().clip(shape).background(dockBrush(p))) {
                if (isOpen || fraction > .001f) Column(Modifier.fillMaxSize().padding(12.dp),verticalArrangement = Arrangement.Center, content = content)
            }
            val handle = RoundedCornerShape(topEnd=24.dp,bottomEnd=24.dp)
            Box(Modifier.width(42.dp).height(70.dp).graphicsLayer {
                transformOrigin = TransformOrigin(0f,.5f)
                scaleX = if (motion) 1 + .15f * sin(PI.toFloat() * fraction) else 1f
            }.clip(handle).background(dockBrush(p)).clickable(role = Role.Button) { change(!current) }, contentAlignment=Alignment.Center) {
                MeanIcon(if (isOpen) "prev" else "next", if (isOpen) "收起目录" else "展开目录")
            }
        }
    }
}

@Composable
fun InkPageIndicator(count: Int, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val p = meanPalette()
    val active = selected.coerceIn(0,count-1)
    val motion = motionEnabled()
    val transition = updateTransition(active, label="page dots")
    val left by transition.animateFloat(transitionSpec = {
        if(!motion) snap() else tween(240, if (targetState > initialState) 100 else 0)
    },label="left edge") { it.toFloat() }
    val right by transition.animateFloat(transitionSpec = {
        if(!motion) snap() else tween(240, if (targetState < initialState) 100 else 0)
    },label="right edge") { it.toFloat() }
    Glass(modifier,24.dp) {
        Row(Modifier.widthIn(max = (count * 42).dp).fillMaxWidth().height(44.dp).drawWithCache {
            val step = size.width / count
            val dot = min(5.dp.toPx(),step*.32f)
            onDrawBehind {
                repeat(count) { drawCircle(p.muted.copy(alpha=.45f),dot*.6f,Offset((it+.5f)*step,size.height/2)) }
                drawRoundRect(p.ink,Offset((min(left,right)+.5f)*step-dot,size.height/2-dot),
                    Size(abs(right-left)*step+2*dot,2*dot),CornerRadius(dot))
            }
        }) {
            repeat(count) { i ->
                Box(Modifier.weight(1f).fillMaxHeight().semantics {
                    this.selected = i == active; contentDescription = "第${i+1}页，共${count}页"
                }.clickable(role = Role.Tab) { onSelect(i) })
            }
        }
    }
}

@Composable
fun NavBreadcrumbs(path: List<String>, onOpen: (Int) -> Unit, modifier: Modifier = Modifier) {
    val p = meanPalette()
    Row(modifier,verticalAlignment=Alignment.CenterVertically) {
        path.forEachIndexed { i, label ->
            if(i>0) MeanIcon("next",null,Modifier.size(15.dp),tint=p.muted)
            Box(Modifier.weight(1f,fill=false).heightIn(min=44.dp).gelPress().clickable { onOpen(i) }
                .padding(horizontal=6.dp),contentAlignment=Alignment.CenterStart) {
                Text(label, maxLines=1, overflow=TextOverflow.Ellipsis, fontFamily=song(),color=if(i==path.lastIndex)p.ink else p.muted)
            }
        }
    }
}

/** One host back action. The preview layer has no input or accessibility targets. */
@Composable
fun SwipeBackFrame(enabled: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier,
                   preview: @Composable () -> Unit, content: @Composable () -> Unit) {
    val motion = motionEnabled()
    val action by rememberUpdatedState(onBack)
    val density = LocalDensity.current.density
    var displacement by remember { mutableStateOf<Float?>(null) }
    val travel by animateFloatAsState(displacement ?: 0f, if(displacement!=null||!motion) snap() else spring(.83f,350f),label="return")
    BackHandler(enabled=enabled) { action() }
    Box(modifier.clip(RoundedCornerShape(18.dp)).navigationDrag(enabled, edgeOnly=true,
        onDrag = { dx,w -> displacement=(dx/w).coerceIn(0f,1f) },
        onFinish = { dx,w,v,cancel ->
            displacement=null
            if (!cancel && (dx>=min(94f*density,w*.22f) || dx>=42f*density && v>.52f)) action()
        })) {
        if (travel>0f && enabled) Box(Modifier.matchParentSize().clearAndSetSemantics { }) { preview() }
        Box(Modifier.matchParentSize().graphicsLayer {
            translationX = if(enabled && motion) travel * size.width else 0f
            scaleY = if(enabled && motion) 1f - .07f * travel else 1f
        }.clip(RoundedCornerShape(18.dp))) { content() }
    }
}

@Composable
fun NavReturnTop(visible: Boolean, onReturn: () -> Unit, modifier: Modifier = Modifier) {
    val ms = if (motionEnabled()) 205 else 0
    AnimatedVisibility(visible,modifier,enter=fadeIn(tween(ms))+slideInVertically(tween(ms)){it/3},
        exit=fadeOut(tween(ms))+slideOutVertically(tween(ms)){it/3}) {
        Glass(radius=24.dp) {
            Box(Modifier.size(44.dp).gelPress().clickable(role=Role.Button,onClick=onReturn),contentAlignment=Alignment.Center) {
                MeanIcon("arrow","回到开头",Modifier.graphicsLayer { rotationZ=-90f })
            }
        }
    }
}

@Composable
fun ChapterLocator(chapters: List<String>, index: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    if(chapters.isEmpty())return
    val p = meanPalette()
    val choose by rememberUpdatedState(onSelect)
    val current = index.coerceIn(chapters.indices)
    var tentative by remember(chapters) { mutableStateOf<Int?>(null) }
    val n = tentative ?: current
    BoxWithConstraints(modifier.widthIn(min=44.dp).heightIn(min=100.dp),contentAlignment=Alignment.CenterEnd) {
        val trackHeight = maxHeight - 44.dp
        val count = chapters.size
        val y = trackHeight * (n.toFloat()/max(1,count-1))
        if (tentative!=null) Box(Modifier.align(Alignment.TopEnd).offset(y=y).padding(end=42.dp).height(44.dp),contentAlignment=Alignment.Center) {
            Text(chapters[n],Modifier.background(p.ink,CircleShape).padding(horizontal=14.dp,vertical=6.dp),color=p.milk,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
        Box(Modifier.width(38.dp).fillMaxHeight().semantics {
            contentDescription="章节定位";stateDescription=chapters[n]
            progressBarRangeInfo=ProgressBarRangeInfo(n.toFloat(),0f..chapters.lastIndex.toFloat(),max(0,count-2))
            setProgress { choose(it.roundToInt().coerceIn(chapters.indices));true }
        }.onKeyEvent { e ->
            if (e.type!=KeyEventType.KeyDown) false else when(e.key) {
                Key.DirectionUp -> {choose(max(0,n-1));true}
                Key.DirectionDown -> {choose(min(count-1,n+1));true}
                else -> false
            }
        }.focusable().pointerInput(count) {
            fun pick(py:Float) = (((py-22.dp.toPx())/(size.height-44.dp.toPx()).coerceAtLeast(1f)).coerceIn(0f,1f)*(count-1)).roundToInt()
            detectVerticalDragGestures(onDragStart={tentative=pick(it.y)},onDragCancel={tentative=null},
                onDragEnd={tentative?.let { choose(it) };tentative=null}) { change, _ ->
                change.consume();tentative=pick(change.position.y)
            }
        }) {
            Box(Modifier.align(Alignment.TopEnd).offset(y=y).width(25.dp).height(44.dp)
                .background(dockBrush(p),RoundedCornerShape(topStart=20.dp,bottomStart=20.dp)),contentAlignment=Alignment.Center) {
                Box(Modifier.width(2.dp).height(17.dp).background(p.muted,CircleShape))
            }
        }
    }
}

@Composable
private fun NavigationCase(title: String, content: @Composable BoxScope.() -> Unit) {
    val p = meanPalette()
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text(title,fontFamily=song(),fontSize=19.sp,color=p.ink)
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.wash).padding(10.dp),
            contentAlignment=Alignment.Center,content=content)
    }
}

@Composable
fun NavigationSamples() {
    val p=meanPalette()
    val motion=motionEnabled()
    val pieces=remember { listOf("初晴","午后","晚风","夜归") }
    val lines=remember { listOf("屋檐的水一滴滴落进陶罐。","窗前有一小块树荫。","灯亮在卖豆花的摊上。","巷口还有一盏灯。") }
    val scope=rememberCoroutineScope()
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(16.dp)) {
        NavigationCase("009　悬浮工具栏") {
            val history=remember { mutableStateListOf(0) }
            val flags=history.last()
            Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("孤舟蓑笠翁，独钓寒江雪。",Modifier.background(if(flags and 1!=0)p.sun.copy(alpha=.2f) else Color.Transparent),fontFamily=song(),color=p.ink)
                    if(flags and 2!=0)MeanIcon("bookmark","已收藏",tint=p.sun)
                }
                FloatingNavTools(flags and 1!=0,flags and 2!=0,{history.add(flags xor 1)},{history.add(flags xor 2)},
                    {if(history.size>1) history.removeAt(history.lastIndex)})
            }
        }
        NavigationCase("010　折叠导航栏") {
            val scroll=rememberScrollState();var folded by remember { mutableStateOf(false) }
            var chapter by remember { mutableIntStateOf(0) }
            LaunchedEffect(scroll) {
                var last=0
                snapshotFlow { scroll.value }.collect { top -> folded=top>last && top>8;last=top }
            }
            Box(Modifier.fillMaxWidth().height(180.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    repeat(4) { i ->Text(lines[(chapter+i)%4],fontFamily=song(),fontSize=18.sp,color=p.ink) }
                    Spacer(Modifier.height(56.dp))
                }
                FoldingNavBar(pieces[chapter],folded,{folded=!folded},{chapter=(chapter+3)%4},{chapter=(chapter+1)%4},Modifier.align(Alignment.BottomCenter))
            }
        }
        NavigationCase("011　边缘抽屉") {
            var show by remember { mutableStateOf(false) };var selected by remember { mutableIntStateOf(0) }
            Box(Modifier.fillMaxWidth().height(178.dp).background(p.green.copy(alpha=.1f)),contentAlignment=Alignment.Center) {
                Text(pieces[selected],fontFamily=song(),fontSize=24.sp,color=p.ink)
                EdgeNavDrawer(show,{show=it},Modifier.fillMaxSize()) {
                    pieces.take(3).forEachIndexed { i, title ->
                        Text(title,Modifier.fillMaxWidth().clickable {selected=i;show=false}.padding(9.dp),fontFamily=song(),color=if(selected==i)p.green else p.ink)
                    }
                }
            }
        }
        NavigationCase("012　页码指示器") {
            var index by remember { mutableIntStateOf(0) }
            Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text(lines[index],fontFamily=song(),color=p.ink)
                InkPageIndicator(pieces.size,index,{index=it})
            }
        }
        NavigationCase("013　面包屑导航") {
            var depth by remember { mutableIntStateOf(2) };val path=listOf("书桌","手记","山中")
            Column {
                NavBreadcrumbs(path.take(depth+1),{depth=it})
                if(depth<2)MeanButton(path[depth+1],{depth++},primary=false)
                else Text(lines.first(),Modifier.padding(8.dp),fontFamily=song(),color=p.muted)
            }
        }
        NavigationCase("014　侧滑返回") {
            var detail by remember { mutableStateOf(false) }
            SwipeBackFrame(detail,{detail=false},Modifier.fillMaxWidth().height(124.dp),
                preview={Text("手记",Modifier.padding(18.dp),fontFamily=song(),color=p.ink)}) {
                Box(Modifier.fillMaxSize().background(p.paper),contentAlignment=Alignment.Center) {
                    if(detail) {
                        Text(lines[1],fontFamily=song(),color=p.ink)
                        IconAction("back","返回",{detail=false},Modifier.align(Alignment.TopStart))
                    } else MeanButton("打开手记",{detail=true})
                }
            }
        }
        NavigationCase("015　悬浮返回顶部") {
            val scroll=rememberScrollState()
            Box(Modifier.fillMaxWidth().height(145.dp)) {
                Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(12.dp)) {
                    pieces.forEachIndexed { i,name ->
                        Text(name,fontFamily=song(),fontSize=19.sp,color=p.ink)
                        Text(lines[i],Modifier.padding(vertical=12.dp),fontFamily=song(),color=p.muted)
                    }
                }
                NavReturnTop(scroll.value>0,{scope.launch {if(motion)scroll.animateScrollTo(0) else scroll.scrollTo(0)}},Modifier.align(Alignment.BottomEnd))
            }
        }
        NavigationCase("016　章节快速定位") {
            var index by remember { mutableIntStateOf(0) }
            Box(Modifier.fillMaxWidth().height(158.dp)) {
                Column(Modifier.align(Alignment.CenterStart).padding(12.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                    Text(pieces[index],fontFamily=song(),fontSize=22.sp,color=p.ink)
                    Text(lines[index],fontFamily=song(),color=p.muted)
                }
                ChapterLocator(pieces,index,{index=it},Modifier.fillMaxSize())
            }
        }
    }
}

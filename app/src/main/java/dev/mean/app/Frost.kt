package dev.mean.app

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Reuse the page display list. Only the bottom strip needs a blur target. */
@Composable
internal fun Modifier.dockFrost(): Modifier {
    val page = rememberGraphicsLayer()
    val strip = rememberGraphicsLayer()
    val paper = meanPalette().bg
    return drawWithCache {
        val wide = size.width >= 467.dp.toPx()
        val frame = if (wide) 420.dp.toPx() else size.width
        val edge = (size.width + frame) / 2
        val inset = (size.width * .05f).coerceIn(16.dp.toPx(),24.dp.toPx())
        val gap = (size.width * .06f).coerceIn(16.dp.toPx(),30.dp.toPx()) + 8.dp.toPx()
        val top = size.height - 86.dp.toPx()
        val radius = CornerRadius(30.dp.toPx())
        val mask = Path().apply {
            addRoundRect(RoundRect(edge-frame+inset,top,edge-gap-60.dp.toPx(),top+60.dp.toPx(),radius))
            val pad = if(wide) 0f else 4.dp.toPx()
            addRoundRect(RoundRect(edge-60.dp.toPx(),top+pad,edge+pad*7,top+60.dp.toPx()-pad,radius))
        }
        val band = IntSize(size.width.roundToInt(),minOf(size.height.roundToInt(),116.dp.roundToPx()))
        val shift = size.height-band.height
        val blur = 12.dp.toPx()
        if(Build.VERSION.SDK_INT>=31) strip.renderEffect=BlurEffect(blur,blur,TileMode.Clamp)
        onDrawWithContent {
            if(Build.VERSION.SDK_INT<31 || !drawContext.canvas.nativeCanvas.isHardwareAccelerated){
                drawContent()
                clipPath(mask){drawRect(paper.copy(.87f))}
            }else{
                page.record { this@onDrawWithContent.drawContent() }
                drawLayer(page)
                strip.record(size=band){
                    drawRect(paper)
                    translate(top = -shift){drawLayer(page)}
                }
                clipPath(mask){translate(top=shift){drawLayer(strip)}}
            }
        }
    }
}

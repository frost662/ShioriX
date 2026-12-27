package app.shiorix.mobile.translate

import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.shiorix.mobile.backend.BackendPageImage
import app.shiorix.mobile.ui.theme.ShioriSpacing
import app.shiorix.mobile.ui.theme.ShioriText
import kotlinx.coroutines.CancellationException
import kotlin.math.min

/** Where a page is in translation. Off unless translation is on and the page has loaded. */
sealed interface TranslationState {
    data object Off : TranslationState
    data object Working : TranslationState
    data class Ready(val page: PageTranslation) : TranslationState
    data class Failed(val message: String) : TranslationState
}

@Composable
internal fun rememberPageTranslation(page: BackendPageImage, loaded: Boolean): TranslationState {
    val context = LocalContext.current
    TranslatePrefs.init(context)
    val on = TranslatePrefs.enabled
    val signature = TranslatePrefs.signature()
    val state by produceState<TranslationState>(TranslationState.Off, page.imageUrl, on, signature, loaded) {
        if (!on || !loaded) {
            value = TranslationState.Off
            return@produceState
        }
        value = TranslationState.Working
        value = try {
            TranslationState.Ready(PageTranslator.translate(context, page))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Translation", "page ${page.index + 1}", e)
            TranslationState.Failed(e.message ?: e.javaClass.simpleName)
        }
    }
    return state
}

/** A small status line over the page while it is being translated, or why it couldn't be. */
@Composable
internal fun BoxScope.TranslationStatus(state: TranslationState) {
    val text = when (state) {
        TranslationState.Working -> "Translating…"
        is TranslationState.Failed -> "Translation failed: ${state.message}"
        else -> return
    }
    Text(
        text,
        style = ShioriText.meta,
        color = Color.White,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(ShioriSpacing.Sp2)
            .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
            .padding(horizontal = ShioriSpacing.Sp3, vertical = ShioriSpacing.Sp2),
    )
}

/**
 * Draws each translation over the box where the original text was, sized to fit.
 * It draws over the image's own area, so it lines up in both fit and fill-width layouts.
 */
@Composable
internal fun BoxScope.TranslationOverlay(translation: PageTranslation, fit: Boolean) {
    val measurer = rememberTextMeasurer()
    var size by remember { mutableStateOf(IntSize.Zero) }
    val layouts = remember(translation, size, fit) { layoutBlocks(translation, size, fit, measurer) }
    Canvas(Modifier.matchParentSize().onSizeChanged { size = it }) {
        layouts.forEach { block ->
            drawRoundRect(
                color = Color.White.copy(alpha = 0.92f),
                topLeft = block.origin,
                size = block.box,
                cornerRadius = CornerRadius(6f),
            )
            drawText(block.text, topLeft = block.textOrigin)
        }
    }
}

private class BlockLayout(val origin: Offset, val box: Size, val text: TextLayoutResult, val textOrigin: Offset)

private fun layoutBlocks(translation: PageTranslation, canvas: IntSize, fit: Boolean, measurer: TextMeasurer): List<BlockLayout> {
    if (canvas.width == 0 || canvas.height == 0 || translation.imageWidth == 0 || translation.imageHeight == 0) return emptyList()
    val cw = canvas.width.toFloat()
    val ch = canvas.height.toFloat()
    val iw = translation.imageWidth.toFloat()
    val ih = translation.imageHeight.toFloat()
    // Same placement as ContentScale.Fit or FillWidth in PageImage, centred in the box.
    val scale = if (fit) min(cw / iw, ch / ih) else cw / iw
    val drawnW = iw * scale
    val drawnH = ih * scale
    val left0 = (cw - drawnW) / 2f
    val top0 = (ch - drawnH) / 2f
    val pad = 4f

    return translation.blocks.mapNotNull { block ->
        val x = left0 + block.left * drawnW
        val y = top0 + block.top * drawnH
        val w = (block.right - block.left) * drawnW
        val h = (block.bottom - block.top) * drawnH
        if (w < 8f || h < 8f) return@mapNotNull null

        val constraints = Constraints(maxWidth = (w - 2 * pad).toInt().coerceAtLeast(1))
        fun measure(fontSp: Float) = measurer.measure(
            AnnotatedString(block.translated),
            style = TextStyle(fontSize = fontSp.sp, color = Color(0xFF111111)),
            overflow = TextOverflow.Clip,
            constraints = constraints,
        )
        // Largest size that fits the box; smallest readable size if nothing fits.
        var fontSp = 26f
        var text = measure(fontSp)
        while (text.size.height > h - 2 * pad && fontSp > 7f) {
            fontSp -= 1f
            text = measure(fontSp)
        }
        BlockLayout(
            origin = Offset(x, y),
            box = Size(w, h),
            text = text,
            textOrigin = Offset(x + (w - text.size.width) / 2f, y + (h - text.size.height) / 2f),
        )
    }
}

package app.shiorix.mobile.ui.reader

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive

/**
 * Settings for the long strip's auto scroll. Auto scroll moves the strip at a steady speed. Natural scroll is a
 * separate option that slows auto scroll while a speech bubble is on screen.
 */
object AutoScrollPrefs {
    private const val FILE = "shiorix_auto_scroll"

    /** Speed from 1 (slowest) to 30 (fastest). */
    const val MIN_SPEED = 1
    const val MAX_SPEED = 30

    private var prefs: SharedPreferences? = null
    private var loaded = false

    var speed by mutableIntStateOf(5)
        private set
    var natural by mutableStateOf(false)
        private set

    /** Reads saved values once. Later calls do nothing. */
    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        prefs = p
        speed = p.getInt("speed", 5).coerceIn(MIN_SPEED, MAX_SPEED)
        natural = p.getBoolean("natural", false)
    }

    fun changeSpeed(value: Int) {
        speed = value.coerceIn(MIN_SPEED, MAX_SPEED)
        prefs?.edit()?.putInt("speed", speed)?.apply()
    }

    fun changeNatural(value: Boolean) {
        natural = value
        prefs?.edit()?.putBoolean("natural", value)?.apply()
    }
}

/** How far auto scroll slows down while a speech bubble is on screen. */
const val NATURAL_SLOW_FACTOR = 0.3f

/**
 * Scrolls the strip while [running] is true. [slowdown] gives the current speed factor (1 is full speed).
 * A finger on the strip takes over: auto scroll waits about two and a half seconds, then carries on.
 */
@Composable
internal fun AutoScrollEffect(running: Boolean, listState: LazyListState, slowdown: () -> Float) {
    val density = LocalDensity.current.density
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = 0L
        var factor = 1f
        var pausedUntil = 0L
        while (isActive) {
            val now = withFrameNanos { it }
            val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceAtMost(0.1f)
            last = now
            if (now < pausedUntil) continue

            // Ease toward the target speed so a bubble coming into view slows the strip smoothly.
            factor += (slowdown() - factor) * (dt * 4f).coerceAtMost(1f)
            val dy = AutoScrollPrefs.speed * 30f * density * factor * dt
            if (dy <= 0f) continue
            try {
                listState.scroll(MutatePriority.Default) { scrollBy(dy) }
            } catch (e: CancellationException) {
                if (!isActive) throw e
                pausedUntil = now + 2_500_000_000L
            }
        }
    }
}

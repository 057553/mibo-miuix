package com.mibo.app.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.squircle.addSquircleRect
import kotlin.math.sin

/** Detail only; image-viewer timing and springs remain unchanged. */
internal val DetailEnterSpring: AnimationSpec<Float> = spring(
    dampingRatio = 0.66f,
    stiffness = 360f,
    visibilityThreshold = 0.001f,
)
internal val DetailExitSpring: AnimationSpec<Float> = spring(
    dampingRatio = 0.82f,
    stiffness = 480f,
    visibilityThreshold = 0.001f,
)

/** One geometry shared by clipping and the inner edge; coordinates stay in the page frame. */
internal data class GlassDetailFrame(val rect: Rect, val radiusPx: Float) {
    fun path(): Path = Path().apply {
        addSquircleRect(
            width = rect.width,
            height = rect.height,
            cornerRadius = radiusPx.coerceIn(0f, minOf(rect.width, rect.height) / 2f),
        )
        translate(Offset(rect.left, rect.top))
    }
}

/**
 * base is the original full-width vertical reveal, evaluated at min(p, 1).
 * Keep raw p: an entrance spring above 1 becomes a bounded quadratic 3dp inset,
 * not an invisible off-screen overshoot or a clamp that erases the spring.
 * The snapshot interval (p <= .2) is untouched. Endpoints have exactly zero inset.
 */
internal fun glassyFrameRect(base: Rect, p: Float, density: Float, cardRadiusPx: Float): GlassDetailFrame {
    val overshoot = ((p - 1f).coerceAtLeast(0f) / 0.08f).coerceAtMost(100f)
    val square = overshoot * overshoot
    val elasticInset = 3f * density * square / (1f + square)
    val breath = if (p > 0.2f && p < 1f) {
        val wave = sin(((p - 0.2f) / 0.8f * Math.PI).toFloat())
        8f * density * wave * wave
    } else 0f
    // Also safe for tiny multi-window surfaces: never invert the reveal rect.
    val side = (breath + elasticInset).coerceAtMost((base.width / 2f - 0.5f).coerceAtLeast(0f))
    val vertical = elasticInset.coerceAtMost((base.height / 2f - 0.5f).coerceAtLeast(0f))
    return GlassDetailFrame(
        rect = Rect(base.left + side, base.top + vertical, base.right - side, base.bottom - vertical),
        radiusPx = cardRadiusPx * (1f - p).coerceIn(0f, 1f) + elasticInset,
    )
}

/** Decorative inner light only, not optical refraction, blur, or a content transform. */
internal fun DrawScope.drawGlassDetailEdge(frame: GlassDetailFrame, p: Float) {
    if (p <= 0.2f || p == 1f) return
    val strength = if (p < 1f) {
        val t = ((p - 0.2f) / 0.8f).coerceIn(0f, 1f)
        4f * t * (1f - t)
    } else {
        val x = ((p - 1f) / 0.08f).coerceIn(0f, 100f)
        x * x / (1f + x * x)
    }
    val path = frame.path()
    clipPath(path) {
        // Half of the 2dp stroke is clipped away: exactly 1dp stays inside the frame.
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.38f * strength),
                    Color.White.copy(alpha = 0.06f * strength),
                    Color.White.copy(alpha = 0.20f * strength),
                ),
                start = frame.rect.topLeft,
                end = frame.rect.bottomRight,
            ),
            style = Stroke(width = 2f * 1.dp.toPx()),
        )
    }
}

/**
 * Cancel restores only. This job belongs to the remembered UI scope, not NonCancellable.
 * A new gesture increments the generation before cancelAndJoin, so the old finally cannot
 * clear the new gesture. LAZY lets us store the Job before its finally can execute.
 */
internal fun CoroutineScope.restoreDetailPreview(entry: NavEntry, token: Int, velocity: Float): Job {
    val job = launch(start = CoroutineStart.LAZY) {
        try {
            if (entry.previewGeneration != token || entry.exiting) return@launch
            coroutineScope {
                launch {
                    if (entry.expand) {
                        entry.progress.animateTo(1f, DetailEnterSpring, initialVelocity = velocity)
                    } else {
                        entry.progress.animateTo(1f, tween(180, easing = ExpandEasing))
                    }
                }
                if (entry.offset.value != Offset.Zero) {
                    launch { entry.offset.animateTo(Offset.Zero, tween(180, easing = ExpandEasing)) }
                }
            }
        } finally {
            if (entry.previewGeneration == token) {
                entry.previewReturnJob = null
                if (!entry.exiting) {
                    entry.previewing = false
                    entry.followFlingActive = false
                    entry.exitBounds = null
                }
            }
        }
    }
    entry.previewReturnJob = job
    job.start()
    return job
}

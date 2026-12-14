package com.mibo.app.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * The detail morph's two springs. Entering is the livelier of the pair — damping 0.85
 * lets the frame overshoot the screen edges by a hair before settling, which is what
 * makes the card read as one object growing rather than a window being resized. The
 * way back is calmer (0.9, stiffer) so the page lands on its card without bouncing
 * past it. Detail only; the image viewer's timing and springs are untouched.
 */
internal val DetailEnterSpring: AnimationSpec<Float> = spring(
    dampingRatio = 0.85f,
    stiffness = 320f,
    visibilityThreshold = 0.001f,
)
internal val DetailExitSpring: AnimationSpec<Float> = spring(
    dampingRatio = 0.9f,
    stiffness = 380f,
    visibilityThreshold = 0.001f,
)

/**
 * The morph frame at [p]: every edge travels from the card's rect to the screen's, so
 * the frame is the card itself at p = 0 and the full screen at p = 1, growing on both
 * axes the way a shared element does. A small overshoot past either end is kept (the
 * enter spring passes 1 before settling, and a hard fling can dip below 0) but bounded,
 * so the frame never inverts. A back gesture shifts the whole frame by the drag on
 * both axes — the page stays under the finger instead of only sliding vertically.
 */
internal fun morphRect(card: Rect, width: Float, height: Float, p: Float, drag: Offset): Rect {
    val t = p.coerceIn(-0.03f, 1.03f)
    return Rect(
        left = card.left * (1f - t) + drag.x,
        top = card.top * (1f - t) + drag.y,
        right = card.right + (width - card.right) * t + drag.x,
        bottom = card.bottom + (height - card.bottom) * t + drag.y,
    )
}

/**
 * How far the snapshot-to-page crossfade has run at [p]: the frozen card holds the
 * frame alone until 0.25, the page fades in over it until 0.55, and past that the page
 * stands alone. The interval sits early on purpose: the page now scales with the frame
 * (see ExpandLayer), so it can take over while the frame is still small instead of
 * appearing at full size beside the card's copy, and the snapshot covers the stretch
 * where the page's non-uniform scale is furthest from its settled shape. Smoothstepped
 * so neither face pops at the ends of the interval. The two alphas are complements, so
 * the frame never goes translucent mid-handover and the list underneath cannot bleed
 * through.
 */
internal fun morphCrossfade(p: Float): Float {
    val t = ((p - 0.25f) / 0.3f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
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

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
 * The detail morph's one spring, read in both directions. Entering and leaving are the
 * same physical motion played forwards and backwards, so they share one curve: a
 * livelier enter spring and a stiffer exit spring met at the top with different
 * velocities, and the return read as a different, more abrupt gesture than the way in.
 * Damping sits just under critical (0.92), so the frame settles without overshooting
 * the screen edges or bouncing off the card, and stiffness 230 puts the visible travel
 * in the 350-450ms range: fast enough to feel attached to the tap, slow enough that
 * the eye can follow the card becoming the page. A release mid-gesture hands the
 * finger's velocity to this same spring either way, so there is no seam to catch on.
 * Detail only; the image viewer's timing and springs are untouched.
 */
internal val DetailEnterSpring: AnimationSpec<Float> = spring(
    dampingRatio = 0.92f,
    stiffness = 230f,
    visibilityThreshold = 0.001f,
)
internal val DetailExitSpring: AnimationSpec<Float> = DetailEnterSpring

/**
 * The morph frame at [p]: every edge travels from the card's rect to the screen's, so
 * the frame is the card itself at p = 0 and the full screen at p = 1. The frame is a
 * clip window, not a stretch: both faces inside it scale uniformly by the frame's
 * width (see ExpandLayer), keeping their own aspect, and the frame's growing height
 * simply reveals more of them, the way a card opening up would. A small overshoot
 * past either end is kept (a hard fling can dip below 0) but bounded, so the frame
 * never inverts. A back gesture shifts the whole frame by the drag on both axes, so
 * the page stays under the finger instead of only sliding vertically.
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
 * frame alone until 0.55, the page dissolves in over it until 0.85, and past that the
 * page stands alone. The interval sits late on purpose. Both faces now scale
 * uniformly by width, so the snapshot's text and the page's text are near their final
 * size for the whole flight, but they sit at different heights (the page carries its
 * top bar above the post), and dissolving between them while the frame is still
 * card-sized put two readable copies of the post on screen at once: the flash. By
 * 0.55 the frame has opened most of the screen, the snapshot occupies only its top
 * stretch, and the dissolve reads as the card's content settling into the page rather
 * than swapping. The same function runs backwards on the way out, so the page first
 * dissolves back into the snapshot while the frame is still large, and only then does
 * the snapshot shrink onto the card: one continuous motion, no second animation to
 * jump between. Smoothstepped so neither face pops at the ends of the interval. The
 * two alphas are complements over an opaque surface fill (see ExpandLayer), so the
 * frame never goes translucent mid-handover and the list cannot bleed through.
 */
internal fun morphCrossfade(p: Float): Float {
    val t = ((p - 0.55f) / 0.3f).coerceIn(0f, 1f)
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

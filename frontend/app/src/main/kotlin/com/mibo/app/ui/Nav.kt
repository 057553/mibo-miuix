package com.mibo.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import com.mibo.app.App
import com.mibo.app.data.NotificationTab
import com.mibo.app.data.Pic
import com.mibo.app.data.RelationKind
import com.mibo.app.screen.SettingsGroup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val ExpandEasing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)
const val RouteSlideMillis = 320
const val RouteParallaxDivisor = 4f

/**
 * The one motion of the card reveal (see ExpandLayer in Root.kt): a spring, shared by the
 * way out of the card and the way back in, so the two directions are one physical motion
 * read in opposite directions and a release mid-gesture hands its momentum to the settle
 * instead of restarting from a curve's fixed first frame. Same values as the capsule
 * reveal in Sonara (damping 0.86, stiffness 210), whose on-device feel is already proven.
 */
val ExpandRevealSpring: AnimationSpec<Float> =
    spring(dampingRatio = 0.86f, stiffness = 210f, visibilityThreshold = 0.0005f)

/**
 * 卡片 ⇄ 正文的容器变换弹簧。临界阻尼（无过冲），刚度 340：约 0.26s 走完 95%、
 * 0.36s 走完 99%，手感落在 350~400ms 一档。进场、退场、跟手松开后的收尾与取消回弹
 * 共用这一根，两个方向读的是同一段物理运动，松手时把手指速度交给它接续。
 * 原 [ExpandRevealSpring]（0.86 / 210）尾巴要拖到 ≈0.6s，看图页仍沿用它。
 */
val CardTransformSpring: AnimationSpec<Float> =
    spring(dampingRatio = 1f, stiffness = 340f, visibilityThreshold = 0.0005f)

/**
 * Where a card page's exit counts as visually landed. ExpandLayer (Root.kt) maps every
 * progress below this line to "exactly the card" — same rect, same corners, snapshot fully
 * opaque — so the exiting entry can leave the stack here instead of holding input until the
 * spring settles at its 0.0005 threshold, and the frame it leaves on is pixel-identical to the
 * card that reappears underneath. The spring itself is untouched.
 */
internal const val ExpandExitLandedProgress = 0.04f

/**
 * Where an image viewer's exit counts as visually landed — the same line as
 * [ExpandExitLandedProgress], read against the viewer's own shrink (see openFrame in
 * MediaScreens.kt). The exit runs on [ExpandRevealSpring] like the card pages, but the
 * entry still sits on top of the stack — and holds all input — until the spring's
 * mathematical end (≈0.61s to its 0.0005 threshold), and a predictive-back commit
 * additionally waits on the fling offset spring beside it (envelope ≈0.44s to 1%,
 * ≈0.66s to 0.1%). Below this line the frame the viewer draws is within 4% of the
 * thumbnail it is returning into — which reappears the moment the entry leaves — the
 * black backdrop is 96% gone, and a thumbnail-less exit is down to a 4%-alpha fade, so
 * removing the entry here unlocks the list at ≈0.26s instead of ≈0.61s. The spring
 * itself is untouched: it still runs while the picture is visibly travelling.
 * Internal rather than private: the viewer's visual layer (MediaScreens.kt) maps its
 * drawn progress against this same line, so the frame it draws reaches the thumbnail's
 * exact end state at the moment of removal instead of cutting the last 4% in one frame.
 */
internal const val ImageExitLandedProgress = 0.04f

/**
 * The viewer's own growth out of a thumbnail and back into it. Both ways run at the same rate:
 * a shorter way back read as the picture snapping shut instead of folding away.
 */
const val ImageZoomMillis = 420

/**
 * How far the route being shown is into its own entrance, for a page that draws that entrance
 * itself instead of being moved by the host. 0 is "not there yet", 1 is settled. Meant for layer
 * and draw blocks, so a running transition never recomposes the page.
 */
@Stable
class RouteTransition(
    val progress: () -> Float,
    val exiting: () -> Boolean,
    // How far a card-expand page above this one has covered it (0 = uncovered,
    // 1 = fully covered). Lets the covered page retire its own chrome — the home
    // top bar slides up and fades early — instead of both pages' bars ghosting
    // through each other during the reveal.
    val coverProgress: () -> Float = { 0f },
    val offset: () -> Offset = { Offset.Zero },
    val onHasReturnTarget: (Boolean) -> Unit = {},
)

val LocalRouteTransition = staticCompositionLocalOf<RouteTransition?> { null }

/**
 * The bounds of the card a detail page grows from. Captured by [expandOrigin] on the
 * feed card and handed to [NavState.push] so the detail page can animate from the card
 * rect instead of sliding in from the right.
 */
@Stable
class ExpandOrigin(
    val layer: GraphicsLayer,
    val cornerRadius: Dp = 24.dp,
) {
    var bounds by mutableStateOf<Rect?>(null)

    /**
     * Bumped to force the card to redraw and re-record [layer]. The snapshot is taken at the
     * moment the card is tapped, so a page leaving later refreshes it to hand back the card as
     * it looks then instead of as it looked under the finger.
     */
    var refreshKey by mutableIntStateOf(0)

    /**
     * The list the card lives in. A card that is half scrolled under the floating bar hands the
     * page a rect that reaches under that bar, and the frame the detail page grows from — and
     * shrinks back into — is drawn above the bar. Rather than layering the frame differently, the
     * list is scrolled just far enough to bring the card out from under the bar, so the return
     * lands on a card the bar cannot cover.
     */
    var listState: LazyListState? = null

    /** The bar floating over [listState]; its bottom edge is the line the card has to clear. */
    var topBar: TopBarBounds? = null

    /** The card's key in [listState], used to check the card is still on screen before moving it. */
    var rowKey: Any? = null

    /** How far past the bar's own edge its material keeps drawing, in pixels. */
    var clearancePx: Float = 0f
}

/**
 * 预测性返回的动效参数（原 COUI PredictiveBackMotionDefaults 的本地等价物，Miuix 无对应）。
 * 数值按手感取近似：fling 退出动画的最短时长、跟手速度上限与回弹弹簧。
 */
internal object MiboPredictiveBackMotion {
    const val MIN_IMAGE_FLING_EXIT_MILLIS = 280

    /** 跟手拖动的速度上限（换算成 px/s 后再钳制）。 */
    val MaxFlingSpeed: Dp = 240.dp

    fun flingDecaySpec(millis: Int): AnimationSpec<Offset> =
        tween(millis, easing = FastOutSlowInEasing)

    fun flingReturnSpringSpec(): AnimationSpec<Offset> =
        spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
}

/**
 * 跟手返回时记录手指轨迹：返回当前偏移，并按最近一段位移估算松手速度。
 * （原 COUI PredictiveBackDragTracker 的本地等价物。）
 */
internal class PredictiveBackDragTracker {
    private var started = false
    private var startX = 0f
    private var startY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var lastTimeMillis = 0L
    private var velocityX = 0f
    private var velocityY = 0f

    fun record(touchX: Float, touchY: Float, frameTimeMillis: Long): Offset {
        if (!started) {
            started = true
            startX = touchX
            startY = touchY
            lastX = touchX
            lastY = touchY
            lastTimeMillis = frameTimeMillis
            return Offset.Zero
        }
        val dt = (frameTimeMillis - lastTimeMillis).coerceAtLeast(1L)
        velocityX = (touchX - lastX) / dt * 1000f
        velocityY = (touchY - lastY) / dt * 1000f
        lastX = touchX
        lastY = touchY
        lastTimeMillis = frameTimeMillis
        return Offset(touchX - startX, touchY - startY)
    }

    fun velocityPxPerSec(maxSpeedPx: Float): Offset = Offset(
        velocityX.coerceIn(-maxSpeedPx, maxSpeedPx),
        velocityY.coerceIn(-maxSpeedPx, maxSpeedPx),
    )
}

@Composable
fun rememberExpandOrigin(cornerRadius: Dp = 24.dp): ExpandOrigin {
    val layer = rememberGraphicsLayer()
    val clearance = with(LocalDensity.current) { AppBarGlassExtraHeight.toPx() }
    return remember(layer, cornerRadius, clearance) {
        ExpandOrigin(layer, cornerRadius).apply { clearancePx = clearance }
    }
}

@Stable
internal class ExpandOriginVisibility(
    private val stack: List<NavEntry>,
    private val paneEntry: () -> NavEntry? = { null },
) {
    fun isHidden(origin: ExpandOrigin, currentEntry: NavEntry?): Boolean {
        val startIndex = if (currentEntry != null) {
            val idx = stack.indexOfFirst { it === currentEntry }
            if (idx >= 0) idx + 1 else 1
        } else {
            1
        }
        val pane = paneEntry()
        for (i in stack.lastIndex downTo startIndex) {
            val entry = stack[i]
            // A page in the right pane sits beside the list, not over it: the card it was opened
            // from stays visible, so its snapshot must keep drawing.
            if (entry === pane) continue
            if (!entry.expand) continue
            if (matches(entry.origin, origin)) return true
        }
        return false
    }

    private fun matches(active: ExpandOrigin?, candidate: ExpandOrigin): Boolean {
        if (active == null) return false
        if (active === candidate) return true
        val key = active.rowKey
        return key != null && key == candidate.rowKey
    }
}

internal val LocalExpandOriginVisibility = staticCompositionLocalOf<ExpandOriginVisibility?> { null }
internal val LocalCurrentNavEntry = staticCompositionLocalOf<NavEntry?> { null }

@Composable
internal fun rememberIsTopRoute(nav: NavState): Boolean {
    val current = LocalCurrentNavEntry.current ?: return false
    return nav.stack.lastOrNull { !it.exiting } === current
}

@Composable
fun Modifier.expandOrigin(origin: ExpandOrigin): Modifier {
    val visibility = LocalExpandOriginVisibility.current
    val currentEntry = LocalCurrentNavEntry.current
    // The full rect, not the part left visible by the list viewport: a card scrolled half off
    // the screen would otherwise hand the page a shorter frame than the card it grows from.
    return onGloballyPositioned {
        origin.bounds = Rect(
            it.positionInRoot(),
            Size(it.size.width.toFloat(), it.size.height.toFloat()),
        )
    }
        .drawWithContent {
            // Reading the key makes a refresh request invalidate this draw, which re-records
            // the snapshot with the card as it looks now. Even when hidden from the list below,
            // keep recording so the expanding/shrinking frame holds an up-to-date card snapshot.
            origin.refreshKey
            origin.layer.record { this@drawWithContent.drawContent() }
            if (visibility?.isHidden(origin, currentEntry) != true) {
                drawLayer(origin.layer)
            }
        }
}

sealed interface Route {
    data object Main : Route
    /** [relogin] 是要重新登录的那个已保存账号的名字，用来提示该登哪个号。 */
    data class Login(val addAccount: Boolean = false, val fresh: Boolean = false, val relogin: String? = null) : Route
    /** 手机号 + 短信验证码登录（Share 方案）：拿到 gsid 后可长期自动换取新 Cookie。 */
    data class SmsLogin(val addAccount: Boolean = false, val relogin: String? = null) : Route
    data class Detail(val id: String, val mid: String, val readOnly: Boolean = false) : Route
    data class EditHistory(val mid: String) : Route
    data class Profile(val uid: String?) : Route
    data class ProfileSearch(val uid: String) : Route
    data class Relations(val uid: String, val kind: RelationKind) : Route
    data class Publish(val draft: String = "") : Route
    data class Chat(val uid: String = "", val name: String, val gid: String = "") : Route
    data class Notifications(val initialTab: NotificationTab = NotificationTab.AtWeibo) : Route
    data class Web(val url: String, val title: String) : Route
    data class Container(val cid: String, val title: String) : Route
    data class SuperTopic(val containerId: String, val fallbackUrl: String) : Route
    data class TopicFeed(val topic: String) : Route
    data object Drafts : Route
    data object History : Route
    data object Accounts : Route
    data object Favorites : Route
    data object MyLikes : Route
    data object Settings : Route
    data class SettingsDetail(val group: SettingsGroup) : Route
    data object BarPosition : Route
    data object AccountRelated : Route
    data object NotifySettings : Route
    data object BlockedAuthors : Route
    data object KeywordBlock : Route
    data object About : Route
    data object Nearby : Route
    data class Topic(val name: String = "") : Route
    data class Images(
        val pics: List<Pic>,
        val index: Int,
        val editableAvatar: Boolean = false,
    ) : Route
    data class Video(val url: String, val title: String, val isLive: Boolean = false, val altUrl: String = "", val oid: String = "") : Route
    data class Vote(val voteId: String) : Route
}

class NavEntry(
    val route: Route,
    val origin: ExpandOrigin? = null,
    initialProgress: Float = 1f,
) {
    val id = nextId++
    val progress = Animatable(initialProgress)
    val offset = Animatable(Offset.Zero, Offset.VectorConverter)
    var exiting by mutableStateOf(false)

    /** True while a back gesture is pulling this entry away, before it is actually popped. */
    var previewing by mutableStateOf(false)

    /**
     * The card rect the exit animation aims at, frozen the moment the exit starts. The live
     * [ExpandOrigin.bounds] keeps tracking the card's layout while the page shrinks — the list
     * settling, the snapshot re-recording, an image finishing loading — and every small update
     * re-aims the frame mid-flight, which reads on screen as the whole page shaking. Aiming at
     * one frozen rect for the whole exit removes that class of jitter entirely.
     */
    var exitBounds by mutableStateOf<Rect?>(null)

    /** Bumped on each predictive-back attempt so an interrupted cancel ease-back won't clear a newer gesture. */
    var previewGeneration = 0

    /** Whether an image viewer entry has a thumbnail origin to return into when flinging back. */
    var hasReturnTarget = true

    /** True while predictive back is running with follow-finger trajectory enabled. */
    var followFlingActive by mutableStateOf(false)

    val expand: Boolean get() = route is Route.Detail && origin?.bounds != null

    /**
     * The viewer grows out of the thumbnail that was tapped rather than sliding in from the right.
     * It draws that growth itself, so it needs the entry's own progress (see [LocalRouteTransition])
     * and the host must leave the page where it is.
     */
    val growsFromImage: Boolean get() = route is Route.Images

    private companion object {
        var nextId = 0
    }
}

@Stable
class NavState {
    val stack = mutableStateListOf<NavEntry>(
        NavEntry(
            when {
                App.startRoute == "main" -> Route.Main
                App.repo.hasSession() || App.settings.localMode -> Route.Main
                else -> Route.SmsLogin()
            }
        )
    )

    private var host: CoroutineScope? = null

    var mainTab by mutableIntStateOf(App.settings.mainTab)
        private set

    /** Bumped on every stack change, including a pane page being swapped for another. */
    var navigationVersion by mutableIntStateOf(0)
        private set

    /**
     * True while the window is wide enough to read a page beside the list. The host sets this from
     * the window configuration, so [push] knows whether a page takes the right pane instead of
     * covering the whole window.
     */
    var wide by mutableStateOf(false)

    /**
     * The detail page drawn beside the list. Only a detail opened straight from the main screen
     * takes the pane; a deeper page still covers the window, so the list on the left is always the
     * page the detail was opened from.
     */
    val paneEntry: NavEntry?
        get() {
            if (!wide || stack.size != 2) return null
            if (stack[0].route !is Route.Main) return null
            return stack[1].takeIf { it.route is Route.Detail }
        }

    val current: Route get() = stack.last().route

    fun attach(scope: CoroutineScope) {
        host = scope
    }

    fun setTab(index: Int) {
        mainTab = index
        App.settings.applyMainTab(index)
    }

    fun push(route: Route, origin: ExpandOrigin? = null) {
        navigationVersion++
        // Tapping another post while a detail sits in the pane swaps the pane's page. Stacking it
        // would cover the split with a third full-screen page the user never asked for.
        val pane = paneEntry
        if (pane != null && route is Route.Detail) {
            pane.exiting = true
            stack.remove(pane)
            stack.add(NavEntry(route, initialProgress = 1f))
            return
        }
        // A page hosted in the pane is already on screen beside the list, so it arrives settled
        // instead of sliding in or growing out of its card over the list.
        val opensInPane = wide && route is Route.Detail && stack.size == 1 &&
            stack[0].route is Route.Main
        val entry = NavEntry(
            route,
            // The pane has no frame to grow from or return into; the card stays in the list.
            if (opensInPane) null else origin,
            initialProgress = if (opensInPane) 1f else 0f,
        )
        stack.add(entry)
        if (opensInPane) return
        val scope = host ?: return
        scope.launch {
            withFrameNanos { }
            val expand = entry.expand
            if (expand) {
                // The reveal is one spring from the card to the full screen; the page itself
                // never moves or fades (see ExpandLayer in Root.kt), so progress is all
                // there is to drive.
                entry.progress.animateTo(
                    targetValue = 1f,
                    animationSpec = CardTransformSpring,
                )
            } else {
                val millis = when {
                    entry.growsFromImage -> ImageZoomMillis
                    else -> RouteSlideMillis
                }
                entry.progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(millis, easing = ExpandEasing),
                )
            }
            // The opening page covers the list by now, so moving the row out from under the bar
            // cannot be seen, and the row is already clear when the page shrinks back into it.
            alignCardBelowBar(entry.origin)
        }
    }

    /** Closes a page hosted in the right pane. It left the window without covering anything, so
     * there is no full-page exit to play. */
    fun dismissPane() {
        val entry = paneEntry ?: return
        if (entry.exiting) return
        entry.exiting = true
        stack.remove(entry)
        navigationVersion++
    }

    fun pop(initialVelocity: Offset = Offset.Zero, initialProgressVelocity: Float = 0f) {
        if (stack.size <= 1) return
        val entry = stack.last()
        if (entry.exiting) return
        navigationVersion++
        // A pane page never covered the list, so it hands the window back at once instead of
        // shrinking into a card the user can still see.
        if (entry === paneEntry) {
            entry.exiting = true
            stack.remove(entry)
            return
        }
        entry.exiting = true
        entry.origin?.let { it.refreshKey++ }
        val scope = host
        if (scope == null) {
            stack.remove(entry)
            return
        }
        scope.launch {
            // A row that ended up under the bar while the page was open still has to be clear of it
            // before the frame starts shrinking, or the card would come back drawn over the bar.
            alignCardBelowBar(entry.origin)
            // Freeze the landing rect now that the row is aligned: from here on the frame aims at
            // this one rect, however much the live bounds keep twitching underneath it.
            entry.exitBounds = entry.origin?.bounds
            val expand = entry.expand
            val hasFlingOffset = entry.offset.value != Offset.Zero || initialVelocity != Offset.Zero
            coroutineScope {
                if (expand) {
                    launch {
                        // The same spring as the way in, run in reverse: the window shrinks
                        // back into the card on the motion it grew out with, and a fling
                        // release hands the spring its starting point mid-flight instead of
                        // restarting a fixed curve — the two stops and starts a tween used
                        // to stitch together here were what read as the return catching.
                        // A gesture release also hands over the page's own speed
                        // (initialProgressVelocity): gesture frames arrive through
                        // snapTo, which leaves the Animatable's velocity at zero, so
                        // without it the spring would still start from rest at the seam.
                        entry.progress.animateTo(
                            targetValue = 0f,
                            animationSpec = CardTransformSpring,
                            initialVelocity = initialProgressVelocity,
                        )
                    }
                    launch {
                        // Input unlocks at visual landing, not at the spring's
                        // mathematical end. Until this entry leaves the stack it sits
                        // on top of the list, and a scroll that begins on its window
                        // stays bound to the dying page for the whole gesture — so
                        // the settle tail (progress 0.04 → 0.0005, ≈0.35s) read as
                        // "the list won't scroll for a while after returning". Once
                        // landed, stop both animatables (a fling offset spring can
                        // outlive the progress spring) and let the removal below run:
                        // the card underneath reappears in the same place with the
                        // same pixels, so nothing on screen changes.
                        while (entry.progress.value > ExpandExitLandedProgress) {
                            withFrameNanos { }
                        }
                        entry.progress.stop()
                        entry.offset.stop()
                    }
                } else {
                    if (entry.growsFromImage) {
                        launch {
                            // The exit runs on the same spring as the card reveal,
                            // not the entrance's tween. The tween's easing starts
                            // at zero velocity whatever speed the page already
                            // has, so a release mid-gesture braked the window to
                            // a standstill and re-accelerated it from the curve's
                            // fixed first frame — the catch in the return that
                            // the card pages fixed by handing the spring the
                            // gesture's own speed (initialProgressVelocity).
                            // From rest (the close button, a plain back press)
                            // the spring is simply the house motion, and the
                            // landed watcher below still cuts its settle tail.
                            // The entrance keeps its tween: it starts from rest
                            // under the finger legitimately, and it is not this
                            // exit's business.
                            entry.progress.animateTo(
                                targetValue = 0f,
                                animationSpec = ExpandRevealSpring,
                                initialVelocity = initialProgressVelocity,
                            )
                        }
                        launch {
                            // Input unlocks at visual landing, not at the tween's
                            // mathematical end — the same watcher as the expand
                            // branch above. Until this entry leaves the stack it
                            // sits on top of the list, and a scroll that begins on
                            // its full-screen gesture layer stays bound to the
                            // dying viewer for the whole gesture; a fling offset
                            // spring running beside it can hold the entry
                            // ≈0.6s, long past the picture's landing. The first
                            // frame is yielded unconditionally so both animations
                            // are actually running before either is stopped (a pop
                            // released already past the line would otherwise stop
                            // an idle Animatable — a no-op — and leave the offset
                            // spring to run out on its own).
                            withFrameNanos { }
                            while (entry.progress.value > ImageExitLandedProgress) {
                                withFrameNanos { }
                            }
                            entry.progress.stop()
                            entry.offset.stop()
                        }
                    } else {
                        val remaining = entry.progress.value.coerceIn(0f, 1f)
                        val millis = (RouteSlideMillis * remaining).roundToInt().coerceAtLeast(1)
                        launch {
                            entry.progress.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(millis, easing = ExpandEasing),
                            )
                        }
                    }
                }
                if (hasFlingOffset) {
                    launch {
                        if (entry.growsFromImage && !entry.hasReturnTarget) {
                            val flingRemaining = entry.progress.value.coerceIn(0f, 1f)
                            val flingMillis = maxOf(
                                (ImageZoomMillis * flingRemaining).roundToInt().coerceAtLeast(1),
                                MiboPredictiveBackMotion.MIN_IMAGE_FLING_EXIT_MILLIS,
                            )
                            entry.offset.animateTo(
                                targetValue = entry.offset.value + initialVelocity * 0.14f,
                                animationSpec = MiboPredictiveBackMotion.flingDecaySpec(flingMillis),
                            )
                        } else {
                            entry.offset.animateTo(
                                targetValue = Offset.Zero,
                                animationSpec = MiboPredictiveBackMotion.flingReturnSpringSpec(),
                                initialVelocity = initialVelocity,
                            )
                        }
                    }
                }
            }
            stack.remove(entry)
        }
    }

    fun reset(route: Route) {
        stack.clear()
        stack.add(NavEntry(route))
        navigationVersion++
    }

    /** Removes an entry whose progress was already driven to zero by a back gesture. */
    fun completePredictivePop(entry: NavEntry) {
        if (stack.lastOrNull() === entry) {
            entry.exiting = true
            stack.remove(entry)
            navigationVersion++
        }
    }

    /** Removes the top entry immediately after a self-driven exit animation (e.g. drag-to-dismiss). */
    fun popImmediate() {
        if (stack.size <= 1) return
        val entry = stack.last()
        if (entry.exiting) return
        entry.exiting = true
        stack.remove(entry)
        navigationVersion++
    }
}

/**
 * Points [origin] at the row it is drawn in, so a page returning into it can move that row clear of
 * the bar. A whole card is composed knowing its row; a quoted block inside a card lives in the same
 * row as that card, so it borrows the card's row when it is tapped.
 */
fun ExpandOrigin.attachToRow(listState: LazyListState?, rowKey: Any?, topBar: TopBarBounds?) {
    this.listState = listState
    this.rowKey = rowKey
    this.topBar = topBar
}

/**
 * Scrolls the list that owns [origin] just far enough to bring the card's top edge below the bar.
 *
 * The frame a detail page grows from and shrinks back into is drawn on the page's own layer, above
 * the bar the covered list keeps underneath it, so a card sitting half under the bar comes back
 * drawn over it. Moving the row instead of restacking the frame leaves the bar where it is: the
 * card ends up somewhere the bar cannot cover it, and nothing has to be raised or reordered.
 *
 * Scrolling the list back down can bring the bar's collapsing title row back, which moves the line
 * the bar ends at, so the move is measured again until the two agree.
 */
internal suspend fun alignCardBelowBar(origin: ExpandOrigin?) {
    if (origin == null) return
    val state = origin.listState ?: return
    val bar = origin.topBar ?: return
    repeat(4) {
        val line = bar.bottom
        if (line <= 0f) return
        // The row may have been dropped by a refresh while the page was open; a stale rect would
        // scroll the list to nowhere.
        val onScreen = origin.rowKey?.let { key ->
            state.layoutInfo.visibleItemsInfo.any { it.key == key }
        } ?: false
        if (!onScreen) return
        val top = origin.bounds?.top ?: return
        val delta = line + origin.clearancePx - top
        if (delta <= 0.5f) return
        // A list already at its start cannot move any further up; the row is as clear as it gets.
        if (state.scrollBy(-delta) == 0f) return
        // One frame for the list to lay out again, one for the bar to report its new edge.
        withFrameNanos { }
        withFrameNanos { }
    }
}

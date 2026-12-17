package com.mibo.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mibo.app.App
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 玻璃分段标签（收藏/话题/热搜/通知共用，替代 Miuix TabRowWithContour）。
 *
 * 库的 TabRowWithContour 是不透明灰轨+白药丸，不跟随液态玻璃/高透主题，
 * 与首页顶栏分段胶囊（Shell.SegmentedTabRow）风格脱节。这里照首页胶囊
 * 同一套材质与动效：外层大胶囊走 SystemGlassBackground（高透）→
 * liquidGlassPanel（液态折射）→ glassPanel（Miuix 玻璃）→ 实色容器，
 * 选中指示为强调色淡填充+同色描边的胶囊，位置弹簧滑动、速度拉伸，
 * 按压整条胀起且液态折射随 pressProgress 增强；横拖松手按距离切格。
 * 双主题共用同一组件，材质分支与首页/底栏一致，不单独调参。
 */
@Composable
fun GlassSegmentedTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 45.dp,
    glassLabel: String = "segmented_tabs",
    badge: (Int) -> Boolean = { false },
    /**
     * 是否采样 backdrop 做液态/Miuix 玻璃。放在 backdrop 录制层内部的内容里
     * （热搜榜分段在列表里，整页正是被录制的那层）必须关：drawBackdrop 画的
     * 是正在录制的同一图层，图层画进自己会直接崩（v2.45 切热搜/关注闪退）。
     * 关时走实色容器胶囊，指示与动效不变。顶栏浮层里的分段（收藏/话题/
     * 通知）在录制层外，保持采样。
     */
    sampleBackdrop: Boolean = true,
) {
    if (tabs.isEmpty()) return
    val scheme = MiuixTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    val backdrop = LocalBackdrop.current
    val density = LocalDensity.current
    val count = tabs.size
    val selected = selectedIndex.coerceIn(0, count - 1)

    val posAnim = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) {
        posAnim.animateTo(
            selected.toFloat(),
            spring(dampingRatio = 0.65f, stiffness = 320f),
        )
    }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var pressed by remember { mutableStateOf(false) }
    val pressProgress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "segmentedTabsPressProgress",
    )
    val shape = RoundedCornerShape(50)

    BoxWithConstraints(
        modifier
            .height(height)
            .observePress { pressed = it }
            .graphicsLayer {
                val scale = 1f + 0.035f * pressProgress
                scaleX = scale
                scaleY = scale
            },
    ) {
        if (!sampleBackdrop) {
            // 录制层内：实色胶囊，不采样、不挂系统玻璃 View。
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(scheme.surfaceContainer, shape)
                    .hdrGlassEdge(height / 2, isDark),
            )
        } else {
            SystemGlassBackground(
                cornerRadius = height / 2,
                isDark = isDark,
                label = glassLabel,
                fallback = Modifier
                    .clip(shape)
                    .then(
                        if (liquidGlassActive(LocalLiquidBackdrop.current)) {
                            Modifier.liquidGlassPanel(
                                LocalLiquidBackdrop.current!!, 50.dp, isDark,
                                pressProgress = pressProgress,
                            )
                        } else if (backdrop != null && blurEffectsEnabled()) {
                            Modifier.glassPanel(
                                backdrop = backdrop,
                                shape = GlassShape(50.dp),
                                style = GlassDefaults.style(isDark),
                                alpha = App.settings.barGlassAlpha,
                                material = hyperGlassMaterial(isDark),
                                stroke = GlassEdgeStrokes.forTheme(isDark),
                                shadow = null,
                                shading = false,
                            )
                        } else {
                            Modifier.background(
                                scheme.surfaceContainer.copy(alpha = App.settings.barGlassAlpha),
                                shape,
                            )
                        },
                    )
                    .hdrGlassEdge(height / 2, isDark),
                modifier = Modifier.matchParentSize(),
            )
        }

        val segmentWidth = (maxWidth - 10.dp) / count
        val segmentWidthPx = with(density) { segmentWidth.toPx() }
        val maxOffset = segmentWidth * (count - 1).coerceAtLeast(0)
        val stretchSeg = (abs(posAnim.velocity) * 0.12f).coerceAtMost(0.6f)
        val indicatorWidth = segmentWidth * (1f + stretchSeg)
        val indicatorX = (segmentWidth * (posAnim.value + 0.5f) - indicatorWidth / 2 +
            with(density) { dragOffsetPx.toDp() })
            .coerceIn(0.dp, (maxOffset + segmentWidth - indicatorWidth).coerceAtLeast(0.dp))

        Box(Modifier.matchParentSize().padding(5.dp)) {
            Box(
                Modifier
                    .offset(x = indicatorX)
                    .width(indicatorWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = 1f + 0.06f * pressProgress
                        scaleY = 1f + 0.10f * pressProgress
                    }
                    .clip(shape)
                    .background(scheme.primary.copy(alpha = 0.15f))
                    .border(1.5.dp, scheme.primary.copy(alpha = 0.55f), shape),
            )
            Row(
                Modifier
                    .fillMaxSize()
                    .pointerInput(count, segmentWidthPx, selected) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val basePx = selected * segmentWidthPx
                                val target = ((basePx + dragOffsetPx) / segmentWidthPx)
                                    .roundToInt().coerceIn(0, count - 1)
                                dragOffsetPx = 0f
                                if (target != selected) onTabSelected(target)
                            },
                            onDragCancel = { dragOffsetPx = 0f },
                        ) { _, dragAmount ->
                            val basePx = selected * segmentWidthPx
                            dragOffsetPx = (basePx + dragOffsetPx + dragAmount)
                                .coerceIn(0f, segmentWidthPx * (count - 1).coerceAtLeast(0)) - basePx
                        }
                    },
            ) {
                tabs.forEachIndexed { index, label ->
                    val active = index == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab,
                            ) { onTabSelected(index) }
                            .semantics { this.selected = active },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = label,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = hdrBoost(
                                    if (active) {
                                        scheme.primary
                                    } else {
                                        scheme.onSurface.copy(
                                            alpha = FloatingNavigationBarDefaults.UnselectedAlpha,
                                        )
                                    },
                                    isDark,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (badge(index)) {
                                Spacer(Modifier.width(4.dp))
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .background(scheme.error, CircleShape),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

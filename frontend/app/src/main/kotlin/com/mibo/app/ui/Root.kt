package com.mibo.app.ui

import android.os.Build
import android.view.RoundedCorner
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.mibo.app.App
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantLayerBackdrop
import com.mibo.app.data.Pic
import com.mibo.app.data.StatusMemory
import com.mibo.app.data.normalizeWeiboMediaUrl
import com.mibo.app.data.superTopicId
import com.mibo.app.screen.AboutScreen
import com.mibo.app.screen.AccountsScreen
import com.mibo.app.screen.CaptchaHost
import com.mibo.app.screen.ChatScreen
import com.mibo.app.screen.ContainerScreen
import com.mibo.app.screen.DetailScreen
import com.mibo.app.screen.DraftsScreen
import com.mibo.app.screen.EditHistoryScreen
import com.mibo.app.screen.FavoritesScreen
import com.mibo.app.screen.HistoryScreen
import com.mibo.app.screen.ImageViewerScreen
import com.mibo.app.screen.LoginScreen
import com.mibo.app.screen.MyLikesScreen
import com.mibo.app.screen.NearbyScreen
import com.mibo.app.screen.NotificationsScreen
import com.mibo.app.screen.AccountRelatedScreen
import com.mibo.app.screen.BlockedAuthorsScreen
import com.mibo.app.screen.KeywordBlockScreen
import com.mibo.app.screen.NotifySettingsScreen
import com.mibo.app.screen.BarPositionScreen
import com.mibo.app.screen.ProfileScreen
import com.mibo.app.screen.ProfileSearchScreen
import com.mibo.app.screen.PublishScreen
import com.mibo.app.screen.RelationsScreen
import com.mibo.app.screen.SettingsGroupScreen
import com.mibo.app.screen.SettingsScreen
import com.mibo.app.screen.SmsLoginScreen
import com.mibo.app.screen.TopicFeedScreen
import com.mibo.app.screen.TopicScreen
import com.mibo.app.screen.SuperTopicScreen
import com.mibo.app.screen.VideoScreen
import com.mibo.app.screen.VisitorMintHost
import com.mibo.app.screen.VoteScreen
import com.mibo.app.screen.WebScreen
import com.mibo.app.ui.components.ConfirmDialog
import com.mibo.app.ui.components.ImageSaver
import com.mibo.app.ui.components.LocalImageSaver
import com.mibo.app.ui.components.SaveHud
import com.mibo.app.ui.components.SaveImageItem
import com.mibo.app.ui.components.SaveImagesMenu
import com.mibo.app.ui.components.CommentComposerHost
import com.mibo.app.ui.components.EditStatusComposerHost
import com.mibo.app.ui.components.RepostComposerHost
import com.mibo.app.ui.components.UpdateDialog
import com.mibo.app.ui.components.rememberImageSaveState
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.squircle.addSquircleRect
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.MiuixPopupHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * How far a back gesture must pull before the page sits back on its card. A release from there
 * returns for good: the frame is already home, so springing the page open again reads as a bug.
 */
private const val LandedProgress = 0.2f

/** Width at which the next page is read beside the list instead of over it. */
private const val WideLayoutMinWidthDp = 600

/**
 * The list's share of a wide window. Weights are relative: 0.72 against the pane's 1 leaves the
 * list about 42% — roughly 250dp on a 600dp window, 350dp on a phone in landscape.
 */
private const val ListPaneWeight = 0.72f
private const val DetailPaneWeight = 1f

/**
 * 链接指向的正是当前详情页这一条时为 true：不要再压一层相同详情，改走刷新补拉。
 * 路由里的 id 可能是 Base62 mid、链接里可能是数字 id（反之亦然），除路由字段外
 * 再按 [StatusMemory] 里登记过的那条核对 id / mid 两种形态。
 */
private fun isCurrentDetail(route: Route.Detail, statusId: String): Boolean {
    if (route.id == statusId || (route.mid.isNotBlank() && route.mid == statusId)) return true
    val status = StatusMemory.find(route.id)
        ?: route.mid.takeIf { it.isNotBlank() }?.let { StatusMemory.find(it) }
    return status != null && (status.id == statusId || status.mid == statusId)
}

@Composable
fun MiboRoot(nav: NavState) {
    val scope = rememberCoroutineScope()
    SideEffect { nav.attach(scope) }

    // A wide window reads the next page beside the list instead of over it. The host owns the
    // window measurements, so it tells the navigator once per configuration change.
    val wide = LocalConfiguration.current.screenWidthDp >= WideLayoutMinWidthDp
    SideEffect { nav.wide = wide }

    // The pane belongs to the tab it was opened from: switching tabs closes it, so the left list
    // and the right page never show two different sections.
    var lastMainTab by remember { mutableIntStateOf(nav.mainTab) }
    LaunchedEffect(nav.mainTab) {
        if (nav.mainTab != lastMainTab) {
            lastMainTab = nav.mainTab
            nav.dismissPane()
        }
    }

    // 启动时顺手续一次网页登录态。
    LaunchedEffect(Unit) { App.repo.refreshSessionIfStale() }

    // 启动时静默查一次更新：自动检查更新与启动检测更新都打开时，每次启动应用自动发请求。
    LaunchedEffect(Unit) {
        if (!App.settings.autoCheckUpdate || !App.settings.checkUpdateOnStartup) return@LaunchedEffect
        App.checkUpdate(manual = false)
    }

    // The search field keeps focus after its result opens a page, and the IME's candidate bar
    // then floats over whatever is on top. Drop focus on every navigation.
    val focusManager = LocalFocusManager.current
    LaunchedEffect(nav.navigationVersion) { focusManager.clearFocus(force = true) }

    MiboPredictiveBackHandler(nav)

    val context = LocalContext.current
    val linkHandler = remember(nav, scope, context) {
        { raw: String ->
            val current = nav.stack.lastOrNull()?.route
            val readOnly = (current is Route.Detail && current.readOnly) || App.repo.guest
            fun openWebPage(rawTarget: String) {
                val target = unwrapShopRedirect(rawTarget)
                if (isExternalShopLink(target) && openShopApp(context, target)) {
                    // 已定向递给电商 App，不再往下走。
                } else if (!App.settings.inAppBrowser && isExternalWebLink(target)) {
                    openExternalUrl(context, target)
                } else {
                    nav.push(Route.Web(target, "网页"))
                }
            }
            fun openImageViewer(imageUrl: String) {
                val normalized = normalizeWeiboMediaUrl(imageUrl)
                nav.push(Route.Images(listOf(Pic(thumb = normalized, large = normalized)), 0))
            }
            fun dispatchResolved(url: String, allowShortLink: Boolean) {
                val voteId = weiboVoteId(url)
                val statusId = weiboStatusId(url)
                val uid = weiboUserId(url)
                val mention = weiboMentionName(url)
                val topicId = superTopicId(url)
                val topicQuery = weiboTopicQuery(url)
                when {
                    topicId != null -> nav.push(
                        Route.SuperTopic(
                            topicId,
                            resolveWeiboLink(url) ?: "https://m.weibo.cn/p/index?containerid=$topicId",
                        ),
                    )
                    topicQuery != null -> nav.push(Route.TopicFeed(topicQuery))
                    voteId != null -> nav.push(
                        if (readOnly) {
                            Route.Web("https://vote.weibo.com/h5/index/index?vote_id=$voteId", "投票")
                        } else Route.Vote(voteId),
                    )
                    isImageLink(url) -> openImageViewer(url)
                    isWeiboPhotoPageLink(url) -> scope.launch {
                        val resolvedTarget = resolveWeiboLink(url) ?: url
                        val pics = App.repo.resolveWeiboPhotoPics(resolvedTarget)
                        if (pics.isNotEmpty()) {
                            nav.push(Route.Images(pics, 0))
                        } else {
                            openWebPage(resolvedTarget)
                        }
                    }
                    isWeiboLiveLink(url) -> nav.push(Route.Video(resolveWeiboLink(url) ?: url, "直播", isLive = true))
                    isVideoLink(url) -> nav.push(Route.Video(resolveWeiboLink(url) ?: url, "视频"))
                    isWeiboWboxLink(url) ->
                        App.toast("微博小程序（wbox）依赖官方客户端内核，第三方客户端暂不支持打开")
                    url.contains("containerid=231601_", ignoreCase = true) ->
                        App.toast("该微博卡片详情暂不支持在第三方客户端打开，可直接查看上方卡片图")
                    statusId != null -> if (current is Route.Detail && isCurrentDetail(current, statusId)) {
                        App.requestDetailRefresh(current.id)
                    } else {
                        nav.push(Route.Detail(statusId, "", readOnly))
                    }
                    uid != null -> nav.push(Route.Profile(uid))
                    // @ 只有昵称，得先换成 uid；换不到才退回内置 WebView。
                    mention != null -> scope.launch {
                        val target = runCatching { App.repo.uidForName(mention) }.getOrNull()
                        if (target != null) {
                            nav.push(Route.Profile(target))
                        } else {
                            resolveWeiboLink(raw)?.let { nav.push(Route.Web(it, mention)) }
                        }
                    }
                    // 小店链接先在应用层把跳转链跟完（linkcard 先换成商品页地址），拿到稳定
                    // 地址再打开；直接丢给 WebView 时第一跳就被小店 SSO 甩去登录页、只剩黑页。
                    // 解析失败时 resolveShortUrl 原样返回入参，等于回落原链。
                    isShopResolveLink(url) -> scope.launch {
                        val start = linkcardShopGoodsUrl(url) ?: url
                        val resolved = App.repo.resolveShortUrl(start)
                        openWebPage(unwrapWeiboLink(resolved))
                    }
                    allowShortLink && isWeiboShortLink(url) -> scope.launch {
                        val rawResolved = App.repo.resolveShortUrl(url)
                        val resolved = unwrapWeiboLink(rawResolved)
                        dispatchResolved(resolved, allowShortLink = false)
                    }
                    else -> resolveWeiboLink(url)?.let(::openWebPage)
                }
            }
            // 「评论配图」是 weibo.cn/sinaurl?u=<图片直链>，流体云深链会包一层 sinaweibo://browser?url=<真实地址>，
            // 或 m.weibo.cn/feature/openapp?scheme=...，先统一拆出真实地址再决定去哪。
            dispatchResolved(unwrapWeiboLink(raw), allowShortLink = true)
            Unit
        }
    }

    LaunchedEffect(App.deepLinkVersion) {
        val deepLink = App.consumeDeepLink() ?: return@LaunchedEffect
        val unwrapped = unwrapWeiboBrowserUrl(deepLink) ?: deepLink
        if (!isWeiboHomeLink(unwrapped)) {
            linkHandler(unwrapped)
        }
    }

    // 长按缩略图弹「保存原图 / 保存实况图」的菜单挂在根节点，任何页面都不用自己搭浮层。
    var saveTargets by remember { mutableStateOf<List<SaveImageItem>?>(null) }
    var saveIndex by remember { mutableIntStateOf(0) }
    var savePress by remember { mutableStateOf<Offset?>(null) }
    val saveState = rememberImageSaveState()
    val imageSaver = remember {
        ImageSaver { items, index, precise ->
            saveTargets = items
            saveIndex = index
            savePress = precise
        }
    }
    // 玻璃菜单要有一层能采样的底：把整摞路由录进 backdrop，菜单浮在上面做模糊和外发光。
    // 录制节点和读 backdrop 的节点必须是兄弟，否则菜单会把自己模糊过的样子再采一遍。
    val rootBackdrop = rememberLayerBackdrop()
    // 液态玻璃：根节点录制 Kyant backdrop 只供录制层外的浮层（popupHost、菜单宿主）
    // 采样，绝不下发给路由内容——录制层包含整摞路由，页面内玻璃控件若采样它等于
    // 采样包含自身的图层，drawBackdrop 递归绘制直接闪退（v2.37 试用包点搜索/历史/
    // 任意跳转全崩即此因）。各页玻璃靠自有录制（主页 Shell、详情、界面调节），
    // 没有自有录制的子页回退 Miuix 玻璃。只在液态开关开时录制。
    val liquidBackdrop = rememberKyantLayerBackdrop()
    val liquidGlass = App.settings.liquidGlass
    val blur = blurEffectsEnabled()
    // 缩略图把自己的屏幕位置登记在这里，看图页才能从被点的那张长出来、再缩回去。
    val imageOrigins = remember { ImageOrigins() }
    val expandOriginVisibility = remember(nav) {
        ExpandOriginVisibility(nav.stack, paneEntry = { nav.paneEntry })
    }

    // 顶栏和底栏在各自的节点里钉密度（见 [PinnedBarDensity]），页面内容跟随系统「显示大小」。
    // 以前这里把整棵树都钉在 360dp 短边，结果正文字号也跟着缩了一档。
    CompositionLocalProvider(
        LocalLinkHandler provides linkHandler,
        LocalImageSaver provides imageSaver,
        LocalImageOrigins provides imageOrigins,
        LocalExpandOriginVisibility provides expandOriginVisibility,
    ) {
        // 根 Scaffold 提供全局 LocalRootDialogStates / LocalRootPopupStates，
        // 让全应用所有对话框（OverlayDialog）、底部面板（OverlayBottomSheet）和菜单（含嵌套 Scaffold 页面）
        // 都落在根节点统一渲染，并读取 rootBackdrop 呈现 ColorOS 17 磨砂玻璃与边缘光。
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            popupHost = {
                CompositionLocalProvider(
                    LocalBackdrop provides if (blur) rootBackdrop else null,
                    LocalLiquidBackdrop provides if (liquidGlass) liquidBackdrop else null,
                ) {
                    MiuixPopupHost()
                }
            },
        ) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .semantics { testTagsAsResourceId = true }
            ) {
            val widthPx = constraints.maxWidth.toFloat()
            val windowWidth = maxWidth
            val screenCorner = rememberScreenCornerRadius()
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdropIf(blur, rootBackdrop)
                    .then(if (liquidGlass) Modifier.kyantLayerBackdrop(liquidBackdrop) else Modifier)
            ) {
                // 每页都按屏幕超级椭圆裁角，裁掉的那一圈是透明的。窗口占满屏幕时它正好落在屏幕
                // 之外，看不见；下拉通知中心、控制中心会让窗口整块下沉缩小，那一圈就翻到屏幕里
                // 侧来了，而栈里每一页裁的是同一个角，于是四角一路漏到下面那一层路由上去。
                val cornerShape = remember(screenCorner) { SquircleClipShape(screenCorner) }
                val pageSurface = pageContainerColor()
                Box(Modifier.fillMaxSize().background(pageSurface))
                val paneEntry = nav.paneEntry
                // A pane entry is still drawn by the same RouteLayer, only inside a narrower box,
                // so the list keeps its composition and scroll position when the pane opens.
                val listPaneWidth = windowWidth * (ListPaneWeight / (ListPaneWeight + DetailPaneWeight))
                val detailPaneWidth = windowWidth - listPaneWidth
                nav.stack.forEachIndexed { index, entry ->
                    key(entry.id) {
                        val inPane = paneEntry != null
                        val isPane = entry === paneEntry
                        val lastIndex = when {
                            !inPane -> nav.stack.lastIndex
                            isPane -> 1
                            else -> 0
                        }
                        Box(
                            Modifier
                                .then(
                                    when {
                                        !inPane -> Modifier.fillMaxSize()
                                        index == 0 -> Modifier
                                            .align(Alignment.CenterStart)
                                            .width(listPaneWidth)
                                            .fillMaxHeight()
                                        else -> Modifier
                                            .align(Alignment.CenterEnd)
                                            .width(detailPaneWidth)
                                            .fillMaxHeight()
                                    }
                                )
                                .zIndex(if (index == nav.stack.lastIndex) 2f else 1f)
                        ) {
                            RouteLayer(
                                entry = entry,
                                index = if (inPane) (if (isPane) 1 else 0) else index,
                                lastIndex = lastIndex,
                                widthPx = widthPx,
                                screenCorner = screenCorner,
                                nav = nav,
                            )
                        }
                    }
                }
                if (paneEntry != null) {
                    // The two panes share one surface tone, so a hairline is what tells the reader
                    // where the list ends.
                    Box(
                        Modifier
                            .align(Alignment.CenterStart)
                            .offset(x = listPaneWidth)
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MiuixTheme.colorScheme.dividerLine)
                            .zIndex(2.5f)
                    )
                }
                // 所以四角补一层页面底色：只画在超级椭圆外侧，页面本身一个像素都不盖，窗口怎么
                // 缩、缩到哪个大小，漏出来的都还是这一页的调子。
                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(3f)
                        .drawBehind {
                            // 页面静止时上面那一页不透明，四角本来就被盖住，这里什么都不用画。
                            // 只有转场（含返回手势预览）时页面才被裁掉角，才需要补这一层。
                            if (nav.stack.all { it.progress.value >= 1f }) return@drawBehind
                            val cut = when (val outline = cornerShape.createOutline(size, layoutDirection, this)) {
                                is Outline.Generic -> outline.path
                                is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                                else -> return@drawBehind
                            }
                            clipPath(cut, ClipOp.Difference) { drawRect(pageSurface) }
                        },
                )
            }

            // HUD 独立于菜单，菜单收起之后它还要自己活 1.6 秒。
            Box(Modifier.fillMaxSize().zIndex(10f)) { SaveHud(saveState) }

            // 保存图片菜单挂在根节点，弹层内容由外层根 Scaffold 的 popupHost 统一承载并采样 rootBackdrop。
            Box(
                Modifier
                    .fillMaxSize()
                    .zIndex(20f)
            ) {
                CompositionLocalProvider(
                    LocalBackdrop provides if (blur) rootBackdrop else null,
                    LocalLiquidBackdrop provides if (liquidGlass) liquidBackdrop else null,
                ) {
                    AppToastHost()
                    GlassMenuHost()
                    LikeConfirmHost()
                    FavConfirmHost()
                    RepostComposerHost()
                    CommentComposerHost()
                    EditStatusComposerHost()
                    SaveImagesMenu(
                        items = saveTargets,
                        index = saveIndex,
                        press = savePress,
                        onDismiss = { saveTargets = null },
                        state = saveState,
                    )
                }
            }

            // 更新提示挂在根节点：自动检查与设置页的手动检查都往 App.pendingUpdate 里写。
            UpdatePrompt()

            // 验证码弹窗与访客铸造宿主：数据层经 CaptchaGate / VisitorMintGate 递话，
            // WebView 与弹窗都归这一层，数据层只等结果。
            CaptchaHost()
            VisitorMintHost()
            }
        }
    }
}

/** 单独一层，只让它读 [App.pendingUpdate]，免得更新状态一变就重组整摞路由。 */
@Composable
private fun UpdatePrompt() {
    val info = App.pendingUpdate ?: return
    UpdateDialog(
        info = info,
        onDismiss = { App.dismissUpdate() },
    )
}

/**
 * Drives the page-follow back animation. Routes with their own nested back handler (the search
 * page's SearchBar) call this again after that handler so the predictive gesture reaches the
 * navigator instead of collapsing the route without an animation.
 *
 * 设置里关掉「预测性返回手势」后，这里改用普通的 [BackHandler] 直接返回：页面不再跟着
 * 手指往回收预览，返回一次到位。
 */
@Composable
fun MiboPredictiveBackHandler(nav: NavState) {
    // 主页根层停在非首页 tab（消息/我）时，返回先切回首页 tab，不直接退出；
    // 切 tab 走 setTab，底栏选中态随之同步，Shell 里 LaunchedEffect(tab) 也会把
    // 滑动隐藏的顶/底栏恢复显示。只有停在首页 tab 时才不注册回调，交给系统
    // 处理，播预测性返回退回桌面的动画。子页面（stack 大于 1）不走这里，
    // 仍按下面逻辑回上一级。
    val atMainRootOffHome = nav.stack.size == 1 &&
        nav.stack.lastOrNull()?.route is Route.Main && nav.mainTab != 0
    if (atMainRootOffHome) {
        BackHandler { nav.setTab(0) }
        return
    }
    val hasPage = nav.stack.size > 1
    // A pane page never covered the window, so there is no card to shrink back into and no page
    // underneath to preview: back simply closes it, like a regular panel.
    if (nav.paneEntry != null) {
        BackHandler(enabled = hasPage) {
            if (nav.stack.lastOrNull()?.exiting != true) nav.pop()
        }
        return
    }
    // Predictive back turned off in settings: plain back handling, no gesture preview.
    if (!App.settings.predictiveBack) {
        BackHandler(enabled = hasPage) {
            if (nav.stack.lastOrNull()?.exiting != true) nav.pop()
        }
        return
    }
    val maxFlingSpeedPx = with(LocalDensity.current) { MiboPredictiveBackMotion.MaxFlingSpeed.toPx() }
    PredictiveBackHandler(enabled = hasPage) { events ->
        val entry = nav.stack.lastOrNull()
        if (entry == null || nav.stack.size <= 1) {
            // 手势进行到一半页面已回到根：吃完事件，避免系统再叠一次返回。
            events.collect { }
            return@PredictiveBackHandler
        }
        if (entry.exiting) {
            events.collect { }
            return@PredictiveBackHandler
        }

        // 图片查看器不跟手（用户裁决）：预测性手势在这里只负责「提交返回」这一个
        // 决定——手势进行中既不把 event.progress 压进 entry.progress，也不把手指
        // 轨迹压进 entry.offset，画面纹丝不动；系统判定提交（事件流正常收完）才调
        // pop()，退场由 pop 自己那条大图缩回小图的弹簧自主播完；手势中途取消
        // （事件流抛 CancellationException）时页面从没动过，无需回弹，取消原样
        // 透传。详情页（expand）与滑页路由的跟手路径在下面原样保留，不走此分支。
        if (entry.growsFromImage) {
            events.collect { }
            if (nav.stack.lastOrNull() === entry && !entry.exiting) {
                nav.pop()
            }
            return@PredictiveBackHandler
        }

        // 跟手轨迹（「预测性返回手势」关闭时已在上方改走普通 BackHandler，不会走到这里）：卡片详情返回跟手；
        // 图片查看器已在上面摘掉手势驱动，滑页路由只跟进度、不跟轨迹。
        val trackFinger = entry.expand
        val dragTracker = if (trackFinger) PredictiveBackDragTracker() else null
        var lastProgress = 1f
        var moved = false
        // The page's own speed under the finger, in progress per second, estimated from
        // the last two gesture events. snapTo leaves the Animatable's velocity at zero,
        // so without this the spring that takes over on release — either way — starts
        // from rest however fast the window was already travelling: a visible catch at
        // the seam. The offset tracker cannot supply it; it measures pixels, not
        // progress.
        var prevProgressValue = 1f
        var prevProgressTime = -1L
        var progressVelocity = 0f
        val token = ++entry.previewGeneration
        entry.previewing = true
        entry.followFlingActive = trackFinger
        // The snapshot was recorded when the card was tapped; re-record it now so the page
        // hands back the card as it looks today, not as it looked under the finger.
        entry.origin?.let { it.refreshKey++ }
        try {
            events.collect { event ->
                val value = (1f - event.progress).coerceIn(0f, 1f)
                if (value < 0.98f) moved = true
                lastProgress = value
                val eventTime = event.frameTimeMillis
                if (prevProgressTime >= 0L && eventTime - prevProgressTime in 1L..100L) {
                    val instant = (value - prevProgressValue) / (eventTime - prevProgressTime) * 1000f
                    progressVelocity = (0.6f * instant + 0.4f * progressVelocity).coerceIn(-10f, 10f)
                }
                prevProgressValue = value
                prevProgressTime = eventTime
                entry.progress.snapTo(value)
                if (dragTracker != null) {
                    entry.offset.snapTo(dragTracker.record(event.touchX, event.touchY, event.frameTimeMillis))
                }
            }
            val commitVelocity = dragTracker?.velocityPxPerSec(maxFlingSpeedPx) ?: Offset.Zero
            // Released past the threshold: finish from wherever the finger left the page.
            if (lastProgress <= 0.02f && moved && entry.offset.value == Offset.Zero && commitVelocity == Offset.Zero) {
                nav.completePredictivePop(entry)
            } else {
                nav.pop(initialVelocity = commitVelocity, initialProgressVelocity = progressVelocity)
            }
        } catch (cancelled: CancellationException) {
            // The page has already collapsed onto its card: the system calls that a cancelled
            // gesture, but there is nothing left to preview, so it goes instead of springing
            // back open under the finger.
            if (lastProgress <= LandedProgress && moved) {
                val cancelVelocity = dragTracker?.velocityPxPerSec(maxFlingSpeedPx) ?: Offset.Zero
                if (entry.offset.value == Offset.Zero && cancelVelocity == Offset.Zero) {
                    nav.completePredictivePop(entry)
                } else {
                    nav.pop(initialVelocity = cancelVelocity, initialProgressVelocity = progressVelocity)
                }
                return@PredictiveBackHandler
            }
            // Released early: ease the page back under the finger. A card page settles on
            // the same spring as its reveal, so the ease-back is the growth read backwards
            // from wherever the finger left it, not a separate fixed ease.
            withContext(NonCancellable) {
                coroutineScope {
                    launch {
                        if (entry.expand) {
                            // Same seam as the commit: the spring takes the page over at
                            // the speed the finger left it travelling, not from rest.
                            entry.progress.animateTo(1f, ExpandRevealSpring, initialVelocity = progressVelocity)
                        } else {
                            entry.progress.animateTo(1f, tween(180, easing = ExpandEasing))
                        }
                    }
                    if (entry.offset.value != Offset.Zero) {
                        launch {
                            entry.offset.animateTo(Offset.Zero, tween(180, easing = ExpandEasing))
                        }
                    }
                }
                if (entry.previewGeneration == token && !entry.exiting) {
                    entry.previewing = false
                    entry.followFlingActive = false
                    entry.exitBounds = null
                }
            }
            throw cancelled
        }
    }
}

/**
 * The right-hand page of a wide window. It is already on screen beside the list, so it draws
 * settled: no slide from the edge, no card frame, and no return target to hand back to.
 */
@Composable
private fun RouteLayer(
    entry: NavEntry,
    index: Int,
    lastIndex: Int,
    widthPx: Float,
    screenCorner: Dp,
    nav: NavState,
) {
    // Read in layer and draw blocks only, so a running gesture invalidates the layer
    // instead of recomposing the whole route.
    val progress: () -> Float = { entry.progress.value }
    val isTop = index == lastIndex
    val belowTop = index == lastIndex - 1
    val top = nav.stack.lastOrNull()
    val topProgress: () -> Float = { top?.progress?.value ?: 1f }
    // The viewer draws its own growth out of the thumbnail, so the host must leave it in place
    // instead of sliding it in from the right.
    val slide = top != null && !top.expand && !top.growsFromImage
    // ColorOS draws the screen corners as an Lp superellipse (hwui "G2", n≈2.5), not a circular
    // arc. A RoundedCornerShape parts from that curve by 0.0718 * radius along the diagonal —
    // 11px at this device's 150px corner — so the four corners showed a crescent of window
    // background. SquircleClipShape traces the same silhouette.
    val cornerShape = remember(screenCorner) { SquircleClipShape(screenCorner) }
    // 原 COUI 的预测性返回背景模糊在 Miuix 没有对应实现：跟手手势与页面动画保留，
    // 底层页面不再随手势模糊；原设置项已失效，于 v0.1.7 移除。

    val layer = Modifier
        .fillMaxSize()
        .zIndex(if (isTop) 2f else 1f)
        .then(
            if (isTop) {
                // Consume taps on empty areas so they cannot fall through to the page
                // below, but let drags reach the scrollable content.
                Modifier.pointerInput(Unit) { detectTapGestures { } }
            } else {
                Modifier
            }
        )
        .graphicsLayer {
            if (slide) {
                translationX = when {
                    isTop -> (1f - progress()) * widthPx
                    belowTop -> -topProgress() * widthPx / RouteParallaxDivisor
                    else -> 0f
                }
                // SquircleClipShape 是路径裁剪，每帧都要光栅化一张裁切蒙版。只有页面真的在移动时
                // 才需要它：静止时上面那一页整屏不透明，裁与不裁看不出区别。
                if (progress() < 1f || topProgress() < 1f) {
                    shape = cornerShape
                    clip = true
                } else {
                    clip = false
                }
            }
        }

    // The viewer reads its own entrance curve through this; everything else is moved by the host.
    val transition = remember(entry) {
        RouteTransition(
            progress = progress,
            exiting = { entry.exiting || entry.previewing },
            coverProgress = { if (belowTop && top?.expand == true) topProgress() else 0f },
            offset = { entry.offset.value },
            onHasReturnTarget = { entry.hasReturnTarget = it },
        )
    }

    CompositionLocalProvider(
        LocalRouteTransition provides transition,
        LocalCurrentNavEntry provides entry,
    ) {
        Box(layer) {
            if (entry.expand) {
                ExpandLayer(entry, progress, { entry.offset.value }) {
                    RouteContent(entry.route, nav)
                }
            } else {
                RouteContent(entry.route, nav)
            }
        }
    }
}

/**
 * The card reveal, modelled on Sonara's capsule reveal (r33): the page itself never
 * moves. It sits at its final full-screen layout from the first frame — no scaling, no
 * translation, no fade, no reflow — and the only thing progress drives is a clip window.
 * The window is as wide as the screen from the first frame and grows out of the tapped
 * card's vertical span only — up and down, never sideways — until it is the full
 * screen, its corner radius shrinking from the card's to zero. The way back is the same
 * window settling back onto the same span. The page's pixels are final at every moment
 * it is drawn — never at two sizes, never relaid out mid-flight. It is not, however,
 * drawn from the first frame: the frozen card snapshot holds the window alone for the
 * first beat (see the draw block below), because the page's own copy of the post would
 * otherwise sit beside the card's copy for the whole growth. The handover between the
 * two is a one-frame cut, the same line in both directions.
 */
@Composable
private fun ExpandLayer(
    entry: NavEntry,
    progress: () -> Float,
    offset: () -> Offset = { Offset.Zero },
    content: @Composable () -> Unit,
) {
    val origin = entry.origin ?: return
    // A gesture pulling the page away is an exit too: the window has to hand back to the
    // card under the finger instead of waiting for the pop.
    val exiting = entry.exiting || entry.previewing
    // On the way out the window aims at the rect frozen when the exit started, not the
    // live bounds: the card's layout keeps reporting small movements while the list
    // settles, and chasing them frame by frame is what made the returning page shake.
    val bounds = (if (exiting) entry.exitBounds else null) ?: origin.bounds ?: return
    val surface = pageContainerColor()
    val cardRadiusPx = with(LocalDensity.current) { origin.cornerRadius.toPx() }

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                // Only while the page grows over the one it came from. On the way out the
                // page underneath is exactly what the user is returning to, and dimming it
                // made the reveal land on a brighter screen than the one the gesture showed.
                if (!exiting) {
                    drawRect(Color.Black, alpha = 0.3f * progress())
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = progress()
                    val anchor = visibleAnchor(bounds, size.width.toFloat(), size.height.toFloat())
                    when {
                        // The card is nowhere on screen (the list scrolled it away while
                        // the page was open): there is no rect to grow from or land on,
                        // so the page simply fades with progress instead of revealing.
                        anchor == null -> alpha = p
                        p < 1f || offset() != Offset.Zero -> {
                            shape = RevealWindowShape(
                                revealRect(anchor, size.width.toFloat(), size.height.toFloat(), p, offset()),
                                cardRadiusPx * (1f - p),
                            )
                            clip = true
                        }
                        // Settled: the window is the whole screen and the page is opaque,
                        // so the clip would cut nothing.
                        else -> clip = false
                    }
                }
                // One of two faces, decided by a single progress read in this one draw
                // block, so the swap lands inside one frame in both directions: while the
                // frozen card snapshot lives, the page is not drawn at all — the window
                // shows the snapshot at the card's own size in its own place, and the
                // window's margins around it stay transparent so the page underneath
                // shows through. Once the window has outgrown the card, the snapshot is
                // gone and the window shows the page alone. The two faces never share a
                // frame: the detail page lays the same post out again near the top of
                // the screen, so any growth of the window past the card exposed that
                // second copy beside the frozen card for as long as both were drawn —
                // the same text readable twice in one frame, in both directions.
                .drawWithContent {
                    val p = progress()
                    val anchor = visibleAnchor(bounds, size.width, size.height)
                    if (anchor != null && p < snapshotCutProgress(anchor, size.height)) {
                        withTransform({ translate(bounds.left, bounds.top) }) {
                            // The card's surface is a translucent tint that the snapshot
                            // carries without a base; filling the page tone behind it
                            // keeps the card the same tone as in the list.
                            drawRect(surface, size = bounds.size)
                            val layerSize = origin.layer.size
                            if (layerSize.width > 0 && layerSize.height > 0) {
                                drawLayer(origin.layer)
                            }
                        }
                    } else {
                        drawContent()
                    }
                }
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    // The window keeps the page's own tone whatever the page is doing: on
                    // the way out the list underneath would otherwise show through the
                    // shrinking window.
                    .background(surface)
            ) {
                content()
            }
        }
    }
}

/**
 * The part of the card that can actually anchor a reveal: its rect clamped to the
 * window. A card half scrolled off an edge or half under a floating bar hands the reveal
 * its visible part; a card with no visible part at all returns null.
 */
private fun visibleAnchor(bounds: Rect, width: Float, height: Float): Rect? {
    val left = bounds.left.coerceIn(0f, width)
    val top = bounds.top.coerceIn(0f, height)
    val right = bounds.right.coerceIn(0f, width)
    val bottom = bounds.bottom.coerceIn(0f, height)
    if (right - left <= 0f || bottom - top <= 0f) return null
    return Rect(left, top, right, bottom)
}

/**
 * The reveal window at [p]: full-width from the first frame — the left and right edges
 * are the screen's own and never move — with only the top and bottom edges on their way
 * from the card's to the screen's. Travelling side edges read as the content twitching
 * sideways (the card sits inset from the screen edges, so every frame of horizontal
 * travel squeezed the visible region), so the growth is purely vertical: at p = 0 the
 * window is the card's vertical span, at p = 1 it is the full screen. A back gesture
 * shifts the window by the drag's vertical component only; the horizontal component is
 * dropped for the same reason.
 */
private fun revealRect(anchor: Rect, width: Float, height: Float, p: Float, drag: Offset): Rect =
    Rect(
        left = 0f,
        top = anchor.top * (1f - p) + drag.y,
        right = width,
        bottom = anchor.bottom + (height - anchor.bottom) * p + drag.y,
    )

/**
 * Where the card snapshot hands the window over to the page: once the window has grown
 * a twelfth of the card's height past the card on whichever vertical side has room to
 * grow — one line for both directions, like the capsule handover this is modelled on.
 * The growth is kept small on purpose: the page is not drawn at all while the snapshot
 * lives (its own copy of the post sits near the top of the screen, so any growth past
 * the card would expose it beside the frozen card), so the frozen face is only the
 * first beat of the motion — long enough to acknowledge the tap and to land on, short
 * enough that the one-frame swap to the page happens while the window is still close
 * to the card. It used to sit at a third of the card's height with the page drawn
 * underneath throughout, which is what left both copies of the text on screen for
 * half the spring's travel.
 */
private fun snapshotCutProgress(anchor: Rect, height: Float): Float {
    val rise = anchor.height / 12f
    val byTop = if (anchor.top > 0f) rise / anchor.top else Float.POSITIVE_INFINITY
    val byBottom = if (height - anchor.bottom > 0f) {
        rise / (height - anchor.bottom)
    } else {
        Float.POSITIVE_INFINITY
    }
    return minOf(byTop, byBottom, 0.2f).coerceAtLeast(0.05f)
}

/** The reveal window's silhouette: the house squircle, standing at an arbitrary rect. */
private class RevealWindowShape(
    private val rect: Rect,
    private val radiusPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path()
        path.addSquircleRect(
            width = rect.width,
            height = rect.height,
            cornerRadius = radiusPx.coerceIn(0f, minOf(rect.width, rect.height) / 2f),
        )
        path.translate(Offset(rect.left, rect.top))
        return Outline.Generic(path)
    }
}

@Composable
private fun RouteContent(route: Route, nav: NavState) {
    when (route) {
        Route.Main -> MainShell(nav)
        is Route.Login -> LoginScreen(nav, route.addAccount, route.fresh, route.relogin)
        is Route.SmsLogin -> SmsLoginScreen(nav, route.addAccount, route.relogin)
        is Route.Detail -> DetailScreen(nav, route.id, route.mid, route.readOnly || App.repo.guest)
        is Route.EditHistory -> EditHistoryScreen(nav, route.mid)
        is Route.Profile -> ProfileScreen(nav, route.uid)
        is Route.ProfileSearch -> ProfileSearchScreen(nav, route.uid)
        is Route.Relations -> RelationsScreen(nav, route.uid, route.kind)
        is Route.Publish -> PublishScreen(nav, route.draft)
        is Route.Chat -> ChatScreen(nav, route.uid, route.name, route.gid)
        is Route.Notifications -> NotificationsScreen(nav, route.initialTab)
        is Route.Web -> WebScreen(nav, route.url, route.title)
        is Route.Container -> if (route.cid == "230267") {
            FavoritesScreen(nav)
        } else {
            ContainerScreen(nav, route.cid, route.title)
        }
        is Route.SuperTopic -> SuperTopicScreen(nav, route.containerId, route.fallbackUrl)
        Route.Drafts -> DraftsScreen(nav)
        Route.History -> HistoryScreen(nav)
        Route.Accounts -> AccountsScreen(nav)
        Route.Favorites -> FavoritesScreen(nav)
        Route.MyLikes -> MyLikesScreen(nav)
        Route.Settings -> SettingsScreen(nav)
        is Route.SettingsDetail -> SettingsGroupScreen(nav, route.group)
        Route.BarPosition -> BarPositionScreen(nav)
        Route.AccountRelated -> AccountRelatedScreen(nav)
        Route.NotifySettings -> NotifySettingsScreen(nav)
        Route.BlockedAuthors -> BlockedAuthorsScreen(nav)
        Route.KeywordBlock -> KeywordBlockScreen(nav)
        Route.About -> AboutScreen(nav)
        Route.Nearby -> NearbyScreen(nav)
        is Route.Topic -> TopicScreen(nav, route.name)
        is Route.TopicFeed -> TopicFeedScreen(nav, route.topic)
        is Route.Images -> ImageViewerScreen(nav, route.pics, route.index, route.editableAvatar)
        is Route.Video -> VideoScreen(nav, route.url, route.title, route.isLive, route.altUrl, route.oid)
        is Route.Vote -> VoteScreen(nav, route.voteId)
    }
}

/**
 * 屏幕圆角的超级椭圆裁剪形状（原 COUI SquircleShape 的等价物）：Miuix 没有现成的 Shape 类，
 * 用 miuix-squircle 的 [addSquircleRect] 路径自己描。
 */
private class SquircleClipShape(
    private val radius: Dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path()
        path.addSquircleRect(
            width = size.width,
            height = size.height,
            cornerRadius = with(density) { radius.toPx() },
        )
        return Outline.Generic(path)
    }
}


@Composable
private fun rememberScreenCornerRadius(): Dp {
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(context, density) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val radius = context.display
                    ?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)
                    ?.radius ?: 0
                with(density) { radius.toDp() }
            }.getOrDefault(0.dp)
        } else {
            0.dp
        }
    }
}

/** 应用内 Toast 宿主：订阅 [App.toastEvent]，在底栏上方居中显示玻璃胶囊，约 1.9 秒后自动收起。 */
@Composable
private fun AppToastHost() {
    val event = App.toastEvent ?: return
    var show by remember(event.id) { mutableStateOf(true) }
    LaunchedEffect(event.id) {
        delay(1900)
        show = false
    }
    if (!show) return
    Box(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(bottom = 96.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        GlassToastPill(event.message)
    }
}

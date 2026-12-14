package com.mibo.app.ui

import android.os.Build
import android.view.RoundedCorner
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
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
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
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
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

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
    val previewScope = rememberCoroutineScope()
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
        // The page's own speed under the finger, in progress per second, estimated from
        // the last two gesture events. snapTo leaves the Animatable's velocity at zero,
        // so without this the spring that takes over on release — either way — starts
        // from rest however fast the window was already travelling: a visible catch at
        // the seam. The offset tracker cannot supply it; it measures pixels, not
        // progress.
        var progressVelocity = 0f
        var lastProgress = 1f
        var moved = false
        val token = ++entry.previewGeneration
        entry.previewReturnJob?.cancelAndJoin()
        entry.previewReturnJob = null
        entry.progress.stop()
        entry.offset.stop()
        val startProgress = entry.progress.value
        lastProgress = startProgress
        val startOffset = entry.offset.value
        var prevProgressValue = startProgress
        var prevProgressTime = -1L
        entry.exitBounds = entry.origin?.bounds
        entry.previewing = true
        entry.followFlingActive = trackFinger
        // The snapshot was recorded when the card was tapped; re-record it now so the page
        // hands back the card as it looks today, not as it looked under the finger.
        entry.origin?.let { it.refreshKey++ }
        try {
            events.collect { event ->
                val value = startProgress * (1f - event.progress.coerceIn(0f, 1f))
                if (value < startProgress - 0.02f) moved = true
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
                    entry.offset.snapTo(startOffset + dragTracker.record(event.touchX, event.touchY, event.frameTimeMillis))
                }
            }
            if (entry.previewGeneration == token && !entry.exiting && nav.stack.lastOrNull() === entry) {
                val commitVelocity = dragTracker?.velocityPxPerSec(maxFlingSpeedPx) ?: Offset.Zero
                // Released past the threshold: finish from wherever the finger left the page.
                if (lastProgress <= 0.02f && moved && entry.offset.value == Offset.Zero &&
                    commitVelocity == Offset.Zero
                ) {
                    nav.completePredictivePop(entry)
                } else {
                    nav.pop(initialVelocity = commitVelocity, initialProgressVelocity = progressVelocity)
                }
            }
        } catch (cancelled: CancellationException) {
            if (entry.previewGeneration == token && !entry.exiting && nav.stack.lastOrNull() === entry) {
                // The page has already collapsed onto its card: the system calls that a
                // cancelled gesture, but there is nothing left to preview, so it goes
                // instead of springing back open under the finger.
                if (lastProgress <= LandedProgress && moved) {
                    val cancelVelocity = dragTracker?.velocityPxPerSec(maxFlingSpeedPx) ?: Offset.Zero
                    if (entry.offset.value == Offset.Zero && cancelVelocity == Offset.Zero) {
                        nav.completePredictivePop(entry)
                    } else {
                        nav.pop(initialVelocity = cancelVelocity, initialProgressVelocity = progressVelocity)
                    }
                    return@PredictiveBackHandler
                }
                previewScope.restoreDetailPreview(entry, token, progressVelocity)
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
            } else if (belowTop && top?.expand == true) {
                // The covered page retires as the detail morph grows over it: a slight
                // scale-down around its centre, so the card reads as lifting off a list
                // that steps back rather than a frame sliding over a frozen screen.
                // Reading the top progress here keeps it in the layer, no recomposition.
                val cover = topProgress().coerceIn(0f, 1f)
                val scale = 1f - 0.03f * cover
                scaleX = scale
                scaleY = scale
            }
        }
        .then(
            if (belowTop && top?.expand == true) {
                // Dimming rides the same cover progress as the scale-down. Drawn over the
                // page's own content; the morph frame above it stays at full brightness.
                Modifier.drawWithContent {
                    drawContent()
                    drawRect(Color.Black, alpha = 0.08f * topProgress().coerceIn(0f, 1f))
                }
            } else {
                Modifier
            }
        )

    // The viewer reads its own entrance curve through this; everything else is moved by the host.
    val transition = remember(entry, top, belowTop) {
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
 * The detail morph: the tapped card itself becomes the page, without anything being
 * stretched. One frame travels from the card's rect to the full screen (see
 * morphRect) as a clip window with the card's corner radius shrinking to zero, while
 * the list underneath steps back a little (see RouteLayer). Inside the frame the two
 * faces, the frozen card snapshot and the page laid out at its final size, share one
 * uniform scale taken from the frame's width alone: a card is nearly screen-wide, so
 * that scale stays within a few percent of 1 for the whole flight, text keeps its
 * size and shape, and the frame's growing height merely reveals more of each face
 * below, the way a card opening up would. The previous morph scaled each axis to the
 * frame separately, which dragged the page's text out vertically from a third of its
 * height and squeezed it back on return: the squash, and half the flash. The faces
 * dissolve late (see morphCrossfade) over an opaque fill of the page tone that
 * covers the whole frame, so the stretch of frame below the snapshot is page surface
 * rather than the list showing through, and the frame's tone never dips mid-handover.
 * The way back is the identical transform read in reverse: the page dissolves back
 * into the snapshot while the frame is still large, then the snapshot, still at the
 * card's own scale, rides the frame down onto the card it came from. The glass bars
 * are part of the page face, so they dissolve in with it near final scale instead of
 * sampling their backdrop through a moving transform.
 */
@Composable
private fun ExpandLayer(
    entry: NavEntry,
    progress: () -> Float,
    offset: () -> Offset = { Offset.Zero },
    content: @Composable () -> Unit,
) {
    val origin = entry.origin ?: return
    // A gesture pulling the page away is an exit too: the frame has to hand back to the
    // card under the finger instead of waiting for the pop.
    val exiting = entry.exiting || entry.previewing
    // On the way out the frame aims at the rect frozen when the exit started, not the
    // live bounds: the card's layout keeps reporting small movements while the list
    // settles, and chasing them frame by frame is what made the returning page shake.
    val bounds = (if (exiting) entry.exitBounds else null) ?: origin.bounds ?: return
    val surface = pageContainerColor()
    val cardRadiusPx = with(LocalDensity.current) { origin.cornerRadius.toPx() }

    // No dimming of its own here. There used to be an enter-only black wash over the
    // list that vanished the frame the exit began, so the return started with the
    // whole screen jumping brighter: half of the abruptness. The covered page's own
    // retreat (RouteLayer) dims gently and symmetrically in both directions, and
    // that is the only darkening the morph needs.
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = 1f
                    clip = false
                    val p = progress()
                    val anchor = visibleAnchor(bounds, size.width.toFloat(), size.height.toFloat())
                    when {
                        // The card is nowhere on screen (the list scrolled it away while
                        // the page was open): there is no rect to grow from or land on,
                        // so the page simply fades with progress instead of morphing.
                        anchor == null -> alpha = p.coerceIn(0f, 1f)
                        p != 1f || offset() != Offset.Zero -> {
                            // The full card rect, not the visible part: a card half off
                            // an edge morphs from where it actually is, and the snapshot
                            // mapping below stays exact.
                            val frame = morphRect(
                                bounds, size.width.toFloat(), size.height.toFloat(), p, offset(),
                            )
                            shape = RevealWindowShape(
                                frame, cardRadiusPx * (1f - p).coerceIn(0f, 1f),
                            )
                            clip = true
                        }
                        // Settled: the frame is the whole screen and the page is opaque,
                        // so the clip would cut nothing.
                        else -> clip = false
                    }
                }
                .drawWithContent {
                    val p = progress()
                    val anchor = visibleAnchor(bounds, size.width, size.height)
                    if (anchor == null) {
                        drawContent()
                        return@drawWithContent
                    }
                    val fade = morphCrossfade(p)
                    if (fade < 1f) {
                        // The frame's own surface, under both faces. The snapshot only
                        // covers the frame's top stretch once the frame outgrows the
                        // card, and the page face is still dissolving in; without this
                        // fill the rest of the frame showed the dimmed list through it,
                        // then snapped to page tone when the page arrived.
                        val frame = morphRect(bounds, size.width, size.height, p, offset())
                        drawRect(surface, topLeft = frame.topLeft, size = frame.size)
                    }
                    if (fade > 0f) {
                        // The page's half of the crossfade, composited at its alpha over
                        // the frame's surface tone; the snapshot fades out over it below.
                        if (fade < 1f) {
                            drawContext.canvas.saveLayer(
                                Rect(Offset.Zero, size), Paint().apply { alpha = fade },
                            )
                            drawContent()
                            drawContext.canvas.restore()
                        } else {
                            drawContent()
                        }
                    }
                    if (fade < 1f) {
                        // The snapshot at the frame's uniform width scale, the same
                        // geometry the page face uses: it widens by the few percent
                        // between card width and screen width and keeps its height,
                        // so its text never stretches. At p = 0 the scale is exactly
                        // 1 and the frame is the card, which is what makes the landing
                        // seamless: the snapshot and the card underneath are the same
                        // pixels in the same place. Drawn over the page while it
                        // dissolves in; the two alphas are complements over the surface
                        // fill, so the frame's tone never dips.
                        val frame = morphRect(bounds, size.width, size.height, p, offset())
                        val snapshotScale = frame.width / bounds.width
                        withTransform({
                            translate(frame.left, frame.top)
                            scale(snapshotScale, snapshotScale, Offset.Zero)
                        }) {
                            // The card's surface is a translucent tint that the snapshot
                            // carries without a base; filling the page tone behind it
                            // keeps the card the same tone as in the list.
                            drawRect(surface, size = bounds.size, alpha = 1f - fade)
                            val layerSize = origin.layer.size
                            if (layerSize.width > 0 && layerSize.height > 0) {
                                origin.layer.alpha = 1f - fade
                                drawLayer(origin.layer)
                                // The same layer is the card's own face in the list once
                                // the entry leaves; never leave it translucent.
                                origin.layer.alpha = 1f
                            }
                        }
                    }
                }
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // The page rides the frame at one uniform scale, the frame's
                        // width over the screen's, origin at the top-left so the
                        // translation is simply the frame's corner. Height is never
                        // scaled: the page keeps its aspect and the frame's clip
                        // reveals it downward as the frame grows, instead of the old
                        // per-axis scale that squashed the whole page into the card's
                        // height and stretched it back out. The drag offset is already
                        // inside the frame (see morphRect), so it is counted once here
                        // and nowhere else. Reading progress and offset in the layer
                        // block keeps the morph off the composition, same as the clip
                        // above. Settled, and when the card is off screen and the page
                        // only fades, the transform is identity, reset in full every
                        // pass so no scale from an earlier frame can linger.
                        transformOrigin = TransformOrigin(0f, 0f)
                        val p = progress()
                        val anchor = visibleAnchor(
                            bounds, size.width.toFloat(), size.height.toFloat(),
                        )
                        if (anchor == null || size.width == 0f || size.height == 0f ||
                            (p == 1f && offset() == Offset.Zero)
                        ) {
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            translationY = 0f
                        } else {
                            val frame = morphRect(
                                bounds, size.width.toFloat(), size.height.toFloat(), p, offset(),
                            )
                            val uniform = (frame.width / size.width).coerceAtLeast(0f)
                            scaleX = uniform
                            scaleY = uniform
                            translationX = frame.left
                            translationY = frame.top
                        }
                    }
                    // The frame keeps the page's own tone whatever the page is doing: on
                    // the way out the list underneath would otherwise show through the
                    // shrinking frame between the two faces. The background sits inside
                    // the layer above, so the tone fills the frame, not the screen.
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

/** The morph frame's silhouette: the house squircle, standing at an arbitrary rect. */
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

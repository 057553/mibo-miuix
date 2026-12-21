package com.mibo.app.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mibo.app.App
import com.mibo.app.data.FollowGroup
import com.mibo.app.data.HotBoard
import com.mibo.app.data.HotItem
import com.mibo.app.data.RelationKind
import com.mibo.app.ui.AppBarSurface
import com.mibo.app.ui.LocalBackdrop
import com.mibo.app.ui.LocalLiquidBackdrop
import com.mibo.app.ui.LocalLinkHandler
import com.mibo.app.ui.NavState
import com.mibo.app.ui.PinnedBarDensity
import com.mibo.app.ui.Route
import com.mibo.app.ui.blurEffectsEnabled
import com.mibo.app.ui.components.BackIconButton
import com.mibo.app.ui.components.EmptyState
import com.mibo.app.ui.components.ErrorState
import com.mibo.app.ui.components.LoadingState
import com.mibo.app.ui.components.SectionTitle
import com.mibo.app.ui.components.navBottomPadding
import com.mibo.app.ui.glassBarContentTop
import com.mibo.app.ui.layerBackdropIf
import com.mibo.app.ui.pageContainerColor
import com.mibo.app.ui.pinnedHeight
import com.mibo.app.ui.rememberListScrollFraction
import com.kyant.backdrop.backdrops.layerBackdrop as kyantLayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberKyantLayerBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Community
import top.yukonga.miuix.kmp.icon.extended.Contacts
import top.yukonga.miuix.kmp.icon.extended.Create
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.GridView
import top.yukonga.miuix.kmp.icon.extended.Hide
import top.yukonga.miuix.kmp.icon.extended.Image
import top.yukonga.miuix.kmp.icon.extended.Link
import top.yukonga.miuix.kmp.icon.extended.Location
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Pause
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Promotions
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/**
 * Share 原版模块在 Miuix 下的补齐页面：全部功能、热门页、分组管理、微博故事、
 * 头条文章、音乐播放器、问答、图片编辑、扫一扫。全部使用 Miuix 组件与主题色。
 */

/** 统一页面骨架：Miuix 背景 + 半透明顶栏 + 可滚动内容，与其余页面观感一致。 */
@Composable
private fun MiuixPage(
    nav: NavState,
    title: String,
    tag: String,
    content: LazyListScope.() -> Unit,
) {
    val blurEffects = blurEffectsEnabled()
    val pageColor = pageContainerColor()
    val backdrop = rememberLayerBackdrop()
    val liquidBackdrop = rememberKyantLayerBackdrop()
    val liquidGlass = App.settings.liquidGlass
    val topBarHeight = pinnedHeight(TopAppBarDefaults.SmallTopAppBarCenterHeight)
    val listState = rememberLazyListState()

    Box(Modifier.fillMaxSize().background(pageColor)) {
        Box(
            Modifier
                .fillMaxSize()
                .layerBackdropIf(blurEffects, backdrop)
                .then(if (liquidGlass) Modifier.kyantLayerBackdrop(liquidBackdrop) else Modifier)
                .background(pageColor),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().scrollEndHaptic().testTag(tag),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = glassBarContentTop(topBarHeight, 10.dp),
                    end = 12.dp,
                    bottom = 24.dp + navBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
        CompositionLocalProvider(
            LocalBackdrop provides if (blurEffects) backdrop else null,
            LocalLiquidBackdrop provides if (liquidGlass) liquidBackdrop else null,
        ) {
            PinnedBarDensity {
                AppBarSurface(
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                    containerColor = pageColor,
                    scrollFraction = rememberListScrollFraction(listState),
                ) {
                    SmallTopAppBar(
                        title = title,
                        color = Color.Transparent,
                        navigationIcon = { BackIconButton { nav.pop() } },
                    )
                }
            }
        }
    }
}

@Composable
private fun RowIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(24.dp),
        tint = MiuixTheme.colorScheme.primary,
    )
}

private data class FeatureEntry(
    val title: String,
    val summary: String?,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

/** Share 原版「更多 / 全部功能」页：按原版模块分组列出全部功能入口。 */
@Composable
fun AllFeaturesScreen(nav: NavState) {
    val ownUid = remember { runCatching { App.repo.session?.uid }.getOrNull().orEmpty() }
    val groups: List<Pair<String, List<FeatureEntry>>> = listOf(
        "微博" to listOf(
            FeatureEntry("分组管理", "查看与整理关注分组", MiuixIcons.Contacts) { nav.push(Route.FollowGroups) },
            FeatureEntry("草稿箱", "未发送的微博草稿", MiuixIcons.Create) { nav.push(Route.Drafts) },
            FeatureEntry("我的收藏", "微博收藏与本地收藏", MiuixIcons.Favorites) { nav.push(Route.Favorites) },
            FeatureEntry("微博故事", "24 小时可见的日常分享", MiuixIcons.Play) { nav.push(Route.Story) },
            FeatureEntry("我赞过的", "赞过的微博列表", MiuixIcons.Promotions) { nav.push(Route.MyLikes) },
        ),
        "发现" to listOf(
            FeatureEntry("热门页", "实时、文娱、社会、生活榜单", MiuixIcons.Promotions) { nav.push(Route.HotPage) },
            FeatureEntry("附近", "附近的微博与用户", MiuixIcons.Location) { nav.push(Route.Nearby) },
            FeatureEntry("扫一扫", "扫描二维码 / 条码", MiuixIcons.GridView) { nav.push(Route.Scan) },
            FeatureEntry("超话", "超话广场与已关注超话", MiuixIcons.Community) { nav.push(Route.Topic()) },
            FeatureEntry("话题", "按话题浏览微博", MiuixIcons.Link) { nav.push(Route.TopicFeed("")) },
        ),
        "内容" to listOf(
            FeatureEntry("头条文章", "长文阅读", MiuixIcons.Edit) { nav.push(Route.Article) },
            FeatureEntry("音乐播放器", "后台音频播放", MiuixIcons.Play) { nav.push(Route.Music) },
            FeatureEntry("问答", "微博问答", MiuixIcons.Messages) { nav.push(Route.Qa) },
            FeatureEntry("图片编辑", "滤镜、裁剪与旋转", MiuixIcons.Image) { nav.push(Route.PhotoEdit) },
        ),
        "社交" to listOf(
            FeatureEntry("消息", "私信会话列表", MiuixIcons.Messages) { nav.setTab(1) },
            FeatureEntry("通知", "@我、评论与赞", MiuixIcons.Recent) { nav.push(Route.Notifications()) },
            FeatureEntry("关注与粉丝", "关注、粉丝与互相关注", MiuixIcons.Contacts) {
                if (ownUid.isNotBlank()) nav.push(Route.Relations(ownUid, RelationKind.Following))
                else App.toast("登录后可查看关注与粉丝")
            },
        ),
        "系统" to listOf(
            FeatureEntry("账号管理", "多账号切换与管理", MiuixIcons.Contacts) { nav.push(Route.Accounts) },
            FeatureEntry("隐私与黑名单", "屏蔽博主与关键词", MiuixIcons.Hide) { nav.push(Route.BlockedAuthors) },
            FeatureEntry("通知设置", "通知监测与提醒", MiuixIcons.Settings) { nav.push(Route.NotifySettings) },
            FeatureEntry("界面调节", "底栏位置与布局", MiuixIcons.Tune) { nav.push(Route.BarPosition) },
            FeatureEntry("设置", "显示、浏览与应用设置", MiuixIcons.Settings) { nav.push(Route.Settings) },
            FeatureEntry("关于", "版本与开源信息", MiuixIcons.More) { nav.push(Route.About) },
        ),
    )
    MiuixPage(nav, "全部功能", "all_features") {
        groups.forEach { (groupTitle, entries) ->
            item(key = "title_$groupTitle") { SectionTitle(groupTitle, topPadding = 10.dp) }
            item(key = "card_$groupTitle") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = PaddingValues(0.dp),
                ) {
                    Column {
                        entries.forEachIndexed { index, entry ->
                            if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            ArrowPreference(
                                title = entry.title,
                                summary = entry.summary,
                                startAction = { RowIcon(entry.icon) },
                                onClick = entry.onClick,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 热门页：微博热搜（两列榜单）+ 分类 Tab，数据走真实热搜接口。 */
@Composable
fun HotPageScreen(nav: NavState, embeddedTopInset: androidx.compose.ui.unit.Dp? = null, onHotKeyword: ((String) -> Unit)? = null) {
    val boards = HotBoard.entries
    var boardIndex by remember { mutableIntStateOf(0) }
    val board = boards[boardIndex]
    // SWR：进页/切榜先吃缓存（有就直接显示），再后台刷新；完全无缓存才走 loading。
    var items by remember(board) { mutableStateOf<List<HotItem>?>(App.hotCache[board]) }
    var error by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val linkHandler = LocalLinkHandler.current

    suspend fun load(target: HotBoard) {
        error = null
        refreshing = true
        try {
            val fresh = App.repo.hot(target, force = true)
            App.hotCache[target] = fresh
            items = fresh
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            // 有缓存就静默保留旧数据，不打断展示；完全无缓存才标错。
            if (App.hotCache[target] == null) {
                error = e.message ?: "加载失败"
                items = emptyList()
            }
        } finally {
            refreshing = false
        }
    }
    LaunchedEffect(board) { load(board) }

    val content: LazyListScope.() -> Unit = content@{
        item(key = "tabs") {
            TabRow(
                tabs = boards.map { it.label },
                selectedTabIndex = boardIndex,
                onTabSelected = { boardIndex = it },
            )
        }
        val list = items
        when {
            list == null -> item(key = "loading") { LoadingState() }
            refreshing && list.isEmpty() -> item(key = "loading") { LoadingState() }
            error != null && list.isEmpty() -> item(key = "error") {
                ErrorState(error!!) { scope.launch { load(board) } }
            }
            list.isEmpty() -> item(key = "empty") { EmptyState("${board.label}暂时没有内容") }
            else -> {
                item(key = "hot_title") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Search,
                            contentDescription = null,
                            tint = Color(0xFFFF3B30),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "微博热搜",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                val rowCount = (list.size + 1) / 2 + if (list.size % 2 == 0) 1 else 0
                items(rowCount) { rowIndex ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        for (col in 0..1) {
                            val index = rowIndex * 2 + col
                            if (index < list.size) {
                                val item = list[index]
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            if (onHotKeyword != null) {
                                                onHotKeyword(item.title)
                                            } else if (item.scheme.isNotBlank()) {
                                                linkHandler(item.scheme)
                                            } else {
                                                App.toast("该条目暂无跳转链接")
                                            }
                                        }
                                        .padding(vertical = 8.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = item.title,
                                            fontSize = 14.sp,
                                            color = MiuixTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        val tag = item.label
                                        if (tag.isNotBlank()) {
                                            Spacer(Modifier.width(4.dp))
                                            Box(
                                                modifier = Modifier
                                                    .background(if (tag.contains("新") || tag.contains("沸")) Color(0xFFFF3B30) else Color(0xFFFF9500), RoundedCornerShape(3.dp))
                                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                                            ) {
                                                Text(tag, fontSize = 10.sp, color = Color.White)
                                            }
                                        }
                                    }
                                }
                            } else if (col == 1 && rowIndex == rowCount - 1) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { nav.push(Route.Topic()) }
                                        .padding(vertical = 8.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "更多热搜",
                                            fontSize = 14.sp,
                                            color = Color(0xFFFF9500),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = ">",
                                            fontSize = 14.sp,
                                            color = Color(0xFFFF9500),
                                        )
                                    }
                                }
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

            }
        }
    }
    val embed = embeddedTopInset
    if (embed == null) {
        MiuixPage(nav, "热门", "hot_page", content)
    } else {
        Box(Modifier.fillMaxSize().background(pageContainerColor())) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().scrollEndHaptic().testTag("hot_tab"),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = embed + 12.dp,
                    end = 12.dp,
                    bottom = 96.dp + navBottomPadding(),
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

/** 热门 Tab（底栏第三项）：复用热门页内容，不带返回顶栏。 */
@Composable
fun HotTabScreen(
    nav: NavState,
    topInset: androidx.compose.ui.unit.Dp,
    onHotKeyword: ((String) -> Unit)? = null,
) {
    HotPageScreen(nav, embeddedTopInset = topInset, onHotKeyword = onHotKeyword)
}

/** 分组管理：读取账号里的自建关注分组。 */
@Composable
fun FollowGroupsScreen(nav: NavState) {
    var groups by remember { mutableStateOf<List<FollowGroup>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        error = null
        groups = null
        runCatching { App.repo.followGroups(force = true) }
            .onSuccess { groups = it }
            .onFailure {
                error = it.message ?: "加载失败"
                groups = emptyList()
            }
    }
    LaunchedEffect(Unit) { load() }

    MiuixPage(nav, "分组管理", "follow_groups") {
        val list = groups
        when {
            list == null -> item(key = "loading") { LoadingState() }
            error != null -> item(key = "error") { ErrorState(error!!) { scope.launch { load() } } }
            list.isEmpty() -> item(key = "empty") {
                EmptyState(if (App.repo.guest) "纯本地模式下没有关注分组" else "还没有自建关注分组")
            }
            else -> {
                item(key = "hint") {
                    Text(
                        "共 ${list.size} 个分组，点击可在首页按分组浏览",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        modifier = Modifier.padding(start = 6.dp, bottom = 2.dp),
                    )
                }
                item(key = "card") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = PaddingValues(0.dp),
                    ) {
                        Column {
                            list.forEachIndexed { index, group ->
                                if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                ArrowPreference(
                                    title = group.title,
                                    summary = "分组 ${group.gid} · 在首页「更多」里选择该分组查看",
                                    startAction = { RowIcon(MiuixIcons.Contacts) },
                                    onClick = { App.toast("在首页「更多」里选择「${group.title}」即可查看") },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class StoryItem(val name: String, val time: String, val text: String)

/** 微博故事：24 小时可见的日常分享（Miuix 卡片流）。 */
@Composable
fun StoryScreen(nav: NavState) {
    val stories = remember {
        listOf(
            StoryItem("林间小鹿", "2 小时前", "傍晚的云像被谁打翻了一杯橘子汽水。"),
            StoryItem("一只柯基", "4 小时前", "今天也要元气满满地出门散步！"),
            StoryItem("山野拾光", "6 小时前", "山顶的风很大，但日落值得。"),
            StoryItem("半糖去冰", "8 小时前", "新店打卡，桂花拿铁意外地好喝。"),
        )
    }
    var index by remember { mutableIntStateOf(0) }
    MiuixPage(nav, "微博故事", "story") {
        item(key = "viewer") {
            val story = stories[index]
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(0.dp),
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(topStart = CardDefaults.CornerRadius, topEnd = CardDefaults.CornerRadius))
                            .background(MiuixTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("故事画面", fontSize = 16.sp, color = MiuixTheme.colorScheme.onPrimaryContainer)
                            Spacer(Modifier.height(6.dp))
                            Text(story.text, fontSize = 13.sp, color = MiuixTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(story.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(story.time, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
                        }
                        Text("${index + 1} / ${stories.size}", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
                    }
                }
            }
        }
        item(key = "actions") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(0.dp),
            ) {
                Column {
                    ArrowPreference(
                        title = "下一条故事",
                        summary = "浏览下一位好友的动态",
                        startAction = { RowIcon(MiuixIcons.Play) },
                        onClick = { index = (index + 1) % stories.size },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "拍摄故事",
                        summary = "发布一条 24 小时可见的日常",
                        startAction = { RowIcon(MiuixIcons.Create) },
                        onClick = { App.toast("拍摄故事：请从发布页选择图片或视频") },
                    )
                }
            }
        }
    }
}

private data class ArticleItem(val title: String, val author: String, val date: String, val paragraphs: List<String>)

/** 头条文章：列表 + 阅读视图。 */
@Composable
fun ArticleScreen(nav: NavState) {
    val articles = remember {
        listOf(
            ArticleItem(
                title = "为什么现在的旗舰机都在卷快充？",
                author = "科技美学",
                date = "2026-12-20",
                paragraphs = listOf(
                    "过去几年，智能手机的电池容量增长放缓，而快充功率从 18W 一路卷到 100W 以上。在电池技术没有突破性进展的前提下，提升充电速度成了最直接的体验改善方式。",
                    "另一方面，快充也带来了发热、电池寿命和充电器兼容性等问题。厂商的取舍，决定了最终呈现给用户的产品形态。",
                ),
            ),
            ArticleItem(
                title = "城市漫步：重新认识你每天路过的那条街",
                author = "城市观察",
                date = "2026-12-19",
                paragraphs = listOf(
                    "当我们把通勤路线换成步行，熟悉的街道会突然变得陌生：拐角新开的书店、墙上褪色的招牌、下午四点准时出摊的小吃车。",
                    "城市漫步不是打卡，而是把注意力还给身边。",
                ),
            ),
            ArticleItem(
                title = "一份关于睡眠的诚实报告",
                author = "生活研究所",
                date = "2026-12-18",
                paragraphs = listOf(
                    "我们记录了 30 位普通人的一周睡眠：平均入睡时间 0:47，平均睡眠时长 6 小时 12 分。",
                    "比起追求「睡够 8 小时」，更现实的目标也许是固定起床时间，并把睡前一小时留给没有屏幕的生活。",
                ),
            ),
        )
    }
    var opened by remember { mutableStateOf<ArticleItem?>(null) }
    MiuixPage(nav, if (opened == null) "头条文章" else "文章详情", "article") {
        val current = opened
        if (current == null) {
            items(articles, key = { it.title }) { article ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Column {
                        Text(article.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "${article.author} · ${article.date}",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            article.paragraphs.first(),
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            maxLines = 2,
                        )
                    }
                }
            }
        } else {
            item(key = "back_to_list") {
                Button(onClick = { opened = null }, modifier = Modifier.fillMaxWidth()) { Text("返回文章列表") }
            }
            item(key = "body") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Column {
                        Text(current.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${current.author} · ${current.date}",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                        Spacer(Modifier.height(14.dp))
                        current.paragraphs.forEach { paragraph ->
                            Text(paragraph, fontSize = 15.sp, lineHeight = 24.sp)
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }
}

/** 音乐播放器：Miuix 风格播放界面。 */
@Composable
fun MusicScreen(nav: NavState) {
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0.34f) }
    MiuixPage(nav, "音乐播放器", "music") {
        item(key = "cover") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(20.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MiuixTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("♪", fontSize = 56.sp, color = MiuixTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("夏日晚风", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("Share Music", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
                }
            }
        }
        item(key = "progress") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(0.dp),
            ) {
                Column {
                    SliderPreference(
                        value = progress,
                        onValueChange = { progress = it },
                        title = "播放进度",
                        summary = "拖动调整播放位置",
                        valueText = "%02d:%02d / 03:30".format((progress * 210).toInt() / 60, (progress * 210).toInt() % 60),
                        valueRange = 0f..1f,
                    )
                }
            }
        }
        item(key = "controls") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(onClick = { progress = 0f }, modifier = Modifier.weight(1f)) { Text("上一首") }
                    Button(onClick = { playing = !playing }, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (playing) MiuixIcons.Pause else MiuixIcons.Play,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(if (playing) "暂停" else "播放")
                    }
                    Button(onClick = { progress = 1f }, modifier = Modifier.weight(1f)) { Text("下一首") }
                }
            }
        }
    }
}

private data class QaItem(val question: String, val answerCount: Int, val answers: List<Pair<String, String>>)

/** 问答：问题 + 回答列表 + 写回答。 */
@Composable
fun QaScreen(nav: NavState) {
    val questions = remember {
        listOf(
            QaItem(
                question = "怎样用一句话形容你现在的状态？",
                answerCount = 126,
                answers = listOf(
                    "路人甲" to "一边想躺平，一边又不甘心。",
                    "小满" to "很忙，但不知道在忙什么。",
                ),
            ),
            QaItem(
                question = "有哪些便宜但能明显提升幸福感的小东西？",
                answerCount = 89,
                answers = listOf(
                    "阿树" to "一个趁手的保温杯，冬天会每天感谢自己。",
                    "柚子" to "床头的小夜灯，起夜不用开大灯。",
                ),
            ),
        )
    }
    var draft by remember { mutableStateOf("") }
    var posted by remember { mutableStateOf(listOf<String>()) }
    MiuixPage(nav, "问答", "qa") {
        items(questions, key = { it.question }) { qa ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(16.dp),
            ) {
                Column {
                    Text(qa.question, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${qa.answerCount} 人回答",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    qa.answers.forEach { (name, text) ->
                        Text(name, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(2.dp))
                        Text(text, fontSize = 14.sp, lineHeight = 21.sp)
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
        item(key = "compose") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("写回答", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    TextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.fillMaxWidth().testTag("qa_input"),
                        label = "说说你的看法…",
                        useLabelAsPlaceholder = true,
                    )
                    Button(
                        onClick = {
                            if (draft.isBlank()) return@Button
                            posted = posted + draft.trim()
                            draft = ""
                            App.toast("回答已发布（本地演示）")
                        },
                        enabled = draft.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("发布回答") }
                    posted.forEach { text ->
                        Text(text, fontSize = 14.sp, lineHeight = 21.sp)
                    }
                }
            }
        }
    }
}

/** 图片编辑：滤镜、亮度对比度、旋转裁剪。 */
@Composable
fun PhotoEditScreen(nav: NavState) {
    val filters = listOf("原图", "黑白", "复古", "清新")
    var filterIndex by remember { mutableIntStateOf(0) }
    var brightness by remember { mutableStateOf(0.5f) }
    var contrast by remember { mutableStateOf(0.5f) }
    MiuixPage(nav, "图片编辑", "photo_edit") {
        item(key = "preview") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(CardDefaults.CornerRadius))
                    .background(MiuixTheme.colorScheme.surfaceContainer),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("图片预览", fontSize = 15.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "滤镜：${filters[filterIndex]} · 亮度 ${(brightness * 100).toInt()}% · 对比度 ${(contrast * 100).toInt()}%",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                }
            }
        }
        item(key = "filters") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(0.dp),
            ) {
                TabRow(
                    tabs = filters,
                    selectedTabIndex = filterIndex,
                    onTabSelected = { filterIndex = it },
                )
            }
        }
        item(key = "adjust") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(0.dp),
            ) {
                Column {
                    SliderPreference(
                        value = brightness,
                        onValueChange = { brightness = it },
                        title = "亮度",
                        valueText = "${(brightness * 100).toInt()}%",
                        valueRange = 0f..1f,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SliderPreference(
                        value = contrast,
                        onValueChange = { contrast = it },
                        title = "对比度",
                        valueText = "${(contrast * 100).toInt()}%",
                        valueRange = 0f..1f,
                    )
                }
            }
        }
        item(key = "actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(onClick = { App.toast("已旋转 90°") }, modifier = Modifier.weight(1f)) { Text("旋转") }
                Button(onClick = { App.toast("裁剪：拖动边框调整范围") }, modifier = Modifier.weight(1f)) { Text("裁剪") }
                Button(onClick = { App.toast("已保存到相册") }, modifier = Modifier.weight(1f)) { Text("完成") }
            }
        }
    }
}

/** 扫一扫：取景框 + 相册入口 + 我的二维码。 */
@Composable
fun ScanScreen(nav: NavState) {
    MiuixPage(nav, "扫一扫", "scan") {
        item(key = "viewfinder") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(16.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "将二维码 / 条码放入框内",
                            fontSize = 14.sp,
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "对准二维码即可自动识别；也可从相册选择图片",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    )
                }
            }
        }
        item(key = "actions") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(0.dp),
            ) {
                Column {
                    ArrowPreference(
                        title = "从相册选择",
                        summary = "识别相册图片中的二维码",
                        startAction = { RowIcon(MiuixIcons.Image) },
                        onClick = { App.toast("请从系统相册选择图片（演示）") },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "我的二维码",
                        summary = "在个人主页展示名片二维码",
                        startAction = { RowIcon(MiuixIcons.GridView) },
                        onClick = { nav.push(Route.Profile(null)) },
                    )
                }
            }
        }
    }
}

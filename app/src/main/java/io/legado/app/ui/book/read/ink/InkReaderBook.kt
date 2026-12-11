package io.legado.app.ui.book.read.ink

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.legado.app.R
import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.bubble.BubbleCandidate
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.association.OpenUrlConfirmActivity
import io.legado.app.ui.book.read.page.entities.column.ImageColumn
import io.legado.app.ui.book.read.page.entities.column.TextHtmlColumn

/**
 * 阅读页闭环入口（U5-A 对外 Compose 面）。
 *
 * 把 [InkReadController]（分页引擎 / 气泡引擎 / 时空锚接线宿主）与 [InkReaderShell]
 * （手势遮罩 + 气泡层 + 底栏壳）组装到一起：
 *
 * 打开书 → [InkReadController.syncChapterFromReadBook] 从 `model/ReadBook` 回源当前书 / 章、
 * 锚定时空总线与候选年代区间、竖排分页 → 竖排逐字绘制 → 短按字 hitTest 命中 →
 * BubbleResolver.resolve 出气泡；边缘空白翻页走 ReadBook 页 / 章通道；长按不出气泡。
 *
 * 状态源（R5，B4-06）：本件不再把书 / 章标题 / 正文文本流传进控制器；章 / 页 / 进度真值
 * 唯一在 `model/ReadBook`，控制器从 ReadBook 现读、变更写回。宿主 Activity 把
 * 目录 / 朗读 / 更多 / 进度跳转 / 气泡动作 / 候选切换回调接进来；引擎细节不在此层外露。
 *
 * 配置接线（H12，patch243）：八处页眉页脚边距、字号、颜色、分隔线开关 / 颜色、页眉页脚
 * 两模式、六槽类型 / 模板一律经 rememberChromeConfigSnapshot 收口为不可变
 * ChromeConfigSnapshot，本件不再散读 ReadBookConfig / ReadTipConfig 静态属性。
 * 快照由观察器持有 State：配置改动 → 快照失效重组 → 下游从快照取值，不再靠 remember 键
 * 碰运气触发重算。装配口径与旧实现逐项一致：
 *  - 八处边距 → [InkChromeMetrics] 出 [ChromeRowPadding]（安全区由壳层叠加）；
 *  - 字号 / 颜色 → [InkChromeStyles.from] 出 [ChromeTextStyle]；
 *  - 分隔线开关 + 槽位行可见性 → [InkChromeDividers.spec] 出 [ChromeDividerSpec]；
 *  - 剩余时长 `{剩余时长}` 经 `chromeSegments.remainLabel` 喂进六槽快照。
 *
 * 安全区（patch243 · W4-B）：本件经 `LocalView.current` 的 RootWindowInsets 同时读
 * `systemBars`（状态栏 / 导航条）与 `displayCutout`（挖孔 / 刘海），顶 / 底轴向分别
 * 取两路 max（纯函数 [InkChromeMetrics.safeInsetsDp]），px 除以 density 转 dp，灌入
 * Shell 的 `topSafePx` / `bottomSafePx`；取不到落 0，不抛、不挂广播、不改 Activity /
 * 控制器。横屏挖孔的左 / 右 inset 不在本件口径内（由正文排版负责）。
 *
 * 不变式（归位口径，B4-05 / B4-06）：
 *  - 本件只做装配，不复制控制器的引擎编排 / 缓存 / 裁决逻辑；控制器经 [controller] 槽位
 *    注入，缺省由 [rememberInkReadController] 随 Composition 记住单例，宿主可自定义接管；
 *  - 动作 / 候选回调缺省实现保留：[onBubbleAction] 缺省走 [InkActionDispatcher.dispatch]
 *    单一出口，[onCandidateSelect] 缺省走控制器整词解析重查；
 *  - 空正文 / 空章节由引擎与渲染层兜底，本层不造第二份章文本 / 进度 / 样式状态（R5）；
 *  - Context 只在本 Composable 作用域经 `LocalContext` 读取交分发器，不向控制器外的
 *    全局对象回传 Activity。
 *
 * @param onBubbleAction 气泡动作回调；缺省走 [InkActionDispatcher] 分发到地图 / 人物 /
 *                       纪年 / 关系页。宿主需要自定义接管时传入自己的实现。
 * @param onCandidateSelect 候选切换：候选条目回传宿主，由控制器走整词解析重查回填。
 * @param onFallback 兜底入口回调（"web" 联网 / "notebook" 生字本）；缺省为空操作。
 */
@Composable
fun InkReaderBook(
    onCatalog: () -> Unit,
    onTts: () -> Unit,
    onMenu: () -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    controller: InkReadController = rememberInkReadController(),
    onBubbleAction: ((Action) -> Unit)? = null,
    onCandidateSelect: ((BubbleCandidate) -> Unit)? = null,
    onFallback: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current

    // 缺省动作分发：五子类 Action 接对应页 / 卡片；未接通的动作 chip 置灰（见 InkActionDispatcher）。
    // 冻结签名：dispatch(action, context, anchor)，锚点取共享时空总线。
    val actionHandler: (Action) -> Unit = onBubbleAction ?: { action ->
        InkActionDispatcher.dispatch(action, context, ContextAnchor)
    }

    // 缺省候选切换：走控制器整词解析重查回填；宿主需要自定义接管时传入自己的实现。
    val candidateHandler: (BubbleCandidate) -> Unit =
        onCandidateSelect ?: controller::switchCandidate

    // 控制器随 Composition 挂载后从 ReadBook 回源当前章 / 页；
    // 后续章 / 页变化由 ReadBook 回调触发控制器再同步，本效应不另存章文本镜像。
    LaunchedEffect(controller) {
        controller.syncChapterFromReadBook()
    }

    // 六槽快照（patch233）：配置六槽 × 占位符真值。真值一律现读 —— 页 / 章 / 进度走
    // ReadBook（控制器翻页后 chromeSegments 变化触发重算），时间 / 电量走两个最小 Composable。
    // 未挂六槽配置时 assemble 落全空，壳层回落旧四段口径，不产生空行。
    val batteryPercent = rememberBatteryPercent()
    val nowMs = rememberMinuteTickMs()
    val chromeSegments = controller.chromeSegments

    // H12 配置快照：字号 / 颜色 / 分隔线色 / 两模式 / 八边距 / 两开关 / 六槽类型与模板 /
    // 状态栏可见性一次性收口；观察器持有 State，配置改动后快照替换、驱动本层重组取值。
    val chromeConfig = rememberChromeConfigSnapshot()

    // 系统栏 + 挖孔安全区（patch243 · W4-B）：RootWindowInsets 的 systemBars 与
    // displayCutout 顶 / 底分别取 max；取不到 inset（rootInsets == null）落 0，
    // 全程可空链式 + 默认值兜底，不捕获异常、不做非空断言。普通屏无挖孔时 cutout 各路为 0，
    // 行为与只取 systemBars 完全一致。横屏 cutout 左右 inset 本件不消费。
    val view = LocalView.current
    val density = LocalDensity.current
    val rootInsets = ViewCompat.getRootWindowInsets(view)
    val systemBars = rootInsets?.getInsets(WindowInsetsCompat.Type.systemBars())
    val cutout = rootInsets?.getInsets(WindowInsetsCompat.Type.displayCutout())
    val safeDp = InkChromeMetrics.safeInsetsDp(
        topSystemPx = systemBars?.top ?: 0,
        topCutoutPx = cutout?.top ?: 0,
        bottomSystemPx = systemBars?.bottom ?: 0,
        bottomCutoutPx = cutout?.bottom ?: 0,
        density = density.density,
    )
    val topSafeDp = safeDp.first
    val bottomSafeDp = safeDp.second

    // 页眉边距：配置四值（dp）→ 行内 padding；安全区由壳层 topSafePx 叠加，本层给 0f。
    val headerPadding = remember(chromeConfig) {
        InkChromeMetrics.headerPadding(
            leftDp = chromeConfig.headerPaddingLeft,
            rightDp = chromeConfig.headerPaddingRight,
            topDp = chromeConfig.headerPaddingTop,
            bottomDp = chromeConfig.headerPaddingBottom,
            topSafeDp = 0f,
        )
    }

    // 页脚边距：配置四值（dp）→ 行内 padding；安全区由壳层 bottomSafePx 叠加，本层给 0f。
    val footerPadding = remember(chromeConfig) {
        InkChromeMetrics.footerPadding(
            leftDp = chromeConfig.footerPaddingLeft,
            rightDp = chromeConfig.footerPaddingRight,
            topDp = chromeConfig.footerPaddingTop,
            bottomDp = chromeConfig.footerPaddingBottom,
            bottomSafeDp = 0f,
        )
    }

    // 槽位文本样式：字号（5..50 由配置侧夹取）+ 颜色（0 = 默认色）。
    val textStyle = remember(chromeConfig) {
        InkChromeStyles.from(chromeConfig.textSize, chromeConfig.textColor)
    }

    // 六槽上屏快照：配置 + 阅读态 + 时钟 + 电量 + 剩余时长一次装配。
    // 快照键覆盖全部配置项；模式、六槽绑定与状态栏可见性也由快照注入，装配层不再回头静态读配置（H12）。
    val chromeSlots = remember(chromeConfig, chromeSegments, batteryPercent, nowMs) {
        InkChromeValues.slots(
            nowMs,
            batteryPercent,
            remainLabel = chromeSegments.remainLabel,
            headerMode = chromeConfig.headerMode,
            footerMode = chromeConfig.footerMode,
            slotBindings = chromeConfig.toBindings(),
            statusBarVisible = chromeConfig.statusBarVisible,
        )
    }

    // 装饰线规格：开 / 关随配置，实际出线再与槽位行可见性合取（见 InkChromeDividers.spec）。
    val dividerSpec = InkChromeDividers.spec(
        showHeaderLine = chromeConfig.showHeaderLine,
        showFooterLine = chromeConfig.showFooterLine,
        tipDividerColor = chromeConfig.dividerColor,
        headerVisible = chromeSlots.headerVisible,
        footerVisible = chromeSlots.footerVisible,
    )

    // 脚注路由（A7）：端口把控制器 / ReadBook 能力灌入，路由只做编排，不自存章 / 页 / 面板真值。
    val footnoteRoute = remember(controller) {
        InkFootnoteRoute(
            object : InkFootnotePort {
                override fun registerFootnotes(entries: List<FootnoteEntry>) {
                    controller.registerFootnotes(entries)
                }

                override fun openFootnote(id: String) {
                    controller.openFootnote(id)
                }

                override fun closeFootnote() {
                    controller.closeFootnote()
                }

                override fun panelState(): FootnoteState = controller.footnoteState.state

                override fun currentChapterIndex(): Int = ReadBook.durChapterIndex

                override fun currentPageIndex(): Int = ReadBook.durPageIndex

                override fun pageCharSizes(): List<Int> =
                    ReadBook.curTextChapter?.pages?.map { it.charSize }.orEmpty()

                override fun pageChapterStart(index: Int): Int =
                    ReadBook.curTextChapter?.getPage(index)?.chapterPosition ?: 0

                override fun pageText(index: Int): String? =
                    ReadBook.curTextChapter?.getPage(index)?.text

                override fun openChapter(chapterIndex: Int, chapterPos: Int) {
                    controller.openChapter(chapterIndex, chapterPos)
                }
            },
        )
    }

    // 章 / 页稳定后重建脚注索引并回灌登记表（章标题段或翻页计数变了就重抽）。
    LaunchedEffect(controller, controller.pageTick, controller.chromeSegments) {
        val chapter = ReadBook.curTextChapter ?: return@LaunchedEffect
        footnoteRoute.onChapterSettled(chapter.getContent())
    }

    // 外链自确认：确认页不可用时，由壳内弹窗承担"先确认再跳"，绝不在无确认的情况下直跳浏览器。
    val pendingExternalUrl = remember { mutableStateOf<String?>(null) }

    // 链接路由（B1–B4）：端口回源 ReadBook / 控制器；Android 依赖（Intent / Toast）只留在本层。
    val linkRoute = remember(controller, footnoteRoute, pendingExternalUrl) {
        InkLinkOpenRoute(
            object : InkLinkPort {
                override fun hitTransform(): InkHitTransform {
                    val view = controller.pageView
                    return InkHitTransform(
                        scale = 1f,
                        contentWidth = view.width.toFloat().coerceAtLeast(1f),
                        contentHeight = view.height.toFloat().coerceAtLeast(1f),
                    )
                }

                override fun pageLinkTargets(): List<InkMediaTarget> =
                    controller.currentTextPage()?.lines.orEmpty().flatMap { line ->
                        line.columns.mapNotNull { column ->
                            val html = column as? TextHtmlColumn ?: return@mapNotNull null
                            val url = html.linkUrl?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                            InkMediaTarget(
                                kind = InkMediaKind.Link,
                                rect = InkMediaRect(
                                    left = html.start,
                                    top = line.lineTop,
                                    right = html.end,
                                    bottom = line.lineBottom,
                                ),
                                linkUrl = url,
                                text = html.charData,
                            )
                        }
                    }

                override fun currentChapterIndex(): Int = ReadBook.durChapterIndex

                override fun chapterCount(): Int = ReadBook.curTextChapter?.chaptersSize ?: 0

                /**
                 * 章引用 → 章序号：仅认纯数字（1 基，越界夹取交给路由的 core 裁决）；
                 * 书名 / 标题 / URL 形态需要章表，装配层暂无公开访问口，返回 null 不臆造。
                 */
                override fun chapterIndexForRef(ref: String): Int? {
                    val raw = ref.trim()
                    if (raw.isEmpty() || raw.any { !it.isDigit() }) return null
                    val oneBased = raw.toIntOrNull() ?: return null
                    return oneBased - 1
                }

                /**
                 * 章内锚点名 → 字符位。
                 *
                 * 只接纯数字片段（`#N`，`#` 已由分类器剥除）：基准取 `TextChapter.getContent()`
                 * （各页 `text` 顺次拼接），与排版 `chapterPosition` 同一坐标系，可直接交
                 * `openChapter(chapterIndex, chapterPos)`。
                 * 命名锚点（`<a name>` / `id`）：章源 HTML 经 `ContentProcessor` 拆段 / 缩进 / 简繁 /
                 * 净化替换后不回存到 `BookChapter` / `TextChapter`，HTML 投影位错位不可反解 →
                 * 返回 null 出提示，不臆造（断点见 `patch240-anchor/未闭合.md` #1）。
                 */
                override fun anchorCharPos(ref: String): Int? {
                    val chapterText = ReadBook.curTextChapter?.getContent().orEmpty()
                    return InkAnchorIndexCore.positionOfDigitRef(ref, chapterText)
                }

                override fun openChapter(chapterIndex: Int, chapterPos: Int) {
                    controller.openChapter(chapterIndex, chapterPos)
                }

                /**
                 * 外链打开（B2）：先确认再跳，口径对齐旧面 `OpenUrlConfirmActivity`
                 * （`AndroidManifest.xml:523` 注册，Activity 读 extra `uri`）。
                 * 确认宿主不可用 / scheme 非 http(s) / 地址空白 → 走 `InkExternalOpenCore` 裁决。
                 */
                override fun openExternal(url: String): Boolean {
                    val confirmIntent = Intent(context, OpenUrlConfirmActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val hasConfirmHost = confirmIntent.resolveActivity(context.packageManager) != null
                    return when (InkExternalOpenCore.decide(url, hasConfirmHost)) {
                        InkExternalOpenCore.Mode.Blocked -> false

                        InkExternalOpenCore.Mode.Confirm -> {
                            context.startActivity(confirmIntent.putExtra("uri", url))
                            true
                        }

                        // 确认页不可用：把地址挂到壳内自确认状态，由阅读页弹窗确认后再跳。
                        // 无浏览器可承接时也不静默吞掉——先确认，确认后仍无承接再提示。
                        InkExternalOpenCore.Mode.SelfConfirm -> {
                            pendingExternalUrl.value = url.trim()
                            true
                        }
                    }
                }

                /** 兜底提示：不新增 strings.xml 键，统一落既有 `unknown_error` 文案。 */
                override fun showMessage(messageKey: String) {
                    Toast.makeText(context, R.string.unknown_error, Toast.LENGTH_SHORT).show()
                }

                /** 转交脚注：`footnote:` / `note:` 链接直接开注释面板（能跨页就跨页）。 */
                override fun deferToFootnote(id: String) {
                    footnoteRoute.openById(id)
                }
            },
        )
    }

    // 朗读路由（D1–D3）：服务起停与运行态只走既有 ReadAloud / BaseReadAloudService 通道，
    // 本层只做端口装配，不另存第二份服务状态、不碰 Service 生命周期。
    val aloudRoute = remember(controller) {
        InkAloudRoute(
            object : InkAloudPort {
                override fun startAloud() = ReadAloud.play(context)

                override fun pauseAloud() = ReadAloud.pause(context)

                override fun resumeAloud() = ReadAloud.resume(context)

                override fun stopAloud() = ReadAloud.stop(context)

                override fun isAloudRunning(): Boolean = BaseReadAloudService.isRun

                override fun isAloudPaused(): Boolean = BaseReadAloudService.pause

                override fun bubbleVisible(): Boolean = controller.bubbleContent != null

                override fun footnoteVisible(): Boolean =
                    controller.footnoteState.state is FootnoteState.Opened
            },
        )
    }

    // 图集路由（C1/C2）：端口回源 ReadBook / 控制器；页面图片目标与章内图集都从当前页列出。
    val galleryRoute = remember(controller) {
        InkImageHitRoute(
            object : InkGalleryPort {
                override fun hitTransform(): InkHitTransform {
                    val view = controller.pageView
                    return InkHitTransform(
                        scale = 1f,
                        contentWidth = view.width.toFloat().coerceAtLeast(1f),
                        contentHeight = view.height.toFloat().coerceAtLeast(1f),
                    )
                }

                override fun pageImageTargets(): List<InkMediaTarget> =
                    controller.currentTextPage()?.lines.orEmpty().flatMap { line ->
                        line.columns.mapNotNull { column ->
                            val image = column as? ImageColumn ?: return@mapNotNull null
                            if (image.src.isBlank()) return@mapNotNull null
                            InkMediaTarget(
                                kind = InkMediaKind.Image,
                                rect = InkMediaRect(
                                    left = image.start,
                                    top = line.lineTop,
                                    right = image.end,
                                    bottom = line.lineBottom,
                                ),
                                src = image.src,
                            )
                        }
                    }

                override fun chapterImageRefs(): List<InkImageRef> =
                    ReadBook.curTextChapter?.pages.orEmpty().flatMap { page ->
                        page.lines.flatMap { line ->
                            line.columns.mapNotNull { column ->
                                val image = column as? ImageColumn ?: return@mapNotNull null
                                image.src.takeIf { it.isNotBlank() }?.let { InkImageRef(src = it) }
                            }
                        }
                    }.distinctBy { it.src }

                override fun currentChapterIndex(): Int = ReadBook.durChapterIndex

                override fun currentPageIndex(): Int = ReadBook.durPageIndex

                override fun currentChapterPos(): Int = ReadBook.durChapterPos

                override fun chapterCount(): Int = ReadBook.curTextChapter?.chaptersSize ?: 0

                /** 只有当前章在 `ReadBook` 里有页表；别的章返回 0，回跳由 core 夹首页（未闭合 #3）。 */
                /**
                 * 邻章页表：`ReadBook` 只保留 prev / cur / next 三章 `TextChapter`
                 *（`ReadBook.kt:184-186`），按章号回这三章取 `pageSize`；更远章未加载返回 0，
                 * core 按「章首页」停降级（未闭合 #18）。
                 */
                override fun pageCount(chapterIndex: Int): Int {
                    val chapter = when (chapterIndex) {
                        ReadBook.durChapterIndex -> ReadBook.curTextChapter
                        ReadBook.durChapterIndex - 1 -> ReadBook.prevTextChapter
                        ReadBook.durChapterIndex + 1 -> ReadBook.nextTextChapter
                        else -> null
                    }
                    return chapter?.pageSize ?: 0
                }

                override fun openChapter(chapterIndex: Int, chapterPos: Int) {
                    controller.openChapter(chapterIndex, chapterPos)
                }
            },
        )
    }

    // 图集跨章两段式回跳（未闭合 #18）：章 / 页稳定后回源比对，章号命中待命目标章补第二段落原位页。
    LaunchedEffect(controller, controller.pageTick, controller.chromeSegments) {
        galleryRoute.onChapterSettled()
    }

    InkReaderShell(
        engineView = controller.pageView,
        host = controller,
        bubbleContent = controller.bubbleContent,
        progress = controller.progress,
        pageTick = controller.pageTick,
        scrollTick = controller.scrollTick,
        onCatalog = onCatalog,
        onTts = onTts,
        onMenu = onMenu,
        onSeek = onSeek,
        onBubbleAction = actionHandler,
        onCandidateSelect = candidateHandler,
        onFallback = onFallback ?: {},
        modifier = modifier,
        chromeSegments = chromeSegments,
        chromeSlots = chromeSlots,
        candlelight = controller.themeState.theme.toCandlelightParams(),
        textStyle = textStyle,
        headerPadding = headerPadding,
        footerPadding = footerPadding,
        dividerSpec = dividerSpec,
        topSafePx = topSafeDp.dp,
        bottomSafePx = bottomSafeDp.dp,
        footnote = footnoteRoute,
        linkRoute = linkRoute,
        aloudRoute = aloudRoute,
        gallery = galleryRoute,
    )

    // 外链自确认弹窗：系统确认页不可用时由壳内承担"先确认再跳"，语义与旧面一致（读者点过才跳）。
    // 确认后若确实没有可承接的浏览器，出提示而不是静默失败。
    pendingExternalUrl.value?.let { pendingUrl ->
        InkExternalConfirmDialog(
            url = pendingUrl,
            onConfirm = {
                pendingExternalUrl.value = null
                val direct = Intent(Intent.ACTION_VIEW, Uri.parse(pendingUrl))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (direct.resolveActivity(context.packageManager) == null) {
                    Toast.makeText(context, "没有可打开该链接的应用", Toast.LENGTH_SHORT).show()
                } else {
                    context.startActivity(direct)
                }
            },
            onDismiss = { pendingExternalUrl.value = null },
        )
    }
}

/**
 * 外链自确认弹窗（确认页不可用时的等价载体）。
 *
 * 只做两件事：展示待打开地址、给出「取消 / 打开」二选一。确认后由调用方决定如何跳转，
 * 本弹窗不持有跳转逻辑，也不改任何配置。
 */
@Composable
private fun InkExternalConfirmDialog(
    url: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("打开外部链接") },
        text = { Text(url) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("打开") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

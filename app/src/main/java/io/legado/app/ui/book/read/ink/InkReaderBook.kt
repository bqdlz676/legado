package io.legado.app.ui.book.read.ink

import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.legado.app.R
import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.bubble.BubbleCandidate
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.core.text.layout.footnote.PlacedNote
import io.legado.app.ui.association.OpenUrlConfirmActivity
import io.legado.app.ui.book.read.page.entities.column.ImageColumn
import io.legado.app.ui.book.read.page.entities.column.TextHtmlColumn
import io.legado.app.ui.book.read.page.provider.ChapterNoteBridge
import io.legado.app.ui.book.read.vertical.verticalBodyText
import io.legado.app.utils.NetworkUtils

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
 * 不变式（归位口径，B4-05 / B4-06）：
 *  - 本件只做装配，不复制控制器的引擎编排 / 缓存 / 裁决逻辑；控制器经 [controller] 槽位
 *    注入，缺省由 [rememberInkReadController] 随 Composition 记住单例，宿主可自定义接管；
 *  - 动作 / 候选回调缺省实现保留：[onBubbleAction] 缺省走 [InkActionDispatcher.dispatch]
 *    单一出口，[onCandidateSelect] 缺省走控制器整词解析重查；
 *  - 空正文 / 空章节由引擎与渲染层兜底，本层不造第二份章文本 / 进度 / 样式状态（R5）；
 *  - Context 只在本 Composable 作用域经 `LocalContext` 读取交分发器，不向控制器外的
 *    全局对象回传 Activity。
 *
 * 视觉口径（换肤收口）：本件纯装配，不自绘根容器 / 顶栏 / 三态纸面；纸底、栏面、
 * 文字与金饰颜色全部下游 [InkReaderShell] 及其内部件承接。气泡 / 脚注浮层归各自
 * 内部件收口，不在本换肤单内顺手动；本件不新增硬编码色值 / 裸 dp。
 *
 * @param onBubbleAction 气泡动作回调；缺省走 [InkActionDispatcher] 分发到地图 / 人物 /
 *                       纪年 / 关系页。宿主需要自定义接管时传入自己的实现。
 * @param onCandidateSelect 候选切换：候选条目回传宿主，由控制器走整词解析重查回填。
 * @param onFallback 兜底入口回调（"web" 联网 / "notebook" 生字本）；缺省为空操作。
 * @param onSelectionHostReady 选区宿主就绪回调：组合内构造 [InkSelectionHost] 后回传宿主，
 *                       由 Activity 写入控制器 `selectionHost`；缺省为 null（不接选区链）。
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
    onSelectionHostReady: ((InkSelectionHost) -> Unit)? = null,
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

    // 选区宿主（N05 接线件）：随控制器记住唯一实例。页源回读引擎自绘 View 当前页；
    // 章 / 高亮列表走 ReadBook 既有默认口径；appContext 取 applicationContext，避免持有 Activity。
    val selectionHost = remember(controller) {
        InkSelectionHost(
            pageProvider = { controller.pageView.page },
            appContext = context.applicationContext,
        )
    }

    // 实例就绪后回传 Activity 侧控制器（controller.selectionHost）；只触发一次，
    // Composition 随控制器键重建时再回传一次，不另存第二份选区真值。
    LaunchedEffect(selectionHost) {
        onSelectionHostReady?.invoke(selectionHost)
    }

    // 控制器随 Composition 挂载后从 ReadBook 回源当前章 / 页；
    // 后续章 / 页变化由 ReadBook 回调触发控制器再同步，本效应不另存章文本镜像。
    LaunchedEffect(controller) {
        controller.syncChapterFromReadBook()
    }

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
        val chapterText = chapter.getContent()
        footnoteRoute.onChapterSettled(chapterText)
        // 引擎页脚排布条目（ChapterNoteBridge.entriesOf）并入登记表：登记表同 id 后登记覆盖先登记，
        // 故桥条目在前、文本抽取条目在后，同 id 以抽取条目为准；注文缺失条目保留标号，面板回落只显标号不造空框。
        val bridgeEntries = runCatching {
            val refs = ChapterNoteBridge.refsOf(chapterText)
            ChapterNoteBridge.entriesOf(
                refs.map { PlacedNote(ref = it, rows = 0, oversize = false) },
            )
        }.getOrDefault(emptyList())
        controller.registerFootnotes(bridgeEntries + footnoteRoute.index.entries)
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

    // 链接路由（B1–B4）：端口回源 ReadBook / 控制器；Android 依赖（Intent / Toast）只留在本层。
    val linkRoute = remember(controller, footnoteRoute) {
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

                        InkExternalOpenCore.Mode.SelfConfirm -> {
                            // 系统确认宿主不可用：壳内自绘确认载体未在本层装配（缺口交 shell / Activity 域单）。
                            // 按 InkExternalOpenCore 契约，确认缺位时不直跳浏览器，回交路由出兜底提示。
                            showMessage(InkLinkOpenCore.MSG_EXTERNAL_FAILED)
                            false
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


    // N-022：离线三输入从既有单源现读——在线态取 NetworkUtils，缓存页数 / 失败信号取 ReadBook，
    // 纯裁决交 InkOfflineFallback；本层不存第二份章 / 页 / 错误状态镜像。
    val offlineOutcome = remember(controller.pageTick, controller.chromeSegments) {
        val online = runCatching { NetworkUtils.isAvailable() }.getOrDefault(true)
        InkOfflineFallback.evaluate(
            online = online,
            chapter = ReadBook.curTextChapter,
            failCount = ReadBook.downloadFailChapters[ReadBook.durChapterIndex] ?: 0,
            msg = ReadBook.msg,
        )
    }

    // N-003：横排正文空态——竖排不进本层；章已就绪但正文全空白才出 BODY 文案，章未就绪留给文字面等待态。
    val bodyEmptyHint = remember(
        controller.pageTick,
        controller.chromeSegments,
        controller.modeState.isHorizontal,
    ) {
        if (!controller.modeState.isHorizontal) return@remember null
        val chapter = ReadBook.curTextChapter ?: return@remember null
        if (chapter.verticalBodyText().isBlank()) {
            HorizontalEmptyStates.hintFor(HorizontalEmptyStates.Slot.BODY)
        } else {
            null
        }
    }

    // 三路空态互斥裁决：离线无缓存 > 横排正文空 > 通用边界 > 就绪；纯函数收口，
    // 壳层只渲染胜出的一路，不在壳内各写一份判空叠层。
    val emptySlot = remember(controller.pageTick, controller.chromeSegments, offlineOutcome, bodyEmptyHint) {
        InkEmptySlotArbitrator.decide(
            offlineOutcome = offlineOutcome,
            bodyHint = bodyEmptyHint,
            pageState = controller.textPageState(),
        )
    }

    // 离线重试：走控制器既有进章通道重载当前章 / 章内位置，不另造重载回路。
    val onOfflineRetry: () -> Unit = {
        controller.openChapter(ReadBook.durChapterIndex, ReadBook.durChapterPos)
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
        chromeSegments = controller.chromeSegments,
        candlelight = controller.themeState.theme.toCandlelightParams(),
        offlineOutcome = offlineOutcome,
        onOfflineRetry = onOfflineRetry,
        emptySlot = emptySlot,
    )

    // 脚注正文浮层宿主（X43 接线二）：点上标后在正文页直接可见，不依赖阅读设置半屏；
    // 有跨页回跳目标时按钮为「返回正文」，无目标为「关闭」；注文内二次引用转交路由开对应注。
    InkFootnoteOverlay(
        state = controller.footnoteState.state,
        onClose = { controller.closeFootnote() },
        onBack = footnoteRoute.backTarget?.let { { footnoteRoute.back() } },
        onRef = { id -> footnoteRoute.openById(id) },
    )
}

package io.legado.app.ui.book.read.ink

import android.os.Bundle
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.page.ReaderDetailKind
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import io.legado.app.ui.components.ReaderSnapshot

/**
 * 点字详情半屏宿主接线件（B1；Q-832 自 [InkReadActivity] 抽出，控单文件 ≤600 行）。
 *
 * 〔职责边界〕
 * 本类只做「Activity 窗口 ↔ [ReaderSheetState] ↔ [ReaderSheetOverlay]」的挂载 / 开合收口：
 * 覆盖层 View 生命周期、入口闸、只读快照采集、链接回调占位。排版引擎、滚动位置、
 * 选中 / 下划线集合一律不触碰；快照字段口径见 [captureReaderSnapshot]。
 *
 * 〔不变式〕
 * 1. [state] 是纯状态层，不持 Activity / Context；本类是唯一持有宿主 Activity 接线引用的
 *    宿主件，[release] 后移除 View 挂载、断开 setContent 闭包，不向全局单例 / object 回传宿主。
 * 2. [attachReaderSheetOverlay] 幂等：重复调用只挂一层 ComposeView；[release] 后本实例随宿主销毁，不再复用。
 * 3. 快照采集全程只读 [ReadBook] 真值，不回写阅读位置 / 选中 / 下划线状态。
 */
class ReaderSheetHost(
    private val activity: AppCompatActivity,
) {

    /** 点字详情半屏状态持有者：请求 / 开合前后快照 / 两段式离场收口在此，纯状态层不持宿主。 */
    val state: ReaderSheetState = ReaderSheetState()

    /** 覆盖层宿主 View；null = 尚未挂载；[release] 后置 null，幂等判据凭此位。 */
    private var sheetHost: ComposeView? = null

    /**
     * 打开入口（`ContentTextView.CallBack.openReaderSheet` 唯一出口）。
     *
     * 入口闸同老壳 `ReadBookActivity:1616` 口径：半屏在场（[ReaderSheetState.isOpen]）或
     * 离场动画中（[ReaderSheetState.isExiting]）直接 return，不重复采快照、不叠第二层；
     * 状态层 `open` 另有 isOpen / exitGate 兜底闸。
     *
     * 三种竞态处置：
     *  - 同一 Activity 多次 open：首份请求与弹起前快照由 B20 守卫锁定，后续请求被拒收，不切换内容；
     *  - 双击连点：`open` 同步置位 request，第二击在同一帧读到 `isOpen=true` 早退；状态层闸双保险；
     *  - 旋转重建：新 Activity 持全新 Host / State（request=null），旧实例 [release] 摘层收口，
     *    不残留弹层；在场请求经 [saveRestoreState] / [restoreStateFromBundle] 随
     *    savedInstanceState 回灌（Q-838），基线以恢复态只读快照为准。
     */
    fun open(request: ReaderDetailRequest) {
        if (state.isOpen || state.isExiting) return
        state.open(request, captureReaderSnapshot())
    }

    /**
     * 挂载点字详情 Compose 覆盖层。覆盖层自身不画背景：InkHalfSheet 以 dialog 模式
     * 起独立窗口承载遮罩与 Sheet，宿主阅读页不被重排、不被重算 layout（切片-11 §5.4）。
     * 幂等保护：[sheetHost] 已挂载则直接返回，重复进入 onCreate 路径不叠第二层。
     */
    fun attachReaderSheetOverlay() {
        if (sheetHost != null) return
        val sheetView = ComposeView(activity).apply {
            setContent {
                ReaderSheetOverlay(
                    state = state,
                    onDismiss = { state.dismiss(captureReaderSnapshot()) },
                    onLinkSelected = ::handleLink,
                )
            }
        }
        activity.window.addContentView(
            sheetView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        sheetHost = sheetView
    }

    /**
     * 摘层收口：先把宿主 ComposeView 从 Window 移除并置 null，打断其 setContent 闭包对
     * 宿主 Activity 的持有；再收口状态持有者（离场闸回落 REMOVED、请求置空）。
     * 重复调用幂等；release 后不再 [attachReaderSheetOverlay]。
     */
    fun release() {
        // 摘层走 View 自身父容器：Window 本身没有 removeView（只有 addContentView / setContentView），
        // 硬写 window.removeView 会在编译期报「Unresolved reference」，且 addContentView 挂到的是
        // Window 的 decorView 下，从 parent 移除与加入端同源，不会摘错层。
        sheetHost?.let { view -> (view.parent as? ViewGroup)?.removeView(view) }
        sheetHost = null
        state.releaseOnHostDestroy()
    }

    /**
     * 重建前把在场请求逐字段落进 Bundle（Q-838 方案 A：Bundle 桥接收口在宿主接线件；
     * 纯状态层 [ReaderSheetState] 不引入 Android 类型，保持普通 JVM 可测）。
     *
     * 〔落盘口径〕
     * 1. 只存 OPEN 在场段：离场段（EXITING）保留请求属两段式动画瞬态，重建后不恢复、不留残影；
     *    未开态不落任何键。
     * 2. 逐字段搬运纯数据，不序列化整个 [ReaderDetailRequest]：该 data class 未实现 Parcelable，
     *    整体 putParcelable 无可用实现；可空字段缺失时由恢复侧按缺省值兜底。
     * 3. 落盘只读请求负载，不回写阅读位置 / 选中 / 下划线；快照基线不随本路径搬运
     *    （恢复侧以恢复当下只读快照作为新基线，理由见 [restoreStateFromBundle]）。
     */
    fun saveRestoreState(outState: Bundle) {
        val request = state.request ?: return
        outState.putString("$STATE_PREFIX.kind", request.kind.name)
        outState.putString("$STATE_PREFIX.token", request.token)
        outState.putString("$STATE_PREFIX.personId", request.personId)
        outState.putString("$STATE_PREFIX.bookId", request.bookId)
        outState.putString("$STATE_PREFIX.chapterId", request.chapterId)
        request.year?.let { outState.putInt("$STATE_PREFIX.year", it) }
        outState.putString("$STATE_PREFIX.excerpt", request.excerpt)
        outState.putString("$STATE_PREFIX.detail", request.detail)
        outState.putString("$STATE_PREFIX.source", request.source)
        if (request.placeOthers.isNotEmpty()) {
            outState.putStringArrayList("$STATE_PREFIX.placeOthers", ArrayList(request.placeOthers))
        }
        // 待考入口纯数据字段逐字段搬运；可空字段缺失时恢复侧按缺省值兜底。
        outState.putString("$STATE_PREFIX.ledgerId", request.ledgerId)
        outState.putString("$STATE_PREFIX.terminalState", request.terminalState)
        outState.putString("$STATE_PREFIX.missingFields", request.missingFields)
        outState.putString("$STATE_PREFIX.triedSources", request.triedSources)
        outState.putString("$STATE_PREFIX.nextSources", request.nextSources)
        outState.putString("$STATE_PREFIX.note", request.note)
        outState.putString("$STATE_PREFIX.lastAttempt", request.lastAttempt)
        outState.putString("$STATE_PREFIX.status", request.status)
        request.attempts?.let { outState.putInt("$STATE_PREFIX.attempts", it) }
    }

    /**
     * 配置变更 / 重建后从 Bundle 回灌在场请求（Q-838）。任一闸不命中即静默不恢复，不抛异常。
     *
     * 〔校验闸〕
     * 1. 字段损坏：`kind` 无法解析回 [ReaderDetailKind]、或 `token` 空白 → 静默放弃；
     *    全新实例本就未开，不清态、不崩。
     * 2. 换书闸：落盘请求 `bookId` 必须等于当前 [ReadBook.book] 的 bookUrl；当前书为空、
     *    落盘 bookId 缺失或两侧不一致 → 放弃恢复并经 [ReaderSheetState.releaseOnHostDestroy]
     *    清态，不显示别书的 Sheet。
     *
     * 〔基线口径〕不重采弹起前快照：重建前那份基线随旧实例销毁，恢复时以恢复当下 ReadBook
     * 真值采一次只读快照作为新基线；§5.4 后续关闭比对以恢复态为准。阅读位置 / 滚动 / 下划线
     * 由 ReadBook 自身持久化恢复，本路径全程只读不回写。
     *
     * 〔幂等与动画〕全新宿主实例状态初始未开；既有 [ReaderSheetState.open] 闸（isOpen /
     * isExiting / 代次 / B20 守卫）拒收重复请求，多次旋转不叠第二层。恢复直接进 OPEN 在场态，
     * 覆盖层 Animatable 初值随 visible=true 取 1f，首组合不跑入场 animateTo；不触发重复查询，
     * 内容装配仍走既有 Overlay 链路。
     */
    fun restoreStateFromBundle(bundle: Bundle?) {
        bundle ?: return
        val kindName = bundle.getString("$STATE_PREFIX.kind") ?: return
        val kind = runCatching { ReaderDetailKind.valueOf(kindName) }.getOrNull() ?: return
        val token = bundle.getString("$STATE_PREFIX.token")?.takeIf { it.isNotBlank() } ?: return
        val savedBookId = bundle.getString("$STATE_PREFIX.bookId")
        val currentBookUrl = ReadBook.book?.bookUrl
        // 换书闸：当前书锚点缺失 / 落盘 bookId 缺失 / 两侧不一致，任一命中放弃恢复并清态。
        if (currentBookUrl.isNullOrBlank() || savedBookId.isNullOrBlank() || savedBookId != currentBookUrl) {
            state.releaseOnHostDestroy()
            return
        }
        val request = ReaderDetailRequest(
            kind = kind,
            token = token,
            year = if (bundle.containsKey("$STATE_PREFIX.year")) {
                bundle.getInt("$STATE_PREFIX.year")
            } else {
                null
            },
            excerpt = bundle.getString("$STATE_PREFIX.excerpt").orEmpty(),
            detail = bundle.getString("$STATE_PREFIX.detail").orEmpty(),
            source = bundle.getString("$STATE_PREFIX.source").orEmpty(),
            placeOthers = bundle.getStringArrayList("$STATE_PREFIX.placeOthers").orEmpty(),
            personId = bundle.getString("$STATE_PREFIX.personId"),
            bookId = savedBookId,
            chapterId = bundle.getString("$STATE_PREFIX.chapterId"),
            ledgerId = bundle.getString("$STATE_PREFIX.ledgerId"),
            terminalState = bundle.getString("$STATE_PREFIX.terminalState"),
            missingFields = bundle.getString("$STATE_PREFIX.missingFields"),
            triedSources = bundle.getString("$STATE_PREFIX.triedSources"),
            nextSources = bundle.getString("$STATE_PREFIX.nextSources"),
            note = bundle.getString("$STATE_PREFIX.note"),
            lastAttempt = bundle.getString("$STATE_PREFIX.lastAttempt"),
            status = bundle.getString("$STATE_PREFIX.status"),
            attempts = if (bundle.containsKey("$STATE_PREFIX.attempts")) {
                bundle.getInt("$STATE_PREFIX.attempts")
            } else {
                null
            },
        )
        // 代次：全新实例默认活进程代次（LIVE_GENERATION=1），回灌请求经既有 open 闸放行；
        // 基线取恢复当下只读快照，不回采旧弹起前快照。
        state.open(request, captureReaderSnapshot())
    }

    /**
     * Sheet 非人物链接 query 回调（纪年 / 字词 / 地名三类候选行；`person:` 前缀人物链接
     * 已在 Overlay 本地 `handleSheetLink` 走 switchPerson 拦截，不会到达本回调）。
     *
     * 现状留空，不静默丢弃也不假装接上：ink 阅读壳尚无「按 query 跳正文定位」通道——
     * 壳内搜索仅存在于内容编辑面板的本地草稿文本（`InkContentEditState.searchQuery`，
     * 搜的是草稿不是阅读正文）；老壳正文定位链路（`navigateToSearch` / `skipToSearch` /
     * `jumpToPosition`，ReadBookActivity:3099-3172）绑定旧横排 ViewModel 搜索结果模型与
     * 旧 ReadView 手势通道，不在本单移植域。query 暂不外跳，待正文搜索定位通道接线单接入后回填。
     */
    private fun handleLink(link: String) {
        // 占位留空：理由见上 KDoc；本函数不读 link、不做跳转，空实现可 grep 回源。
    }

    /**
     * 采集当前阅读页只读快照：章序号 / 段内偏移 / 滚动位置 / 下划线可见性 / 已选段集合。
     * 采集全程只读，不回写任何阅读状态；字段来源口径：
     *  - chapterIndex：[ReadBook.durChapterIndex]，章序号真值（同老壳 :1652）。
     *  - segmentOffset：[ReadBook.durChapterPos]，章内字符偏移真值（同老壳 :1653）。
     *  - scrollPosition：竖排壳为整页翻页模型，[VerticalPageView] 无连续滚动容器 / scrollY；
     *    取最近真值 [ReadBook.durPageIndex]（当前页序号，单位为页序号而非像素），前后两次同口径。
     *  - underlineVisible：沿用老壳 :1655 口径，按当前书是否存有高亮记录判定；竖排渲染层
     *    尚未绘制高亮（B4-08~B4-10 剥桩批次），此处只冻结存储口径，开合前后一致即可逐字段比对。
     *  - selectedSegments：竖排壳无独立选中段模型（选区通道未接入，控制器 isTextSelected 恒 false），
     *    置空集；待选区接入后补齐。
     */
    private fun captureReaderSnapshot(): ReaderSnapshot {
        val bookUrl = ReadBook.book?.bookUrl.orEmpty()
        return ReaderSnapshot(
            chapterIndex = ReadBook.durChapterIndex,
            segmentOffset = ReadBook.durChapterPos,
            scrollPosition = ReadBook.durPageIndex,
            underlineVisible = ReadBook.highlights.any { it.bookUrl == bookUrl },
            selectedSegments = emptySet(),
        )
    }

    companion object {
        /** 重建恢复 Bundle 键前缀，隔离宿主其它状态槽（与 Activity 的 STATE_EDIT_PANEL 同口径）。 */
        private const val STATE_PREFIX = "readerSheetRequest"
    }
}

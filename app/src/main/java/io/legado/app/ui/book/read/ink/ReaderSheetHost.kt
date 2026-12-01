package io.legado.app.ui.book.read.ink

import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import io.legado.app.model.ReadBook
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
     *    不残留弹层；基线跨重建恢复槽位（`saveSnapshotBaseline` / `restoreAfterRecreation`）
     *    本单未桥接，口径同老壳，留后续单接线。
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
}

package io.legado.app.ui.config.preview

import io.legado.app.core.host.bookcardgrid.BookCardGridHost
import io.legado.app.core.host.bookcardgrid.BookCardGridStats
import io.legado.app.core.host.bookcardgrid.CardItem
import io.legado.app.core.host.bookcardgrid.CardSize
import io.legado.app.core.host.bookcardgrid.GridEvent
import io.legado.app.core.host.bookcardgrid.GridMark
import io.legado.app.core.host.bookcardgrid.GridStage

/**
 * 书卡 / 网格布局规格面板桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把预览面板选的档位与宽度（dp）翻译成 core `bookcardgrid` 事件；列数推导、
 *    行数 ceil(条目 / 列数)、进度钳制、空标题 / 空作者兜底规则全部留在 [BookCardGridHost]，本桥不复制。
 *  - [View.appNote] 留存 app 既有书架卡片口径说明，并排展示；本面板不改既有书架卡片链路。
 *
 * 持有方式：Host 为桥内部私有字段，构造缝可在测试替换；事件单向流进 [host.dispatch]，
 * 快照经只读访问器回读，面板不直接改 Host 内部表。
 */
class ShelfGridSpecPreviewBridge(
    private val host: BookCardGridHost = BookCardGridHost(),
) {

    /**
     * 一帧网格规格对照视图（app 上屏模型，纯数据）。
     *
     * @param spanCount 推导列数；按宽度与档位等比缩放，最少 2 列。
     * @param layoutRows 推导行数 = ceil(条目数 / 列数)。
     * @param itemCount 当前条目数。
     * @param size 当前卡片档位。
     * @param stage core 显式四态。
     * @param lastMark 最近一次事件处置标记。
     * @param reason Failed 态人读原因；常规态为 null。
     * @param stats Host 累计统计只读快照。
     * @param sampleTitles 经 core 兜底文案解析后的上屏标题序列。
     * @param appNote app 既有书架卡片口径说明（对照侧，不改既有链路）。
     */
    data class View(
        val spanCount: Int,
        val layoutRows: Int,
        val itemCount: Int,
        val size: CardSize,
        val stage: GridStage,
        val lastMark: GridMark,
        val reason: String?,
        val stats: BookCardGridStats,
        val sampleTitles: List<String>,
        val appNote: String,
    )

    /** 按档位 [size] 与宽度 [widthDp]（dp）重算列数 / 行数；宽度 ≤0 由 core 拒收并保留旧列数。 */
    fun applySpec(items: List<CardItem>, size: CardSize, widthDp: Int): View {
        host.dispatch(GridEvent.DataReady(items))
        host.dispatch(GridEvent.SetSize(size))
        host.dispatch(GridEvent.Resize(widthDp))
        return snapshot()
    }

    /** 复位到初始快照；累计统计不清零（core 口径）。 */
    fun reset(): View {
        host.dispatch(GridEvent.Reset)
        return snapshot()
    }

    /** 数据缺失：保留已有项，落 Failed 终端态（core 口径）。 */
    fun dataMissing(reason: String): View {
        host.dispatch(GridEvent.DataMissing(reason))
        return snapshot()
    }

    /** 当前对照视图只读快照。 */
    fun snapshot(): View {
        val state = host.state
        return View(
            spanCount = state.spanCount,
            layoutRows = state.layoutRows,
            itemCount = state.items.size,
            size = state.size,
            stage = host.stage,
            lastMark = host.lastMark,
            reason = host.reason,
            stats = host.stats,
            sampleTitles = state.items.map { host.displayTitle(it) },
            appNote = APP_NOTE,
        )
    }

    private companion object {
        const val APP_NOTE = "app 既有口径：封面占位 / 作者兜底由书架卡片与缩略图加载链路各自处理；" +
            "core 口径：档位基准列数 COMPACT 4 / NORMAL 3 / LARGE 2 @360dp，宽度等比缩放取整、最少 2 列，" +
            "进度钳到 0..100，标题空落「未知书名」、作者空落「佚名」，行数 = ceil(条目 / 列数)。"
    }
}

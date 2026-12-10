package io.legado.app.ui.config.preview

import io.legado.app.core.host.searchfacet.FacetBucket
import io.legado.app.core.host.searchfacet.FacetEvent
import io.legado.app.core.host.searchfacet.FacetItem
import io.legado.app.core.host.searchfacet.FacetMark
import io.legado.app.core.host.searchfacet.FacetResult
import io.legado.app.core.host.searchfacet.FacetStage
import io.legado.app.core.host.searchfacet.SearchfacetHost
import io.legado.app.core.host.searchfacet.SearchfacetStats

/**
 * 搜索分面统计预览桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把面板草稿行翻译成 core `searchfacet` 事件；三档桶分组、计数、整数百分比四舍五入、
 *    空白标签 / 缺失年份归「未知」等规则全部留在 [SearchfacetHost]，本桥不复制第二份分面规则。
 *  - 面板只做对照展示，不接入既有搜索结果列表；不替换 app 既有结果分组口径。
 */
class FacetPreviewBridge(
    private val host: SearchfacetHost = SearchfacetHost(),
) {

    /** 最近一帧对照视图；初始为 core 空载 Empty 态。 */
    private var view: FacetPreviewView = emptyView()

    /** 投递条目清单并按 core 口径统计三档分面，生成当前汇总快照。 */
    fun submit(items: List<FacetItem>): FacetPreviewView {
        host.accept(FacetEvent.DataReady(items))
        val result: FacetResult = host.accept(FacetEvent.Compile)
        view = result.toView()
        return view
    }

    /** 复位：清空条目与汇总；累计统计不清零（core 口径，Reset 只清条目/汇总，不动 recorder）。 */
    fun reset(): FacetPreviewView {
        host.accept(FacetEvent.Reset)
        view = emptyView().copy(stats = host.stats())
        return view
    }

    /** 当前汇总只读快照。 */
    fun snapshot(): FacetPreviewView = view

    private fun FacetResult.toView(): FacetPreviewView {
        val summary = summary
        return FacetPreviewView(
            total = summary.total,
            sources = summary.sources,
            categories = summary.categories,
            years = summary.years,
            stage = host.stage(),
            mark = mark,
            reason = reason,
            stats = host.stats(),
        )
    }

    private fun emptyView(): FacetPreviewView = FacetPreviewView(
        total = 0,
        sources = emptyList(),
        categories = emptyList(),
        years = emptyList(),
        stage = FacetStage.Empty,
        mark = FacetMark.Ok,
        reason = null,
        stats = SearchfacetStats.Empty,
    )

    companion object {

        /** 面板示例条目：覆盖双来源 / 双分类 / 缺失年份归未知。 */
        val sampleItems: List<FacetItem> = listOf(
            FacetItem("a", "源A", "小说", 2020),
            FacetItem("b", "源A", "小说", 2020),
            FacetItem("c", "源B", "散文", null),
        )

        /**
         * 草稿解析：每行 `书id,来源,分类,年份(可空)`；中英文逗号均分隔。
         * 字段不足三段、书 id 留空的行不进入 core（本地解析失败不落 Host）；
         * 年份留空或非整数按缺失处理（归「未知」桶）。
         */
        fun parseItems(raw: String): List<FacetItem> {
            val items = mutableListOf<FacetItem>()
            for (line in raw.lines()) {
                val parts = line.trim().split(Regex("[,，]"))
                if (parts.size < 3) continue
                val bookId = parts[0].trim()
                val source = parts[1].trim()
                val category = parts[2].trim()
                if (bookId.isBlank()) continue
                val year = if (parts.size >= 4) parts[3].trim().toIntOrNull() else null
                items.add(FacetItem(bookId, source, category, year))
            }
            return items
        }
    }
}

/**
 * 一帧分面统计对照视图（app 上屏模型，纯数据）。
 *
 * @property total 有效条目总数。
 * @property sources 书源桶（标签 / 计数 / 整数百分比）。
 * @property categories 分类桶。
 * @property years 年份桶；缺失年份归「未知」。
 * @property stage core 显式四态。
 * @property mark core 判定标记。
 * @property reason 空态 / 非法态的人读原因；常规态为 null。
 * @property stats core 累计统计只读快照。
 */
data class FacetPreviewView(
    val total: Int,
    val sources: List<FacetBucket>,
    val categories: List<FacetBucket>,
    val years: List<FacetBucket>,
    val stage: FacetStage,
    val mark: FacetMark,
    val reason: String?,
    val stats: SearchfacetStats,
)

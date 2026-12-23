package io.legado.app.ui.config.preview

import io.legado.app.core.host.searchrecall.RecallEvent
import io.legado.app.core.host.searchrecall.RecallField
import io.legado.app.core.host.searchrecall.RecallHit
import io.legado.app.core.host.searchrecall.RecallMark
import io.legado.app.core.host.searchrecall.RecallResult
import io.legado.app.core.host.searchrecall.RecallStage
import io.legado.app.core.host.searchrecall.SearchrecallHost
import io.legado.app.core.host.searchrecall.SearchrecallStats

/**
 * 多源召回排序预览桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把面板草稿行翻译成 core `searchrecall` 事件；档位加权（标题 3 / 作者 2 / 正文 1）、
 *    同分先比来源数再按书 id 升序等排序规则全部留在 [SearchrecallHost]，本桥不复制第二份排序。
 *  - 面板只做对照展示，不接入既有搜索结果流；不替换 app 既有 `SearchMatcher` 排序口径。
 */
class RecallPreviewBridge(
    private val host: SearchrecallHost = SearchrecallHost(),
) {

    /** 最近一帧对照视图；初始为 core 空载 Empty 态。 */
    private var view: RecallPreviewView = emptyView()

    /** 投递命中清单并按 core 档位权重排序，生成当前榜单快照。 */
    fun submit(hits: List<RecallHit>): RecallPreviewView {
        host.accept(RecallEvent.DataReady(hits))
        val result: RecallResult = host.accept(RecallEvent.Compile)
        view = result.toView()
        return view
    }

    /** 复位：清空命中与榜单；累计统计不清零（core 口径，Reset 只清命中/榜单，不动 recorder）。 */
    fun reset(): RecallPreviewView {
        host.accept(RecallEvent.Reset)
        view = emptyView().copy(stats = host.stats())
        return view
    }

    /** 当前榜单只读快照。 */
    fun snapshot(): RecallPreviewView = view

    private fun RecallResult.toView(): RecallPreviewView {
        val ranking = ranking
        return RecallPreviewView(
            ids = ranking.ids,
            scores = ranking.scores,
            sources = ranking.sources,
            stage = host.stage(),
            mark = mark,
            reason = reason,
            stats = host.stats(),
        )
    }

    private fun emptyView(): RecallPreviewView = RecallPreviewView(
        ids = emptyList(),
        scores = emptyMap(),
        sources = emptyMap(),
        stage = RecallStage.Empty,
        mark = RecallMark.Ok,
        reason = null,
        stats = SearchrecallStats.Empty,
    )

    companion object {

        /** 面板示例命中：跨档位 / 跨来源，覆盖同分破平。 */
        val sampleHits: List<RecallHit> = listOf(
            RecallHit("红楼梦", RecallField.Title, "源A"),
            RecallHit("红楼梦", RecallField.Author, "源B"),
            RecallHit("三国演", RecallField.Body, "源A"),
            RecallHit("水浒", RecallField.Title, "源C"),
        )

        /**
         * 草稿解析：每行 `书id,档位(title/author/body),来源`；中英文逗号均分隔。
         * 字段不足三段、书 id 或来源留空的行不进入 core（本地解析失败不落 Host）；
         * 档位词面未识别按正文档处理。
         */
        fun parseHits(raw: String): List<RecallHit> {
            val hits = mutableListOf<RecallHit>()
            for (line in raw.lines()) {
                val parts = line.trim().split(Regex("[,，]"))
                if (parts.size < 3) continue
                val bookId = parts[0].trim()
                val fieldToken = parts[1].trim().lowercase()
                val source = parts[2].trim()
                if (bookId.isBlank() || source.isBlank()) continue
                hits.add(RecallHit(bookId, fieldOf(fieldToken), source))
            }
            return hits
        }

        private fun fieldOf(token: String): RecallField = when (token) {
            "title" -> RecallField.Title
            "author" -> RecallField.Author
            else -> RecallField.Body
        }
    }
}

/**
 * 一帧召回排序对照视图（app 上屏模型，纯数据）。
 *
 * @property ids core 榜单书 id 有序序列。
 * @property scores 每条书 id 的档位加权得分（core 口径）。
 * @property sources 每条书 id 去重来源条数。
 * @property stage core 显式四态。
 * @property mark core 判定标记。
 * @property reason 空态 / 非法态的人读原因；常规态为 null。
 * @property stats core 累计统计只读快照。
 */
data class RecallPreviewView(
    val ids: List<String>,
    val scores: Map<String, Int>,
    val sources: Map<String, Int>,
    val stage: RecallStage,
    val mark: RecallMark,
    val reason: String?,
    val stats: SearchrecallStats,
)

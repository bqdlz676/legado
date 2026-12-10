package io.legado.app.core.index

/**
 * 名物索引「条目互引关系建立 + 反向链接汇总 + 悬空引用与环引用标注」状态机的条目模型、
 * 裁决 sealed、处理事件与集中阈值（纯 JVM 内核件，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定一批已知条目名与一批「源条目 → 目标条目」引用（带出现章节下标），
 * 「归一后匹配目标 / 目标不存在进悬空清单不丢边 / 自引与互指成环标注环路径但保留边 /
 * 反向链接按目标聚合且按章节升序 / 边数超限截断 / 源或目标为空拒绝」都是封闭规则判定；
 * 本件不做分词、不读时钟、不读全局状态、不持有视图状态，也不引用平台包与视觉层包
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。引用持久化与索引页渲染归接线层，
 * 本件只出结论快照与事件留痕。
 *
 * 〔与同包既有件的分工〕
 * - WB15 `IndexDedupState` / `IndexDeduper` 管「同名条目去重」：逐条候选对照登记表裁决接纳。
 * - WB39 `IndexAliasState` / `IndexAliasMerger` 管「别名归并到主条目 + 别名链环路」。
 * - 本件管「条目与条目之间的互引边」：边来自正文引用而非别名表，悬空目标是「索引里查无此条」，
 *   与别名双主冲突不是同一失败面；两套结构由接线层各自挂载，互不持有对方状态。
 *
 * 〔边界口径，冻结在本件常量处〕
 * - 比较口径：源名与目标名先裁首尾空白、压连续空白、ASCII 大小写折叠，归一后再比相等；
 *   归一规则见 [CrossRefBuilder.normalize]。
 * - 悬空：目标归一后在已知条目表中查无匹配 → 进悬空清单并列具体条目，边不静默丢弃。
 * - 环引用：自引（A→A）或互指成环（A→B→A、A→B→C→A）→ 标注首尾相接的环路径，边保留不剔除。
 * - 残缺输入一律落封闭 sealed 分支并带原因码；禁 `null` 兜底、禁静默替选、禁空白态。
 */
object CrossRefState {

    /**
     * 保留引用边数上限（兜底取值；规格切片无「引用边数上限」逐字条文）。
     *
     * 兜底理由：`docs/规格/功能/00-功能约束.md:28` 与 `docs/落文-规矩总纲.md:109` 的
     * 示例数字（8/120/2000）是灌数模式不是配额，未给引用图边顶；取 2000 对齐该批数据量级，
     * 超出视为引用图串号或跨表混入，截断后在 [CrossRefResult.Capped.dropped] 留痕交人工核对，
     * 不静默丢边也不无限堆图。调参只改本常量与对应单测。
     */
    const val MAX_EDGES: Int = 2000

    /**
     * 一条原始引用（不可变纯数据；构建函数只读它，不就地改字段）。
     *
     * @param source 源条目名原文；归一后为空串则该条落 [RejectReason.EMPTY_SOURCE]。
     * @param target 目标条目名原文；归一后为空串则该条落 [RejectReason.EMPTY_TARGET]。
     * @param chapterIndex 出现章节下标（章节序号，越小越早）；反向链接按它升序排列。
     */
    data class CrossRef(
        val source: String,
        val target: String,
        val chapterIndex: Int,
    )

    /**
     * 悬空引用记录：目标归一后在已知条目表中查无匹配，并列具体条目留痕，边不静默丢弃。
     *
     * @param source 源条目名原文（归一后非空）。
     * @param target 查无匹配的目标条目名原文。
     * @param chapterIndex 出现章节下标。
     */
    data class DanglingRef(
        val source: String,
        val target: String,
        val chapterIndex: Int,
    )

    /**
     * 环路径记录：首尾相接的归一节点序列（末节点回指首节点），自引环为 [A, A]。
     *
     * @param nodes 环上节点归一序列，首尾同名；至少两个元素（自引环两个 A）。
     */
    data class CyclePath(
        val nodes: List<String>,
    )

    /**
     * 反向链接单条出处：被引条目在某章节被某源条目引用一次。
     *
     * @param source 引用方条目名原文（展示形，不改写归一键）。
     * @param chapterIndex 出现章节下标；同一目标下按它升序，同值再按源名字典序。
     */
    data class BacklinkOccurrence(
        val source: String,
        val chapterIndex: Int,
    )

    /**
     * 反向链接聚合：按目标条目归一聚合全部出处，出处按章节升序稳定排列。
     *
     * @param target 被引目标条目名（同归一键首登的原文 trim 形）。
     * @param occurrences 指向本目标的出处清单（章节升序 → 源名字典序升序，精确重复去重）。
     */
    data class Backlink(
        val target: String,
        val occurrences: List<BacklinkOccurrence>,
    )

    /**
     * 拒绝原因码：单条引用整体拒绝必须带本码与说明，禁止只给一句自由文本。
     */
    enum class RejectReason {

        /** 源条目名归一后为空（空串 / 纯空白）。 */
        EMPTY_SOURCE,

        /** 目标条目名归一后为空（空串 / 纯空白）。 */
        EMPTY_TARGET,
    }

    /**
     * 引用处理事件：每条边界判定都发一条事件留痕，供接线层回查与 B 段对账；
     * 事件只记录发生了什么，不携带可被静默吞掉的结论。
     */
    sealed interface CrossRefEvent {

        /** 源名归一为空，该引用未入图；[rawSource] 留原始源名原文。 */
        data class SourceEmpty(val rawSource: String, val rawTarget: String, val chapterIndex: Int) : CrossRefEvent

        /** 目标名归一为空，该引用未入图；[rawTarget] 留原始目标名原文。 */
        data class TargetEmpty(val rawSource: String, val rawTarget: String, val chapterIndex: Int) : CrossRefEvent

        /** 目标 [target] 在已知条目表中查无匹配，进悬空清单，边保留留痕。 */
        data class DanglingDetected(val source: String, val target: String, val chapterIndex: Int) : CrossRefEvent

        /** 检出环引用，[path] 为首尾相接的环路径；环上边保留，不剔除。 */
        data class CycleFound(val path: List<String>) : CrossRefEvent

        /** 引用边超 [MAX_EDGES] 上限，尾部 [dropped] 条被截断丢弃。 */
        data class DroppedByCap(val dropped: Int) : CrossRefEvent
    }

    /**
     * 引用图裁决封闭六态：无引用 / 已建图 / 存在悬空 / 存在环 / 超限截断 / 整体拒绝；
     * 互斥，禁 `null` 兜底。各态都带 [events] 事件留痕，悬空清单与环路径必须显式列出具体条目，
     * 不允许只给计数不给清单。
     */
    sealed interface CrossRefResult {

        /** 本次构建过程发出的全部事件（保序），供接线层回查每条边界判定。 */
        val events: List<CrossRefEvent>

        /**
         * 无引用：入参引用表为空，或全部引用在归一前就被拒绝之外无可建边的情形；
         * 本态不产出边、反向链接与悬空清单。
         */
        data class NoReferences(
            override val events: List<CrossRefEvent>,
        ) : CrossRefResult

        /**
         * 已建图：无悬空、无环、未触上限；[edges] 为稳定排序后的保留边，
         * [edgeCount] 为边数，[orphanCount] 为既无出边也无入边的孤立条目数，
         * [backlinks] 为按目标聚合的反向链接清单。
         */
        data class Built(
            val edges: List<CrossRef>,
            val edgeCount: Int,
            val orphanCount: Int,
            val backlinks: List<Backlink>,
            override val events: List<CrossRefEvent>,
        ) : CrossRefResult

        /**
         * 存在悬空：[dangling] 为查无目标的悬空清单，逐条显式列出；
         * [edges] 为其余已解析保留边，悬空与正常边共存，不整体作废。
         */
        data class Dangling(
            val edges: List<CrossRef>,
            val dangling: List<DanglingRef>,
            val orphanCount: Int,
            val backlinks: List<Backlink>,
            override val events: List<CrossRefEvent>,
        ) : CrossRefResult

        /**
         * 存在环：[cycles] 为检出的环路径清单（首尾相接节点序列）；环上边保留不剔除。
         * [dangling] 为同批检出的悬空清单（无则空表），避免悬空信息被环态吞掉。
         */
        data class Cyclic(
            val edges: List<CrossRef>,
            val cycles: List<CyclePath>,
            val dangling: List<DanglingRef>,
            val orphanCount: Int,
            val backlinks: List<Backlink>,
            override val events: List<CrossRefEvent>,
        ) : CrossRefResult

        /**
         * 超限截断：保留边排序后超 [MAX_EDGES]，[edges] 为前 [MAX_EDGES] 条，
         * [dropped] 为尾部被截断丢弃的边数；[edgeCount] 为保留面计数。
         */
        data class Capped(
            val edges: List<CrossRef>,
            val edgeCount: Int,
            val dropped: Int,
            val orphanCount: Int,
            val backlinks: List<Backlink>,
            override val events: List<CrossRefEvent>,
        ) : CrossRefResult

        /**
         * 整体拒绝：全部引用均因源或目标为空被拒，无任何可建边；[reason] 为原因码，
         * [message] 为可回源的中文说明，[rejectedRefs] 留被拒原始引用便于词典侧回查。
         */
        data class Rejected(
            val reason: RejectReason,
            val message: String,
            val rejectedRefs: List<CrossRef>,
            override val events: List<CrossRefEvent>,
        ) : CrossRefResult
    }
}

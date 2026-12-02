package io.legado.app.core.index

/**
 * 名物索引「别名归并到主条目 + 同主条目下排序 + 交叉别名冲突」状态机的条目模型、
 * 裁决 sealed、处理事件与集中阈值（纯 JVM 内核件，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定一批待入索引的主条目（主名 + 别名清单 + 出现次数 + 章节首现序），
 * 「别名归一后并入主条 / 自并拒绝 / 同一别名指向两个主条进冲突清单 / 别名链成环拒绝 /
 * 超条目上限截断 / 三键稳定排序」都是封闭规则判定；本件不做分词、不读时钟、不读全局状态、
 * 不持有视图状态，也不引用平台包与视觉层包（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。条目持久化与索引页渲染归接线层与展示层，本件只出结论快照与事件留痕。
 *
 * 〔与 WB15 `IndexDedupState` / `IndexDeduper` 的分工〕
 * - WB15 管「同名去重」：逐条候选对照既有登记表，裁决接纳 / 并入同族 / 同名异源并列 / 拒绝，
 *   并按首字笔顺档落分栏键。
 * - 本件管「别名归并与排序」：一批条目内别名归一挂主、交叉别名冲突显式列出、别名链环路
 *   拒绝、条目数上限截断，并按出现次数 / 章节首现序 / 主名字典序三键稳定排序。两套结构由
 *   接线层各自挂载，互不持有对方状态；同名全等的去重口径仍走 WB15，本件不重复实现。
 *
 * 〔边界口径，冻结在本件常量处〕
 * - 比较口径：主名与别名先做全半角归并、ASCII 大小写折叠、首尾裁空白并压连续空白，
 *   归一后再比相等；归一规则见 [IndexAliasMerger.normalize]。
 * - 自并：归一别名与自身归一主名相同 → 该条自并拒绝，不把主名挂成自己的别名。
 * - 双主冲突：同一归一别名指向两个及以上不同主条目 → 进冲突清单并列留痕，本件不替上层
 *   任选一条；涉冲突的别名不静默挂到任一主条名下。
 * - 环路：主条目经别名互指成环（A→B→C→A）→ 拒绝并给出环路径；环上条目剔除，环外条目保留。
 * - 残缺 / 越界输入一律落封闭 sealed 分支并带原因码；禁 `null` 兜底、禁静默替选、禁空白态。
 */
object IndexAliasState {

    /**
     * 归并后允许保留的主条目数上限（兜底取值，规格切片无「索引条目数上限」逐字条文）。
     *
     * 兜底理由：名物索引按类别懒加载（`docs/规格/功能/00-功能约束.md:72`），单类首屏条目
     * 需可控；取 500 覆盖常规单类量级，超出视为词典串号或跨类混入，截断后在
     * [AliasMergeResult.Capped.dropped] 留痕交人工核对，不静默丢条目也不无限堆表。
     * 调参只改本常量与对应单测。
     */
    const val MAX_ENTRIES: Int = 500

    /**
     * 待归并的原始条目（不可变纯数据；归并函数只读它，不就地改任何字段）。
     *
     * @param mainName 主名原文；trim 归一后为空串则该条落 [RejectReason.EMPTY_MAIN]。
     * @param aliases 本主名下辖别名原文表；归一后为空的别名剔除，与主名相同的别名触发自并拒绝。
     * @param occurrence 出现次数（非负整数）；同归一主名的多条原始条目累加留痕，不取大覆盖。
     * @param firstChapterOrder 章节首现序（章节序号，越小越早）；同主名多条取最小值，
     *   由接线层 / 词典层注入，本件不计算章节顺序。
     */
    data class AliasEntry(
        val mainName: String,
        val aliases: List<String> = emptyList(),
        val occurrence: Int = 0,
        val firstChapterOrder: Int = 0,
    )

    /**
     * 归并后的主条目快照（不可变；排序与冲突剥离都基于本结构）。
     *
     * @param mainName 展示主名（同主名首登的原文 trim 形式，不改写归一键）。
     * @param mainKey 内部键：归一后的主名串；别名挂接、冲突归并与环路判定都按本键回挂。
     * @param aliases 归一后的别名清单（保序去重）；指向双主的冲突别名在产出前剥离，不挂本条目。
     * @param occurrence 累计出现次数；同主名多条累加，不置零、不取大覆盖。
     * @param firstChapterOrder 章节首现序；同主名多条取最小值。
     */
    data class AliasMergedEntry(
        val mainName: String,
        val mainKey: String,
        val aliases: List<String>,
        val occurrence: Int,
        val firstChapterOrder: Int,
    )

    /**
     * 交叉别名冲突记录：同一归一别名指向两个及以上主条目，并列留痕，本件不替选。
     *
     * @param alias 归一后的冲突别名。
     * @param mainKeys 指向的不同主条目键（按首现序保序去重）；至少两条，禁静默只留一条。
     */
    data class AliasConflict(
        val alias: String,
        val mainKeys: List<String>,
    )

    /**
     * 拒绝原因码：每条整体拒绝必须带本码与说明，禁止只给一句自由文本。
     */
    enum class RejectReason {

        /** 全部候选主名归一后为空（空串 / 纯空白）；无任何可保留条目。 */
        EMPTY_MAIN,

        /** 全部候选条目均自并拒绝（归一别名与自身主名相同）；无任何可保留条目。 */
        SELF_ALIAS,
    }

    /**
     * 归并处理事件：每条边界判定都发一条事件留痕，供接线层回查与 B 段对账；
     * 事件只记录发生了什么，不携带可被静默吞掉的结论。
     */
    sealed interface AliasMergeEvent {

        /** 主名归一后为空，该条未入归并表；[rawMainName] 留原始主名原文。 */
        data class MainEmpty(val rawMainName: String) : AliasMergeEvent

        /** 别名 [alias] 与自身主名 [mainName] 归一相同，自并拒绝，该条未入归并表。 */
        data class SelfAliasRejected(val mainName: String, val alias: String) : AliasMergeEvent

        /** 别名 [alias] 同时指向 [mainKeys] 多个主条目，进冲突清单，不静默挂主。 */
        data class ConflictDetected(val alias: String, val mainKeys: List<String>) : AliasMergeEvent

        /** 检出别名环路，[cycle] 为环路径（首尾相接的归一主名序列），环上条目剔除。 */
        data class CycleFound(val cycle: List<String>) : AliasMergeEvent

        /** 条目超 [MAX_ENTRIES] 上限，排序后尾部主条 [mainKey] 被截断丢弃。 */
        data class DroppedByCap(val mainKey: String) : AliasMergeEvent
    }

    /**
     * 归并裁决封闭五态：已归并 / 别名冲突 / 环路拒绝 / 超限截断 / 整体拒绝；互斥，禁 `null` 兜底。
     * 各态都带 [events] 事件留痕，冲突与环路径必须显式列出，不允许只给计数不给清单。
     */
    sealed interface AliasMergeResult {

        /** 本次归并过程发出的全部事件（保序），供接线层回查每条边界判定。 */
        val events: List<AliasMergeEvent>

        /**
         * 已归并：无冲突、无环路、未触上限；[entries] 为三键排序后的主条目快照，
         * [mainCount] 为主条目数，[mergedAliasCount] 为挂在各主条下的别名总数。
         */
        data class Merged(
            val entries: List<AliasMergedEntry>,
            val mainCount: Int,
            val mergedAliasCount: Int,
            override val events: List<AliasMergeEvent>,
        ) : AliasMergeResult

        /**
         * 别名冲突：[conflicts] 为双主（及以上）冲突清单，逐条显式列出；
         * [entries] 为未涉冲突、已排序的保留条目（冲突与正常条目共存，不整体作废）。
         */
        data class Conflict(
            val conflicts: List<AliasConflict>,
            val entries: List<AliasMergedEntry>,
            override val events: List<AliasMergeEvent>,
        ) : AliasMergeResult

        /**
         * 环路拒绝：[cycle] 为检出的环路径（归一主名序列，首尾相接）；环上条目已剔除，
         * [entries] 为环外保留并排序的条目；本态不替上层断环归并。
         */
        data class CycleRejected(
            val cycle: List<String>,
            val entries: List<AliasMergedEntry>,
            override val events: List<AliasMergeEvent>,
        ) : AliasMergeResult

        /**
         * 超限截断：保留条目排序后超 [MAX_ENTRIES]，[entries] 为前 [MAX_ENTRIES] 条，
         * [dropped] 为尾部被截断丢弃的条目数；[mainCount] / [mergedAliasCount] 为保留面计数。
         */
        data class Capped(
            val entries: List<AliasMergedEntry>,
            val mainCount: Int,
            val mergedAliasCount: Int,
            val dropped: Int,
            override val events: List<AliasMergeEvent>,
        ) : AliasMergeResult

        /**
         * 整体拒绝：无任何可保留条目；[reason] 为原因码，[message] 为可回源的中文说明，
         * [rawMainNames] 留原始主名清单便于词典侧回查。
         */
        data class Rejected(
            val reason: RejectReason,
            val message: String,
            val rawMainNames: List<String>,
            override val events: List<AliasMergeEvent>,
        ) : AliasMergeResult
    }
}

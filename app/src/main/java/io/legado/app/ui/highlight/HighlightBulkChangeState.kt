package io.legado.app.ui.highlight

/**
 * WB168 · 高亮批量换色状态机模型（纯 Kotlin，零平台依赖）。
 *
 * 为什么存在：阅读页多选高亮后，需要「一次把选中多条标记改成同一色档、生成一条可撤销的
 * 批量变更记录」的中立规则；本件把选中集、目标色档、变更记录、密封状态与事件、集中阈值
 * 收敛到 sealed 结构，边界（空选集 / 非法色档 / 同色 / 超上限 / 标识重复）显式留痕，
 * 消费方穷尽分支，禁 null 兜底、禁静默截断后段。
 *
 * 〔分工〕本件只定义数据模型、阈值、状态与事件；校验、apply / revert 纯函数编排见
 * [HighlightBulkRecolor]。单条着色算法、渲染叠色、持久化与撤销栈实现均归外层既有件：
 * 本件只产出批量变更记录，不另建第二套撤销栈（与同包 [HighlightUndoMachine] 的分域见
 * 交付报告 §未验证项与交接 冲突矩阵）。
 */

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 批量换色集中阈值：条数上限与合法色档键集只在此处出现一次，改口径只改本对象，
 * 机器与单测一律引用本表，禁在实现里散落魔法数。
 */
object HighlightBulkChangeLimits {

    /**
     * 单次批量换色允许合并为一条变更记录的最大条目数。
     *
     * W21 兜底口径：`docs/落文-规格切片/` 01–27 各切片、`docs/落文-原文-04-八项新功能.md`
     * 与 `docs/落文-设计规格.md` 均未单列高亮批量换色的条数上限；取值沿用同包撤销批量上限
     * 先例 `HighlightUndoLimits.MAX_BULK_SIZE = 100`（app/src/main/java/io/legado/app/ui/highlight/
     * HighlightUndoState.kt:23），一次多选换色的常见量级低于规则贴入；超出整批拒绝、不截断后段。
     */
    const val MAX_BULK_SIZE: Int = 100

    /**
     * 合法色档键集：只读引用 [HighlightMark.entries] 冻结的 `colorToken` 名，封闭集合，
     * 本件不自造色值键。
     *
     * 锚规格：五档 token 名见 app/src/main/java/io/legado/app/ui/highlight/HighlightMark.kt:23-35；
     * token 色值表见 docs/落文-设计规格.md:465-469 与
     * docs/落文-规格切片/切片-03-设计token与四层框架.md:266-273。
     */
    val VALID_TIER_KEYS: Set<String> =
        HighlightMark.entries.map { it.colorToken }.toSet()

    /** 色档键是否落在封闭合法集内；空白键按非法处理，不就近取相邻档兜底。 */
    fun isValidTierKey(tierKey: String): Boolean = tierKey in VALID_TIER_KEYS
}

// ─────────────────────────── 选中条目 ───────────────────────────

/**
 * 选中集中的一条待换色标记：标识与其当前原色档键；纯数据、不挂 Room 实体与视图对象。
 *
 * @property markId 高亮条目主键；空白视为非法条目，不做默认兜底。
 * @property originalTierKey 本条当前色档键，须落在 [HighlightBulkChangeLimits.VALID_TIER_KEYS] 内。
 */
data class HighlightBulkChangeEntry(
    val markId: String,
    val originalTierKey: String,
)

// ─────────────────────────── 变更记录 ───────────────────────────

/**
 * 一条可撤销的批量变更记录：一次批量换色动作的整体快照，供撤销时按标识逐条还原原色档。
 *
 * 为什么存在：多选换色在交互上是一次动作，撤销也必须整体回退；同一批改动的多条目合并为
 * 同一记录，记录内标识按字典序稳定排序，还原顺序确定、不依赖 hash 序。
 *
 * @property changeSeq 变更序号：由调用方序号源注入的单调序号，状态机自身不分配序号、不读时钟。
 * @property targetTierKey 本次换色的目标色档键，必在封闭合法集内。
 * @property originalTierByMark 受影响条目「标识 → 变更前色档键」映射；键按标识字典序排列。
 */
data class HighlightBulkChangeRecord(
    val changeSeq: Long,
    val targetTierKey: String,
    val originalTierByMark: Map<String, String>,
) {

    /** 受影响条数：映射条目数；未受影响（本就同档）的条目不进入本记录。 */
    val affectedCount: Int get() = originalTierByMark.size

    /** 记录内标识清单，按标识字典序升序，输出确定序、不依赖输入遍历次序。 */
    val orderedMarkIds: List<String> get() = originalTierByMark.keys.sorted()
}

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/**
 * 批量换色入口与撤销入口拒绝原因码：与 [HighlightBulkChangeState.Rejected] 分支一一对应，
 * 供上层按码提示，不靠匹配字符串猜状态。
 */
enum class HighlightBulkChangeRejectReason {

    /** 待换色标记集为空，无可换色条目；不按空默认选集兜底。 */
    SELECTION_EMPTY,

    /** 目标色档键不在封闭合法集 [HighlightBulkChangeLimits.VALID_TIER_KEYS] 内；不就近取相邻档。 */
    TARGET_TIER_INVALID,

    /** 标识为空白或纯空白；不做 trim 后兜底保留。 */
    MARK_ID_INVALID,

    /** 选中集内标识重复；同一标识只允许出现一次，整批拒绝。 */
    DUPLICATE_ID,

    /** 选中条数超过 [HighlightBulkChangeLimits.MAX_BULK_SIZE]；整批拒绝、不截断后段。 */
    OVER_LIMIT,

    /** 全部条目原色档与目标档相同，无任何变更；幂等不产生变更记录。 */
    SAME_TIER_IDENTICAL,

    /** 当前无可撤销的已应用记录（撤销请求落到空白 / 已撤销态）。 */
    NOTHING_TO_REVERT,
}

// ─────────────────────────── 密封状态 ───────────────────────────

/**
 * 批量换色状态机密封状态；消费方必须穷尽三个分支，漏分支不得回退默认态。
 *
 * 生命周期：空白态 [Empty] → 校验通过 → [Applied]（携带变更序号与受影响条数）；
 * 边界输入 → [Rejected]（带原因码与人读明细）；[Applied] 撤销后回到 [Empty]。
 */
sealed interface HighlightBulkChangeState {

    /**
     * 空白态：链路尚未接收任何成功换色动作，或最近一次批量变更已被撤销。
     */
    object Empty : HighlightBulkChangeState

    /**
     * 已应用：一批选中标记已改为目标色档，变更快照落在 [record]。
     *
     * @property record 本次批量变更记录；变更序号、目标档与受影响条数均由其承载。
     */
    data class Applied(val record: HighlightBulkChangeRecord) : HighlightBulkChangeState {

        /** 本次变更序号，透传自记录。 */
        val changeSeq: Long get() = record.changeSeq

        /** 本次受影响条数，透传自记录。 */
        val affectedCount: Int get() = record.affectedCount

        /** 本次目标色档键，透传自记录。 */
        val targetTierKey: String get() = record.targetTierKey
    }

    /**
     * 拒绝：边界输入显式留痕；[reason] 归类，[message] 带人读取值，不回退默认色 / 默认档。
     */
    data class Rejected(
        val reason: HighlightBulkChangeRejectReason,
        val message: String,
    ) : HighlightBulkChangeState
}

// ─────────────────────────── 事件 ───────────────────────────

/**
 * 批量换色输入事件；状态机为纯函数，事件只携带本次入参与变更序号，不持有可变状态。
 */
sealed interface HighlightBulkChangeEvent {

    /**
     * 发起一次批量换色：把 [entries] 选中条目改为目标档 [targetTierKey]。
     *
     * @property entries 选中条目清单，顺序即选集顺序；机器不就地改动本列表。
     * @property targetTierKey 目标色档键；须落在封闭合法集内。
     * @property changeSeq 本次变更序号，由调用方序号源注入；机器自身不分配序号。
     */
    data class Apply(
        val entries: List<HighlightBulkChangeEntry>,
        val targetTierKey: String,
        val changeSeq: Long,
    ) : HighlightBulkChangeEvent

    /** 撤销请求：依据最近一条已应用记录还原各条目原色档。 */
    object Revert : HighlightBulkChangeEvent
}

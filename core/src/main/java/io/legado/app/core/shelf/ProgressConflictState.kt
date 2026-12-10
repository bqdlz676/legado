package io.legado.app.core.shelf

/**
 * 阅读进度多端冲突仲裁 · 状态与模型（纯 Kotlin，core 侧零平台依赖）。
 *
 * 〔职责〕同一本书在两台及以上设备上各留下一份进度快照时，本件只承载「快照字段、封闭状态、
 * 事件与阈值常量」；比对规则收口在 [ProgressArbiter]。状态四态互斥：无冲突 / 已采纳 /
 * 待裁决 / 拒绝，禁 `null` 兜底、禁静默覆盖、禁随机取舍。
 *
 * 〔为什么归 core/shelf〕书架域负责「本机与各端进度以哪一份为准」的收口判断；规则是给定
 * 纯数据后的确定性纯函数，不读时钟、不读网络、不持有视图状态，不 import `android.*` 与
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。持久化落库、
 * 多端同步协议、时钟取时、UI 提示归接线层。
 *
 * 〔规格锚点〕
 * - 冲突主规则「最后修改时间戳，晚的覆盖早的」：`docs/落文-规格切片/落文-原文-03-阅读进度云同步.md:22`。
 * - 同步字段为 bookId + chapterId + 字符偏移：`docs/落文-规格切片/落文-原文-03-阅读进度云同步.md:12`；
 *   本件快照取章下标（0 起始）+ 章内字符偏移 + 时间戳 + 来源端标识，bookId 由接线层按书分组传入。
 * - 规格未给时间戳漂移容差、章内位置明显更远的步长、单章位置硬上限；下列阈值为兜底取值，
 *   理由见各常量 KDoc，规格补口径后以规格为准并回填本锚行。
 */

/**
 * 单端阅读进度快照（不可变纯数据；仲裁函数只读它，不就地改任何字段）。
 *
 * @param chapterIndex 章下标，0 起始；与目录顺序一致，负数属非法快照。
 * @param position 章内字符偏移（码元下标），0 起始；负数属非法，是否越出章长由调用方按
 *        [ProgressArbiter] 传入的章长表判定。
 * @param timestamp 保存时间戳（epoch 毫秒，非负）；内核自身不读时钟，时间戳由调用方取好传入。
 * @param source 来源端标识（设备名 / 端号）；空白串视为来源未知，仲裁入口即拒收。
 */
data class ProgressSnapshot(
    val chapterIndex: Int,
    val position: Long,
    val timestamp: Long,
    val source: String,
)

/**
 * 已采纳理由码封闭集合：胜者是按哪一级比较链胜出的，接入层可逐字对账 / 埋点 / 单测断言；
 * 文案可改，原因码必须稳定。
 */
enum class AdoptReason {

    /** 胜者时间戳更新；主规则锚点见文件头 KDoc。 */
    NEWER_TIMESTAMP,

    /** 时间戳相同，胜者章节索引更大（读到更靠后的章）。 */
    LARGER_CHAPTER,

    /** 时间戳与章索引均相同，胜者章内位置更靠后。 */
    LARGER_POSITION,

    /** 时间戳 / 章索引 / 位置仍相同，取来源标识字典序更小者；确定性兜底，禁随机。 */
    SOURCE_LEXICOGRAPHIC,

    /** 只有一份候选，无冲突可比；校验通过后直接采纳。 */
    SINGLE_CANDIDATE,

    /** 两份快照四字段全等（重传 / 重复打开留痕）；保留首份，不按冲突拒绝。 */
    IDENTICAL_DUPLICATE,
}

/**
 * 待裁决理由码封闭集合：规则不足以静默取舍，双候选原样上交，由上层（人工选择 / 再同步）
 * 收口；内核不替用户挑边。
 */
enum class PendingReason {

    /** 同章内落后方位置明显更靠后，且时间戳落后超漂移容差：可能是远端进度更新、也可能是时钟漂移，悬置待裁。 */
    STALE_BUT_FARTHER,

    /** 时间戳更新的一份反而回到更早章节：疑似回退 / 误覆盖，不静默采纳新端。 */
    ROLLBACK_EARLIER_CHAPTER,
}

/**
 * 拒绝原因码封闭集合：合法边界之外的坏数据被挡回，不进入比较链；原因码稳定，细节落
 * [ProgressConflictState.Rejected.detail]。
 */
enum class RejectReason {

    /** 时间戳异常：为零或负数（epoch 毫秒必须非负；零视为未取到时钟）。 */
    TIMESTAMP_INVALID,

    /** 章下标非法：负数；章长表存在时下标超出章表长度一并按越界拒收。 */
    CHAPTER_INDEX_INVALID,

    /** 章内位置越界：负数，或 ≥ 当章字符长度（章长表已给时判定）。 */
    POSITION_OUT_OF_BOUNDS,

    /** 来源未知：来源端标识为空白串；无法区分两端，不参与仲裁。 */
    SOURCE_UNKNOWN,
}

/**
 * 冲突仲裁封闭状态：四态互斥；禁 `null`、禁抛运行时异常，`when` 穷尽后再渲染。
 */
sealed interface ProgressConflictState {

    /**
     * 无冲突：没有可比较的候选（空输入 / 复位态）；不猜默认位置。
     */
    data object NoConflict : ProgressConflictState

    /**
     * 已采纳：比较链给出确定胜者。
     *
     * @param winner 被采纳的快照；字段经校验合法。
     * @param reason 胜出依据（哪一级比较链 / 单候选 / 全等重复）。
     */
    data class Adopted(
        val winner: ProgressSnapshot,
        val reason: AdoptReason,
    ) : ProgressConflictState

    /**
     * 待裁决：两份候选都合法，但规则不足以静默取舍；双候选原样保留，上交上层裁决。
     *
     * @param left 第一份候选（入参顺序原样保留，不按时间戳重排，避免掩盖原始两端）。
     * @param right 第二份候选。
     * @param reason 悬置原因。
     */
    data class Pending(
        val left: ProgressSnapshot,
        val right: ProgressSnapshot,
        val reason: PendingReason,
    ) : ProgressConflictState

    /**
     * 拒绝：候选含坏数据，比较链不启动。
     *
     * @param reason 拒绝原因码。
     * @param detail 中文短句，含非法字段实测值，可回源展示。
     * @param snapshot 被拒快照；双候选场景下先检出的那一份，另一份未参与判定。
     */
    data class Rejected(
        val reason: RejectReason,
        val detail: String,
        val snapshot: ProgressSnapshot?,
    ) : ProgressConflictState
}

/**
 * 喂给状态机的事件封闭集合：单候选提议 / 双候选比对 / 复位。
 */
sealed interface ProgressConflictEvent {

    /**
     * 单候选提议：一份快照进入仲裁；校验通过落 [ProgressConflictState.Adopted]（SINGLE_CANDIDATE），
     * 坏数据落 [ProgressConflictState.Rejected]。
     */
    data class Offer(val snapshot: ProgressSnapshot) : ProgressConflictEvent

    /**
     * 双候选比对：两端快照进入比较链；顺序不影响终态（确定性、可复现），交换入参结果一致。
     */
    data class Compare(val a: ProgressSnapshot, val b: ProgressSnapshot) : ProgressConflictEvent

    /** 复位：清空当前仲裁结论，回到 [ProgressConflictState.NoConflict]。 */
    data object Clear : ProgressConflictEvent
}

/**
 * 仲裁阈值集中处：所有漂移 / 步长常量只在此定义，分支内不散落魔法数。
 */
object ProgressConflictThresholds {

    /**
     * 时间戳漂移容差（毫秒）：落后方时间戳早于领先方超过该值，且位置明显更靠后时，转待裁决，
     * 不按时间戳静默覆盖。
     *
     * 〔W21 兜底〕规格 `docs/落文-规格切片/落文-原文-03-阅读进度云同步.md:22` 只定「晚的覆盖早的」，
     * 未给时钟漂移容差；兜底取 5 分钟（300_000 ms）：跨端离线回填 / 时钟回拨的常见量级在分钟级，
     * 秒级差异按正常新旧排序，分钟级以上且位置倒挂才上交人工；规格补容差口径后以规格为准。
     */
    const val TIMESTAMP_DRIFT_THRESHOLD_MS: Long = 300_000L

    /**
     * 同章内「位置明显更靠后」的最小步长（字符码元）：同章下落后方偏移领先达到该差值，才算
     * 「明显更远」；差一步两步属正常翻页抖动，不触发待裁决。
     *
     * 〔W21 兜底〕规格未给章内位置步长；兜底取 256 码元：参照竖排阅读半屏到一屏的字符量级，
     * 一屏以内的偏差可由翻页抖动解释，超出才视为位置倒挂。规格补步长口径后以规格为准。
     */
    const val FAR_AHEAD_POSITION_DELTA: Long = 256L
}

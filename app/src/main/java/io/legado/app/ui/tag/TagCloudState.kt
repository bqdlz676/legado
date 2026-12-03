package io.legado.app.ui.tag

/**
 * WB311 · 标签云「同名归并 + 权重分档 + 上限截断」计划态模型（纯 Kotlin，不接 Compose、
 * 不碰平台类型、零 IO）。
 *
 * 为什么存在：书库 / 发现页标签云需要一份「条目清单 + 展示上限 + 字号档数 → 归并后带档位
 * 的标签计划」的确定性归约。同名标签权重累加、权重归一到字号档、超上限按权重取前 N、零权重
 * 标签不展示；空清单、空白名、负权重、累加溢出、全零权重、上限为 0、档数非法这些边界若藏进
 * 默认值或 `null`，接线层必然漏处理。本件把每条出口钉成 sealed 分支：计划态携带入选标签、
 * 档位下标、名次与留痕计数；拒绝态携带原因码与定位细节，消费方按分支穷尽，禁 null 兜底、
 * 禁静默降级。
 *
 * 〔分工〕本件只管权重归并 / 分档 / 截断的规则形状；排布绘制、配色、折行省略归接线层，
 * 本件不持有画布、不读时钟、不读写存储。core 侧 `core/tagcloud/TagCloudLayout` 走对数复合分
 * 与热度择大口径，与本件的「权重直接累加 + 零权重剔除」口径不同，两件互不 import，并存差异
 * 回传 B 段裁决（见报告 §交接 冲突矩阵）。
 *
 * 〔纯度〕本件零平台依赖：不 import `android.*` / `androidx.*`；包声明 `io.legado.app.ui.tag`
 * 非 import，同包类型可直接引用。
 */

// ─────────────────────────── 输入模型 ───────────────────────────

/**
 * 一条待归并标签条目（不可变纯数据）。
 *
 * @property name 标签名；由归约器 trim 归一，trim 后为空白的条目在入口被拒，不进有效路径。
 * @property weight 权重（Long 口径，避免与 Int 混算；同名条目权重在此口径上累加）。
 */
data class TagCloudEntry(
    val name: String,
    val weight: Long,
)

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 标签云计划链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，归约器与测试都回源这里。
 */
object TagCloudLimits {

    /**
     * 字号档数硬顶（兜底：规格切片未给标签云档数；P2 约束同屏字号不超过 3 档，本值取防御上限
     * 8，接线层实际档位表不得越过 P2；档数 ≤ 0 或 > [MAX_TIER_COUNT] 整批拒绝）。
     */
    const val MAX_TIER_COUNT: Int = 8
}

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/**
 * 标签云计划拒绝原因码封闭集合：与归约器拒绝分支一一对应，供上层按码提示，不靠匹配字符串
 * 猜状态。
 */
enum class TagCloudRejectReason {

    /** 条目集为空：清单为 0，无底数可归并；显式拒绝，不生成空计划默认态。 */
    EMPTY_ENTRIES,

    /** 标签名空白：trim 后为空串，无法按键稳定归并与排序。 */
    BLANK_NAME,

    /** 权重为负：负数属脏数据，不钳零兜底，整批拒绝交上游清洗。 */
    NEGATIVE_WEIGHT,

    /** 累加溢出：同名权重累加越过 Long 上界，不截尾静默吞掉，整批拒绝。 */
    WEIGHT_OVERFLOW,

    /** 展示上限非法：≤ 0 不构成可截断的计划；不猜默认上限。 */
    INVALID_LIMIT,

    /** 字号档数非法：≤ 0 或超过 [TagCloudLimits.MAX_TIER_COUNT]；不就近夹取。 */
    INVALID_TIER_COUNT,
}

// ─────────────────────────── 计划条目 ───────────────────────────

/**
 * 一条入选标签的计划描述（不可变纯数据）。
 *
 * @property name 归并后的正式标签名（trim 归一）。
 * @property weight 同名条目累加后的有效权重。
 * @property tierIndex 命中的字号档下标，0 起，越大越显眼。
 * @property rank 计划名次，1 起，按输出顺序编号。
 */
data class PlannedTag(
    val name: String,
    val weight: Long,
    val tierIndex: Int,
    val rank: Int,
)

// ─────────────────────────── 两态 ───────────────────────────

/**
 * 标签云计划状态机两态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。
 *
 * 上层 `when(state)` 须穷尽两分支：计划态对外给入选标签清单、留痕计数与全零标记；拒绝态回退
 * 到拒绝前口径继续归约。全零权重由 [Planned.allZeroWeight] 显式携带，不靠「清单为空」这一
 * 歧义形态推断。
 */
sealed interface TagCloudState {

    /**
     * 计划态：有效标签完成同名累加、分档、排序与截断。
     *
     * @property entries 入选标签计划列表（已截断，名次 1 起；零权重标签不在本清单内）。
     * @property mergedCount 归并后的去重标签总数（截断前、剔除零权重前）。
     * @property zeroWeightCount 权重累加后为 0 的标签条数（不展示，留痕可查）。
     * @property truncatedCount 被上限截断丢弃的正权重标签条数。
     * @property allZeroWeight 是否全部去重标签权重为 0；是则 [entries] 为空清单，与空集拒绝
     * 区分开。
     * @property tierCount 本次实际使用的字号档数。
     */
    data class Planned(
        val entries: List<PlannedTag>,
        val mergedCount: Int,
        val zeroWeightCount: Int,
        val truncatedCount: Int,
        val allZeroWeight: Boolean,
        val tierCount: Int,
    ) : TagCloudState

    /**
     * 拒绝态：空清单 / 空白名 / 负权重 / 累加溢出 / 上限非法 / 档数非法，未生效计划；
     * 改输入后可直接重试，不静默改写输入、不出降级默认空态。
     *
     * @property reason 拒绝原因码。
     * @property detail 非空定位说明，带实际非法值与阈值口径，供上层留痕。
     */
    data class Rejected(
        val reason: TagCloudRejectReason,
        val detail: String,
    ) : TagCloudState
}

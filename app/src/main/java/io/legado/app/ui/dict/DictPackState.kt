package io.legado.app.ui.dict

/**
 * 词典包启用集合与优先级排序的条目模型、sealed 状态、事件与集中阈值（纯 Kotlin，不碰平台与视图类型）。
 *
 * 为什么存在：阅读侧可挂多个词典包，上层需要回答「当前启用了哪几个、按什么顺序查、并列怎么裁、
 * 全停用后留哪一个」。若用一个布尔加可空集合承载，超上限、id 重复、名称为空、全停用这些边界会
 * 藏进可空字段；本件把每个出口钉成 sealed 分支，消费方按态穷尽分支，不读成 `null` 兜底，也不静默降级。
 *
 * 〔分工〕本件只定义条目、状态、事件与阈值；校验、排序、降级与冲突留痕的迁移规则见 [DictPackSwitcher]。
 * 候选跨词典合并归 core 侧 `DictCandidateMerger`，查询缓存归 `DictCachePolicy`，义项排序归
 * `DictSenseRanker`，本件不介入查询结果层。
 */

/**
 * 一个词典包在启用配置里的事实快照：只携启停与排序所需纯数据，不挂词库句柄、视图对象或查询结果。
 *
 * @property id 稳定标识；同一份配置内不可重复，不可为空
 * @property name 展示名；去空白后不可为空
 * @property enabled 当前是否启用
 * @property priority 排序优先级；数值越小越靠前（小者优先），相同优先级按 id 字典序兜底
 */
data class DictPackEntry(
    val id: String,
    val name: String,
    val enabled: Boolean,
    val priority: Int,
)

/**
 * 拒绝原因码：与 [DictPackState.Rejected] 一一对应，供上层按码分支提示，不靠匹配字符串猜原因。
 */
enum class DictPackRejectReason {
    /** id 重复（含为空）：同一轮配置出现两个及以上相同 id，或存在空白 id。 */
    DUPLICATE_ID,

    /** 名称为空：去空白后名称长度为 0。 */
    EMPTY_NAME,

    /** 启用数超上限：启用包数超过 [DictPackLimits.MAX_ENABLED_PACKS]。 */
    OVER_CAP,

    /** 空输入：待配置条目清单本身为空。 */
    EMPTY_INPUT,
}

/**
 * 同优先级冲突报告：一组启用包挂在同一优先级上，输出序按 id 字典序兜底，此处留痕供上层提示并列。
 *
 * @property priority 发生并列的优先级值
 * @property ids 并列包 id，按字典序升序排列
 */
data class DictPackPriorityConflict(
    val priority: Int,
    val ids: List<String>,
)

/**
 * 词典包启用与优先级状态机的全部出口；消费方按态穷尽分支，禁止把空集读成 `null` 或静默兜底。
 */
sealed class DictPackState {

    /** 初始 / 复位态：尚无任何词典包配置。 */
    object Idle : DictPackState()

    /**
     * 已切换：启用集非空，按优先级升序（小者优先）输出稳定序；同优先级按 id 字典序兜底，并列留痕在 [conflicts]。
     *
     * @property enabled 启用包，按 [DictPackEntry.priority] 升序、同值按 id 字典序排列
     * @property order 启用包 id 序列，与 [enabled] 下标一致，供只取序的消费方使用
     * @property conflicts 同优先级并列冲突清单；无并列时为空表
     */
    data class Switched(
        val enabled: List<DictPackEntry>,
        val order: List<String>,
        val conflicts: List<DictPackPriorityConflict>,
    ) : DictPackState()

    /**
     * 已降级：原启用集被全部停用，按口径自动保留原最高优先级的唯一包，不静默出空态。
     *
     * @property retained 被强制保留为启用的唯一包
     * @property priorHighestPriority 降级前启用集中的最高优先级值（priority 最小者），留痕供上层提示
     */
    data class Fallback(
        val retained: DictPackEntry,
        val priorHighestPriority: Int,
    ) : DictPackState()

    /**
     * 拒绝：输入校验未过，不进入任何启用态；携带原因、说明与被拒条目清单。
     *
     * @property reason 机器判定的拒绝原因码
     * @property message 人读说明，写清命中的是哪个 id / 名称 / 计数
     * @property rejected 被拒的原始条目清单，原样回带以便上层修正
     */
    data class Rejected(
        val reason: DictPackRejectReason,
        val message: String,
        val rejected: List<DictPackEntry>,
    ) : DictPackState()
}

/**
 * 状态机事件：整轮配置重建，或在既有配置上启停单个包，或复位。
 */
sealed class DictPackEvent {

    /** 用一批条目重建整轮启用配置。 */
    data class Configure(val packs: List<DictPackEntry>) : DictPackEvent()

    /** 翻转指定包的启停态。 */
    data class Toggle(val id: String) : DictPackEvent()

    /** 启用指定包；已启用则幂等无操作。 */
    data class Enable(val id: String) : DictPackEvent()

    /** 停用指定包；已停用则幂等无操作。 */
    data class Disable(val id: String) : DictPackEvent()

    /** 复位回 [DictPackState.Idle]。 */
    object Reset : DictPackEvent()
}

/**
 * 阈值集中处：最大同时启用包数只在此处出现一次，改口径只改本对象，不在迁移器与调用方散落魔法数。
 */
object DictPackLimits {

    /**
     * 最大同时启用词典包数。
     *
     * 兜底口径：规格切片与 `docs/数据-词库格式与索引-20261202.md` 均无启用上限条目；取 5——首屏
     * 可并列展示的词典来源量级，超出并列会挤压候选合并层的来源展示；规格补条目后回填此处并改单测夹具。
     */
    const val MAX_ENABLED_PACKS: Int = 5
}

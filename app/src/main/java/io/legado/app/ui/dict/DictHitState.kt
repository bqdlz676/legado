package io.legado.app.ui.dict

/**
 * 查词结果在释义文本内命中定位的状态、命中区间、等级、事件与集中阈值（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：词典释义上屏后，需要把用户查询词在释义文本里的位置标出来用于高亮；查不到精确写法时
 * 还要按前缀、同根两级降级定位，同时把「查询词空白、释义为空、释义超上限」三类不可受理出口钉成 sealed
 * 分支。若用可空区间列表加布尔承载，无命中、降级等级、超限截断会藏进可空字段；本件把每个出口写成
 * sealed 分支，消费方按态穷尽，不读成 `null` 兜底，也不静默降级或静默丢命中。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；定位扫描、三级降级与截断留痕的纯规则见 [DictHitLocator]。
 * 词条层候选命中归 [DictLookupState]，义项排序裁剪归 core 侧 `DictSenseRanker`，本件只面向「释义文本
 * + 查询词」出字符下标集，不做词条匹配、不做富文本排版。
 */

/**
 * 一处命中的字符区间：半开 [start, end)，与释义字符序列对齐（0 起始，UTF-16 码元计）。
 *
 * @property start 区间起始下标（含）
 * @property end 区间结束下标（不含）；恒满足 `0 <= start < end <= definition.length`
 */
data class HitRange(
    val start: Int,
    val end: Int,
)

/**
 * 命中等级：三级降级链，精确优先，无前缀再退同根；同一轮定位只携带最高命中等级。
 */
enum class HitTier {
    /** 精确：查询词在释义中作为连续子串出现（大小写不敏感）。 */
    EXACT,

    /** 前缀：无精确命中，释义某词元以查询词为词首前缀。 */
    PREFIX,

    /** 同根：无精确、无前缀，释义某词元与查询词共享前 [DictHitLimits.ROOT_SHARED_CHARS] 个字。 */
    ROOT,
}

/**
 * 拒绝原因码：与 [DictHitState.Rejected] 一一对应，供上层按码分支提示，不靠匹配字符串猜原因。
 */
enum class HitRejectReason {
    /** 查询词空白：去空白后长度为 0，不发起定位。 */
    BLANK_QUERY,

    /** 释义为空：释义去空白后长度为 0，无可定位文本。 */
    EMPTY_DEFINITION,

    /** 释义超上限：释义长度超 [DictHitLimits.MAX_DEFINITION_LENGTH]，整段拒绝扫描。 */
    DEFINITION_TOO_LONG,
}

/**
 * 命中定位集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 *
 * 〔规格出处〕切片与词库格式文档未给释义长度 / 高亮区间上限，下列数值为边界兜底（取值理由见交付报告
 * §交付）；若后续规格补条目，应先回改本对象常量，再改测试夹具。
 */
object DictHitLimits {

    /** 释义可受理的最大字符数（UTF-16 码元计）；超出落 [HitRejectReason.DEFINITION_TOO_LONG]，不静默截断释义。 */
    const val MAX_DEFINITION_LENGTH: Int = 1000

    /** 单次定位回报的命中区间上限；超出保留原始总数并置 `capped`，不静默丢命中。 */
    const val MAX_HIT_COUNT: Int = 20

    /** 同根匹配要求查询词与词元共享的前导字数；查询词短于该字数时不进入同根降级。 */
    const val ROOT_SHARED_CHARS: Int = 2
}

/**
 * 命中定位状态机的全部出口；消费方按态穷尽分支，禁止把空集读成 `null` 或静默兜底。
 */
sealed interface DictHitState {

    /** 归一用于定位的查询词；拒绝态保留原始查询词供提示回显。 */
    val query: String

    /**
     * 已命中：按某一等级定位到若干区间。
     *
     * @property tier 本轮命中的最高等级
     * @property hits 回报区间；按位置升序；超 [DictHitLimits.MAX_HIT_COUNT] 时为截断后的前段
     * @property totalCount 命中原始总数；与 [hits] 长度不一致时 [capped] 为 `true`
     * @property capped `true` 表示命中总数超上限，截断已显式标记，被裁区间不静默丢弃
     */
    data class Hitted(
        override val query: String,
        val tier: HitTier,
        val hits: List<HitRange>,
        val totalCount: Int,
        val capped: Boolean,
    ) : DictHitState

    /**
     * 无命中：查询词与释义均可受理，但三级降级链均未定位到区间；进空态提示，不伪装成命中。
     *
     * @property reason 无命中原因说明，供上层提示换词
     */
    data class NoHit(
        override val query: String,
        val reason: String,
    ) : DictHitState

    /**
     * 拒绝：输入不可受理，带原因码与说明；不降级为无命中，也不返回空区间集。
     *
     * @property reasonCode 拒绝类别
     * @property reason 可展示的拒绝说明，带上限数值或空白判定口径
     */
    data class Rejected(
        override val query: String,
        val reasonCode: HitRejectReason,
        val reason: String,
    ) : DictHitState
}

/**
 * 命中定位事件（sealed 两类：提交定位、复位）。事件只携原始文本，归一与扫描在定位器内完成。
 */
sealed interface DictHitEvent {

    /**
     * 提交定位：对一条释义发起查询词命中定位。
     *
     * @property query 用户查询词，未归一
     * @property definition 待扫描的释义文本，未归一
     */
    data class Locate(val query: String, val definition: String) : DictHitEvent

    /** 复位：清空上一轮定位结果，回到待提交状态。 */
    data object Reset : DictHitEvent
}

package io.legado.app.ui.replace

/**
 * 落文 · 替换规则链应用与短路判定状态机：规则节点模型、逐条留痕模型、sealed 状态与事件、集中阈值
 * （纯 Kotlin，零平台 / 视图依赖）。
 *
 * 为什么存在：多条替换规则在同一源串上按序串行应用；单条规则命中后是否中断后续规则，由短路开关决定；
 * 非法模式、空模式、结果超长、串行次数超限一律整链拒绝。本件把「跑规则链 + 逐条留痕」从 ViewModel
 * 抽成无状态纯模型：每个出口钉成 sealed 分支，结果串、逐条留痕、拒绝原因随状态携带，消费方按态穷尽，
 * 禁 `null` 兜底、禁静默降级、禁部分放行。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；顺序应用、短路与长度闸见 [ReplaceChainRunner]。
 * 本件不编译正则、不接视图、不做 IO；不引用 `java.util.regex`，模式合法性只做字符串前置校验。
 */

/**
 * 链上一条替换规则：纯数据镜像，只携带匹配串与替换串，不绑定实体、视图或平台类型。
 *
 * @property pattern 待匹配串：应用期按字面匹配（元字符不具特殊含义）；合法性在应用前前置校验
 * @property replacement 命中片段改写为的替换串；空串表示删除命中片段
 */
data class ReplaceChainRule(
    val pattern: String,
    val replacement: String,
)

/**
 * 单条规则应用留痕：规则序、命中处数、应用前后长度、是否在本规则后短路中断。
 *
 * 为什么留痕：替换链不是黑盒，消费方要按规则序回源核对每步打在哪、前后长度如何；未命中规则也留一条
 * `hitCount = 0` 的空痕，便于核对规则是否被跳过。
 *
 * @property ruleIndex 规则在入参列表中的序号（0 起始）
 * @property pattern 命中判定所用匹配串原文
 * @property hitCount 本规则在当前文本上的命中处数；未命中为 0
 * @property lengthBefore 本规则应用前文本长度（字符计）
 * @property lengthAfter 本规则应用后文本长度（字符计）；未命中时与 [lengthBefore] 相等
 * @property stoppedHere 短路开关开启且本规则命中后链在此中断为 `true`；其余为 `false`
 */
data class ReplaceChainTrace(
    val ruleIndex: Int,
    val pattern: String,
    val hitCount: Int,
    val lengthBefore: Int,
    val lengthAfter: Int,
    val stoppedHere: Boolean,
)

/**
 * 规则链被显式拒绝的原因码；与 [ReplaceChainState.Rejected] 分支一一对应，供上层按码分支提示，
 * 不靠匹配字符串猜状态。
 */
enum class ReplaceChainRejectReason {

    /** 规则列表为空：无可执行动作，整链拒绝，不回退空文本兜底。 */
    EMPTY_RULE_LIST,

    /** 模式非法：括号 / 方括号 / 花括号不配对，或以反斜杠结尾；整链拒绝，不在半应用状态上返回。 */
    INVALID_PATTERN,

    /** 模式为空：空匹配串会造成空匹配死循环，整链拒绝。 */
    EMPTY_PATTERN,

    /** 结果超长：某步替换后文本长度超过结果上限；整链拒绝，不返回已完成部分。 */
    RESULT_TOO_LONG,

    /** 串行次数超限：规则条数超过串行应用次数上限；整链拒绝，不截断后段规则。 */
    SERIAL_COUNT_EXCEEDED,
}

/**
 * 规则链集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ReplaceChainLimits {

    /**
     * 串行应用次数上限（条，含本值）：规则条数超过本值整链拒绝，不截断后段。
     *
     * 锚点：同域执行队列口径 `app/src/main/java/io/legado/app/ui/replace/ReplaceOrderState.kt:99`
     * 的 `MAX_RULE_COUNT = 50`；本件同档取 50，保证一批规则规模口径一致。
     */
    const val MAX_RULE_APPLICATIONS: Int = 50

    /**
     * 结果文本长度上限（字符计，含本值）：某步替换后长度超过本值整链拒绝。
     *
     * 兜底说明：规格切片 01–27 与 `docs/落文-原文/落文-原文-04-八项新功能.md` grep 实测均无替换结果
     * 长度条目；此处兜底取 40000（4 万字符，约一章正文量级），超量拒绝交接线层缩小规则范围，不在内部
     * 截断降级。阈值集中此处，分支内不散落魔法数。
     */
    const val MAX_RESULT_LENGTH: Int = 40000
}

/**
 * 规则链状态（sealed 三态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface ReplaceChainState {

    /**
     * 已应用：规则按序跑完（或被短路中断），结果串与逐条留痕随状态携带。
     *
     * @property result 应用后文本；未命中任何规则时与入参源串逐字一致
     * @property traces 逐条规则留痕，顺序与入参规则序一致；短路中断后段规则不留痕
     * @property shortCircuited 是否发生过短路中断：任一规则 `stoppedHere` 为 `true` 时为 `true`
     */
    data class Applied(
        val result: String,
        val traces: List<ReplaceChainTrace>,
        val shortCircuited: Boolean,
    ) : ReplaceChainState

    /**
     * 源串为空：无可匹配内容，不产留痕；原空串随状态回传，不按空规则处理。
     *
     * @property reason 人机可读说明
     */
    data class EmptySource(
        val reason: String,
    ) : ReplaceChainState

    /**
     * 规则链非法拒绝：带原因码、涉事规则序与模式原文交上层提示，不静默转空态或缓存兜底。
     *
     * @property reason 拒绝原因码
     * @property detail 人机可读拒绝说明，列明涉事规则序与实测数值
     * @property offendingRuleIndex 触发拒绝的规则序（0 起始）；规则尚不可知时为 -1
     * @property offendingPattern 触发拒绝的模式原文；规则尚不可知时为空串
     */
    data class Rejected(
        val reason: ReplaceChainRejectReason,
        val detail: String,
        val offendingRuleIndex: Int,
        val offendingPattern: String,
    ) : ReplaceChainState
}

/**
 * 规则链事件（sealed 两类）；归约器按 `(state, event)` 纯函数迁移，不持有可变状态。
 */
sealed interface ReplaceChainEvent {

    /**
     * 提交一轮规则链：归约器当场完成空列表 / 串行次数 / 模式合法性 / 长度闸校验与逐规则应用。
     *
     * @property source 待处理源串（只读入参，归约器绝不回写）
     * @property rules 待应用规则列表；顺序即应用顺序
     * @property maxResultLength 结果文本长度上限（字符计，含本值）
     * @property shortCircuit 短路开关：`true` 表示某规则命中后中断后续规则；`false` 表示跑完整链
     */
    data class ChainSubmitted(
        val source: String,
        val rules: List<ReplaceChainRule>,
        val maxResultLength: Int,
        val shortCircuit: Boolean,
    ) : ReplaceChainEvent

    /** 退出规则链，回到空基线态。 */
    data object Reset : ReplaceChainEvent
}

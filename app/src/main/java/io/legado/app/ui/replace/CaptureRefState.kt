package io.legado.app.ui.replace

/**
 * 落文 · 替换模板捕获组引用静态校验状态机：引用模型、拒绝原因、sealed 状态与事件、集中阈值（纯 Kotlin，零平台 / 视图依赖）。
 *
 * 为什么存在：替换规则落地时，替换模板（replacement）里的 `$1` / `${2}` 是对正则捕获组的反向引用；
 * 若引用序号超过该正则实际捕获组数、序号写成 0、花括号内不是数字，运行期替换会取到空组或抛异常。
 * 本件把「模板文本 + 捕获组数 → 引用清单 / 越界清单 / 拒绝原因」抽成中立纯模型与可穷尽状态，
 * 校验结论按态携带引用序号、出现位置与最大值；消费方按分支穷尽，禁 `null` 兜底、禁静默丢弃越界项。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；逐字符扫描与校验归 [CaptureRefValidator]。
 * 正文匹配 / 替换执行归内核 `core/rule/CleanRuleMatcher.kt`；批量执行规划归 WB74 `ReplaceBatchPlanner`；
 * 生效范围选择归 WB19 `ReplaceScopeResolver`；导入文本行校验归 WB96 `ReplaceImportValidator`。
 */

/**
 * 引用写法封闭两类：`$n` 简写与 `${n}` 花括号写法；两类都取第 n 个捕获组，定位与报错时区分写法。
 */
enum class RefForm {

    /** `$n`：美元符后直接跟数字串，如 `$1`。 */
    DOLLAR_N,

    /** `${n}`：美元符加花括号包裹数字串，如 `${1}`。 */
    BRACE_N,
}

/**
 * 单处捕获组引用（不可变纯数据；校验器只读模板文本，不就地改写入参）。
 *
 * @property group 捕获组序号（1 起；`0` 属非法引用，校验器落拒绝态，不进合法清单）
 * @property start 引用起始下标（含，0 起始，相对模板原文）
 * @property end 引用结束下标（不含）；花括号写法含闭合 `}`
 * @property form 写法：简写 [RefForm.DOLLAR_N] / 花括号 [RefForm.BRACE_N]
 */
data class CaptureRef(
    val group: Int,
    val start: Int,
    val end: Int,
    val form: RefForm,
)

/**
 * 整版拒绝的原因码；与 [CaptureRefState.Rejected] 分支一一对应，消费方按码分支给提示，不靠匹配字符串猜状态。
 */
enum class CaptureRejectReason {

    /** 模板为空或纯空白：无扫描对象，不产引用清单。 */
    EMPTY_TEMPLATE,

    /** 模板长度超过 [CaptureRefLimits.MAX_TEMPLATE_LENGTH]；有界校验载荷，超量整版拒绝。 */
    TEMPLATE_TOO_LONG,

    /** 捕获组数非正（0 或负数）：正则没有可引用的组，模板引用无从核对。 */
    GROUP_COUNT_NON_POSITIVE,

    /** 捕获组数超过 [CaptureRefLimits.MAX_GROUP_COUNT]；病态正则不进本校验链路。 */
    GROUP_COUNT_OVER_LIMIT,

    /** 引用序号不是纯数字（花括号内为空 / 含字母 / 未闭合 / 整数溢出等非法语法）。 */
    NON_DIGIT_GROUP,

    /** 引用序号为 0：`$0` / `${0}` 取整段匹配，本校验口径按非法引用拒绝（与内核运行期口径不同，见冲突矩阵）。 */
    ZERO_GROUP,

    /** 模板扫描后一处合法引用都没有；纯文本模板不进本捕获组校验链路。 */
    NO_REFERENCES,

    /** 模板内引用次数超过 [CaptureRefLimits.MAX_REFERENCES]；有界清单，超量整版拒绝。 */
    REF_COUNT_OVER_LIMIT,
}

/**
 * 捕获组引用校验链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object CaptureRefLimits {

    /**
     * 替换模板字符长度上限（含本值，字符数）。
     *
     * 兜底说明：规格切片 01–27 与 `docs/落文-原文/落文-原文-04-八项新功能.md` grep 实测均无替换模板长度条目，
     * 此处兜底取 500；模板为单条规则的替换串，属有界校验载荷，超量整版拒绝，避免超长串拖垮逐字符扫描与留痕。
     * 取值对齐同域导入侧文本上限 `app/src/main/java/io/legado/app/ui/replace/ReplaceImportState.kt:86`
     * （`MAX_LINES = 500`）的有界载荷量级。
     */
    const val MAX_TEMPLATE_LENGTH: Int = 500

    /**
     * 单条模板内引用次数上限（含本值，处）。
     *
     * 兜底说明：规格切片未给单模板引用次数条目，此处兜底取 20；引用清单为有界列表，超量整版拒绝。
     * 取值对齐同域 UI 有界清单档位 `app/src/main/java/io/legado/app/ui/dict/DictGroupState.kt:188`
     * （`MAX_DICT_COUNT = 20`）与 `app/src/main/java/io/legado/app/ui/highlight/CrossPageHighlightState.kt:16`
     * （`MAX_FRAGMENT_COUNT = 20`）。
     */
    const val MAX_REFERENCES: Int = 20

    /**
     * 正则捕获组数上限（含本值，组）。
     *
     * 兜底说明：规格切片未给捕获组数条目，此处兜底取 50；病态深嵌套正则不进本校验链路。
     * 取值对齐同域执行队列档位 `app/src/main/java/io/legado/app/ui/replace/ReplaceBatchState.kt:84`
     * （`MAX_CHUNK_REPLACEMENTS = 50`）与内核留痕上限
     * `core/src/main/java/io/legado/app/core/rule/CleanRuleMatcher.kt:28`（`TRACE_LIMIT = 50`）。
     */
    const val MAX_GROUP_COUNT: Int = 50
}

/**
 * 捕获组引用校验状态机的全部状态；消费方必须穷尽分支，禁止漏分支后回退默认值。
 *
 * 终态三支：[Validated]（引用全部合法）/ [OutOfRange]（存在越界引用，逐条列出不静默）/
 * [Rejected]（前置闸或非法语法整版拒绝，带原因码与人读明细）。
 */
sealed interface CaptureRefState {

    /**
     * 已校验：模板内引用全部落在捕获组数范围内；引用清单按模板内出现顺序稳定排列。
     *
     * @property refs 合法引用清单，出现顺序即模板从左到右扫描序，不依赖哈希遍历序
     * @property groupCount 入参正则实际捕获组数
     * @property maxRefGroup 清单内最大引用序号；清单非空时 ≥1
     * @property refCount 引用计数，与 [refs] 长度一致
     */
    data class Validated(
        val refs: List<CaptureRef>,
        val groupCount: Int,
        val maxRefGroup: Int,
        val refCount: Int,
    ) : CaptureRefState

    /**
     * 越界：模板内存在序号大于捕获组数的引用；越界项逐条带回，不静默截断、不降级为合法态。
     *
     * @property outOfRange 越界引用清单，按出现顺序排列；每项序号均大于 [groupCount]
     * @property groupCount 入参正则实际捕获组数（可用组数）
     * @property maxRefGroup 全部引用（含越界项）中的最大序号，供界面一次性提示缺口
     * @property reason 人读明细，记录越界序号与可用组数
     */
    data class OutOfRange(
        val outOfRange: List<CaptureRef>,
        val groupCount: Int,
        val maxRefGroup: Int,
        val reason: String,
    ) : CaptureRefState

    /**
     * 拒绝：模板空 / 超长 / 捕获组数非法 / 序号非法 / 无引用 / 引用超上限；带原因码、人读明细、收到数量与上限值，
     * 不回退默认空态。
     *
     * @property reason 拒绝归类
     * @property message 人读明细，记录拒绝时的具体取值
     * @property receivedCount 实际收到的模板长度 / 引用数 / 组数；不适用时为 `null`
     * @property limit 触发拒绝的上限值（取自 [CaptureRefLimits]）；不适用时为 `null`
     */
    data class Rejected(
        val reason: CaptureRejectReason,
        val message: String,
        val receivedCount: Int?,
        val limit: Int?,
    ) : CaptureRefState
}

/**
 * 状态机事件（sealed 两类）；归约器按 `(state, event)` 纯函数迁移，不持有可变状态。
 */
sealed interface CaptureRefEvent {

    /**
     * 提交一段待校验的替换模板与该正则的捕获组数；归约器当场完成逐字符扫描与校验。
     *
     * @property template 替换模板原文（只读入参，归约器绝不回写）
     * @property groupCount 该正则实际捕获组数（0 起始正则的 `groupCount()` 口径，本件要求 ≥1）
     */
    data class RefSubmitted(
        val template: String,
        val groupCount: Int,
    ) : CaptureRefEvent

    /** 退出校验，回到无上下文基线（空模板拒绝态），不保留上一批引用清单。 */
    data object Reset : CaptureRefEvent
}

package io.legado.app.ui.dict

/**
 * 词条复制格式拼装的字段模型、档位、拒绝原因、sealed 状态、事件与集中阈值（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：词典词条上屏后需要把「词头 / 音标 / 词性 / 释义 / 例句」拼成可复制文本，分纯文本与
 * Markdown 两档；缺音标 / 词性要省略该段并显式回报，例句超条数上限要截断并标记，总长超硬上限、
 * 词头为空、释义为空、单字段超长要整段拒绝。若用可空字符串加布尔承载，省略、截断、拒绝会藏进
 * 可空字段；本件把每个出口写成 sealed 分支，消费方按态穷尽，不读成 `null` 兜底，也不静默降级。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；两档拼装规则与裁剪留痕的纯规则见 [DictCopyComposer]。
 * 查词命中定位归 [DictHitLocator]，词条候选匹配归 [DictLookupState]，词条互链跳转归 [LinkJumpMachine]，
 * 分组归 [DictGroupMachine]；本件只面向「已选定词条的字段集合」出可复制文本，不做查词、不做版本
 * 比较、不做分组与互链。
 */

/**
 * 词条可复制字段集合；音标 / 词性可空，空段在拼装时省略并回报。
 *
 * @property headword 词头（必填，去空白后不得为空）
 * @property phonetic 音标（可空；`null` 或空白表示无音标段）
 * @property partOfSpeech 词性（可空；`null` 或空白表示无词性段）
 * @property senses 释义列表（必填非空；每条为一个义项）
 * @property examples 例句列表（可为空集合；超出 [DictCopyLimits.MAX_EXAMPLE_COUNT] 的前段截断并标记）
 */
data class DictCopyEntry(
    val headword: String,
    val phonetic: String?,
    val partOfSpeech: String?,
    val senses: List<String>,
    val examples: List<String>,
)

/**
 * 复制输出档位：封闭两档，纯文本走全角分隔符，Markdown 走强调与列表标记。
 */
enum class DictCopyTier {
    /** 纯文本档：全角分隔符与「例：」前缀，不含 Markdown 强调 / 列表符号。 */
    PLAIN_TEXT,

    /** Markdown 档：词头加粗、音标 / 词性斜体、释义项目列表、例句引用块。 */
    MARKDOWN,
}

/**
 * 被省略 / 被裁剪的字段名：拼装结果显式回报缺哪一段，不靠读文本猜。
 */
enum class DictCopyField {
    /** 词头段（必填，缺失走拒绝态，不进省略列表）。 */
    HEADWORD,

    /** 音标段：输入为空，拼装时省略。 */
    PHONETIC,

    /** 词性段：输入为空，拼装时省略。 */
    PART_OF_SPEECH,

    /** 释义段。 */
    SENSE,

    /** 例句段。 */
    EXAMPLE,
}

/**
 * 拒绝原因码：与 [DictCopyState.Rejected] 一一对应，供上层按码分支提示，不靠匹配字符串猜原因。
 */
enum class DictCopyRejectReason {
    /** 词头为空：去空白后长度为 0，不发起拼装。 */
    BLANK_HEADWORD,

    /** 档位未知：传入档位为 `null`，不猜测默认档。 */
    UNKNOWN_TIER,

    /** 释义为空：释义列表为空或全部空白，无可拼装义项。 */
    EMPTY_SENSES,

    /** 总长超硬上限：拼装文本超 [DictCopyLimits.MAX_TOTAL_LENGTH]，整段拒绝，不静默截断总长。 */
    TOTAL_TOO_LONG,

    /** 单字段超长：词头 / 音标 / 词性 / 单条释义 / 单条例句超 [DictCopyLimits.MAX_FIELD_LENGTH]。 */
    FIELD_TOO_LONG,
}

/**
 * 复制拼装集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 *
 * 〔规格出处〕规格切片与词库格式文档未给复制文本总长 / 单字段长度 / 例句条数上限，下列数值为边界
 * 兜底（取值理由见交付报告 §交付）；若后续规格补条目，应先回改本对象常量，再改测试夹具。
 * 另：`DictLookupLimits.MAX_QUERY_LENGTH=60`（DictLookupState.kt:77）口径只约束「输入查询词」归一
 * 长度，不借用为复制输出长度；复制文本面向剪贴板单条粘贴，量级与输入框不同。
 */
object DictCopyLimits {

    /** 拼装文本可受理的最大字符数（UTF-16 码元计）；超出落 [DictCopyRejectReason.TOTAL_TOO_LONG]。 */
    const val MAX_TOTAL_LENGTH: Int = 4000

    /** 单个字段（词头 / 音标 / 词性 / 单条释义 / 单条例句）可受理的最大字符数；超出落 [DictCopyRejectReason.FIELD_TOO_LONG]。 */
    const val MAX_FIELD_LENGTH: Int = 300

    /** 回报例句条数上限；超出保留前段并置 `truncated`，被裁例句不静默丢弃。 */
    const val MAX_EXAMPLE_COUNT: Int = 5
}

/**
 * 复制拼装状态机的全部出口；消费方按态穷尽分支，禁止把空集读成 `null` 或静默兜底。
 */
sealed interface DictCopyState {

    /** 原始词头；拒绝态保留原始词头供提示回显。 */
    val headword: String

    /**
     * 已拼装：两档之一出可复制文本。
     *
     * @property text 拼装完成的可复制文本；行分隔固定为换行符
     * @property actualLength 文本实际字符数（UTF-16 码元计），恒等于 `text.length`
     * @property truncated `true` 表示例句超 [DictCopyLimits.MAX_EXAMPLE_COUNT] 已按上限截断并显式标记
     * @property omittedFields 输入为空而省略的字段；固定按音标、词性顺序排列，不含必填段
     */
    data class Assembled(
        override val headword: String,
        val text: String,
        val actualLength: Int,
        val truncated: Boolean,
        val omittedFields: List<DictCopyField>,
    ) : DictCopyState

    /**
     * 拒绝：输入不可受理，带原因码与说明；不降级为空文本，也不返回空串剪贴板内容。
     *
     * @property reasonCode 拒绝类别
     * @property reason 可展示的拒绝说明，带上限数值或空白判定口径
     */
    data class Rejected(
        override val headword: String,
        val reasonCode: DictCopyRejectReason,
        val reason: String,
    ) : DictCopyState
}

/**
 * 复制拼装事件（sealed 两类：提交拼装、复位）。事件只携原始字段集合与档位，裁剪在拼装器内完成。
 */
sealed interface DictCopyEvent {

    /**
     * 提交拼装：对一条词条按指定档位拼可复制文本。
     *
     * @property entry 词条字段集合，未裁剪
     * @property tier 输出档位；`null` 落 [DictCopyRejectReason.UNKNOWN_TIER]
     */
    data class Compose(val entry: DictCopyEntry, val tier: DictCopyTier?) : DictCopyEvent

    /** 复位：清空上一轮拼装结果，回到待提交状态。 */
    data object Reset : DictCopyEvent
}

package io.legado.app.ui.dict

/**
 * 查词输入归一与候选键生成的 sealed 状态、事件、原因码与集中阈值（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：词典弹窗键入串在发往取候选之前，需要先把「首尾空白、连续空白、全半角、大小写、
 * 零宽污染」收成同口径词面，并生成确定性候选键序列；超长、含控制字符、纯空白三类边界若混进
 * 可空字段，会在下游静默降级成一次空查询。本件把每个出口钉成 sealed 分支：已归一 / 已清空 /
 * 拒绝（带细分原因与码点），消费方按态穷尽，不许读成 `null` 兜底，也不许静默截断。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；归一规则与键序列生成见 [DictQueryNormalizer]。
 * 查词链路九态迁移归 WB03 [DictLookupState] / [DictLookupReducer]；缓存键归一归 core/dict
 * [io.legado.app.core.dict.DictCachePolicy]，本件不越界复用其私有 helper。
 */

/**
 * 归一结果模型：原始输入、归一串与候选键序列三者同包携带，供接线层回读原串留痕、拿归一串发查词、
 * 拿键序列做缓存 / 历史匹配。
 *
 * @property raw 用户原始输入（未改动，留痕用）
 * @property normalized 归一后的词面；已折叠空白、全角转半角、小写、去零宽
 * @property keys 候选键序列；左到右确定序，首现去重，不依赖 hash 序
 */
data class DictQueryNormResult(
    val raw: String,
    val normalized: String,
    val keys: List<String>,
)

/**
 * 拒绝细分原因码：与 [DictQueryState.Rejected] 分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。
 */
enum class DictQueryRejectReason {

    /** 输入超长：归一后长度超 [DictQueryLimits.MAX_QUERY_LENGTH]，显式拒绝，不发取候选请求。 */
    TOO_LONG,

    /** 含控制字符：出现 U+0000–U+001F 中未被空白折叠覆盖的控制码，拒绝并带首个违规码点。 */
    CONTROL_CHAR,
}

/**
 * 状态原因码：与 sealed 分支一一对应，不靠匹配字符串猜状态。
 */
enum class DictQueryReasonCode {

    /** 已归一：词面合法，归一串与键序列随态携带。 */
    NORMALIZED,

    /** 已清空：空串或归一后纯空白，无可查词面。 */
    CLEARED,

    /** 拒绝：超长 / 含控制字符，带细分原因与留痕信息。 */
    REJECTED,
}

/**
 * 查词输入归一集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object DictQueryLimits {

    /**
     * 归一后查询词长度上限；与 WB03 查词链路共用同一字长表，不在本件另立一套（W22 防双口径）。
     *
     * 回源：[DictLookupLimits.MAX_QUERY_LENGTH]
     * （`app/src/main/java/io/legado/app/ui/dict/DictLookupState.kt:77`，取值 60）；
     * core 侧缓存键上限 `DictCacheLimits.MAX_KEY_LENGTH` 同为 60
     * （`core/src/main/java/io/legado/app/core/dict/DictCacheState.kt:40`）。
     * 规格切片 08 / 09 未给查词输入长度条目，本常量属复用既有兜底口径，不在本件新拟数值。
     */
    const val MAX_QUERY_LENGTH: Int = DictLookupLimits.MAX_QUERY_LENGTH
}

/**
 * 查词输入归一状态（sealed 三态；调用方按原因码 / 按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface DictQueryState {

    /** 用户原始输入（未归一，留痕用）。 */
    val raw: String

    /** 状态原因码；与本分支一一对应。 */
    val reasonCode: DictQueryReasonCode

    /**
     * 已归一：词面合法，归一串与候选键序列随态携带。
     *
     * @property normalized 归一后的词面
     * @property keys 候选键序列（左到右确定序）；[keyCount] 即其长度
     */
    data class Normalized(
        override val raw: String,
        val normalized: String,
        val keys: List<String>,
    ) : DictQueryState {
        override val reasonCode: DictQueryReasonCode = DictQueryReasonCode.NORMALIZED

        /** 候选键数量；与 [keys] 长度一致，供上层不展开列表即可计数。 */
        val keyCount: Int get() = keys.size
    }

    /**
     * 已清空：原始输入为空串，或归一后只剩空白；无可查词面，不发起取候选。
     *
     * @property normalized 归一后空串（恒为 `""`），便于与已归一态对齐字段读法
     */
    data class Cleared(
        override val raw: String,
        val normalized: String = "",
    ) : DictQueryState {
        override val reasonCode: DictQueryReasonCode = DictQueryReasonCode.CLEARED
    }

    /**
     * 拒绝：超长或含控制字符；显式拒绝本次输入，不静默截断、不剥除违规字符后放行。
     *
     * @property reason 细分拒绝类别
     * @property detail 可展示的拒绝说明；超长带上限数值，控制字符带码点
     * @property offendingCodepoint 首个违规控制字符码点；超长态为 `null`
     * @property rawLength 触发拒绝的原始输入长度（字符计），留痕用
     */
    data class Rejected(
        override val raw: String,
        val reason: DictQueryRejectReason,
        val detail: String,
        val offendingCodepoint: Int?,
        val rawLength: Int,
    ) : DictQueryState {
        override val reasonCode: DictQueryReasonCode = DictQueryReasonCode.REJECTED
    }
}

/**
 * 查词输入事件（sealed 两类：键入变更、清空复位）。
 */
sealed interface DictQueryEvent {

    /**
     * 键入变更：每次输入变更带来原始串；归一与键生成在归一器内完成，事件只携原始文本。
     *
     * @property raw 用户原始输入，未归一
     */
    data class InputChanged(val raw: String) : DictQueryEvent

    /** 清空复位：输入框被清空 / 弹窗复位，回到已清空态。 */
    data object Clear : DictQueryEvent
}

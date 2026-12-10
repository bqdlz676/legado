package io.legado.app.ui.txt

/**
 * 纯文本（txt）导入前「头部字节 → 编码裁决 + 正文起始偏移」判定的模型、sealed 状态、
 * 依据码、拒绝原因码与集中阈值（纯 Kotlin，不碰平台、视图类型、文件 IO 与时钟）。
 *
 * 为什么存在：txt 书导入前需要回答「头部 BOM 声明了什么编码、无 BOM 时该按 UTF-8 /
 * GB18030 / UTF-16 哪一套解、BOM 占掉了几个字节、探测不到时按哪套兜底」。若用可空
 * 编码名加布尔承载，空字节串、仅 BOM 无正文、BOM 与正文矛盾、样本不足、非法 UTF-8
 * 这些边界会藏进默认值兜底；本件把每个出口钉成 sealed 分支，消费方按态穷尽，不读成
 * `null` 兜底，也不静默降级。
 *
 * 〔判定口径〕
 * - BOM 优先：头部命中 BOM 即按 BOM 编码裁决，正文起始偏移等于 BOM 字节长度；
 * - 无 BOM 时固定优先序：严格 UTF-8 > GB18030 区间命中 > 无 BOM UTF-16 零字节模式；
 *   同输入两次调用结果一致，并列时按此序确定，不引入随机源；
 * - 探测不到（非法 UTF-8 且无本地编码 / UTF-16 模式命中）落兜底编码分支，不抛异常；
 * - 空字节串、仅 BOM 无正文、BOM 与正文矛盾、前缀过短且非 ASCII 落拒绝分支，带原因码。
 *
 * 〔分工〕本件只定义模型、状态与阈值；BOM 识别、UTF-8 严格扫描、GB18030 区间计数与
 * UTF-16 零字节模式判定规则见 [TxtEncodingDetector]。本件不打开文件、不读 Prefs、
 * 不接视图层；既有多候选打分探测归 `core/charset/CharsetDetector`，HTML meta 编码
 * 探测归 `utils/EncodingDetect`，UTF-8 BOM 字符串剥离归 `utils/Utf8BomUtils`。
 */

/**
 * 编码裁决依据码：每条结论给出可回源的判定证据；新增依据必须对应探测规则里的某条命中。
 */
enum class TxtEncodingEvidence {

    /** 文件头三字节 EF BB BF，UTF-8 BOM，硬证据。 */
    BOM_UTF8,

    /** 文件头两字节 FF FE，UTF-16LE BOM，硬证据。 */
    BOM_UTF16_LE,

    /** 文件头两字节 FE FF，UTF-16BE BOM，硬证据。 */
    BOM_UTF16_BE,

    /** 字节流通过 UTF-8 逐字节严格校验，无非法序列。 */
    STRICT_UTF8,

    /** GB18030 / GBK 双字节（含四字节）区间命中。 */
    GB18030_RANGE_HIT,

    /** 无 BOM，但单奇偶位零字节占比达到 UTF-16 模式阈值。 */
    UTF16_ZERO_PATTERN,

    /** 样本过短且全 ASCII，按兜底 UTF-8 先行解码，交接线层取更长头部复核。 */
    FALLBACK_UTF8,

    /** 非法 UTF-8 且无其它候选命中，按兜底 GB18030 先行解码，交接线层重试。 */
    FALLBACK_GB18030,
}

/**
 * 拒绝原因码：与 [TxtEncodingState.TxtEncodingRejected] 分支一一对应，供上层按码
 * 分支处理，不靠匹配字符串猜原因。
 */
enum class TxtEncodingRejectReason {

    /** 空字节串：前缀长度为零，连 BOM 都无从识别。 */
    EMPTY_INPUT,

    /** 仅 BOM 无正文：BOM 之后没有可解码字节。 */
    BOM_ONLY,

    /** BOM 与正文矛盾：BOM 声明的编码与后续正文严格校验结果不一致，不替 BOM 静默背书。 */
    BOM_CONTRADICTION,

    /** 前缀不足三字节且含非 ASCII 字节：样本量不足以判 BOM 与多字节编码。 */
    SHORT_PREFIX,
}

/**
 * 编码判定集中阈值与编码名常量：阈值与编码名只在此处出现一次，改口径只改本对象，
 * 不在探测器与调用方散落魔法数。
 */
object TxtEncodingLimits {

    /**
     * UTF-16 零字节判定阈值：单一奇偶位零字节占比达到本值即出 UTF-16 候选。
     *
     * 锚点：`core/src/main/java/io/legado/app/core/charset/CharsetDetector.kt:40`
     * `UTF16_ZERO_RATIO: Float = 0.30f`，本件同口径沿用，不另立阈值。
     */
    const val UTF16_ZERO_RATIO: Float = 0.30f

    /**
     * 短前缀下限（字节）：低于此值不做三字节 BOM 与多字节区间判定。
     *
     * 兜底取值：UTF-8 BOM 最长三字节，不足三字节连 UTF-8 BOM 都判不全；取值 3。
     */
    const val SHORT_PREFIX_BYTES: Int = 3

    /** 候选编码名：一律 String 常量，不用 Char 字面量，不在代码面散落裸编码名。 */
    const val CHARSET_UTF8: String = "UTF-8"

    /** UTF-16 小端编码名（含 BOM 与无 BOM 零字节模式两种出处）。 */
    const val CHARSET_UTF16_LE: String = "UTF-16LE"

    /** UTF-16 大端编码名（含 BOM 与无 BOM 零字节模式两种出处）。 */
    const val CHARSET_UTF16_BE: String = "UTF-16BE"

    /** 本地多字节编码名：GB18030 区间命中与非法 UTF-8 兜底共用。 */
    const val CHARSET_GB18030: String = "GB18030"
}

/**
 * 编码判定状态机全部出口；消费方按态穷尽分支，禁止把拒绝读成 `null` 或静默兜底。
 */
sealed interface TxtEncodingState {

    /**
     * 已裁决：BOM 硬证据或无 BOM 下规则命中，给出编码名、正文起始偏移与依据码。
     *
     * @property charset 裁决编码名（[TxtEncodingLimits] 常量之一）
     * @property bodyOffset 正文起始偏移：BOM 已消费字节数；无 BOM 为 0
     * @property evidence 命中依据码，可回源到探测规则
     * @property note 人读短句，写清命中哪条规则，不携带解码句柄
     */
    data class TxtEncodingResolved(
        val charset: String,
        val bodyOffset: Int,
        val evidence: TxtEncodingEvidence,
        val note: String,
    ) : TxtEncodingState

    /**
     * 兜底裁决：探测依据不足，按固定兜底编码先行解码；接线层应取更长头部复核，
     * 或解码失败后按候选顺序降级重试。
     *
     * @property charset 兜底编码名
     * @property bodyOffset 正文起始偏移；兜底分支无 BOM，恒为 0
     * @property evidence 兜底依据码（[TxtEncodingEvidence.FALLBACK_UTF8] /
     *   [TxtEncodingEvidence.FALLBACK_GB18030]）
     * @property note 人读短句，写清为何走兜底
     */
    data class TxtEncodingFallback(
        val charset: String,
        val bodyOffset: Int,
        val evidence: TxtEncodingEvidence,
        val note: String,
    ) : TxtEncodingState

    /**
     * 拒绝：边界输入不进入裁决；携带原因码、人读说明、BOM 已消费偏移（如有）与
     * 命中依据（如有，无依据时为 `null` 但分支本身不缺失）。
     *
     * @property reason 机器判定的拒绝原因码
     * @property message 人读说明，写清命中哪类边界与口径
     * @property bodyOffset BOM 已消费字节数；无 BOM 场景为 0
     * @property evidence 命中的 BOM 依据码；无依据时为 `null`
     */
    data class TxtEncodingRejected(
        val reason: TxtEncodingRejectReason,
        val message: String,
        val bodyOffset: Int,
        val evidence: TxtEncodingEvidence?,
    ) : TxtEncodingState
}

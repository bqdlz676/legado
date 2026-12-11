package io.legado.app.ui.about

/**
 * 关于页应用版本串比较与更新提示判定的段模型、sealed 状态、事件与集中阈值
 * （纯 Kotlin，不碰平台、视图类型与 SharedPreferences）。
 *
 * 为什么存在：关于页 / 手动检查更新需要回答「远端版本是否高于本机、是否该弹更新提示、
 * 两端版本串是否合法」。若用可空版本号加布尔承载，空串、非数字段、段数不等、前导零、
 * 超长段、非 ASCII 后缀这些边界会藏进默认值兜底；本件把每个出口钉成 sealed 分支，
 * 消费方按态穷尽，不读成 `null` 兜底，也不静默降级。
 *
 * 〔比较口径 · 语义化版本〕
 * - 数字段逐段数值比较：`1.10` 高于 `1.9`，不按字符串字典序；
 * - 段数不等时缺段补 0：`1.9` 与 `1.9.0` 相同，`2.0.0` 高于 `1.9`；
 * - 预发布后缀参与优先级：正式版高于同核心段的预发布版；预发布标识符链按
 *   「数字标识符比数值、字母标识符比 ASCII 字典序、数字 < 字母、短链 < 长链」裁决；
 * - 构建元数据（`+` 之后）不参与优先级，只随规范化串回带留痕；
 * - 相等判定序：核心段与预发布链全等才判 SAME，构建元数据不同不改主序。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；解析、逐段比较与提示裁决规则见
 * [VersionCompareJudger]。本件不联网、不读本机版本号、不接下载与弹窗；
 * 远端发布清单筛选归 `help/update/AppUpdateSelector`，词典包版本归 `ui/dict`，
 * 设置项联动归 `ui/config/SettingRuleResolver`，文件排序归 `ui/file/FileSortPlanner`。
 */

/**
 * 候选版本相对本机版本的概念序：只描述谁高谁低，不携带弹窗与下载去向。
 */
enum class VersionCompareOrder {
    /** 候选核心段（含预发布链）高于本机。 */
    NEWER,

    /** 候选与本机核心段、预发布链一致。 */
    SAME,

    /** 候选低于本机，属版本倒退嫌疑。 */
    OLDER,
}

/**
 * 更新提示裁决出口类别：只描述去向，不携下载句柄与忽略版本配置。
 */
enum class VersionCompareVerdict {
    /** 可提示更新：候选严格高于本机，上层可据此弹更新提示。 */
    UPDATE_AVAILABLE,

    /** 已是最新：两端一致，不提示。 */
    UP_TO_DATE,

    /** 版本倒退嫌疑：候选低于本机，拒绝按升级处理，留痕交上层裁决。 */
    DOWNGRADE_SUSPECT,
}

/**
 * 版本串拒绝原因码：与 [VersionCompareState.Rejected] 分支一一对应，
 * 供上层按码分支提示，不靠匹配字符串猜原因。
 */
enum class VersionCompareRejectReason {
    /** 空串：去空白后版本串为空，连主版本段都没有。 */
    EMPTY_VERSION,

    /** 空段：连续点号、首尾点号导致某一段是空串。 */
    EMPTY_SEGMENT,

    /** 段含非数字：某一段出现字母 / 符号，或预发布标识符含非法 ASCII 标点。 */
    SEGMENT_NOT_NUMERIC,

    /** 段数超上限：核心段数超过 [VersionCompareLimits.MAX_SEGMENT_COUNT]。 */
    SEGMENT_COUNT_OVER_CAP,

    /** 段超长：某一段数字位宽超过 [VersionCompareLimits.MAX_SEGMENT_DIGITS]，进入溢出区。 */
    SEGMENT_OVERFLOW,

    /** 非 ASCII 后缀：预发布 / 构建后缀含 ASCII 之外的字符。 */
    NON_ASCII_SUFFIX,

    /** 版本串超长：原始版本串长度超过 [VersionCompareLimits.MAX_VERSION_LENGTH]。 */
    VERSION_TOO_LONG,
}

/**
 * 预发布链上的单个标识符：数字标识符比数值，字母标识符比 ASCII 字典序，二者数字 < 字母。
 */
sealed class VersionComparePreReleaseId {

    /** 纯数字标识符；值已按十进制数值解析，前导零不影响大小。 */
    data class Numeric(val value: Long) : VersionComparePreReleaseId()

    /** 字母（含字母数字混合）标识符；按 ASCII 字典序比较。 */
    data class Alphanumeric(val text: String) : VersionComparePreReleaseId()
}

/**
 * 解析后的应用版本：核心数字段 + 可选预发布链 + 可选构建元数据；不可变，比较时缺段补 0。
 *
 * @property segments 核心数字段（主 / 次 / 修订 / …），解析后段值非负
 * @property preRelease 预发布标识符链；`null` 表示正式版无预发布后缀
 * @property buildMetadata 构建元数据原文（不含前导 `+`）；不参与优先级，仅留痕
 * @property normalized 规范化版本串，如 `1.10.3`、`1.10.3-beta.2`、`1.10.3+build.7`
 */
data class VersionCompareVersion(
    val segments: List<Long>,
    val preRelease: List<VersionComparePreReleaseId>?,
    val buildMetadata: String?,
    val normalized: String,
)

/**
 * 版本比较集中阈值：段数上限、段内数字位宽、版本串长度上限只在此处出现一次，
 * 改口径只改本对象，不在解析器与调用方散落魔法数。
 */
object VersionCompareLimits {

    /**
     * 核心段数上限。
     *
     * 锚点：`app/src/main/java/io/legado/app/ui/dict/DictUpdateState.kt:160`
     * `MAX_SEGMENT_COUNT = 4`；`app/src/main/java/io/legado/app/ui/dict/DictPackVersionState.kt:107`
     * 同值 4。本件同为「主.次.修订.附加」四段式量级，沿用 4；超出四段视为非规范版本串进拒绝态。
     */
    const val MAX_SEGMENT_COUNT: Int = 4

    /**
     * 单段数字位宽上限（十进制位数）。
     *
     * 兜底口径：规格切片与既有版本件均无单段位宽条目；取 9——9 位为十亿位边界，
     * 超过 9 位即进入 Int 十位溢出区，Long 虽可解析，但版本段位宽锁 9 位防超长串吞比较预算；
     * 预发布数字标识符同口径。规格补条目后回填此处并改单测夹具。
     */
    const val MAX_SEGMENT_DIGITS: Int = 9

    /**
     * 版本串长度上限（字符）。
     *
     * 锚点：`app/src/main/java/io/legado/app/ui/dict/DictPackVersionState.kt:123`
     * `MAX_VERSION_LENGTH = 64`；常规 `主.次.修订[-预发布][+构建]` 形态远短于此，
     * 超 64 字符多为串被拼入相邻元数据，按非法拒绝。
     */
    const val MAX_VERSION_LENGTH: Int = 64
}

/**
 * 版本比较状态机全部出口；消费方按态穷尽分支，禁止把拒绝读成 `null` 或静默兜底。
 */
sealed interface VersionCompareState {

    /**
     * 待比较：复位后的初始态，不携带任何版本串；比较发起前的空出口，不伪装成已裁决或拒绝。
     */
    object Idle : VersionCompareState

    /**
     * 已裁决：两侧版本串均合法，给出概念序、提示去向与两端规范化版本串。
     *
     * @property current 本机解析版本
     * @property candidate 远端候选解析版本
     * @property order 候选相对本机的概念序
     * @property verdict 更新提示裁决去向
     * @property currentNormalized 本机端规范化版本串（原样回带）
     * @property candidateNormalized 候选端规范化版本串（原样回带）
     */
    data class Adjudicated(
        val current: VersionCompareVersion,
        val candidate: VersionCompareVersion,
        val order: VersionCompareOrder,
        val verdict: VersionCompareVerdict,
        val currentNormalized: String,
        val candidateNormalized: String,
    ) : VersionCompareState

    /**
     * 拒绝：输入校验未过，不进入任何裁决态；携带原因码、人读说明与两侧原始版本串以便上层修正。
     *
     * @property reason 机器判定的拒绝原因码
     * @property message 人读说明，写清命中哪一侧、哪一段与阈值口径
     * @property currentRaw 本机端原始版本串（原样回带，未解析）
     * @property candidateRaw 候选端原始版本串（原样回带，未解析）
     */
    data class Rejected(
        val reason: VersionCompareRejectReason,
        val message: String,
        val currentRaw: String,
        val candidateRaw: String,
    ) : VersionCompareState
}

/**
 * 状态机事件：发起一轮版本比较，或复位回待比较态。
 */
sealed interface VersionCompareEvent {

    /**
     * 用两侧原始版本串发起一轮比较。
     *
     * @property currentRaw 本机版本串
     * @property candidateRaw 远端候选版本串
     */
    data class Compare(
        val currentRaw: String,
        val candidateRaw: String,
    ) : VersionCompareEvent

    /** 复位回待比较态；本件状态迁移无内部可变状态，复位由上层持有。 */
    object Reset : VersionCompareEvent
}

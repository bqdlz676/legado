package io.legado.app.ui.error

/**
 * 错误提示分级与重试入口可见性判定的配置模型、目录映射、sealed 计划状态与集中阈值
 * （纯 Kotlin，零 android / 零 androidx import，可在纯 JVM 下单测）。
 *
 * 为什么存在：界面层收到一批错误条目时，需要一条固定出口链：
 * 「错误码映射提示级别 → 不可重试类不出重试按钮 → 连续同类错误合并计数 →
 * 致命错误升级为提示条」。若把级别、可重试性、合并计数藏进 ViewModel 的可空字段，
 * 未知错误码、空白消息、同类风暴、致命与可重试自相矛盾、负数已试次数、空列表这些脏输入
 * 会静默降级成默认提示；本件把每个出口钉成 sealed 分支，消费方按态穷尽，
 * 禁 `null` 兜底、禁静默降级、禁空白态。
 *
 * 〔分域边界（W22）〕本件只管「一批错误条目的纯规则分级与提示计划」：不碰网络 IO、
 * 不碰磁盘写、不起协程、不读系统时钟、不绑定视图控件。退避节奏归
 * `ui/download/DownloadRetryPlanner`；书库数据体检严重级归 `core/health/LibraryHealthScan`；
 * 本件与上述各域只通过纯数据字段交接，不互相引用其类型。
 */

/**
 * 错误 HUD 集中阈值：魔法数只在此处出现一次，改口径只改本对象，规划器与测试都回源这里。
 */
object ErrorHudLimits {

    /**
     * 最大允许连续重试次数：已试次数达到本值即隐藏重试入口；小于本值才保留按钮。
     *
     * 〔W21 锚点〕先例同域 `app/src/main/java/io/legado/app/ui/download/DownloadQueueState.kt:52`
     * `DEFAULT_MAX_ATTEMPTS = 3`，沿用三次量级；负值由守卫闸拒绝，取 0 属确定语义：
     * 首次失败即耗尽收口，不视为非法配置。
     */
    const val MAX_RETRIES: Int = 3

    /**
     * 连续同类错误合并计数上限：同一错误码连续出现超过本值即整批拒绝，交接线层
     * 分流 / 上报，本件不在内部做截断降级。
     *
     * 〔W21 兜底取值〕规格切片与既有提示类件均无连续风暴条目阈值；取 5——一条提示条
     * 上同码重复 5 次以内可合并展示，超过即视为风暴，需接线层介入。规格补条目后回填此处。
     */
    const val MAX_MERGE_COUNT: Int = 5
}

/**
 * 提示级别：信息 < 警告 < 错误 < 致命。
 *
 * 为什么分四级：接线层按级别决定挂气泡还是升级提示条；排序权重冻结在 [rank]，
 * 禁在分支里另写魔法序。
 */
enum class HudLevel {

    /** 信息：可后处理的提示项，不打断当前操作。 */
    INFO,

    /** 警告：弱网 / 限流等可恢复问题，通常保留重试入口。 */
    WARNING,

    /** 错误：操作失败，多数不可自动恢复，不出重试按钮。 */
    ERROR,

    /** 致命：数据源失效等必须升级为提示条的问题，不出重试按钮。 */
    FATAL;

    /** 稳定排序权重：信息 0、警告 1、错误 2、致命 3。 */
    val rank: Int get() = ordinal
}

/**
 * 错误可重试性归类：目录码上自带口径，避免接线层再查表猜能不能重试。
 */
enum class ErrorKind {

    /** 可重试：弱网 / 超时 / 限流类，保留重试入口。 */
    RETRYABLE,

    /** 不可重试：解析 / 鉴权 / 缺内容类，不出重试按钮。 */
    NON_RETRYABLE,

    /** 致命：数据源失效类，升级提示条，不出重试按钮。 */
    FATAL,
}

/**
 * 已知错误码目录：码值冻结，接线层按码回源；每个码挂默认级别与可重试归类。
 *
 * @property code 错误码原文标识（入参条目按此匹配）
 * @property level 该码默认提示级别
 * @property kind 该码默认可重试归类
 */
enum class ErrorHudErrorCode(
    val code: String,
    val level: HudLevel,
    val kind: ErrorKind,
) {

    /** 网络不可用：弱网，可重试，警告级。 */
    NETWORK_UNAVAILABLE("network_unavailable", HudLevel.WARNING, ErrorKind.RETRYABLE),

    /** 请求超时：可重试，警告级。 */
    TIMEOUT("timeout", HudLevel.WARNING, ErrorKind.RETRYABLE),

    /** 触发限流：可重试，警告级。 */
    RATE_LIMITED("rate_limited", HudLevel.WARNING, ErrorKind.RETRYABLE),

    /** 内容解析失败：不可重试，错误级。 */
    PARSE_FAILED("parse_failed", HudLevel.ERROR, ErrorKind.NON_RETRYABLE),

    /** 鉴权失败：不可重试，错误级。 */
    AUTH_FAILED("auth_failed", HudLevel.ERROR, ErrorKind.NON_RETRYABLE),

    /** 内容缺失：不可重试，错误级。 */
    CONTENT_MISSING("content_missing", HudLevel.ERROR, ErrorKind.NON_RETRYABLE),

    /** 数据源失效：致命，升级提示条，不出重试按钮。 */
    SOURCE_DEAD("source_dead", HudLevel.FATAL, ErrorKind.FATAL);

    companion object {

        /**
         * 按原文码解析目录项；未命中返回 [ErrorHudCodeMapping.Unknown]，不用可空逃逸。
         */
        fun resolve(raw: String): ErrorHudCodeMapping {
            val matched = entries.firstOrNull { it.code == raw }
                ?: return ErrorHudCodeMapping.Unknown(raw)
            return ErrorHudCodeMapping.Known(matched)
        }
    }
}

/**
 * 错误码解析结果：目录命中 / 未命中两态穷尽；未命中保留原始码备查，不造占位目录项。
 */
sealed interface ErrorHudCodeMapping {

    /** 目录命中：带出匹配到的已知码。 */
    data class Known(val code: ErrorHudErrorCode) : ErrorHudCodeMapping

    /** 目录未命中：保留原始错误码字符串，交守卫闸整批拒绝。 */
    data class Unknown(val raw: String) : ErrorHudCodeMapping
}

/**
 * 单条错误条目快照（只读入参，规划器不回写、不就地改动）。
 *
 * @property code 错误码原文标识；未命中目录落拒绝态
 * @property message 人类可读说明；空白（trim 后为空）落拒绝态
 * @property fatal 条目侧致命标记；与 [retryable] 同时为真属自相矛盾，落拒绝态
 * @property retryable 条目侧可重试标记；与 [fatal] 同时为真属自相矛盾，落拒绝态
 */
data class ErrorHudEntry(
    val code: String,
    val message: String,
    val fatal: Boolean,
    val retryable: Boolean,
)

/**
 * 连续同类错误合并组：同一错误码连续出现的条目压成一组，计数为连续条数。
 *
 * @property code 错误码原文标识
 * @property level 该组提示级别（取目录默认级别）
 * @property kind 该组可重试归类
 * @property message 组内首条消息原值（空白消息已在守卫闸挡回，此处非空）
 * @property repeatCount 连续同类计数（≥1）
 */
data class ErrorHudGroup(
    val code: String,
    val level: HudLevel,
    val kind: ErrorKind,
    val message: String,
    val repeatCount: Int,
)

/**
 * 拒绝细分码：与 [ErrorHudPlan.Rejected] 一一对应；每条守卫闸一个码，原因可直接展示核对。
 */
enum class ErrorHudRejectReason {

    /** 已重试次数为负：次数 < 0 切不出重试耗尽判定；整批拒绝，不静默夹取为 0。 */
    NEGATIVE_RETRIES,

    /** 错误码未知：原文码不在目录内；整批拒绝，不按默认级别猜测兜底。 */
    UNMAPPED_CODE,

    /** 错误消息为空白：trim 后为空；整批拒绝，不造占位消息。 */
    BLANK_MESSAGE,

    /** 连续同类错误超上限：同码连续条数 > [ErrorHudLimits.MAX_MERGE_COUNT]；整批拒绝分流。 */
    MERGE_OVERFLOW,

    /** 致命与可重试同时成立：条目侧 fatal 与 retryable 双真，语义自相矛盾；整批拒绝。 */
    FATAL_RETRYABLE_CONFLICT,
}

/**
 * 错误提示计划状态（sealed 分支；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 *
 * 纯函数输出：同输入两次计划逐项一致；不读时钟、不引随机源、不起协程。
 */
sealed interface ErrorHudPlan {

    /**
     * 空错误列表：入参条目为空集合；确定序空结果，不出任何提示组、不出重试按钮，
     * 不返回 `null`、不造占位条目。
     */
    data object Idle : ErrorHudPlan

    /**
     * 计划就绪：条目全部通过守卫闸，分级 / 重试入口 / 合并计数已定格。
     *
     * @property level 本批最高提示级别（按级别权重取最高）
     * @property retryVisible 重试入口是否可见：仅当全组均可重试且未达重试上限
     * @property banner 是否升级提示条：级别为 [HudLevel.FATAL] 时为真
     * @property groups 连续同类合并组（次序按入参先后）
     * @property totalCount 条目总数（各组重复计数之和）
     */
    data class Ready(
        val level: HudLevel,
        val retryVisible: Boolean,
        val banner: Boolean,
        val groups: List<ErrorHudGroup>,
        val totalCount: Int,
    ) : ErrorHudPlan

    /**
     * 拒绝：守卫闸挡回；不产出提示计划。拒绝态为终态，后续重算按新入参走。
     *
     * @property reason 拒绝细分码
     * @property reasonText 可展示的拒绝原因说明（中文短句，可直接供上层核对）
     */
    data class Rejected(
        val reason: ErrorHudRejectReason,
        val reasonText: String,
    ) : ErrorHudPlan
}

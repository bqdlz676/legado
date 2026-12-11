package io.legado.app.core.quote

/**
 * 摘录时刻相对化的输入模型、封闭状态族与事件；阈值集中在本件，格式化规则内核归
 * [QuoteTimeFormatter]。
 *
 * 为什么存在：摘录卡片与清单列表需要把「摘录时刻」按一个可注入的参考时刻折算成
 * 「刚刚 / N 分钟前 / 今天 HH:mm / 昨天 HH:mm / 今年 M月d日 / 更早 yyyy年M月d日」
 * 六档相对文案，并回报与文案档一一对应的分组键；不读系统时钟、不持有平台类型，
 * core 零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import，纯 JVM 可被单测。
 *
 * 〔口径冻结〕
 * - 参考时刻由调用方注入（通常为当前时刻），本件不调 `System.currentTimeMillis()`，
 *   同输入两次折算走同一分支、逐字一致，不依赖哈希遍历序。
 * - 非法输入一律落封闭分支：时刻负值 / 未来超容差落 [QuoteTimeState.InvalidMoment]，
 *   时区偏移越界 / 参考时刻非法落 [QuoteTimeState.Rejected]；禁 `null` 兜底、禁抛异常、
 *   禁静默降级、禁空白态。
 * - 阈值与偏移区间集中在本件顶部常量，分支内不散落魔法数；文案零填充规则统一归
 *   格式化件（时分两位补零，月 / 日不补零）。
 */

/**
 * 刚刚档阈值（秒）：流逝不足本值一律归「刚刚」，达到本值进分钟档。
 *
 * 兜底取值（W21：已全目录 grep `docs/落文-规格切片/` 与
 * `docs/落文-原文/落文-原文-04-八项新功能.md`，无摘录相对时间档位条文）：取 60 秒，
 * 与派单夹具口径「59 秒归刚刚、60 秒进分钟」对齐，即区间 `[0, 60)` 为刚刚档。
 */
const val JUST_THRESHOLD_SECONDS: Long = 60

/**
 * 分钟档上限（秒）：流逝达到本值（60 分钟）离开分钟档，进入跨天 / 日期档。
 *
 * 兜底取值（W21：规格无条目）：取 3_600 秒（60 分钟），区间 `[60, 3600)` 为
 * 「N 分钟前」档；59 分钟仍在分钟档内，60 分钟起按日期档折算。
 */
const val MINUTE_LIMIT_SECONDS: Long = 3_600

/**
 * 未来容差（秒）：摘录时刻领先参考时刻不超过本值视为时钟漂移内的刚刚；超出即拒绝。
 *
 * 兜底取值（W21：规格无条目）：取 60 秒，覆盖设备时钟与服务时钟的短时漂移；
 * 超过容差的「未来时刻」不静默折算成相对文案，落 [InvalidMomentReason.FUTURE_OVER_TOLERANCE]。
 */
const val FUTURE_TOLERANCE_SECONDS: Long = 60

/** 合法时区偏移分钟下界（含）：UTC-12，对应 ISO 1801 法定偏移区间西端兜底。 */
const val MIN_OFFSET_MINUTES: Int = -720

/** 合法时区偏移分钟上界（含）：UTC+14，对应 ISO 1801 法定偏移区间东端兜底。 */
const val MAX_OFFSET_MINUTES: Int = 840

/**
 * 相对化输入：摘录时刻、参考时刻、时区偏移三者全为入参，不可变。
 *
 * @property momentMillis 摘录时刻（毫秒时间戳）；负值视为非法，整条落非法分支
 * @property referenceMillis 参考时刻（毫秒时间戳，通常为现在）；零或负值视为非法，整条拒绝
 * @property offsetMinutes 时区偏移分钟（如 +480 为 UTC+8）；越出 [MIN_OFFSET_MINUTES]..[MAX_OFFSET_MINUTES] 拒绝
 */
data class QuoteTimeInput(
    val momentMillis: Long,
    val referenceMillis: Long,
    val offsetMinutes: Int,
)

/**
 * 相对文案档位：六档互斥，顺序即判定顺序（刚刚 → 分钟前 → 今天 → 昨天 → 同年 → 更早）。
 *
 * @property groupKey 与本档一一对应的分组键，供列表按档聚组；文案档与分组键不允许错位。
 */
enum class TimeTier(val groupKey: TimeGroupKey) {

    /** 刚刚档：流逝不足 [JUST_THRESHOLD_SECONDS] 秒，文案「刚刚」。 */
    JUST(TimeGroupKey.JUST),

    /** 分钟前档：流逝在 [JUST_THRESHOLD_SECONDS]..[MINUTE_LIMIT_SECONDS) 秒，文案「N 分钟前」。 */
    MINUTES_AGO(TimeGroupKey.MINUTES_AGO),

    /** 今天档：与参考时刻同一本地日，文案「今天 HH:mm」。 */
    TODAY(TimeGroupKey.TODAY),

    /** 昨天档：为参考时刻本地日前一天，文案「昨天 HH:mm」。 */
    YESTERDAY(TimeGroupKey.YESTERDAY),

    /** 同年档：与参考时刻同年但不同日，文案「M月d日」。 */
    SAME_YEAR(TimeGroupKey.SAME_YEAR),

    /** 更早年份档：年份早于参考时刻，文案「yyyy年M月d日」。 */
    EARLIER_YEAR(TimeGroupKey.EARLIER_YEAR),
}

/**
 * 分组键：与 [TimeTier] 同序，键串稳定可作持久化 / 聚组标识，不依赖文案语序。
 *
 * @property key 稳定分组键串；同一档位两次折算必须回报同一键串。
 */
enum class TimeGroupKey(val key: String) {

    /** 刚刚档分组键。 */
    JUST("just"),

    /** 分钟前档分组键。 */
    MINUTES_AGO("minutes_ago"),

    /** 今天档分组键。 */
    TODAY("today"),

    /** 昨天档分组键。 */
    YESTERDAY("yesterday"),

    /** 同年档分组键。 */
    SAME_YEAR("same_year"),

    /** 更早年份档分组键。 */
    EARLIER_YEAR("earlier_year"),
}

/**
 * 时刻非法原因码：封闭枚举，区分负值与未来超容差，禁裸字符串兜底、禁混进同一分支。
 */
enum class InvalidMomentReason {

    /** 摘录时刻为负：时间戳口径非法，不静默按 0 或当前时刻兜底。 */
    NEGATIVE_MOMENT,

    /** 摘录时刻未来超容差：领先参考时刻超过 [FUTURE_TOLERANCE_SECONDS] 秒，时钟漂移解释不了。 */
    FUTURE_OVER_TOLERANCE,
}

/**
 * 拒绝原因码：封闭枚举，区分时区偏移越界与参考时刻非法。
 */
enum class QuoteTimeRejectReason {

    /** 时区偏移越界：不在 [MIN_OFFSET_MINUTES]..[MAX_OFFSET_MINUTES] 区间内。 */
    OFFSET_OUT_OF_RANGE,

    /** 参考时刻非法：零或负值，无法作为折算基准。 */
    REFERENCE_MOMENT_INVALID,
}

/**
 * 相对化封闭状态族：已格式化 / 时刻非法 / 拒绝 三态互斥，禁 `null` 字段、禁抛异常、
 * 禁静默降级、禁空白态；同输入两次调用逐字段一致。
 */
sealed interface QuoteTimeState {

    /**
     * 已格式化：[text] 为相对文案，[tier] 为文案档位，[groupKey] 为对应分组键。
     *
     * @property text 相对文案（六档之一的最终展示串）
     * @property tier 文案档位；与 [groupKey] 同表，不允许错位
     * @property groupKey 分组键，供列表聚组与持久化分组
     */
    data class Formatted(
        val text: String,
        val tier: TimeTier,
        val groupKey: TimeGroupKey,
    ) : QuoteTimeState

    /**
     * 时刻非法：摘录时刻负值或未来超容差；[reasonCode] 为封闭原因码，[reason] 为人话留痕，
     * [momentMillis] 为触发非法的摘录时刻，待补齐后可重试。
     */
    data class InvalidMoment(
        val reasonCode: InvalidMomentReason,
        val reason: String,
        val momentMillis: Long,
    ) : QuoteTimeState

    /**
     * 拒绝：时区偏移越界或参考时刻非法；[reasonCode] 为封闭原因码，[reason] 为人话留痕。
     */
    data class Rejected(
        val reasonCode: QuoteTimeRejectReason,
        val reason: String,
    ) : QuoteTimeState
}

/** 相对化输入事件：提交一份时刻 + 参考时刻 + 偏移供折算；事件本身不可变、不携带可变状态。 */
sealed interface QuoteTimeEvent {

    /**
     * 提交一次相对化折算；[input] 的字段顺序即校验顺序依据，输出稳定性以此为准。
     */
    data class Format(val input: QuoteTimeInput) : QuoteTimeEvent
}

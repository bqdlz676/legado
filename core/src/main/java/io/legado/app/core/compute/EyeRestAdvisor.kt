package io.legado.app.core.compute

import kotlin.math.max

/**
 * 连续用眼时长与休息提醒判定（纯 JVM 内核，零平台依赖，时间戳与夜间标记由调用方注入）。
 *
 * 为什么归 core：连续阅读时长累计、间隔到点判定、强度升级、夜间缩短间隔、略过后降噪与再升级，
 * 都是给定纯数据后的规则判定；本件只出「提醒等级 + 建议休息时长 + 下次提醒时刻」判定结果，
 * 不发通知、不震动、不改亮度、不读系统时钟、不持有视图状态，不 import `android.*` 与
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔与 W124 [ReadingStatsAggregator] 的分工〕W124 做会话级阅读量 / 时长汇总（日 / 周 / 月
 * 分桶、精读 / 跳读、连续天数），落统计口径；本件只面向「当下这一段连续用眼该不该提醒休息」
 * 的实时判定，不汇总历史档位、不产统计报表。两者都把挂机 / 切后台片段剔出有效时长，但 W124
 * 剔出的会话留痕进统计桶，本件剔出连续用眼时钟后再按是否超阈决定是否归零，互不持有对方状态。
 * 〔与 W65 NightShadeContract 的分工〕W65 求解夜读色温 / 亮度 / 蒙层 / 蓝光削减曲线；
 * 本件只按调用方注入的 [isNight] 选缩短后的夜间间隔，**不改亮度、不调色温、不叠蒙层**。
 * 夜间判断本身（日出日落 / 本地时刻）归 W65 与上层时钟，本件不判钟点。
 *
 * 〔口径冻结〕时间戳为 epoch 毫秒（Double，以便 NaN / Infinity 显式判定），调用方注入，
 * 内核不读时钟、不调系统日历。有效阅读时长只累计 ACTIVE 片段；IDLE（挂机）片段不计入时长，
 * 超长挂机视为离页休息清零；BACKGROUND（切后台）短于休息阈不计时长且保留连续用眼串，
 * 达到休息阈视为一次休息清零。非法输入落 [EyeRestOutcome.InsufficientData] 封闭分支，
 * 禁 `null` 兜底、禁静默默认值、禁空白态。
 */
object EyeRestAdvisor {

    // ---- 判定阈值与窗口常量（集中一处，禁散落魔法数；改提醒手感只动这里） ----

    /** 基础提醒间隔默认值（45 分钟）：连续有效阅读达到它给一次轻提示。阈值以调用方入参为准。 */
    const val DEFAULT_BASE_INTERVAL_MS: Double = 45.0 * 60.0 * 1000.0

    /** 夜间提醒间隔默认值（30 分钟）：夜间更易疲劳，间隔短于白天；须严格小于基础间隔。 */
    const val DEFAULT_NIGHT_INTERVAL_MS: Double = 30.0 * 60.0 * 1000.0

    /** 挂机阈默认值（10 分钟）：IDLE 片段严格大于它视为挂着离页、清零连续用眼串；等于阈值仍只剔除不清零。 */
    const val DEFAULT_IDLE_THRESHOLD_MS: Double = 10.0 * 60.0 * 1000.0

    /** 离页休息阈默认值（5 分钟）：BACKGROUND 片段达到它视为一次休息、计时归零；短于它只剔除时长、保留连续串。 */
    const val DEFAULT_REST_THRESHOLD_MS: Double = 5.0 * 60.0 * 1000.0

    /** 忽略累计上限默认值（3 倍基础间隔）：略过后累计有效阅读超过它再升级一次强提示；未超不再刷屏。
     *  取 3 倍而非 2 倍：2 倍间隔是中等档升级线，上限须留在其后，强提示档才有独立可达区间。 */
    const val DEFAULT_IGNORE_CAP_MS: Double = 3.0 * DEFAULT_BASE_INTERVAL_MS

    /** 建议休息时长占连续有效阅读时长的比例：用眼越久建议休得越久，此为比例基线。 */
    private const val REST_RATIO: Double = 0.1

    /** 建议休息时长下限（分钟）：避免短用眼也弹出过长休息建议。 */
    private const val MIN_REST_MS: Double = 1.0 * 60.0 * 1000.0

    /** 建议休息时长上限（分钟）：避免长用眼建议休息时长失控。 */
    private const val MAX_REST_MS: Double = 20.0 * 60.0 * 1000.0

    /** 轻提示休息时长倍率：基准档。 */
    private const val REST_MULT_LIGHT: Double = 1.0

    /** 中等提示休息时长倍率：强度上调，建议休息同步加长。 */
    private const val REST_MULT_MEDIUM: Double = 1.5

    /** 强提示休息时长倍率：最高档，建议休息最长。 */
    private const val REST_MULT_STRONG: Double = 2.0

    /** 片段类型：有效阅读 / 挂机未操作 / 切后台离页。 */
    enum class SegmentKind {
        /** 前台在读：计入连续有效阅读时长。 */
        ACTIVE,

        /** 挂机：仍在书页但无操作；不计时长，超长视为离页休息清零。 */
        IDLE,

        /** 切后台：离开阅读页；短于休息阈不计时长且保留连续串，达到休息阈视为休息清零。 */
        BACKGROUND,
    }

    /**
     * 阅读片段（不可变纯数据；判定函数只读它，不就地改字段）。
     * @param startMs 片段开始时间戳（epoch 毫秒，有限非负口径）；调用方注入，内核不读时钟。
     * @param endMs 片段结束时间戳（epoch 毫秒，有限）；须不早于 [startMs]。
     * @param kind 片段类型，见 [SegmentKind]。
     */
    data class Segment(
        val startMs: Double,
        val endMs: Double,
        val kind: SegmentKind,
    )

    /**
     * 上一轮提醒留态（不可变；由上层按上一次判定结果回填，本件不记忆会话历史）。
     * @param alreadyAdvised 本段连续用眼是否已提醒过一次；true 时未升到更高档不重复提醒。
     * @param dismissed 本次提醒是否被用户主动略过；true 时未超忽略上限不再刷屏，超上限再升级一次。
     * @param advisedLevel 上一次已提醒到的等级；null 且 [alreadyAdvised] 为 true 时按最轻档基线比较。
     */
    data class RestPrior(
        val alreadyAdvised: Boolean = false,
        val dismissed: Boolean = false,
        val advisedLevel: Level? = null,
    )

    /** 提醒等级：轻提示 / 中等 / 强提示，随连续用眼时长与是否略过逐级升级。 */
    enum class Level {
        /** 轻提示：首次达到提醒间隔，建议短休。 */
        LIGHT,

        /** 中等：累计超过 2 倍间隔仍未休息，强度上调。 */
        MEDIUM,

        /** 强提示：略过后累计超忽略上限，再升级一次。 */
        STRONG,
    }

    /** 判定封闭四态：可提醒 / 已降噪 / 未到点 / 数据不足或非法，互斥禁 `null`。 */
    sealed interface EyeRestOutcome {

        /**
         * 到点可提醒：本件只出判定，通知弹出 / 震动 / 横幅落位归接线层，本件不写通知。
         * @param level 提醒等级，见 [Level]。
         * @param suggestedRestMs 建议休息时长（毫秒），随等级与用眼时长缩放。
         * @param nextAt 下次复核 / 下次提醒时刻（epoch 毫秒，注入时钟口径）。
         */
        data class Advise(
            val level: Level,
            val suggestedRestMs: Double,
            val nextAt: Double,
        ) : EyeRestOutcome

        /**
         * 已略过 / 同段不重复：本轮不刷屏，[nextAt] 为下次可再提醒的时刻。
         * @param nextAt 下次可再提醒时刻（epoch 毫秒）。
         * @param reason 降噪原因（中文短句，可回源展示）。
         */
        data class Snoozed(
            val nextAt: Double,
            val reason: String,
        ) : EyeRestOutcome

        /**
         * 未到提醒点：连续有效阅读尚不足间隔，[nextAt] 为预计到点时刻。
         * @param nextAt 预计到点时刻（epoch 毫秒）。
         * @param reason 未到点原因（中文短句）。
         */
        data class NotYet(
            val nextAt: Double,
            val reason: String,
        ) : EyeRestOutcome

        /**
         * 数据不足 / 输入非法：基础间隔 ≤0、夜间间隔越界、挂机阈 ≤0、休息阈 ≤0、忽略上限 ≤0、
         * 时间戳非有限、片段时段倒置等；不猜默认值兜底。
         */
        data class InsufficientData(val reason: String) : EyeRestOutcome
    }

    /**
     * 判定入口：校验参数与片段时间戳 → 累计连续有效阅读时长（剔挂机 / 切后台，离页超阈归零）→
     * 按所选间隔与上一轮留态出四态判定。校验顺序：当前时刻有限 → 基础间隔 → 夜间间隔 →
     * 挂机阈 → 休息阈 → 忽略上限 → 逐片段字段（非有限 / 时段倒置）。
     * 本函数纯：不读时钟、不抛运行时异常、不就地改动入参；同输入两次调用结果一致。
     *
     * @param segments 阅读片段列表，按时间先后排列；本件不重排顺序，逐段做字段校验。
     * @param nowMs 当前时刻（epoch 毫秒，有限）；调用方注入，内核不读系统时钟。
     * @param isNight 是否处于夜间；true 取缩短后的 [nightIntervalMs]，false 取 [baseIntervalMs]。
     * @param prior 上一轮提醒留态；默认本段尚未提醒、未被略过。
     * @param baseIntervalMs 基础间隔（毫秒）；须有限且 > 0，默认 [DEFAULT_BASE_INTERVAL_MS]。
     * @param nightIntervalMs 夜间间隔（毫秒）；须有限、> 0 且严格小于基础间隔，默认 [DEFAULT_NIGHT_INTERVAL_MS]。
     * @param idleThresholdMs 挂机阈（毫秒）；须有限且 > 0，默认 [DEFAULT_IDLE_THRESHOLD_MS]。
     * @param restThresholdMs 离页休息阈（毫秒）；须有限且 > 0，默认 [DEFAULT_REST_THRESHOLD_MS]。
     * @param ignoreCapMs 忽略累计上限（毫秒）；须有限且 > 0，默认 [DEFAULT_IGNORE_CAP_MS]。
     */
    fun advise(
        segments: List<Segment>,
        nowMs: Double,
        isNight: Boolean,
        prior: RestPrior = RestPrior(),
        baseIntervalMs: Double = DEFAULT_BASE_INTERVAL_MS,
        nightIntervalMs: Double = DEFAULT_NIGHT_INTERVAL_MS,
        idleThresholdMs: Double = DEFAULT_IDLE_THRESHOLD_MS,
        restThresholdMs: Double = DEFAULT_REST_THRESHOLD_MS,
        ignoreCapMs: Double = DEFAULT_IGNORE_CAP_MS,
    ): EyeRestOutcome {
        // 边界分支：当前时刻非有限，epoch 毫秒口径不可作复核基准。
        if (!nowMs.isFinite()) {
            return EyeRestOutcome.InsufficientData(
                "当前时刻 $nowMs 非有限，NaN / Infinity 不可作复核基准",
            )
        }
        // 边界分支：基础间隔非有限 / ≤0，无提醒节拍可算。
        if (!baseIntervalMs.isFinite() || baseIntervalMs <= 0.0) {
            return EyeRestOutcome.InsufficientData(
                "基础间隔 $baseIntervalMs 非法：须为有限正数（≤ 0 或 NaN / Infinity 不可作提醒节拍）",
            )
        }
        // 边界分支：夜间间隔非有限 / ≤0，无夜间节拍可算。
        if (!nightIntervalMs.isFinite() || nightIntervalMs <= 0.0) {
            return EyeRestOutcome.InsufficientData(
                "夜间间隔 $nightIntervalMs 非法：须为有限正数",
            )
        }
        // 边界分支：夜间间隔越界——夜间本应更短，反长于或等于基础间隔即配置非法。
        if (nightIntervalMs >= baseIntervalMs) {
            return EyeRestOutcome.InsufficientData(
                "夜间间隔 $nightIntervalMs 不短于基础间隔 $baseIntervalMs：夜间间隔须严格更短",
            )
        }
        // 边界分支：挂机阈 ≤0，无法区分挂机与在读。
        if (!idleThresholdMs.isFinite() || idleThresholdMs <= 0.0) {
            return EyeRestOutcome.InsufficientData(
                "挂机阈 $idleThresholdMs 非法：须为有限正数",
            )
        }
        // 边界分支：休息阈 ≤0，无法判定离页是否够一次休息。
        if (!restThresholdMs.isFinite() || restThresholdMs <= 0.0) {
            return EyeRestOutcome.InsufficientData(
                "休息阈 $restThresholdMs 非法：须为有限正数",
            )
        }
        // 边界分支：忽略上限 ≤0，略过后无累计升级余地。
        if (!ignoreCapMs.isFinite() || ignoreCapMs <= 0.0) {
            return EyeRestOutcome.InsufficientData(
                "忽略上限 $ignoreCapMs 非法：须为有限正数",
            )
        }

        // 逐片段字段校验：时间戳非有限 / 时段倒置，带定位拒绝，整批不出局部判定。
        segments.forEachIndexed { index, segment ->
            if (!segment.startMs.isFinite() || !segment.endMs.isFinite()) {
                return EyeRestOutcome.InsufficientData(
                    "第 $index 条片段时间戳非有限（start=${segment.startMs}, end=${segment.endMs}），" +
                        "NaN / Infinity 不可作 epoch 毫秒",
                )
            }
            if (segment.endMs < segment.startMs) {
                return EyeRestOutcome.InsufficientData(
                    "第 $index 条片段时段倒置：结束 ${segment.endMs} 早于开始 ${segment.startMs}",
                )
            }
        }

        val activeMs = accumulateActiveMs(segments, idleThresholdMs, restThresholdMs)
        val intervalMs = if (isNight) nightIntervalMs else baseIntervalMs
        val doubleIntervalMs = 2.0 * intervalMs

        // 无有效阅读：挂机 / 切后台片段不计时长，尚未积累可判定的连续用眼。
        if (activeMs <= 0.0) {
            return EyeRestOutcome.NotYet(
                nextAt = nowMs + intervalMs,
                reason = "尚未累积有效阅读时长（挂机 / 切后台片段不计入连续用眼）",
            )
        }

        val reached = levelOf(activeMs, intervalMs, doubleIntervalMs, ignoreCapMs)

        // 已主动略过：未超忽略上限不再刷屏；超上限再升级一次强提示。
        if (prior.dismissed) {
            if (activeMs >= ignoreCapMs) {
                return EyeRestOutcome.Advise(
                    level = Level.STRONG,
                    suggestedRestMs = restFor(Level.STRONG, activeMs),
                    nextAt = nowMs + intervalMs,
                )
            }
            return EyeRestOutcome.Snoozed(
                nextAt = nowMs + max(ignoreCapMs - activeMs, 0.0),
                reason = "用户已略过本次提醒，累计未超忽略上限，不再刷屏",
            )
        }

        // 本段已提醒过：未升到更高档不重复提醒；等级高于上一次才再次出提醒。
        if (prior.alreadyAdvised) {
            val priorRank = prior.advisedLevel?.ordinal ?: Level.LIGHT.ordinal
            if (reached == null || reached.ordinal <= priorRank) {
                return EyeRestOutcome.Snoozed(
                    nextAt = nowMs + max(intervalMs - activeMs, 0.0),
                    reason = "同一时段已提醒过，未升到更高等级不重复提醒",
                )
            }
            return EyeRestOutcome.Advise(
                level = reached,
                suggestedRestMs = restFor(reached, activeMs),
                nextAt = nowMs + intervalMs,
            )
        }

        if (reached == null) {
            return EyeRestOutcome.NotYet(
                nextAt = nowMs + max(intervalMs - activeMs, 0.0),
                reason = "连续有效阅读未到提醒间隔",
            )
        }

        return EyeRestOutcome.Advise(
            level = reached,
            suggestedRestMs = restFor(reached, activeMs),
            nextAt = nowMs + intervalMs,
        )
    }

    // ---- 内部实现 ----

    /**
     * 累计连续有效阅读时长：ACTIVE 片段累加；IDLE 片段不计时长，严格大于挂机阈视为离页休息清零；
     * BACKGROUND 片段短于休息阈不计时长且保留连续串，达到休息阈视为一次休息清零。
     */
    private fun accumulateActiveMs(
        segments: List<Segment>,
        idleThresholdMs: Double,
        restThresholdMs: Double,
    ): Double {
        var activeMs = 0.0
        for (segment in segments) {
            val duration = segment.endMs - segment.startMs
            when (segment.kind) {
                SegmentKind.ACTIVE -> activeMs += duration
                SegmentKind.IDLE -> {
                    // 挂机超阈视为挂着离页：连续用眼串清零；短挂机只剔时长，不清零。
                    if (duration > idleThresholdMs) activeMs = 0.0
                }
                SegmentKind.BACKGROUND -> {
                    // 离页达到休息阈算一次休息：计时归零；短切后台只剔时长，保留连续串。
                    if (duration >= restThresholdMs) activeMs = 0.0
                }
            }
        }
        return activeMs
    }

    /** 按累计有效时长定等级：≥ 忽略上限强提示，≥ 2 倍间隔中等，≥ 间隔轻提示；未到点返回 null。 */
    private fun levelOf(
        activeMs: Double,
        intervalMs: Double,
        doubleIntervalMs: Double,
        ignoreCapMs: Double,
    ): Level? = when {
        activeMs >= ignoreCapMs -> Level.STRONG
        activeMs >= doubleIntervalMs -> Level.MEDIUM
        activeMs >= intervalMs -> Level.LIGHT
        else -> null
    }

    /** 建议休息时长：用眼时长 × 休息比例 × 等级倍率，夹在下 / 上限之间；恒为正数。 */
    private fun restFor(level: Level, activeMs: Double): Double {
        val mult = when (level) {
            Level.LIGHT -> REST_MULT_LIGHT
            Level.MEDIUM -> REST_MULT_MEDIUM
            Level.STRONG -> REST_MULT_STRONG
        }
        val raw = activeMs * REST_RATIO * mult
        return raw.coerceIn(MIN_REST_MS, MAX_REST_MS)
    }
}

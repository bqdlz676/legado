package io.legado.app.core.lock

import kotlin.math.floor
import io.legado.app.core.lock.ScreenTimeoutPolicyContract.Contract.TimeoutConfig
import io.legado.app.core.lock.ScreenTimeoutPolicyContract.ScreenTimeoutOutcome
import io.legado.app.core.lock.ScreenTimeoutPolicyContract.TimeoutInput

/**
 * 阅读锁屏超时调度（纯 JVM 内核，功能侧冻结项）。
 *
 * 〔本件定位〕给定「距上次触摸时长、是否朗读中、是否翻页动画中、用户是否开启朗读不锁屏」
 * 与一组集中阈值，一次性判定本轮阅读会话应保持亮屏 / 将要变暗（倒计时剩余）/ 应变暗；
 * 另含「朗读保持」例外态与两类数据非法态。只出不可变封闭结论，不持有运行时状态、
 * 不抛运行时异常、不调用任何系统亮屏 / 熄屏 API。
 *
 * 〔职责边界·冻结〕
 * - 本件只做「判」：剩余毫秒由入参时长与阈值相减得出，core 侧不读系统时钟、不调
 *   任何平台计时 API，计时基准由接线层注入，换时钟源不影响本件。
 * - 真正的亮屏保持（WakeLock / FLAG_KEEP_SCREEN_ON）、倒计时 UI、变暗动画归接线层与
 *   视觉侧；本件零 `android.*` / `androidx.*` / `io.legado.app.ui.*` import
 *   （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 * - 朗读播放状态、翻页动画起止由各自域产出布尔标志喂给本件；本件不反查播放器与动效引擎。
 *
 * 〔阈值口径·冻结〕四类超时窗口集中在 [Contract]，禁在判定分支里散落魔法数：
 * 基础阈值（无朗读、无动画时的亮屏上限）、朗读阈值（朗读中按更长一档）、动画宽限
 * （翻页动画进行中一次性叠加的延长量）、预告窗（剩余落入此窗即进入「将要变暗」）。
 * 动画宽限只在本轮动画标志为真时叠加一次：本件无状态、不滚动续期，动画结束后下一轮
 * 判定不再带宽限，宽限是否续期由上层按动画起止重新给标志。
 *
 * 〔边界口径·冻结〕阈值 ≤ 0、阈值为 NaN / Inf、无触摸时长为负，全部落封闭非法态，
 * 不补默认值、不静默降级、不出空白态；数据闸门先于业务例外，非法输入不被「朗读保持」
 * 例外掩盖。朗读保持例外优先于变暗判定：即使时长已超阈值，只要朗读中且用户开启
 * 朗读不锁屏，一律归 [ScreenTimeoutOutcome.ReadingHeld]，不归应变暗。
 */
interface ScreenTimeoutPolicyContract {

    /**
     * 判定入参快照（不可变纯数据）。
     *
     * @param idleSinceTouchMillis 距上次触摸经过的毫秒数；负数值落 InvalidIdle 时长非法态
     * @param readingAloud 是否处于朗读播放中；为真时超时改按朗读阈值
     * @param pageAnimationRunning 是否处于翻页动画进行中；为真时本轮叠加一次动画宽限
     * @param keepAwakeWhileReading 用户是否开启「朗读不锁屏」；与 [readingAloud] 同时为真时保持亮屏
     */
    data class TimeoutInput(
        val idleSinceTouchMillis: Long,
        val readingAloud: Boolean,
        val pageAnimationRunning: Boolean,
        val keepAwakeWhileReading: Boolean,
    )

    /**
     * 判定封闭结论：保持亮屏 / 将要变暗 / 应变暗 / 朗读保持 / 阈值非法 / 时长非法，
     * 六态互斥，禁 null 兜底、禁外部扩展。
     */
    sealed interface ScreenTimeoutOutcome {

        /**
         * 保持亮屏：剩余毫秒仍在预告窗之外，本轮无需提示变暗。
         *
         * @param remainingMillis 距超时剩余毫秒（阈值 - 已静置时长），供上层回显倒计时
         * @param reason 判定依据（回源描述，不参与下游算账）
         */
        data class KeepAwake(
            val remainingMillis: Double,
            val reason: String,
        ) : ScreenTimeoutOutcome

        /**
         * 将要变暗：剩余毫秒落入预告窗（0 < 剩余 ≤ 预告窗），上层可预告即将息屏。
         *
         * @param remainingMillis 距超时剩余毫秒；严格大于 0，等于预告窗边界也归本态
         * @param reason 判定依据（回源描述，不参与下游算账）
         */
        data class AboutToDim(
            val remainingMillis: Double,
            val reason: String,
        ) : ScreenTimeoutOutcome

        /**
         * 应变暗：剩余毫秒 ≤ 0，本轮应进入息屏流程（接线层执行）。
         *
         * @param remainingMillis 距超时剩余毫秒；≤ 0，负值为已超出阈值的时长
         * @param reason 判定依据（回源描述，不参与下游算账）
         */
        data class ShouldDim(
            val remainingMillis: Double,
            val reason: String,
        ) : ScreenTimeoutOutcome

        /**
         * 朗读保持：朗读中且用户开启「朗读不锁屏」，本周期不进入任何变暗分支。
         *
         * @param remainingMillis 按朗读阈值折算的信息性剩余；保持态下不据此变暗，可能为负
         * @param reason 保持依据（用户设置 + 朗读状态，回源描述）
         */
        data class ReadingHeld(
            val remainingMillis: Double,
            val reason: String,
        ) : ScreenTimeoutOutcome

        /**
         * 阈值非法：任一阈值 ≤ 0 或为 NaN / Inf；上层走待补设置分支，不得解释为「永不超时」。
         *
         * @param reason 非法阈值定位与数值（回源描述）
         */
        data class InvalidThreshold(val reason: String) : ScreenTimeoutOutcome

        /**
         * 时长非法：无触摸时长为负；计时数据异常，上层不得按负时长推算剩余。
         *
         * @param reason 非法时长定位与数值（回源描述）
         */
        data class InvalidIdle(val reason: String) : ScreenTimeoutOutcome
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 基础超时缺省（毫秒）：无朗读、无动画时的亮屏上限；规格切片未给数字，按常见阅读静置节奏兜底。 */
        const val DEFAULT_BASE_TIMEOUT_MILLIS: Double = 15_000.0

        /** 朗读超时缺省（毫秒）：朗读中按更长一档，避免听书途中误息屏；长于基础阈值。 */
        const val DEFAULT_READING_TIMEOUT_MILLIS: Double = 30_000.0

        /** 动画宽限缺省（毫秒）：翻页动画进行中一次性叠加的延长量，不让翻页途中触发变暗。 */
        const val DEFAULT_ANIMATION_GRACE_MILLIS: Double = 3_000.0

        /** 预告窗缺省（毫秒）：剩余 ≤ 此窗即进入「将要变暗」，给用户一次触摸挽留的时间。 */
        const val DEFAULT_PREVIEW_WINDOW_MILLIS: Double = 5_000.0

        /**
         * 阈值配置快照（不可变）；四项均为毫秒浮点，便于承载 NaN / Inf 非法态校验。
         *
         * @param baseTimeoutMillis 基础阈值；必须 > 0 且有限
         * @param readingTimeoutMillis 朗读阈值；必须 > 0 且有限，长于基础阈值为业务建议而非闸门
         * @param animationGraceMillis 动画宽限；必须 > 0 且有限
         * @param previewWindowMillis 预告窗；必须 > 0 且有限
         */
        data class TimeoutConfig(
            val baseTimeoutMillis: Double = DEFAULT_BASE_TIMEOUT_MILLIS,
            val readingTimeoutMillis: Double = DEFAULT_READING_TIMEOUT_MILLIS,
            val animationGraceMillis: Double = DEFAULT_ANIMATION_GRACE_MILLIS,
            val previewWindowMillis: Double = DEFAULT_PREVIEW_WINDOW_MILLIS,
        )

        /**
         * 纯函数判定：入参快照 + 阈值配置 → 六态封闭结论。
         *
         * 校验顺序：时长闸门 → 阈值闸门 → 朗读保持例外 → 有效阈值择档与宽限叠加 →
         * 三态收口。本函数确定性：同一输入两次调用结论与剩余毫秒完全一致；不读时钟、
         * 不查平台状态、不抛异常。
         */
        fun evaluate(
            idleSinceTouchMillis: Long,
            readingAloud: Boolean,
            pageAnimationRunning: Boolean,
            keepAwakeWhileReading: Boolean,
            config: TimeoutConfig = TimeoutConfig(),
        ): ScreenTimeoutOutcome {
            val idleIssue = validateIdle(idleSinceTouchMillis)
            if (idleIssue != null) return ScreenTimeoutOutcome.InvalidIdle(idleIssue)

            val thresholdIssue = validateThresholds(config)
            if (thresholdIssue != null) return ScreenTimeoutOutcome.InvalidThreshold(thresholdIssue)

            if (readingAloud && keepAwakeWhileReading) {
                val heldRemaining = config.readingTimeoutMillis - idleSinceTouchMillis
                return ScreenTimeoutOutcome.ReadingHeld(
                    remainingMillis = heldRemaining,
                    reason = "朗读中且用户开启朗读不锁屏，本周期保持亮屏，不进入变暗判定",
                )
            }

            val effective = effectiveThreshold(readingAloud, pageAnimationRunning, config)
            val remaining = effective - idleSinceTouchMillis

            return when {
                remaining <= 0.0 -> ScreenTimeoutOutcome.ShouldDim(
                    remainingMillis = remaining,
                    reason = "已静置 ${idleSinceTouchMillis}ms，有效阈值 ${formatMs(effective)}ms，剩余不大于 0，应变暗",
                )
                remaining <= config.previewWindowMillis -> ScreenTimeoutOutcome.AboutToDim(
                    remainingMillis = remaining,
                    reason = "剩余 ${formatMs(remaining)}ms 落入预告窗 ${formatMs(config.previewWindowMillis)}ms，将要变暗",
                )
                else -> ScreenTimeoutOutcome.KeepAwake(
                    remainingMillis = remaining,
                    reason = "剩余 ${formatMs(remaining)}ms 超出预告窗 ${formatMs(config.previewWindowMillis)}ms，保持亮屏",
                )
            }
        }

        /**
         * 快照重载：把 [TimeoutInput] 四字段拆开转交给离散参数判定；纯转发，不另立规则。
         */
        fun evaluate(
            input: TimeoutInput,
            config: TimeoutConfig = TimeoutConfig(),
        ): ScreenTimeoutOutcome = evaluate(
            idleSinceTouchMillis = input.idleSinceTouchMillis,
            readingAloud = input.readingAloud,
            pageAnimationRunning = input.pageAnimationRunning,
            keepAwakeWhileReading = input.keepAwakeWhileReading,
            config = config,
        )

        /**
         * 有效阈值择档：朗读中取朗读阈值，否则取基础阈值；翻页动画进行中叠加一次动画宽限。
         * 抽成内部可见函数供单测核对择档口径；纯函数无状态。
         */
        fun effectiveThreshold(
            readingAloud: Boolean,
            pageAnimationRunning: Boolean,
            config: TimeoutConfig,
        ): Double {
            val base = if (readingAloud) config.readingTimeoutMillis else config.baseTimeoutMillis
            return if (pageAnimationRunning) base + config.animationGraceMillis else base
        }

        /** 时长闸门：负时长为计时数据异常；返回中文理由即非法，null = 可进判定。 */
        private fun validateIdle(idleSinceTouchMillis: Long): String? {
            if (idleSinceTouchMillis < 0L) {
                return "无触摸时长 ${idleSinceTouchMillis}ms（< 0），计时数据异常"
            }
            return null
        }

        /** 阈值闸门：任一阈值非有限值（NaN / Inf）或 ≤ 0 即非法；逐项定位便于回源。 */
        private fun validateThresholds(config: TimeoutConfig): String? {
            val labeled = listOf(
                "基础阈值" to config.baseTimeoutMillis,
                "朗读阈值" to config.readingTimeoutMillis,
                "动画宽限" to config.animationGraceMillis,
                "预告窗" to config.previewWindowMillis,
            )
            for ((label, value) in labeled) {
                if (!value.isFinite()) {
                    return "$label 为非法有限值（NaN / Inf）：$value，阈值数据异常"
                }
                if (value <= 0.0) {
                    return "$label 为 ${formatMs(value)}ms（≤ 0），阈值数据异常"
                }
            }
            return null
        }

        /** 毫秒回显格式化：整数毫秒不带小数，非整数保留两位；仅用于理由串，不参与判定。 */
        private fun formatMs(value: Double): String =
            if (value == floor(value) && !value.isInfinite()) {
                value.toLong().toString()
            } else {
                String.format("%.2f", value)
            }
    }
}

/**
 * 锁屏超时判定门面（归功能侧）：规则收口在 [ScreenTimeoutPolicyContract.Contract]，
 * 本对象只做门面转发。写法口径同 schedule 域门面：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object ScreenTimeoutPolicy : ScreenTimeoutPolicyContract {

    /** 超时判定门面：委托 [ScreenTimeoutPolicyContract.Contract.evaluate]，纯函数无附加状态。 */
    fun evaluate(
        idleSinceTouchMillis: Long,
        readingAloud: Boolean,
        pageAnimationRunning: Boolean,
        keepAwakeWhileReading: Boolean,
        config: ScreenTimeoutPolicyContract.Contract.TimeoutConfig = ScreenTimeoutPolicyContract.Contract.TimeoutConfig(),
    ): ScreenTimeoutPolicyContract.ScreenTimeoutOutcome =
        ScreenTimeoutPolicyContract.Contract.evaluate(
            idleSinceTouchMillis,
            readingAloud,
            pageAnimationRunning,
            keepAwakeWhileReading,
            config,
        )

    /** 快照重载门面转发：委托 [Contract.evaluate] 的 [TimeoutInput] 入口。 */
    fun evaluate(
        input: ScreenTimeoutPolicyContract.TimeoutInput,
        config: ScreenTimeoutPolicyContract.Contract.TimeoutConfig = ScreenTimeoutPolicyContract.Contract.TimeoutConfig(),
    ): ScreenTimeoutPolicyContract.ScreenTimeoutOutcome = ScreenTimeoutPolicyContract.Contract.evaluate(input, config)

    /** 阈值配置门面转发：缺省四项集中常量，供接线层只覆写需要调整的项。 */
    fun defaultConfig(): ScreenTimeoutPolicyContract.Contract.TimeoutConfig = ScreenTimeoutPolicyContract.Contract.TimeoutConfig()
}

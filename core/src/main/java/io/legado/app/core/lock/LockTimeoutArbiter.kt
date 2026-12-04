package io.legado.app.core.lock

import io.legado.app.core.lock.LockTimeoutArbiterContract.ArbiterInput
import io.legado.app.core.lock.LockTimeoutArbiterContract.ArbiterResult
/**
 * 隐私锁「超时重锁与手势豁免裁决」纯 JVM 内核件（功能侧冻结项）。
 *
 * 〔本件定位〕给定锁状态、上次解锁/进入前台时刻、后台停留时长、宽限秒数、连续失败
 * 次数、解锁手势、朗读/听书任务标志、生物识别可用标志这组入参快照，收口到五类封闭
 * 结论（放行 / 重锁 / 强制重锁 / 数据不足 / 不可受理），回显是否重验、剩余宽限毫秒、
 * 是否立即上锁、豁免动作白名单、应停重负载清单、失败档位、是否需提示。
 *
 * 〔职责边界·冻结〕本件只做「判」：不读系统时钟、不查平台状态、不调身份核验 API，
 * 计时基准与核验动作由接线层注入执行；锁面弹出、倒计时 UI、负载启停命令归接线层与
 * 视觉侧；朗读/动效/粒子/星图状态由各自域产布尔标志喂入，本件不反查播放器与引擎。
 *
 * 〔规则口径·冻结〕宽限期内回前台不重锁，超出宽限哪怕 1ms 也要重锁（毫秒整数比较，
 * 不引入浮点余量）；朗读任务切后台不算离开，豁免一次（宽限 ×2），超 2 倍仍重锁、
 * 超 3 倍强制重锁；失败分正常/冷却/需等待/需重置四档，到重置档强制重锁；未设锁直接
 * 放行、不装配负载；锁定结论必须列全应停重负载（3D 星图/粒子/动效；非朗读再停音频）。
 *
 * 〔边界口径·冻结〕非法输入先落封闭闸门（不可受理 / 数据不足），不补默认值、不静默
 * 降级；数据闸门先于业务例外，非法配置不被朗读豁免掩盖。
 */
interface LockTimeoutArbiterContract {

    /** 当前隐私锁状态；[UNKNOWN] 落数据不足态。 */
    enum class LockState {
        /** 用户未设隐私锁：任何输入都不触发锁逻辑。 */
        NO_LOCK_SET,

        /** 当前处于已锁状态，回前台必须重新核验身份。 */
        LOCKED,

        /** 本轮已解锁，按后台停留时长与宽限裁决是否重锁。 */
        UNLOCKED,

        /** 状态未知：缺锁状态事实，落数据不足态，不许猜成未锁或已锁。 */
        UNKNOWN,
    }

    /** 解锁手势类型；[BIOMETRIC] 需配合生物识别可用标志裁决。 */
    enum class UnlockMethod {
        /** 滑动手势解锁。 */
        SWIPE,

        /** 密码输入解锁。 */
        PASSWORD,

        /** 生物识别解锁；不可用时该手势不可受理。 */
        BIOMETRIC,
    }

    /** 连续失败档位：节奏受限程度逐级抬升，[RESET_REQUIRED] 须走完整重置流程。 */
    enum class FailureTier {
        /** 正常：失败次数未达冷却阈值，可继续尝试。 */
        NORMAL,

        /** 冷却：已达冷却阈值，后续尝试节奏受限。 */
        COOLDOWN,

        /** 需等待：进入等待档，冷却未过前不接受新的快速尝试。 */
        WAITING,

        /** 需重置：失败次数到上限，必须重新走完整验证流程，不再接受连续试错。 */
        RESET_REQUIRED,
    }

    /** 锁定期间应停掉的重负载类别；清单由结论装配，不许粒子在锁面背后续跑。 */
    enum class HeavyLoad {
        /** 3D 星图 / 沙盘地形渲染。 */
        STAR_MAP_3D,

        /** 墨爆粒子系统。 */
        PARTICLES,

        /** 过渡与反馈动效。 */
        ANIMATION,

        /** 朗读 / 音频播放；仅在非朗读任务的锁定态列入应停清单。 */
        AUDIO,
    }

    /** 锁定或豁免期间仍允许执行的动作白名单。 */
    enum class LockAction {
        /** 暂停朗读：听书途中锁面 / 豁免期内用户仍可暂停播放。 */
        PAUSE_READING,
    }

    /** 强制重锁的触发原因；供接线层区分「重试失败兜底」与「离得过久」。 */
    enum class ForceTrigger {
        /** 失败次数到重置档，须重置验证流程。 */
        FAIL_RESET,

        /** 后台停留超过宽限 3 倍，长时间离开后强制重锁。 */
        TIMEOUT_TRIPLE,
    }

    /**
     * 判定入参快照（不可变纯数据）。
     *
     * @param lockState 当前锁状态；[LockState.UNKNOWN] 落数据不足态
     * @param lastUnlockAtMillis 上次解锁时刻毫秒；0 且本次进入前台时刻也为 0 判首启无记录
     * @param foregroundAtMillis 本次进入前台时刻毫秒；早于上次解锁时刻判时间戳回退
     * @param backgroundMillis 后台停留时长毫秒；负值落不可受理态
     * @param gracePeriodSeconds 用户设置的宽限期秒数；0 表示回前台即重锁，负值不可受理
     * @param failureCount 连续失败次数；负值不可受理，极大值落需重置档
     * @param unlockMethod 本次核验手势类型
     * @param importantForegroundTask 是否有朗读 / 听书等重要前台任务
     * @param biometricAvailable 生物识别是否可用；手势为生物识别且不可用落不可受理
     */
    data class ArbiterInput(
        val lockState: LockState,
        val lastUnlockAtMillis: Long,
        val foregroundAtMillis: Long,
        val backgroundMillis: Long,
        val gracePeriodSeconds: Int,
        val failureCount: Int,
        val unlockMethod: UnlockMethod,
        val importantForegroundTask: Boolean,
        val biometricAvailable: Boolean,
    )

    /**
     * 判定封闭结论：五态互斥，禁 null 兜底、禁外部扩展。
     *
     * @property reason 判定依据（回源描述，不参与下游算账）
     */
    sealed interface LockVerdict {
        val reason: String

        /**
         * 放行：未设锁 / 宽限内回前台 / 朗读豁免窗口内，本轮无需重新验证。
         *
         * @param exemptedOnce 是否为朗读任务豁免一次命中；真时白名单保留暂停朗读动作
         */
        data class Allow(
            override val reason: String,
            val exemptedOnce: Boolean,
        ) : LockVerdict

        /**
         * 重锁：超过宽限（或朗读豁免上限），需要重新核验身份。
         */
        data class Relock(override val reason: String) : LockVerdict

        /**
         * 强制重锁：失败到重置档 / 超时达 3 倍，锁面拦截且不接受普通快速重试。
         *
         * @param trigger 强制重锁触发原因
         */
        data class ForceRelock(
            override val reason: String,
            val trigger: ForceTrigger,
        ) : LockVerdict

        /**
         * 数据不足：锁状态未知 / 首启无解锁记录 / 时间戳回退；上层走待补数据分支，
         * 不得解释为未锁放行或已锁拦截。
         */
        data class InsufficientData(override val reason: String) : LockVerdict

        /**
         * 不可受理：非法输入（负失败次数 / 负后台时长 / 负宽限 / 生物识别不可用）；
         * 上层不得按正常锁流程推进。
         */
        data class Unacceptable(override val reason: String) : LockVerdict
    }

    /**
     * 裁决结果快照：结论 + 全套可执行输出，字段全部不可变、无 null 包装。
     *
     * @param verdict 五类封闭结论之一
     * @param reverifyRequired 是否需重新验证；仅重锁 / 强制重锁为真
     * @param remainingGraceMillis 剩余宽限毫秒；放行态为剩余量，锁定与非法态为 0
     * @param lockImmediately 是否立即上锁；重锁 / 强制重锁为真
     * @param allowedActions 锁定或豁免期间仍允许的动作白名单
     * @param heavyLoadsToStop 锁定期间应停掉的重负载清单
     * @param failureTier 连续失败档位
     * @param promptNeeded 是否需向用户提示（冷却 / 等待 / 重置 / 补数据 / 不可受理）
     */
    data class ArbiterResult(
        val verdict: LockVerdict,
        val reverifyRequired: Boolean,
        val remainingGraceMillis: Long,
        val lockImmediately: Boolean,
        val allowedActions: Set<LockAction>,
        val heavyLoadsToStop: Set<HeavyLoad>,
        val failureTier: FailureTier,
        val promptNeeded: Boolean,
    )

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 冷却阈值（次）：失败次数达此值进冷却档；规格切片未给数字，按常见锁策略兜底。 */
        const val COOLDOWN_AT: Int = 3

        /** 等待阈值（次）：失败次数达此值进需等待档；兜底，非规格原文。 */
        const val WAITING_AT: Int = 6

        /** 重置阈值（次）：失败次数达此值进需重置档并强制重锁；兜底，非规格原文。 */
        const val RESET_AT: Int = 10

        /** 朗读豁免倍数：朗读任务豁免窗口 = 宽限 × 2；超出此倍数仍重锁。 */
        const val READING_EXEMPTION_MULTIPLIER: Long = 2L

        /** 强制重锁倍数：后台停留超过宽限 × 3 判强制重锁。 */
        const val FORCE_TRIPLE_MULTIPLIER: Long = 3L

        /** 宽限秒数转毫秒系数；单独一处换算，禁散落乘法。 */
        private const val MILLIS_PER_SECOND: Long = 1_000L

        /**
         * 纯函数裁决：入参快照 → 结果快照。
         *
         * 校验顺序：不可受理闸门 → 数据不足闸门 → 未设锁放行 → 失败档位定级 →
         * 已锁回前台 → 宽限 / 朗读豁免 / 倍数超时裁决 → 负载与动作装配。
         * 本函数确定性：同一输入两次调用结论与各字段完全一致；不读时钟、不抛异常。
         */
        fun evaluate(input: ArbiterInput): ArbiterResult {
            val unacceptable = validateAcceptable(input)
            if (unacceptable != null) {
                return unresolved(
                    verdict = LockVerdict.Unacceptable(unacceptable),
                    tier = failureTierOf(input.failureCount),
                    prompt = true,
                )
            }

            val insufficient = validateData(input)
            if (insufficient != null) {
                return unresolved(
                    verdict = LockVerdict.InsufficientData(insufficient),
                    tier = failureTierOf(input.failureCount),
                    prompt = true,
                )
            }

            if (input.lockState == LockState.NO_LOCK_SET) {
                return ArbiterResult(
                    verdict = LockVerdict.Allow(
                        reason = "未设隐私锁，任何输入都不触发锁逻辑，直接放行",
                        exemptedOnce = false,
                    ),
                    reverifyRequired = false,
                    remainingGraceMillis = 0L,
                    lockImmediately = false,
                    allowedActions = emptySet(),
                    heavyLoadsToStop = emptySet(),
                    failureTier = FailureTier.NORMAL,
                    promptNeeded = false,
                )
            }

            val tier = failureTierOf(input.failureCount)
            val graceMillis = input.gracePeriodSeconds.toLong() * MILLIS_PER_SECOND
            val elapsed = input.backgroundMillis

            if (input.lockState == LockState.LOCKED) {
                return lockedResult(input, tier, "当前处于已锁状态，回前台必须重新核验身份")
            }

            return unlockedResult(input, tier, graceMillis, elapsed)
        }

        /** 失败档位定级：次数逐级落四档；负次数已被不可受理闸门拦在档外。 */
        fun failureTierOf(failureCount: Int): FailureTier = when {
            failureCount >= RESET_AT -> FailureTier.RESET_REQUIRED
            failureCount >= WAITING_AT -> FailureTier.WAITING
            failureCount >= COOLDOWN_AT -> FailureTier.COOLDOWN
            else -> FailureTier.NORMAL
        }

        /** 不可受理闸门：负次数 / 负后台时长 / 负宽限 / 生物识别不可用，逐项定位理由。 */
        private fun validateAcceptable(input: ArbiterInput): String? {
            if (input.failureCount < 0) {
                return "连续失败次数 ${input.failureCount}（< 0），计数数据异常，不可受理"
            }
            if (input.backgroundMillis < 0L) {
                return "后台停留 ${input.backgroundMillis}ms（< 0），计时数据异常，不可受理"
            }
            if (input.gracePeriodSeconds < 0) {
                return "宽限期 ${input.gracePeriodSeconds}s（< 0），配置数据异常，不可受理"
            }
            if (input.unlockMethod == UnlockMethod.BIOMETRIC && !input.biometricAvailable) {
                return "手势为生物识别但当前不可用，该手势不可受理，请切换密码或滑动"
            }
            return null
        }

        /** 数据不足闸门：未知状态 / 首启双零时刻 / 时间戳回退，不猜放行也不猜拦截。 */
        private fun validateData(input: ArbiterInput): String? {
            if (input.lockState == LockState.UNKNOWN) {
                return "锁状态未知，缺少身份核验前提，数据不足"
            }
            if (input.lastUnlockAtMillis == 0L && input.foregroundAtMillis == 0L) {
                return "上次解锁与本次进入前台时刻均为 0，首启无解锁记录，数据不足"
            }
            if (input.lastUnlockAtMillis > 0L && input.foregroundAtMillis < input.lastUnlockAtMillis) {
                return "进入前台时刻 ${input.foregroundAtMillis} 早于上次解锁时刻 " +
                    "${input.lastUnlockAtMillis}，时间戳回退，数据不足"
            }
            return null
        }

        /** 已锁回前台：立即上锁，负载按锁定口径装配，失败档位随入参定级。 */
        private fun lockedResult(
            input: ArbiterInput,
            tier: FailureTier,
            reason: String,
        ): ArbiterResult = ArbiterResult(
            verdict = LockVerdict.Relock(reason),
            reverifyRequired = true,
            remainingGraceMillis = 0L,
            lockImmediately = true,
            allowedActions = actionsFor(locked = true, readingTask = input.importantForegroundTask),
            heavyLoadsToStop = heavyLoadsFor(locked = true, readingTask = input.importantForegroundTask),
            failureTier = tier,
            promptNeeded = tier != FailureTier.NORMAL,
        )

        /** 已解锁分支：宽限内放行 → 朗读豁免一次 → 重置档 / 3 倍超时强制重锁 → 普通重锁。 */
        private fun unlockedResult(
            input: ArbiterInput,
            tier: FailureTier,
            graceMillis: Long,
            elapsed: Long,
        ): ArbiterResult {
            val reading = input.importantForegroundTask

            if (elapsed <= graceMillis) {
                return ArbiterResult(
                    verdict = LockVerdict.Allow(
                        reason = "后台停留 ${elapsed}ms 在宽限 ${graceMillis}ms 内，放行不重锁",
                        exemptedOnce = false,
                    ),
                    reverifyRequired = false,
                    remainingGraceMillis = graceMillis - elapsed,
                    lockImmediately = false,
                    allowedActions = emptySet(),
                    heavyLoadsToStop = emptySet(),
                    failureTier = tier,
                    promptNeeded = tier != FailureTier.NORMAL,
                )
            }

            if (reading && graceMillis > 0L &&
                elapsed <= READING_EXEMPTION_MULTIPLIER * graceMillis
            ) {
                val exemptRemaining = READING_EXEMPTION_MULTIPLIER * graceMillis - elapsed
                return ArbiterResult(
                    verdict = LockVerdict.Allow(
                        reason = "朗读/听书任务切后台不算离开，豁免一次：停留 ${elapsed}ms 在 " +
                            "${READING_EXEMPTION_MULTIPLIER} 倍宽限 ${READING_EXEMPTION_MULTIPLIER * graceMillis}ms 内",
                        exemptedOnce = true,
                    ),
                    reverifyRequired = false,
                    remainingGraceMillis = maxOf(0L, exemptRemaining),
                    lockImmediately = false,
                    allowedActions = setOf(LockAction.PAUSE_READING),
                    heavyLoadsToStop = emptySet(),
                    failureTier = tier,
                    promptNeeded = tier != FailureTier.NORMAL,
                )
            }

            if (tier == FailureTier.RESET_REQUIRED) {
                return forcedRelock(
                    input, tier, ForceTrigger.FAIL_RESET,
                    reason = "连续失败 ${input.failureCount} 次达重置档，须重置验证流程，强制重锁",
                )
            }

            if (graceMillis > 0L && elapsed > FORCE_TRIPLE_MULTIPLIER * graceMillis) {
                return forcedRelock(
                    input, tier, ForceTrigger.TIMEOUT_TRIPLE,
                    reason = "后台停留 ${elapsed}ms 超过宽限 ${graceMillis}ms 的 " +
                        "${FORCE_TRIPLE_MULTIPLIER} 倍，长时间离开，强制重锁",
                )
            }

            return ArbiterResult(
                verdict = LockVerdict.Relock(
                    reason = "后台停留 ${elapsed}ms 超出宽限 ${graceMillis}ms，需重新核验身份",
                ),
                reverifyRequired = true,
                remainingGraceMillis = 0L,
                lockImmediately = true,
                allowedActions = actionsFor(locked = true, readingTask = reading),
                heavyLoadsToStop = heavyLoadsFor(locked = true, readingTask = reading),
                failureTier = tier,
                promptNeeded = tier != FailureTier.NORMAL,
            )
        }

        /** 强制重锁装配：拦截 + 立即上锁 + 全量重负载清单 + 提示。 */
        private fun forcedRelock(
            input: ArbiterInput,
            tier: FailureTier,
            trigger: ForceTrigger,
            reason: String,
        ): ArbiterResult = ArbiterResult(
            verdict = LockVerdict.ForceRelock(reason, trigger),
            reverifyRequired = true,
            remainingGraceMillis = 0L,
            lockImmediately = true,
            allowedActions = actionsFor(locked = true, readingTask = input.importantForegroundTask),
            heavyLoadsToStop = heavyLoadsFor(locked = true, readingTask = input.importantForegroundTask),
            failureTier = tier,
            promptNeeded = true,
        )

        /** 锁定期间重负载清单：3D 星图 / 粒子 / 动效必停；非朗读任务再停音频。 */
        fun heavyLoadsFor(locked: Boolean, readingTask: Boolean): Set<HeavyLoad> {
            if (!locked) return emptySet()
            val base = setOf(HeavyLoad.STAR_MAP_3D, HeavyLoad.PARTICLES, HeavyLoad.ANIMATION)
            return if (readingTask) base else base + HeavyLoad.AUDIO
        }

        /** 锁定或豁免期间动作白名单：朗读任务保留暂停朗读，其余不开放解锁面之外动作。 */
        fun actionsFor(locked: Boolean, readingTask: Boolean): Set<LockAction> =
            if (locked && readingTask) setOf(LockAction.PAUSE_READING) else emptySet()

        /** 闸门态结果装配：不要求重新验证、不上锁、不装配负载，只回结论与提示。 */
        private fun unresolved(
            verdict: LockVerdict,
            tier: FailureTier,
            prompt: Boolean,
        ): ArbiterResult = ArbiterResult(
            verdict = verdict,
            reverifyRequired = false,
            remainingGraceMillis = 0L,
            lockImmediately = false,
            allowedActions = emptySet(),
            heavyLoadsToStop = emptySet(),
            failureTier = tier,
            promptNeeded = prompt,
        )
    }
}

/**
 * 隐私锁超时裁决门面（归功能侧）：规则收口在 [LockTimeoutArbiterContract.Contract]，
 * 本对象只做门面转发。写法口径同 lock 域门面：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object LockTimeoutArbiter : LockTimeoutArbiterContract {

    /** 裁决门面：委托 [LockTimeoutArbiterContract.Contract.evaluate]，纯函数无附加状态。 */
    fun evaluate(
        input: LockTimeoutArbiterContract.ArbiterInput,
    ): LockTimeoutArbiterContract.ArbiterResult =
        LockTimeoutArbiterContract.Contract.evaluate(input)
}

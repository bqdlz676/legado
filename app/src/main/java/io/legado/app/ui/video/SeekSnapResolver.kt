package io.legado.app.ui.video

import kotlin.math.abs

/**
 * 进度条拖拽吸附归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 吸附候选：在候选关键时间戳表中取距目标时刻最近者；等距并列时固定「时刻更小者
 *    优先，时刻相同取表内靠前下标」的确定序，不依赖 hash 序 / 入参顺序以外的随机因素；
 *  - 容差判定：最近候选距离 ≤ [SeekSnapEvent.SeekRequest.toleranceMs] 才吸附；容差
 *    之外落原位定位态 [SeekSnapState.Located]，不吸附、不改写目标时刻；
 *  - 越界夹取：吸附候选落在时轴 [0, durationMs] 之外时，夹回时轴内并以
 *    [SeekSnapClampReport] 回报方向与原值，禁静默夹取；
 *  - 拒绝：时长非正、容差非正、目标时刻越界、候选表为空、候选含非有限值，一律返回
 *    [SeekSnapState.Rejected] 并携带原因码，状态不做静默降级；
 *  - 确定性：同输入两次归约结果逐位一致；无 IO、无 clock、无随机、不依赖 hash 序，
 *    入参列表不改写。
 */
object SeekSnapResolver {

    /**
     * 纯函数裁决：四项入参 → 定位 / 吸附 / 夹取 / 拒绝快照；不碰平台 / 播放器类型，不抛业务异常。
     *
     * 校验顺序固定：时长 → 容差 → 候选表空 → 目标时刻越界 → 候选有限性；任一前置校验
     * 失败即拒绝，不再进入候选比较与吸附。
     */
    fun evaluate(
        durationMs: Double,
        targetTimeMs: Double,
        toleranceMs: Double,
        candidates: List<Double>,
    ): SeekSnapState {
        validate(durationMs, targetTimeMs, toleranceMs, candidates)?.let {
            return SeekSnapState.Rejected(it)
        }

        val best = pick(candidates, targetTimeMs)

        if (best.distanceMs > toleranceMs) {
            return SeekSnapState.Located(targetTimeMs)
        }

        return when {
            best.candidateTimeMs < 0.0 -> SeekSnapState.Clamped(
                targetTimeMs = targetTimeMs,
                clamp = SeekSnapClampReport(
                    originalMs = best.candidateTimeMs,
                    clampedMs = 0.0,
                    reason = SeekSnapClampReason.BELOW_ZERO,
                ),
            )
            best.candidateTimeMs > durationMs -> SeekSnapState.Clamped(
                targetTimeMs = targetTimeMs,
                clamp = SeekSnapClampReport(
                    originalMs = best.candidateTimeMs,
                    clampedMs = durationMs,
                    reason = SeekSnapClampReason.ABOVE_DURATION,
                ),
            )
            else -> SeekSnapState.Snapped(
                targetTimeMs = targetTimeMs,
                candidateTimeMs = best.candidateTimeMs,
                candidateIndex = best.index,
                distanceMs = best.distanceMs,
            )
        }
    }

    /**
     * 事件归约：[state] + [event] → 新快照；[SeekSnapEvent.Cancel] 回到无在拖态。
     */
    fun reduce(state: SeekSnapState, event: SeekSnapEvent): SeekSnapState = when (event) {
        is SeekSnapEvent.SeekRequest -> evaluate(
            durationMs = event.durationMs,
            targetTimeMs = event.targetTimeMs,
            toleranceMs = event.toleranceMs,
            candidates = event.candidates,
        )
        SeekSnapEvent.Cancel -> SeekSnapState.Idle
    }

    /**
     * 顺序归约一串事件：被拒绝的事件落拒绝态，继续喂后续事件；空序列原样返回 [initial]。
     */
    fun reduceAll(
        initial: SeekSnapState,
        events: List<SeekSnapEvent>,
    ): SeekSnapState {
        var current = initial
        for (event in events) {
            current = reduce(current, event)
        }
        return current
    }

    /**
     * 前置校验：按固定顺序逐项检查，首个失败项即返回对应原因码；全部通过返回 null。
     * 非有限值（NaN / ±Inf）并入同一条非正 / 越界分支，不另开原因码。
     */
    private fun validate(
        durationMs: Double,
        targetTimeMs: Double,
        toleranceMs: Double,
        candidates: List<Double>,
    ): SeekSnapRejectReason? {
        if (!durationMs.isFinite() || durationMs <= 0.0) {
            return SeekSnapRejectReason.NonPositiveDuration(
                "时轴长度 $durationMs ms 非有限或非正",
            )
        }
        if (!toleranceMs.isFinite() || toleranceMs <= 0.0) {
            return SeekSnapRejectReason.NonPositiveTolerance(
                "吸附容差 $toleranceMs ms 非有限或非正",
            )
        }
        if (candidates.isEmpty()) {
            return SeekSnapRejectReason.EmptyCandidates(
                "候选关键时间戳表为空，无可吸附刻度",
            )
        }
        if (!targetTimeMs.isFinite() || targetTimeMs < 0.0 || targetTimeMs > durationMs) {
            return SeekSnapRejectReason.TargetOutOfRange(
                "目标时刻 $targetTimeMs ms 落在 [0, $durationMs] 之外或非有限",
            )
        }
        if (candidates.any { !it.isFinite() }) {
            return SeekSnapRejectReason.CandidateNotFinite(
                "候选表内含非有限值（NaN / ±Inf），距离比较无定义",
            )
        }
        return null
    }

    /**
     * 候选挑选：固定确定序——距离更近者胜；等距时时刻更小者胜；时刻相同取表内靠前下标。
     * 手工遍历比较，不依赖集合排序的 hash 序，同输入结果逐位一致。
     */
    private fun pick(candidates: List<Double>, targetTimeMs: Double): CandidateHit {
        var best: CandidateHit? = null
        candidates.forEachIndexed { index, candidate ->
            val hit = CandidateHit(
                index = index,
                candidateTimeMs = candidate,
                distanceMs = abs(targetTimeMs - candidate),
            )
            if (best == null || hit.defeats(best!!)) {
                best = hit
            }
        }
        return best!!
    }

    /** 私有命中结构：归约器内部传递，不外露给宿主。 */
    private data class CandidateHit(
        val index: Int,
        val candidateTimeMs: Double,
        val distanceMs: Double,
    ) {
        /** 本命中是否在确定序上压过 [other]：距离 → 时刻 → 下标，逐级比较。 */
        fun defeats(other: CandidateHit): Boolean = when {
            distanceMs < other.distanceMs -> true
            distanceMs > other.distanceMs -> false
            candidateTimeMs < other.candidateTimeMs -> true
            candidateTimeMs > other.candidateTimeMs -> false
            index < other.index -> true
            else -> false
        }
    }
}

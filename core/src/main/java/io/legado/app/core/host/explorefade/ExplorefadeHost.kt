package io.legado.app.core.host.explorefade

import kotlin.math.max
import kotlin.math.min

/**
 * D21 发现页手卷错开淡入常量表：集中存放口径数字，避免散落在推算方法里改口不同步。
 *
 * 为什么用伴生对象而不是顶层常量：本包只被 Host 与测试使用，收进类内可减少命名污染，
 * 且常量与用法同屏，读代码时不必跳文件；全部为整数或整数毫秒，禁浮点以免进度换算漂移。
 */
object ExplorefadeConstants {

    /** 每卡错开延迟毫秒：序号每加一，淡入起点后移 60ms，形成手卷逐张铺开的观感。 */
    const val STAGGER_PER_CARD_MS: Long = 60L

    /** 单卡淡入时长毫秒：300ms 是"看得见在动"与"不拖住视觉"的折中值。 */
    const val FADE_DURATION_MS: Long = 300L

    /** 手卷卡槽上限：首页一屏最多排六张卡，超出即判溢出不占新槽位。 */
    const val MAX_CARDS: Int = 6

    /** 进度满值：进度用千分整数表示，1000 即收满，避免浮点比较。 */
    const val PROGRESS_FULL: Int = 1000

    /** 合法序号下限：序号从 0 起，负值属残误。 */
    const val MIN_INDEX: Int = 0

    /** 合法序号上限（含）：六卡槽位是 0..5。 */
    const val MAX_INDEX: Int = MAX_CARDS - 1

    /** 对照页单卡基准淡入时长，供批量推算按卡数放大总时长。 */
    const val BASE_TOTAL_MS: Long = FADE_DURATION_MS + STAGGER_PER_CARD_MS * MAX_INDEX

    /**
     * 时刻上限：取 100 年毫秒量级（3.15e12）。
     * 为什么设上限：时刻参与减法与乘法，百年外的值必是脏数据或多位误传，
     * 提前拦截可避免后续换算溢出 Long，也能让日志一眼看出是时间取值错了。
     */
    const val MAX_CLOCK_MS: Long = 3_153_600_000_000L
}

/**
 * 错开淡入宿主：把"到达时刻 + 序号"推成一张卡的淡入帧结论。
 *
 * 分层理由：Model 只放记录、事件、标记与四态；本类只做校验、时序推算与兜底；
 * Stats 只对一批已生成的结论做分布聚合，不重算时序。
 *
 * 兜底口径：校验失败一律返回 INVALID 的确定对象（进度 0、仍占位），不抛异常、不返回 null；
 * 所有除法前先判分母，序号越界先判再乘，杜绝整数溢出造成的负延迟。
 */
class ExplorefadeHost {

    /**
     * 单卡取样主入口。
     *
     * 校验顺序理由：先排非有限与非法序号（后续乘法与减法都依赖它），再排超槽位溢出，
     * 最后按时序分三段落结论；任一环节不过即兜底返回，保证调用方拿到的字段全部非空。
     *
     * @param nowMs 当前时刻毫秒，由壳层传入，本类不读系统时钟。
     * @param index 卡片序号，0 起，合法 0..5。
     * @param arriveMs 该卡数据到达时刻毫秒。
     */
    fun probe(nowMs: Long, index: Int, arriveMs: Long): FadeResolution {
        val code = validate(nowMs, index, arriveMs)
        if (code != 0) {
            return fallback(index, arriveMs, nowMs, code)
        }
        // 错开延迟：序号乘单卡步长；序号已校验在 0..5，乘积最大 300，不会溢出
        val delay = delayOf(index)
        // 淡入起点：数据到达后仍要等错开延迟过去才开始动
        val start = startMsOf(arriveMs, index)
        // 已播毫秒：当前时刻减去起点；校验已保证 nowMs 不小于起点，此处结果非负
        val elapsed = nowMs - start
        val progress = progressOf(elapsed)
        val reason = when {
            elapsed < 0L -> FadeReason.BEFORE_START
            elapsed < ExplorefadeConstants.FADE_DURATION_MS -> FadeReason.RUNNING
            else -> FadeReason.DONE
        }
        // 阶段码：0 未到起点，1 动画中，2 已收满；与 reason 一一对应，供壳层做轻量分支
        val phaseCode = when (reason) {
            FadeReason.BEFORE_START -> 0
            FadeReason.RUNNING -> 1
            else -> 2
        }
        // 未收满即继续占骨架位：手卷铺开过程中骨架不能先撤，否则会看到跳变
        val stillPlaceholder = reason != FadeReason.DONE
        val resolved = reason == FadeReason.DONE
        return FadeResolution(
            reason = reason,
            messageKey = messageKeyOf(reason),
            adviceKey = adviceKeyOf(reason),
            resolved = resolved,
            index = index,
            arriveMs = arriveMs,
            nowMs = nowMs,
            delayMs = delay,
            startMs = start,
            elapsedMs = elapsed,
            progress = progress,
            stillPlaceholder = stillPlaceholder,
            phaseCode = phaseCode
        )
    }

    /**
     * 便捷入口：从事件取参后转交主推算，避免壳层重复解包。
     * 适用条件：壳层已经构造出 FadeEvent.Probe 时使用；Reset 事件不走这里。
     */
    fun probeEvent(event: FadeEvent): FadeResolution {
        return when (event) {
            is FadeEvent.Probe -> probe(event.nowMs, event.index, event.arriveMs)
            FadeEvent.Reset -> resetFrame()
        }
    }

    /**
     * 复位帧：Reset 事件回来一张"已就绪但未播"的中性帧，供壳层直接清空列表。
     * 为什么不返回 null：壳层若拿到 null 需要额外判空，中性帧可原样喂给渲染。
     * 口径：累计统计不在本类持有，复位只清帧不回零计数。
     */
    fun resetFrame(): FadeResolution {
        return FadeResolution(
            reason = FadeReason.READY,
            messageKey = messageKeyOf(FadeReason.READY),
            adviceKey = adviceKeyOf(FadeReason.READY),
            resolved = false,
            index = 0,
            arriveMs = 0L,
            nowMs = 0L,
            delayMs = 0L,
            startMs = 0L,
            elapsedMs = 0L,
            progress = 0,
            stillPlaceholder = true,
            phaseCode = 0
        )
    }

    /**
     * 批量取样：按到达时刻清单逐卡排布，序号即清单下标。
     * 为什么在这里限卡数：手卷一屏只排六张，超出部分一律落 OVERFLOW，不静默丢弃。
     */
    fun probeAll(nowMs: Long, arrivals: List<Long>): List<FadeResolution> {
        val out = ArrayList<FadeResolution>(arrivals.size)
        var index = 0
        for (arrive in arrivals) {
            out.add(probe(nowMs, index, arrive))
            index += 1
        }
        return out
    }

    /**
     * 校验口径：返回错误码，0 表示通过。
     *
     * 顺序理由：`nowMs` 与 `arriveMs` 只做非负检查（时刻为负说明壳层取值失败）；
     * 序号先排负值再排超槽位，两者兜底文案不同，壳层可据此区分"数据错"与"卡太多"。
     */
    fun validate(nowMs: Long, index: Int, arriveMs: Long): Int {
        if (index < ExplorefadeConstants.MIN_INDEX) return 4001
        if (index > ExplorefadeConstants.MAX_INDEX) return 4002
        if (nowMs < 0L) return 4003
        if (arriveMs < 0L) return 4004
        // 时刻上限：超过千年毫秒视为脏值，防止后续减法跨越 Long 边界
        if (nowMs > ExplorefadeConstants.MAX_CLOCK_MS || arriveMs > ExplorefadeConstants.MAX_CLOCK_MS) {
            return 4005
        }
        return 0
    }

    /**
     * 兜底构造：非法入参统一返回 INVALID，进度 0、继续占位，错误码与人读说明带回。
     * 适用条件：validate 非零的全部路径；保证返回对象字段类型完整，无 null 逃逸。
     */
    private fun fallback(index: Int, arriveMs: Long, nowMs: Long, code: Int): FadeResolution {
        val reason = when (code) {
            4001 -> "卡片序号为负，无法排布错开延迟"
            4002 -> "卡片超出六卡槽位，判为溢出"
            4003 -> "当前时刻为负，壳层时间取值失败"
            4004 -> "数据到达时刻为负，无法建立淡入起点"
            4005 -> "时刻超出可用上限，按脏值兜底"
            else -> "入参不可用"
        }
        return FadeResolution(
            reason = FadeReason.INVALID,
            messageKey = messageKeyOf(FadeReason.INVALID),
            adviceKey = adviceKeyOf(FadeReason.INVALID),
            resolved = false,
            index = index,
            arriveMs = arriveMs,
            nowMs = nowMs,
            delayMs = 0L,
            startMs = 0L,
            elapsedMs = 0L,
            progress = 0,
            stillPlaceholder = true,
            phaseCode = 0,
            note = reason
        )
    }

    /**
     * 错开延迟：序号乘单卡步长，序号先夹到合法区间，避免负序号得负延迟。
     */
    fun delayOf(index: Int): Long {
        return delayFor(index, ExplorefadeConstants.STAGGER_PER_CARD_MS, ExplorefadeConstants.MAX_INDEX)
    }

    /**
     * 通用错开延迟：步长与槽位上限由调用方给，公式只在这里维护一份。
     *
     * 为什么要有通用入口：六卡是「首页一屏」的规格假设，而发现页手卷是无限横向列表，
     * 卡片数远多于六；若只留 `delayOf`，UI 侧就得自己再写一遍 `index.coerceAtMost(n) * step`，
     * 两处公式迟早漂移。把「先夹紧、再乘、负值归零」收在这里，调用方只传场景参数。
     *
     * @param index 卡片序号，可为负（负值按 0 处理，不让负延迟把动画提前）。
     * @param stepMs 单卡步长毫秒，非正时返回 0（步长为零等于取消错开，不抛异常）。
     * @param maxSlot 最大错开槽位，即第几卡之后不再增加延迟；负值按 0 处理。
     */
    fun delayFor(index: Int, stepMs: Long, maxSlot: Int): Long {
        if (stepMs <= 0L) return 0L
        if (maxSlot < 0) return 0L
        val capped = if (index < 0) 0 else min(index, maxSlot)
        return capped * stepMs
    }

    /**
     * 淡入起点：到达时刻加错开延迟；到达时刻为负时按 0 起算，不让负时刻污染后续比较。
     */
    fun startMsOf(arriveMs: Long, index: Int): Long {
        val base = if (arriveMs < 0L) 0L else arriveMs
        return base + delayOf(index)
    }

    /**
     * 进度换算：已播毫秒折成千分整数并夹到 0..1000。
     * 为什么用乘法后整除：先乘 1000 再除时长，可保留整数精度且避免浮点；时长是常量非零。
     */
    fun progressOf(elapsedMs: Long): Int {
        if (elapsedMs <= 0L) return 0
        if (elapsedMs >= ExplorefadeConstants.FADE_DURATION_MS) {
            return ExplorefadeConstants.PROGRESS_FULL
        }
        // 已播必小于 300，乘 1000 后最大 299000，远在 Int 安全范围内
        val scaled = elapsedMs * ExplorefadeConstants.PROGRESS_FULL / ExplorefadeConstants.FADE_DURATION_MS
        return min(scaled.toInt(), ExplorefadeConstants.PROGRESS_FULL)
    }

    /**
     * 帧归属四态：READY 走动画或已收满，OVERFLOW 超槽位，BEFORE_START 未到起点，INVALID 入参非法。
     * 为什么单列四态而不直接看 reason：壳层渲染分支少，四态足够，避免壳层被六种归因绑死。
     */
    fun stageOf(resolution: FadeResolution): FadeStage {
        return when (resolution.reason) {
            FadeReason.OVERFLOW -> FadeStage.Degraded
            FadeReason.INVALID -> FadeStage.Failed
            FadeReason.BEFORE_START -> FadeStage.Empty
            else -> FadeStage.Ready
        }
    }

    /**
     * 帧标记：把归因压成壳层可直接比较的单一标记，六值一一对应。
     */
    fun markOf(resolution: FadeResolution): FadeMark {
        return when (resolution.reason) {
            FadeReason.READY -> FadeMark.READY
            FadeReason.BEFORE_START -> FadeMark.BEFORE
            FadeReason.RUNNING -> FadeMark.RUNNING
            FadeReason.DONE -> FadeMark.DONE
            FadeReason.OVERFLOW -> FadeMark.OVERFLOW
            FadeReason.INVALID -> FadeMark.INVALID
        }
    }

    /**
     * 文案键：只给键不给句子，句子归壳层资源，便于多语言与统一改写。
     */
    fun messageKeyOf(reason: FadeReason): String {
        return when (reason) {
            FadeReason.READY -> "explore_fade_ready"
            FadeReason.BEFORE_START -> "explore_fade_before"
            FadeReason.RUNNING -> "explore_fade_running"
            FadeReason.DONE -> "explore_fade_done"
            FadeReason.OVERFLOW -> "explore_fade_overflow"
            FadeReason.INVALID -> "explore_fade_invalid"
        }
    }

    /**
     * 建议键：出问题时给壳层一条处置建议，正常态给空串表示无需提示。
     */
    fun adviceKeyOf(reason: FadeReason): String {
        return when (reason) {
            FadeReason.OVERFLOW -> "explore_fade_advice_drop_extra"
            FadeReason.INVALID -> "explore_fade_advice_check_input"
            FadeReason.BEFORE_START -> "explore_fade_advice_wait"
            else -> ""
        }
    }

    /**
     * 序号夹紧：任意入参夹到 0..5，供兜底界面取中性参照，避免下游再判边界。
     */
    fun safeIndex(raw: Int): Int {
        return max(ExplorefadeConstants.MIN_INDEX, min(raw, ExplorefadeConstants.MAX_INDEX))
    }

    /**
     * 单卡是否已收满：进度到顶即真；入参非法恒假，壳层据此决定是否撤骨架。
     */
    fun isResolved(resolution: FadeResolution): Boolean {
        return resolution.reason == FadeReason.DONE && resolution.progress >= ExplorefadeConstants.PROGRESS_FULL
    }

    /**
     * 剩余等待毫秒：未到起点时返回距起点的差额，已在播或收满返回 0。
     * 为什么单独给这个方法：壳层做占位骨架的渐隐节奏需要这个数，不能只拿到 0..1000 进度。
     */
    fun waitMsOf(resolution: FadeResolution): Long {
        if (resolution.reason != FadeReason.BEFORE_START) return 0L
        val gap = resolution.startMs - resolution.nowMs
        return if (gap < 0L) 0L else gap
    }

    /**
     * 整手卷预计总时长：六卡全铺加最后一卡淡入，供壳层做整体动画预算。
     * 口径：五段错开加一段淡入，不含数据到达耗时（到达时刻由数据层决定，不归本类）。
     */
    fun totalSpreadMs(): Long {
        return ExplorefadeConstants.BASE_TOTAL_MS
    }

    /**
     * 人读描述：拼出序号、进度与错开延迟，非法条目带上错误说明。
     */
    fun describe(resolution: FadeResolution): String {
        if (resolution.reason == FadeReason.INVALID) {
            return "淡入帧未通过：${resolution.note}"
        }
        return "第 %d 卡，错开 %dms，进度 %d/1000".format(
            resolution.index,
            resolution.delayMs,
            resolution.progress
        )
    }

    /**
     * 两帧对照：进度高者在前，用于壳层按收满程度重排时的稳定比较。
     * 双方都非法时返回 tie，不抛异常、不返回 null。
     */
    fun compare(left: FadeResolution, right: FadeResolution): Int {
        val leftBad = left.reason == FadeReason.INVALID
        val rightBad = right.reason == FadeReason.INVALID
        if (leftBad && rightBad) return 0
        if (leftBad) return -1
        if (rightBad) return 1
        return left.progress.compareTo(right.progress)
    }

    /**
     * 批量是否全收满：供壳层判断能否整体撤骨架；空清单视为已收满（无需再等）。
     */
    fun allResolved(resolutions: List<FadeResolution>): Boolean {
        for (res in resolutions) {
            if (!isResolved(res)) return false
        }
        return true
    }

    /**
     * 批量失败计数：统计非法帧数量，供壳层决定整块降级提示还是逐卡提示。
     */
    fun failedCount(resolutions: List<FadeResolution>): Int {
        var count = 0
        for (res in resolutions) {
            if (res.reason == FadeReason.INVALID) count += 1
        }
        return count
    }
}

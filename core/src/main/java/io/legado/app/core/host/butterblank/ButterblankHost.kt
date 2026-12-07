package io.legado.app.core.host.butterblank

/**
 * 空态收口状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：翼展、翼宽 ≥0 合法，负值落 Failed；翼展为零落 SPAN_ZERO；脉数为负落 VEIN_ILLEGAL；
 * 翼宽为零落 WIDTH_ZERO（三者均为 Empty）；脉数为零但其余齐备落 Degraded；三项齐备落 Ready。
 * 每类空态回写稳定文案键与处置建议。nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class ButterblankHost {

    /** 当前收口结果（不可变，外部只读）。 */
    var state: BlankResult = BlankResult(
        wingspan = 0,
        veinCount = 0,
        wingWidth = 0,
        copyKey = "",
        advice = "",
        matched = BlankMark.READY,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ButterblankStats = ButterblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Resolve -> onResolve(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onResolve(e: BlankEvent.Resolve): BlankResult {
        if (e.wingspan < 0 || e.wingWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        val branch = when {
            e.wingspan == 0 -> Branch(
                copyKey = "butterblank-span-zero",
                advice = "补录翼展后再校验对称性",
                matched = BlankMark.SPAN_ZERO,
                stage = BlankStage.Empty,
                emptyStats = true,
                degradedStats = false,
            )
            e.veinCount < 0 -> Branch(
                copyKey = "butterblank-vein-illegal",
                advice = "脉数不能为负，请回填正整数",
                matched = BlankMark.VEIN_ILLEGAL,
                stage = BlankStage.Empty,
                emptyStats = true,
                degradedStats = false,
            )
            e.wingWidth == 0 -> Branch(
                copyKey = "butterblank-width-zero",
                advice = "翼宽为零，无法测算翅脉间距",
                matched = BlankMark.WIDTH_ZERO,
                stage = BlankStage.Empty,
                emptyStats = true,
                degradedStats = false,
            )
            e.veinCount == 0 -> Branch(
                copyKey = "butterblank-vein-zero",
                advice = "脉数暂缺，按基线脉数估算",
                matched = BlankMark.VEIN_MISSING,
                stage = BlankStage.Degraded,
                emptyStats = false,
                degradedStats = true,
            )
            else -> Branch(
                copyKey = "butterblank-ready",
                advice = "数据齐备，可进入压印流程",
                matched = BlankMark.READY,
                stage = BlankStage.Ready,
                emptyStats = false,
                degradedStats = false,
            )
        }
        apply(e, branch)
        return state
    }

    private fun apply(e: BlankEvent.Resolve, branch: Branch) {
        state = BlankResult(
            wingspan = e.wingspan,
            veinCount = e.veinCount,
            wingWidth = e.wingWidth,
            copyKey = branch.copyKey,
            advice = branch.advice,
            matched = branch.matched,
        )
        configured = true
        reasonCode = 0
        lastMark = branch.matched
        stats = stats.copy(
            emptyCount = stats.emptyCount + if (branch.emptyStats) 1 else 0,
            degradedCount = stats.degradedCount + if (branch.degradedStats) 1 else 0,
            spanZeroCount = stats.spanZeroCount + if (branch.matched == BlankMark.SPAN_ZERO) 1 else 0,
            veinIllegalCount = stats.veinIllegalCount + if (branch.matched == BlankMark.VEIN_ILLEGAL) 1 else 0,
            widthZeroCount = stats.widthZeroCount + if (branch.matched == BlankMark.WIDTH_ZERO) 1 else 0,
        )
        if (stage != BlankStage.Failed) {
            stage = branch.stage
        }
    }

    private fun onReset(): BlankResult {
        state = BlankResult(
            wingspan = 0,
            veinCount = 0,
            wingWidth = 0,
            copyKey = "",
            advice = "",
            matched = BlankMark.READY,
        )
        configured = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        return state
    }

    private data class Branch(
        val copyKey: String,
        val advice: String,
        val matched: BlankMark,
        val stage: BlankStage,
        val emptyStats: Boolean,
        val degradedStats: Boolean,
    )

    companion object {
        const val CODE_INVALID_INPUT = 1
    }
}

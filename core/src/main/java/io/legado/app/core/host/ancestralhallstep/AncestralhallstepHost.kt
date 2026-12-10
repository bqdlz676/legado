package io.legado.app.core.host.ancestralhallstep

/**
 * 昭穆班位落阶宿主（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：阶距 d 为非负实数；NaN、无穷大先于正负判定（NaN 比较恒假，后判会漏网）。
 * 五阶边界上闭下开，边界值归属写死在 [rankFor] 的 when 次序里；d > 4 外延归穆二并打 extended 标记。
 * 越界回 INVALID 结论，不抛异常；nowMs 仅透传，不取系统时钟。
 */
class AncestralhallstepHost {

    /** 当前落阶结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        distance = 0.0,
        rank = StepRank.UNASSIGNED,
        rankIndex = -1,
        extended = false,
        boundaryNote = "",
        sideLabel = StepRank.UNASSIGNED.side,
    )
        private set

    /** 宿主显式三态：Ready / Outer / Failed。 */
    var stage: StepStage = StepStage.Failed
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AncestralhallstepStats = AncestralhallstepStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Assign -> onAssign(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onAssign(e: StepEvent.Assign): StepResolution {
        val d = e.distance

        // 第一闸：NaN。阶距未立，不可入班。
        if (d.isNaN()) {
            return fail(StepMark.NAN_INPUT, d, "ancestralhallstep-nan-distance")
        }
        // 第二闸：无穷大。阶距无穷超出世次序列。
        if (d.isInfinite()) {
            return fail(StepMark.INF_INPUT, d, "ancestralhallstep-inf-distance")
        }
        // 第三闸：负值。世次只能向前数，负阶距不成立。
        if (d < 0.0) {
            return fail(StepMark.NEGATIVE, d, "ancestralhallstep-negative-distance")
        }

        val extended = d > OUTER_LIMIT
        val rank = rankFor(d)
        val note = noteFor(rank, extended)

        if (extended) {
            // 外延分支：班位仍落穆二，但归因 OUTER，提示祧迁另议，不计入五阶内 ready 档。
            stats = stats.copy(
                outerCount = stats.outerCount + 1,
                muErCount = stats.muErCount + 1,
                muCount = stats.muCount + 1,
            )
            lastMark = StepMark.OUTER
            lastHint = "ancestralhallstep-outer"
            stage = StepStage.Outer
            state = StepResolution(
                reason = StepReason.OUTER,
                messageKey = "ancestralhallstep-outer",
                adviceKey = "ancestralhallstep-advice-tiao",
                resolved = false,
                distance = d,
                rank = rank,
                rankIndex = rank.index,
                extended = true,
                boundaryNote = note,
                sideLabel = rank.side,
            )
            return state
        }

        // 五阶内正常落班：按班位分账昭、穆、中室三档计数。
        stats = stats.copy(
            readyCount = stats.readyCount + 1,
            taiZuCount = stats.taiZuCount + if (rank == StepRank.TAI_ZU) 1 else 0,
            zhaoYiCount = stats.zhaoYiCount + if (rank == StepRank.ZHAO_YI) 1 else 0,
            muYiCount = stats.muYiCount + if (rank == StepRank.MU_YI) 1 else 0,
            zhaoErCount = stats.zhaoErCount + if (rank == StepRank.ZHAO_ER) 1 else 0,
            muErCount = stats.muErCount + if (rank == StepRank.MU_ER) 1 else 0,
            zhaoCount = stats.zhaoCount + if (rank.isZhao) 1 else 0,
            muCount = stats.muCount + if (rank.isMu) 1 else 0,
        )
        lastMark = StepMark.READY
        lastHint = ""
        stage = StepStage.Ready
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "ancestralhallstep-ready",
            adviceKey = "ancestralhallstep-advice-none",
            resolved = true,
            distance = d,
            rank = rank,
            rankIndex = rank.index,
            extended = false,
            boundaryNote = note,
            sideLabel = rank.side,
        )
        return state
    }

    /**
     * 阶距落阶：when 次序即边界次序，上界闭区间。
     * 写死归属：d == 0 太祖；(0,1] 昭一；(1,2] 穆一；(2,3] 昭二；(3,4] 穆二；d > 4 外延仍归穆二。
     * 之所以用 <= 逐级收窄而不是取整就近：班位是礼制序列，边界值错一阶就颠倒昭穆。
     */
    private fun rankFor(d: Double): StepRank = when {
        d == 0.0 -> StepRank.TAI_ZU
        d <= 1.0 -> StepRank.ZHAO_YI
        d <= 2.0 -> StepRank.MU_YI
        d <= 3.0 -> StepRank.ZHAO_ER
        d <= OUTER_LIMIT -> StepRank.MU_ER
        else -> StepRank.MU_ER
    }

    /** 边界说明逐阶写死，供注记层回读核对归属。 */
    private fun noteFor(rank: StepRank, extended: Boolean): String = when (rank) {
        StepRank.TAI_ZU -> "阶距 0：太祖居中，不属昭穆"
        StepRank.ZHAO_YI -> "阶距 (0,1]：上界 1.0 归昭一"
        StepRank.MU_YI -> "阶距 (1,2]：上界 2.0 归穆一"
        StepRank.ZHAO_ER -> "阶距 (2,3]：上界 3.0 归昭二"
        StepRank.MU_ER -> if (extended) "阶距 >4.0：外延归穆二，待祧迁另议" else "阶距 (3,4]：上界 4.0 归穆二"
        StepRank.UNASSIGNED -> "入参非法：未序"
    }

    /** 失败分支收口：回 UNASSIGNED 哨兵，数值项不出 null。 */
    private fun fail(mark: StepMark, distance: Double, hint: String): StepResolution {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = mark
        lastHint = hint
        stage = StepStage.Failed
        state = StepResolution(
            reason = StepReason.INVALID,
            messageKey = hint,
            adviceKey = "ancestralhallstep-advice-check-distance",
            resolved = false,
            distance = distance,
            rank = StepRank.UNASSIGNED,
            rankIndex = -1,
            extended = false,
            boundaryNote = "入参非法：未序",
            sideLabel = StepRank.UNASSIGNED.side,
        )
        return state
    }

    private fun onReset(): StepResolution {
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            distance = 0.0,
            rank = StepRank.UNASSIGNED,
            rankIndex = -1,
            extended = false,
            boundaryNote = "",
            sideLabel = StepRank.UNASSIGNED.side,
        )
        stage = StepStage.Failed
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    /** 五阶边界表：按班位次序回读各阶上下界，供注记层画昭穆班次图。 */
    fun boundaryTable(): List<StepRank> = listOf(
        StepRank.TAI_ZU,
        StepRank.ZHAO_YI,
        StepRank.MU_YI,
        StepRank.ZHAO_ER,
        StepRank.MU_ER,
    )

    /** 阶距是否在五阶之内（含边界）；外延与非法值回 false，不重复落阶判定。 */
    fun isWithinFive(distance: Double): Boolean =
        !distance.isNaN() && !distance.isInfinite() && distance >= 0.0 && distance <= OUTER_LIMIT

    companion object {
        /** 二穆外延界限：阶距大于此值即出五阶，外延归穆二并标 extended。 */
        const val OUTER_LIMIT = 4.0
    }
}

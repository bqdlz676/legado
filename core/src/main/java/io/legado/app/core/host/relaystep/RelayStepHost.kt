package io.legado.app.core.host.relaystep

/**
 * 落阶宿主：把单件公文的里程与时限折算成紧迫度，再按五阶边界定级。
 * 纯函数、无外部状态；同一输入重复调用结果一致。非法入参回错误码与兜底阶，不抛异常。
 *
 * 收口取舍：校验先于折算，时限非正先挡住除零，非法入参回错误码与兜底阶、不抛异常；边界集中写死为常量、等值归属低阶闭区间，避免散落在分支里被后续改动误调；兜底阶固定最慢步递并由 note 标注错误码，不冒充正常定级；压界预警只看一阶内，跨阶差距过大应回查里程时限而非提示升阶。
 */
object RelayStepHost {

    // 阶边界集中写死为常量，避免散落在分支里被后续改动误调；
    // 改边界必须改这里，并同步测试里的等值归属用例。
    private const val BOUND_BUBU = 20.0
    private const val BOUND_MADI = 50.0
    private const val BOUND_JIJIAO = 80.0
    private const val BOUND_JINZIPAI = 100.0

    /** 兜底阶：校验失败时回到步递，note 标注错误码，不冒充正常定级。 */
    private fun fallback(code: StepErrorCode, note: String): StepResult = StepResult(
        code = code,
        tier = RelayTier.BUBU,
        rank = RelayTier.BUBU.rank,
        urgency = 0.0,
        boundaryNote = note
    )

    /**
     * 校验并落阶。
     * 紧迫度口径：里程除以时限，即每小时需推进的里数；数值越大越急。
     * 校验先于折算：时限非正会导致除零，必须先挡住。
     */
    fun classify(request: StepRequest): StepResult {
        if (request.routeId.isBlank()) {
            return fallback(StepErrorCode.EMPTY_ROUTE, "单号为空，未参与落阶")
        }
        if (!request.miles.isFinite()) {
            return fallback(StepErrorCode.NON_FINITE_MILES, "里程为 NaN 或无穷")
        }
        if (request.miles < 0.0) {
            return fallback(StepErrorCode.NEGATIVE_MILES, "里程为负，方向不可逆")
        }
        if (!request.deadlineHours.isFinite()) {
            return fallback(StepErrorCode.NON_FINITE_DEADLINE, "时限为 NaN 或无穷")
        }
        if (request.deadlineHours <= 0.0) {
            return fallback(StepErrorCode.NON_POSITIVE_DEADLINE, "时限非正，无法折算紧迫度")
        }

        val urgency = request.miles / request.deadlineHours
        if (!urgency.isFinite()) {
            return fallback(StepErrorCode.NON_FINITE_URGENCY, "折算后紧迫度非有限值")
        }

        val tier = resolve(urgency)
        val note = describe(urgency, tier)
        return StepResult(
            code = StepErrorCode.OK,
            tier = tier,
            rank = tier.rank,
            urgency = urgency,
            boundaryNote = note
        )
    }

    /**
     * 落阶判定：下界开、上界闭。
     * 等值归属写死：20.0 归步递，50.0 归马递，80.0 归急脚，100.0 归金字牌；
     * 只有越过 100.0 才升飞骑。判定自上而下短路，先落低阶再抬阶。
     */
    private fun resolve(urgency: Double): RelayTier = when {
        urgency <= BOUND_BUBU -> RelayTier.BUBU
        urgency <= BOUND_MADI -> RelayTier.MADI
        urgency <= BOUND_JIJIAO -> RelayTier.JIJIAO
        urgency <= BOUND_JINZIPAI -> RelayTier.JINZIPAI
        else -> RelayTier.FEIQI
    }

    /** 生成边界说明：标出所落阶与上界，便于回查等值归属是否符合口径。 */
    private fun describe(urgency: Double, tier: RelayTier): String {
        val ceiling = if (tier.upperBound.isFinite()) tier.upperBound.toString() else "无穷"
        return "紧迫度 $urgency 落${tier.displayName}（上界 $ceiling，闭区间归本阶）"
    }

    /** 暴露边界常量供统计层与测试核对，不允许上层自行另造一套阈值。 */
    fun boundaries(): List<Double> = listOf(BOUND_BUBU, BOUND_MADI, BOUND_JIJIAO, BOUND_JINZIPAI)

    /**
     * 五阶区间表：下界取上一阶上界，首阶下界为 0；飞骑上界留无穷。
     * 供界面展示阶距与压界提示，区间口径与 resolve 完全一致。
     */
    fun bands(): List<TierBand> {
        val lower = listOf(0.0, BOUND_BUBU, BOUND_MADI, BOUND_JIJIAO, BOUND_JINZIPAI)
        return RelayTier.values().mapIndexed { i, tier ->
            TierBand(
                tier = tier,
                lowerBound = lower[i],
                upperBound = tier.upperBound,
                label = tier.displayName
            )
        }
    }

    /** 取某阶的标准送达时限（小时），阶次越高时限越紧。 */
    fun slaHours(tier: RelayTier): Double = tier.standardHours

    /**
     * 压界预警：紧迫度距上界不足一成时提示可升阶。
     * 为什么只看一阶内：跨阶差距过大说明定级本身存疑，应回查里程时限而非提示升阶。
     */
    fun nearUpperBound(result: StepResult): Boolean {
        if (!result.isOk) return false
        val upper = result.tier.upperBound
        if (!upper.isFinite()) return false
        val room = upper - result.urgency
        return room <= upper * 0.1 && room >= 0.0
    }

    /** 批量落阶：逐件复用单件校验，保持同一套错误码与兜底口径。 */
    fun classifyAll(requests: List<StepRequest>): List<StepResult> =
        requests.map { classify(it) }

    /** 紧迫度所在阶的中文段名，供地图注记直接取用。 */
    fun bandLabel(urgency: Double): String = resolve(urgency).displayName

    /** 判断某紧迫度是否确实落在指定阶内，供测试与统计层复核归属。 */
    fun contains(tier: RelayTier, urgency: Double): Boolean = resolve(urgency) == tier

    /** 下一阶；飞骑已顶阶，回 null 表示无可再升。 */
    fun nextTier(tier: RelayTier): RelayTier? = RelayTier.values().getOrNull(tier.rank)

    /** 取紧迫度命中的区间描述，与 resolve 共用同一套边界。 */
    fun bandOf(urgency: Double): TierBand {
        val tier = resolve(urgency)
        return bands().first { it.tier == tier }
    }

    /**
     * 运力可行性：所需时速不超过所落阶的时速上界即视为可递送。
     * 上界取阶边界（里/小时）；时限非正或数值非有限时判不可行，不抛异常。
     */
    fun feasible(request: StepRequest, result: StepResult): Boolean {
        if (!result.isOk) return false
        if (request.deadlineHours <= 0.0 || !request.miles.isFinite()) return false
        val needed = request.miles / request.deadlineHours
        val capacity = result.tier.upperBound
        return needed.isFinite() && needed <= capacity
    }
}

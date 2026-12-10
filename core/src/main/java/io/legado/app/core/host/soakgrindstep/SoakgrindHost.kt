package io.legado.app.core.host.soakgrindstep

/**
 * SoakgrindHost —— 分阶判定宿主。
 * 纯函数式：同一温度必落同一阶；越界返回带错误码的确定对象，不抛异常。
 */
class SoakgrindHost {

    /**
     * 落阶主入口。
     * 边界归属规则（写死，不可在调用侧改）：边界值归高阶——温度达到某档边界，
     * 即归入以该边界为起点的上一阶。理由：工艺上到温就算进入该阶，若归低阶，
     * 临界值会在两阶之间反复横跳，批次记录不稳定。
     * 区间明细：
     *   磨浆   T < 40
     *   滤渣   40 ≤ T < 60
     *   煮浆   60 ≤ T < 85
     *   点浆   85 ≤ T < 98
     *   蹲脑   T ≥ 98
     */
    fun classify(tempC: Double): SoakgrindResult {
        if (tempC.isNaN()) return fail(SoakgrindCode.TEMP_NAN, tempC)
        if (tempC.isInfinite()) return fail(SoakgrindCode.TEMP_INFINITE, tempC)
        if (tempC < 0.0) return fail(SoakgrindCode.TEMP_NEG, tempC)

        val stage = stageOf(tempC)
        return SoakgrindResult(
            tempC = tempC,
            stageCode = stage,
            stageName = SoakgrindName.of(stage),
            atBoundary = isBoundary(tempC),
            errorCode = SoakgrindCode.OK,
            message = "落阶：${SoakgrindName.of(stage)}",
        )
    }

    /**
     * 按规则取阶段编号：先比最低档，逐级上推；边界比较用闭区间起点。
     * 适用条件：温度已通过 NaN 与负值校验；本函数不重复校验。
     */
    private fun stageOf(tempC: Double): Int = when {
        tempC < SoakgrindBounds.B1 -> SoakgrindStage.GRIND
        tempC < SoakgrindBounds.B2 -> SoakgrindStage.STRAIN
        tempC < SoakgrindBounds.B3 -> SoakgrindStage.BOIL
        tempC < SoakgrindBounds.B4 -> SoakgrindStage.CURD
        else -> SoakgrindStage.REST
    }

    /**
     * 是否压在四条边界之一上。
     * 用相等比较：边界值本身是常数，浮点录入若带误差由调用侧先取整，这里不模糊匹配。
     */
    fun isBoundary(tempC: Double): Boolean = when {
        tempC.isNaN() -> false
        else -> tempC == SoakgrindBounds.B1 ||
            tempC == SoakgrindBounds.B2 ||
            tempC == SoakgrindBounds.B3 ||
            tempC == SoakgrindBounds.B4
    }

    /** 直接取阶段中文名：供展示层免造结果对象。 */
    fun stageName(tempC: Double): String = classify(tempC).stageName

    /** 边界表预览：返回四条边界与其归入的上一阶名称，供台账对照。 */
    fun boundaryTable(): List<Pair<Double, String>> = listOf(
        SoakgrindBounds.B1 to SoakgrindName.of(SoakgrindStage.STRAIN),
        SoakgrindBounds.B2 to SoakgrindName.of(SoakgrindStage.BOIL),
        SoakgrindBounds.B3 to SoakgrindName.of(SoakgrindStage.CURD),
        SoakgrindBounds.B4 to SoakgrindName.of(SoakgrindStage.REST),
    )

    /** 取某阶段常规温区窗口：供台账核对落阶温度是否符合工艺习惯。 */
    fun windowOf(stageCode: Int): Pair<Double, Double> = SoakgrindWindow.of(stageCode)

    /**
     * 温度是否落在该阶段常规窗口内。
     * 为什么单独判窗口：落阶只看温度区间，窗口复核看工艺习惯，两者口径不同；
     * 落阶正确但出窗，提示工艺参数偏离，而不是判定错误。
     */
    fun inWindow(stageCode: Int, tempC: Double): Boolean {
        if (tempC.isNaN() || tempC < 0.0) return false
        val (low, high) = SoakgrindWindow.of(stageCode)
        return tempC >= low && tempC <= high
    }

    /**
     * 两阶段是否工艺相邻：next 恰好是 prev 的下一道工序。
     * 适用条件：编号都在五阶之内；越界编号返回 false，不抛异常。
     */
    fun isAdjacent(prev: Int, next: Int): Boolean {
        val seq = SoakgrindOrder.sequence()
        val prevIndex = seq.indexOf(prev)
        val nextIndex = seq.indexOf(next)
        return prevIndex >= 0 && nextIndex == prevIndex + 1
    }

    /** 是否向前推进：next 编号大于 prev 即向后续工序走；并列或回退返回 false。 */
    fun isForward(prev: Int, next: Int): Boolean =
        prev in 0..4 && next in 0..4 && next > prev

    /**
     * 五阶温区一览：编号、名称、常规窗口，供工艺台账整表打印。
     * 顺序按工艺先后，不按温度乱序，避免台账阅读时来回翻阶。
     */
    fun stageWindowTable(): List<Triple<Int, String, Pair<Double, Double>>> =
        SoakgrindOrder.sequence().map { code ->
            Triple(code, SoakgrindName.of(code), SoakgrindWindow.of(code))
        }

    /** 复核入口：与 classify 同一套规则，供幂等对账。 */
    fun recheck(tempC: Double): SoakgrindResult = classify(tempC)

    /** 兜底构造：阶段编号回退 -1，名称“未定阶”，字段齐全不留 null。 */
    private fun fail(code: Int, tempC: Double): SoakgrindResult {
        val msg = when (code) {
            SoakgrindCode.TEMP_NAN -> "浆温为 NaN"
            SoakgrindCode.TEMP_INFINITE -> "浆温为无穷大"
            SoakgrindCode.TEMP_NEG -> "浆温为负"
            else -> "未知错误码"
        }
        return SoakgrindResult(
            tempC = tempC,
            stageCode = -1,
            stageName = SoakgrindName.of(-1),
            atBoundary = false,
            errorCode = code,
            message = msg,
        )
    }
}

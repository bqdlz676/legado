package io.legado.app.core.host.basketbodyform

/**
 * 形制批次统计：只汇总成功条目上的工艺均值；失败条目单独计数与分码落表。
 * 空批次返回全零统计对象，不返回 null；除均值分母外不做除法风险外溢。
 */
data class BasketbodyformStats(
    // 批次总条数：含失败条目，用于对账输入规模
    val totalCount: Int,
    // 计算成功条数：errorCode == OK
    val successCount: Int,
    // 失败条数：非 OK 条目数
    val failCount: Int,
    // 成功条目平均展开篾长（mm）
    val avgStripLengthMm: Double,
    // 成功条目平均单位容积耗篾
    val avgConsumption: Double,
    // 成功条目最高理论承重（N）
    val maxLoadLimitN: Double,
    // 最高承重条目对应的口径，便于回查是哪只篓
    val maxLoadDiameter: Double,
    // 成功条目平均竖篾根数
    val avgVerticalCount: Double,
    // 成功条目平均搭接余量（mm），用于排料备篾估算
    val avgLapAllowanceMm: Double,
    // 用料档位分布：键为档位标签，值为命中条数
    val gradeBreakdown: Map<String, Int>,
    // 错误码分布：键为错误码，值为命中条数；成功码不入此表
    val errorBreakdown: Map<Int, Int>
) {
    companion object {

        /** 空批次零值：所有数值字段置 0，分布为空表。 */
        fun empty(): BasketbodyformStats = BasketbodyformStats(
            totalCount = 0,
            successCount = 0,
            failCount = 0,
            avgStripLengthMm = 0.0,
            avgConsumption = 0.0,
            maxLoadLimitN = 0.0,
            maxLoadDiameter = 0.0,
            avgVerticalCount = 0.0,
            avgLapAllowanceMm = 0.0,
            gradeBreakdown = emptyMap(),
            errorBreakdown = emptyMap()
        )

        /** 从一批输出聚合；成功 / 失败分流，空列表直接返回零值。 */
        fun from(outputs: List<BasketBodyFormOutput>): BasketbodyformStats {
            if (outputs.isEmpty()) return empty()
            // 成功条目先滤出：均值与极值都只在成功集上算，失败的退化值不污染均值
            val success = outputs.filter { it.errorCode == FormErrorCode.OK }
            val fails = outputs.filter { it.errorCode != FormErrorCode.OK }
            // 错误码计数：逐条累加同码条数，保留原始码值便于分码排查
            val breakdown = mutableMapOf<Int, Int>()
            for (item in fails) {
                breakdown[item.errorCode] = (breakdown[item.errorCode] ?: 0) + 1
            }
            if (success.isEmpty()) {
                // 全失败批次：工艺均值置零，仅保留规模与错误分布
                return BasketbodyformStats(
                    totalCount = outputs.size,
                    successCount = 0,
                    failCount = fails.size,
                    avgStripLengthMm = 0.0,
                    avgConsumption = 0.0,
                    maxLoadLimitN = 0.0,
                    maxLoadDiameter = 0.0,
                    avgVerticalCount = 0.0,
                    avgLapAllowanceMm = 0.0,
                    gradeBreakdown = emptyMap(),
                    errorBreakdown = breakdown
                )
            }
            // 总长均值：成功条目总长求和除以成功条数
            val avgLength = success.sumOf { it.totalStripLengthMm } / success.size
            // 耗篾均值：同上口径，不与总长均值互相折算
            val avgConsumption = success.sumOf { it.consumptionPerVolume } / success.size
            // 竖篾根数均值：反映同一口径下篾宽档位的疏密
            val avgVertical = success.sumOf { it.verticalCount }.toDouble() / success.size
            // 最高承重条目：按承重上限取最大，并列时保留先出现的一条
            val maxEntry = success.maxByOrNull { it.loadLimitN }
            // 搭接余量均值：同口径备篾时按此估额外搭头
            val avgLap = success.sumOf { it.lapAllowanceMm } / success.size
            // 档位分布：按成功条目的标签归类计数
            val gradeBreakdown = mutableMapOf<String, Int>()
            for (item in success) {
                gradeBreakdown[item.gradeLabel] = (gradeBreakdown[item.gradeLabel] ?: 0) + 1
            }
            return BasketbodyformStats(
                totalCount = outputs.size,
                successCount = success.size,
                failCount = fails.size,
                avgStripLengthMm = avgLength,
                avgConsumption = avgConsumption,
                maxLoadLimitN = maxEntry?.loadLimitN ?: 0.0,
                maxLoadDiameter = maxEntry?.diameter ?: 0.0,
                avgVerticalCount = avgVertical,
                avgLapAllowanceMm = avgLap,
                gradeBreakdown = gradeBreakdown,
                errorBreakdown = breakdown
            )
        }
    }
}

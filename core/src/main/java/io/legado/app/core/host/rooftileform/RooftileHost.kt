package io.legado.app.core.host.rooftileform

/**
 * 屋面形制计算入口（Host 层）。
 *
 * 职责边界：Host 只做“入参校验 → 调用 Guard 公式 → 封装确定结果”，
 * 不做界面渲染、不抛业务异常；所有坏数据都落成带错误码的结果对象。
 */
class RooftileHost {

    /**
     * 计算一坡屋面的瓦垄数、单垄瓦片数与覆瓦面积。
     *
     * 校验顺序为什么这样排：先拦 NaN，否则后续 <= 0 的比较对 NaN 恒为 false，
     * 坏数据会漏到公式里；再按 长 → 宽 → 坡角 → 垄距 的顺序分流，
     * 最后才查超上限，便于错误信息直接指出第一个出问题的量。
     */
    fun compute(input: RooftileFormInput): RooftileFormResult {
        if (RooftileGuard.hasNaN(input)) {
            return fail(RooftileErr.ERR_NAN, "存在未填或非数值的入参（NaN），无法估算覆瓦量")
        }

        if (input.lengthM <= 0.0) {
            return fail(RooftileErr.ERR_LENGTH, "屋面长须为正数，当前为 ${input.lengthM}")
        }
        if (input.widthM <= 0.0) {
            return fail(RooftileErr.ERR_WIDTH, "屋面宽（水平投影）须为正数，当前为 ${input.widthM}")
        }
        if (!RooftileGuard.angleInRange(input.angleDeg)) {
            return fail(
                RooftileErr.ERR_ANGLE,
                "坡角须落在 [0, ${RooftileConst.MAX_ANGLE_DEG}) 度，当前为 ${input.angleDeg}"
            )
        }
        if (input.pitchM <= 0.0 || input.pitchM < RooftileConst.MIN_PITCH_M) {
            return fail(
                RooftileErr.ERR_PITCH,
                "瓦垄距须不小于 ${RooftileConst.MIN_PITCH_M} 米，当前为 ${input.pitchM}"
            )
        }
        if (input.lengthM > RooftileConst.MAX_DIM_M || input.widthM > RooftileConst.MAX_DIM_M) {
            return fail(
                RooftileErr.ERR_OVERFLOW,
                "屋面尺寸超出工程上限 ${RooftileConst.MAX_DIM_M} 米，按极巨入参拦截"
            )
        }

        // 公式段：先展坡面斜长，再算展开面积，最后布垄、配瓦。
        // 二阶影响：坡角越大斜长越长，瓦垄数只由水平宽与垄距决定，不随坡角变，
        // 因此斜长只影响单垄瓦片数，不影响垄数，避免两个量互相重复放大。
        val slope = RooftileGuard.slopeLength(input.widthM, input.angleDeg)
        val area = input.lengthM * slope
        val ridges = RooftileGuard.ridgeCount(input.widthM, input.pitchM)
        val perRidge = RooftileGuard.tilesPerRidge(slope)
        // 垄数 × 单垄片数：两计数均可能到十万级，相乘用 Long 中间量，避免 Int 回绕成负数/小数后绕过下料闸。
        val total = (ridges.toLong() * perRidge).toInt()
        val waste = RooftileGuard.tilesWithWaste(total)
        val perRidgeArea = RooftileGuard.areaPerRidge(area, ridges)
        val flat = RooftileGuard.isFlatRoof(input.angleDeg)

        return RooftileFormResult(
            ridgeCount = ridges,
            tilesPerRidge = perRidge,
            totalTiles = total,
            tilesWithWaste = waste,
            slopeLengthM = slope,
            coverAreaM2 = area,
            areaPerRidgeM2 = perRidgeArea,
            flatRoof = flat,
            err = RooftileErr.OK,
            message = "估算完成：$ridges 道垄、单垄 $perRidge 片瓦、覆瓦面积 %.2f 平方米".format(area)
        )
    }

    /** 便捷重载，便于调用方直接传四个数值而不先构造输入对象。 */
    fun compute(
        lengthM: Double,
        widthM: Double,
        angleDeg: Double,
        pitchM: Double
    ): RooftileFormResult = compute(RooftileFormInput(lengthM, widthM, angleDeg, pitchM))

    /** 只出坡角标签的轻量入口，列表批量标注时免算全量覆瓦量。 */
    fun roofLabel(angleDeg: Double): String = RooftileGuard.roofLabel(angleDeg)

    /**
     * 垄距提示：偏密 / 合宜 / 偏宽。
     * 为什么单独给提示而不拦：垄距偏离常用区间仍可施工，只是要复核排瓦余量，
     * 硬拦截会把可下料的屋面误判成坏数据。
     */
    fun pitchHint(pitchM: Double): String = when {
        pitchM < RooftileGuard.COMMON_PITCH_MIN -> "垄距偏密，注意排瓦余量"
        pitchM > RooftileGuard.COMMON_PITCH_MAX -> "垄距偏宽，检查垄数是否够"
        else -> "垄距合宜"
    }

    /**
     * 批量估算：逐条独立计算，坏条不拖累好条。
     * 为什么不在 Host 内做并行：本层保持纯函数顺序执行，便于复测与单线程排程；
     * 并发交给上层调度，避免计算层引入线程复杂度。
     */
    fun computeBatch(inputs: List<RooftileFormInput>): List<RooftileFormResult> =
        inputs.map { compute(it) }

    /** 统一构造失败结果：数值项归零，错误码与说明留在对象上，绝不返回 null。 */
    private fun fail(err: RooftileErr, message: String): RooftileFormResult =
        RooftileFormResult(
            ridgeCount = 0,
            tilesPerRidge = 0,
            totalTiles = 0,
            tilesWithWaste = 0,
            slopeLengthM = 0.0,
            coverAreaM2 = 0.0,
            areaPerRidgeM2 = 0.0,
            flatRoof = false,
            err = err,
            message = message
        )
}

package io.legado.app.core.host.inlaygold

/**
 * 兜底诊断主机：六种坏输入各自回落到确定对象，不抛异常、不返回 null。
 *
 * 判定优先级：空胎体 → 全 NaN → 零面积 → 负曲率 → 超巨 → 极微 → 正常。
 * 为什么按这个顺序：先判“有没有胎体”，再判“数能不能用”，最后判“数合不合区间”，
 * 上层提示可以直接对照状态码补测。
 * 数值纪律：所有产出数值必须有限且非负；夹取边界在 [InlaygoldRescueResult] 常量内写死。
 */
object InlaygoldHost {

    /** 诊断主入口。 */
    fun diagnose(input: InlaygoldBlankInput): InlaygoldRescueResult {
        if (!input.present) {
            return rescue(
                status = InlaygoldStatus.EMPTY_BLANK,
                area = 0.0,
                curvature = 0.0,
                corners = 0,
                volume = 0.0,
                message = "空胎体：未交胎体测量，全部回落零值",
                recovered = true
            )
        }

        val areaNan = input.areaCm2.isNaN() || input.areaCm2.isInfinite()
        val curveNan = input.curvature.isNaN() || input.curvature.isInfinite()
        val volumeNan = input.volumeMl.isNaN() || input.volumeMl.isInfinite()
        if (areaNan || curveNan || volumeNan) {
            return rescue(
                status = InlaygoldStatus.ALL_NAN,
                area = 0.0,
                curvature = 0.0,
                corners = 0,
                volume = 0.0,
                message = "参数含 NaN / 无穷，全部回落零值，待补测",
                recovered = true
            )
        }

        if (input.areaCm2 == 0.0) {
            return rescue(
                status = InlaygoldStatus.ZERO_AREA,
                area = 0.0,
                curvature = 0.0,
                corners = 0,
                volume = 0.0,
                message = "零面积胎体：无可涂刷表面，按零值兜底",
                recovered = true
            )
        }

        if (input.curvature < 0.0) {
            // 曲率反向只夹曲率：面积与道数仍可参考，避免一条坏值拖垮整组数据。
            return rescue(
                status = InlaygoldStatus.NEGATIVE_CURVATURE,
                area = input.areaCm2,
                curvature = 0.0,
                corners = input.cornerCount.coerceAtLeast(0),
                volume = input.volumeMl.coerceAtLeast(0.0),
                message = "负曲面率已夹到 0；请复核测量方向",
                recovered = true
            )
        }

        if (input.areaCm2 > InlaygoldRescueResult.AREA_UPPER_LIMIT) {
            return rescue(
                status = InlaygoldStatus.OVERSIZED,
                area = InlaygoldRescueResult.AREA_UPPER_LIMIT,
                curvature = input.curvature.coerceIn(0.0, 1.0),
                corners = input.cornerCount.coerceAtLeast(0),
                volume = input.volumeMl.coerceAtLeast(0.0),
                message = "面积超上限，已夹到工艺上限；建议拆件核算",
                recovered = true
            )
        }

        if (input.areaCm2 < InlaygoldRescueResult.AREA_LOWER_LIMIT) {
            return rescue(
                status = InlaygoldStatus.UNDERSCALED,
                area = InlaygoldRescueResult.AREA_LOWER_LIMIT,
                curvature = input.curvature.coerceIn(0.0, 1.0),
                corners = input.cornerCount.coerceAtLeast(0),
                volume = input.volumeMl.coerceAtLeast(0.0),
                message = "面积低于下限，已夹到工艺下限；微件需复核",
                recovered = true
            )
        }

        // 正常态：原值直通，边角与耗漆量仅做非负夹取，不改写有效测量。
        return rescue(
            status = InlaygoldStatus.OK,
            area = input.areaCm2,
            curvature = input.curvature.coerceIn(0.0, 1.0),
            corners = input.cornerCount.coerceAtLeast(0),
            volume = input.volumeMl.coerceAtLeast(0.0),
            message = "入参正常，采用原值",
            recovered = false
        )
    }

    /** 便捷重载：数值直传诊断。 */
    fun diagnose(
        present: Boolean,
        areaCm2: Double,
        curvature: Double,
        cornerCount: Int,
        volumeMl: Double
    ): InlaygoldRescueResult =
        diagnose(InlaygoldBlankInput(present, areaCm2, curvature, cornerCount, volumeMl))

    /** 各状态处置规则表：与诊断分支一一对应，回查时按状态码取条目。 */
    val RULES: List<InlaygoldRule> = listOf(
        InlaygoldRule(InlaygoldStatus.EMPTY_BLANK, "面积回落 0", "曲率回落 0"),
        InlaygoldRule(InlaygoldStatus.ZERO_AREA, "面积保持 0", "曲率回落 0"),
        InlaygoldRule(InlaygoldStatus.NEGATIVE_CURVATURE, "面积保留", "曲率夹到 0"),
        InlaygoldRule(InlaygoldStatus.ALL_NAN, "面积回落 0", "曲率回落 0"),
        InlaygoldRule(InlaygoldStatus.OVERSIZED, "面积夹到上限", "曲率夹到 [0,1]"),
        InlaygoldRule(InlaygoldStatus.UNDERSCALED, "面积夹到下限", "曲率夹到 [0,1]"),
        InlaygoldRule(InlaygoldStatus.OK, "原值直通", "曲率夹到 [0,1]")
    )

    /** 按状态码取处置规则；未登记的状态回落 OK 条目，避免查表空指针。 */
    fun ruleFor(status: InlaygoldStatus): InlaygoldRule =
        RULES.firstOrNull { it.status == status } ?: RULES.last()

    /** 产出完整注记：状态标签 + 兜底数值 + 处置说明，供清单卡片直接取用。 */
    fun describe(result: InlaygoldRescueResult): String =
        "${result.status.label}｜面积 ${result.fallbackAreaCm2} cm²｜" +
            "曲率 ${result.fallbackCurvature}｜边角 ${result.fallbackCorners}｜" +
            "耗漆 ${result.fallbackVolumeMl} ml｜${result.message}"

    /** 批量诊断：逐条独立兜底，坏条目不中断整批。 */
    fun diagnoseBatch(inputs: List<InlaygoldBlankInput>): List<InlaygoldRescueResult> =
        inputs.map { diagnose(it) }

    /** 六种约定兜底状态的次序表，供清单按固定顺序展示。 */
    fun fallbackKinds(): List<InlaygoldStatus> =
        InlaygoldStatus.values().filter { it.isFallback }

    /** 面积夹取：先判有限，再夹到 [下限, 上限]，产出不带 NaN。 */
    fun clampArea(area: Double): Double {
        if (area.isNaN() || area.isInfinite()) return 0.0
        return area.coerceIn(InlaygoldRescueResult.AREA_LOWER_LIMIT, InlaygoldRescueResult.AREA_UPPER_LIMIT)
    }

    /** 曲率夹取到 [0,1]；NaN 回落 0.0。 */
    fun clampCurvature(curvature: Double): Double {
        if (curvature.isNaN() || curvature.isInfinite()) return 0.0
        return curvature.coerceIn(0.0, 1.0)
    }

    // —— 六种约定坏输入的确定工厂：测试与上层都可直接取用，口径一致。 ——

    /** 1. 空胎体：标记未交胎体。 */
    fun rescueEmpty(): InlaygoldBlankInput =
        InlaygoldBlankInput(present = false, areaCm2 = 0.0, curvature = 0.0, cornerCount = 0, volumeMl = 0.0)

    /** 2. 零面积。 */
    fun rescueZeroArea(): InlaygoldBlankInput =
        InlaygoldBlankInput(present = true, areaCm2 = 0.0, curvature = 0.2, cornerCount = 2, volumeMl = 0.0)

    /** 3. 负曲面率。 */
    fun rescueNegativeCurvature(): InlaygoldBlankInput =
        InlaygoldBlankInput(present = true, areaCm2 = 500.0, curvature = -0.3, cornerCount = 3, volumeMl = 60.0)

    /** 4. 参数全 NaN。 */
    fun rescueAllNan(): InlaygoldBlankInput =
        InlaygoldBlankInput(
            present = true,
            areaCm2 = Double.NaN,
            curvature = Double.NaN,
            cornerCount = 0,
            volumeMl = Double.NaN
        )

    /** 5. 极巨：超上限。 */
    fun rescueOversized(): InlaygoldBlankInput =
        InlaygoldBlankInput(present = true, areaCm2 = 1.0e9, curvature = 0.8, cornerCount = 6, volumeMl = 9000.0)

    /** 6. 极微：低于下限。 */
    fun rescueUnderscaled(): InlaygoldBlankInput =
        InlaygoldBlankInput(present = true, areaCm2 = 1.0e-9, curvature = 0.1, cornerCount = 0, volumeMl = 0.001)

    /** 统一构造兜底产出，收口有限性与非负纪律。 */
    private fun rescue(
        status: InlaygoldStatus,
        area: Double,
        curvature: Double,
        corners: Int,
        volume: Double,
        message: String,
        recovered: Boolean
    ): InlaygoldRescueResult =
        InlaygoldRescueResult(
            status = status,
            fallbackAreaCm2 = area,
            fallbackCurvature = curvature,
            fallbackCorners = corners,
            fallbackVolumeMl = volume,
            message = message,
            recovered = recovered
        )
}

package io.legado.app.core.host.stemsocketblank

/**
 * 六种兜底收口宿主（纯 JVM，不取系统钟、不做 IO、不抛异常、不返 null）。
 *
 * 判定优先级：对象缺失 → 全参数 NaN → 零瓣径 → 负瓣数 → 极巨 → 极微 → 正常放行。
 * 优先级写死是因为一个输入可能同时踩多类坏值，先命中的场景先处置，
 * 保证同一输入多次收口结果确定。
 */
class StemsocketblankHost {

    /** 兜底主入口：接 [BlankInput]，返确定结果对象。 */
    fun guard(input: BlankInput): BlankResult {
        // 场景一：花头整朵缺录，给最保守默认值。
        if (!input.present) {
            return BlankResult(
                kind = BlankKind.EMPTY_HEAD,
                code = BlankCode.RECOVERED,
                handled = true,
                safeDiameterMm = BlankSpec.DEFAULT_DIAMETER_MM,
                safePetalCount = BlankSpec.DEFAULT_COUNT,
                safeLayerCount = BlankSpec.DEFAULT_LAYER,
                note = "空花头缺录，按独头单层默认值收口"
            )
        }

        // 场景四：三项参数全部非有限值，几何与计数都无法成立。
        if (!input.diameterMm.isFinite() &&
            !input.petalCount.isFinite() &&
            !input.layerCount.isFinite()
        ) {
            return BlankResult(
                kind = BlankKind.ALL_NAN,
                code = BlankCode.REJECTED_DEFAULT,
                handled = true,
                safeDiameterMm = BlankSpec.DEFAULT_DIAMETER_MM,
                safePetalCount = BlankSpec.DEFAULT_COUNT,
                safeLayerCount = BlankSpec.DEFAULT_LAYER,
                note = "参数全 NaN，三项均不可比，按默认值收口"
            )
        }

        // 场景二：瓣径为零，不成瓣，拒绝用料并留默认。
        if (input.diameterMm == 0.0) {
            return BlankResult(
                kind = BlankKind.ZERO_DIAMETER,
                code = BlankCode.REJECTED_DEFAULT,
                handled = true,
                safeDiameterMm = BlankSpec.DEFAULT_DIAMETER_MM,
                safePetalCount = BlankSpec.DEFAULT_COUNT,
                safeLayerCount = BlankSpec.DEFAULT_LAYER,
                note = "瓣径为零，按默认瓣径收口"
            )
        }

        // 场景三：瓣数为负，属录入错误，瓣数抬到下限。
        if (input.petalCount < 0.0) {
            return BlankResult(
                kind = BlankKind.NEGATIVE_COUNT,
                code = BlankCode.CLAMPED,
                handled = true,
                safeDiameterMm = BlankSpec.DEFAULT_DIAMETER_MM,
                safePetalCount = BlankSpec.MIN_PETAL_COUNT,
                safeLayerCount = BlankSpec.DEFAULT_LAYER,
                note = "瓣数为负，瓣数夹回下限"
            )
        }

        // 场景五：瓣径超上限，夹回上限，防极巨爆量。
        if (input.diameterMm > BlankSpec.MAX_DIAMETER_MM) {
            return BlankResult(
                kind = BlankKind.OVERSIZE,
                code = BlankCode.CLAMPED,
                handled = true,
                safeDiameterMm = BlankSpec.MAX_DIAMETER_MM,
                safePetalCount = clampCount(input.petalCount),
                safeLayerCount = clampLayer(input.layerCount),
                note = "瓣径极巨，夹回工艺上限"
            )
        }

        // 场景六：瓣径低于下限但非零，夹回下限，防极微裁不出。
        if (input.diameterMm < BlankSpec.MIN_DIAMETER_MM) {
            return BlankResult(
                kind = BlankKind.UNDERSIZE,
                code = BlankCode.CLAMPED,
                handled = true,
                safeDiameterMm = BlankSpec.MIN_DIAMETER_MM,
                safePetalCount = clampCount(input.petalCount),
                safeLayerCount = clampLayer(input.layerCount),
                note = "瓣径极微，夹回工艺下限"
            )
        }

        // 正常放行：数值有限且在区间内，原样收口。
        return BlankResult(
            kind = BlankKind.PASSTHROUGH,
            code = BlankCode.RECOVERED,
            handled = true,
            safeDiameterMm = input.diameterMm,
            safePetalCount = clampCount(input.petalCount),
            safeLayerCount = clampLayer(input.layerCount),
            note = "入参正常，原样放行"
        )
    }

    /** 批量收口：逐件走同一判定，结果顺序与入参一致。 */
    fun guardAll(inputs: List<BlankInput>): List<BlankResult> =
        inputs.map { guard(it) }

    // —— 六种场景的确定性工厂：供测试与缺省页直接取固定兜底对象 ——

    /** 空花头兜底对象。 */
    fun emptyHead(): BlankResult = guard(BlankInput(false, 0.0, 0.0, 0.0))

    /** 零瓣径兜底对象。 */
    fun zeroDiameter(): BlankResult = guard(BlankInput(true, 0.0, 6.0, 2.0))

    /** 负瓣数兜底对象。 */
    fun negativeCount(): BlankResult = guard(BlankInput(true, 12.0, -3.0, 2.0))

    /** 全 NaN 兜底对象。 */
    fun allNaN(): BlankResult = guard(
        BlankInput(true, Double.NaN, Double.NaN, Double.NaN)
    )

    /** 极巨兜底对象。 */
    fun oversize(): BlankResult = guard(BlankInput(true, 500.0, 30.0, 4.0))

    /** 极微兜底对象。 */
    fun undersize(): BlankResult = guard(BlankInput(true, 0.2, 6.0, 1.0))

    /** 瓣数收口：有限负值抬下限，超上限压上限；非有限值落默认。 */
    private fun clampCount(raw: Double): Int = when {
        !raw.isFinite() -> BlankSpec.DEFAULT_COUNT
        raw < BlankSpec.MIN_PETAL_COUNT -> BlankSpec.MIN_PETAL_COUNT
        raw > BlankSpec.MAX_PETAL_COUNT -> BlankSpec.MAX_PETAL_COUNT
        else -> raw.toInt()
    }

    /** 层数收口：口径同瓣数，单独一层以便后续分层调整。 */
    private fun clampLayer(raw: Double): Int = when {
        !raw.isFinite() -> BlankSpec.DEFAULT_LAYER
        raw < BlankSpec.MIN_LAYER -> BlankSpec.MIN_LAYER
        raw > BlankSpec.MAX_LAYER -> BlankSpec.MAX_LAYER
        else -> raw.toInt()
    }

    /** 只判定场景不算收口：供录入侧预检分流，返回命中的 [BlankKind]。 */
    fun inspect(input: BlankInput): BlankKind {
        if (!input.present) return BlankKind.EMPTY_HEAD
        if (!input.diameterMm.isFinite() &&
            !input.petalCount.isFinite() &&
            !input.layerCount.isFinite()
        ) return BlankKind.ALL_NAN
        if (input.diameterMm == 0.0) return BlankKind.ZERO_DIAMETER
        if (input.petalCount < 0.0) return BlankKind.NEGATIVE_COUNT
        if (input.diameterMm > BlankSpec.MAX_DIAMETER_MM) return BlankKind.OVERSIZE
        if (input.diameterMm < BlankSpec.MIN_DIAMETER_MM) return BlankKind.UNDERSIZE
        return BlankKind.PASSTHROUGH
    }

    /** 瓣径收口：有限值夹回区间，非有限落默认瓣径。 */
    fun normalizeDiameter(raw: Double): Double = when {
        !raw.isFinite() -> BlankSpec.DEFAULT_DIAMETER_MM
        raw > BlankSpec.MAX_DIAMETER_MM -> BlankSpec.MAX_DIAMETER_MM
        raw < BlankSpec.MIN_DIAMETER_MM -> BlankSpec.MIN_DIAMETER_MM
        else -> raw
    }

    /** 是否为可放行输入：与 guard 的 PASSTHROUGH 口径一致，供预检。 */
    fun isAcceptable(input: BlankInput): Boolean = inspect(input) == BlankKind.PASSTHROUGH

    /** 瓣数收口对外入口：口径与私有夹紧函数一致，供录入侧单独调用。 */
    fun normalizeCount(raw: Double): Int = clampCount(raw)

    /** 层数收口对外入口：口径与私有夹紧函数一致，供录入侧单独调用。 */
    fun normalizeLayer(raw: Double): Int = clampLayer(raw)

    /** 兜底默认结果：与 [BlankPolicy.defaultInput] 对应，缺省页直接取。 */
    fun defaultResult(): BlankResult = guard(BlankPolicy.defaultInput())
}

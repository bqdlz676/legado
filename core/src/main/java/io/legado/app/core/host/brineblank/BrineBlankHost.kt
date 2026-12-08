package io.legado.app.core.host.brineblank

import kotlin.math.isFinite
import kotlin.math.maxOf
import kotlin.math.minOf

/**
 * 兜底宿主：六类脏数据逐一钳成确定安全值；
 * 分支优先级写死在 classify 里，先到先得，避免一条输入同时落两个桶。
 */
class BrineBlankHost {

    /**
     * 单条兜底入口。
     * 优先级：无记录 → 全 NaN → 负面积 → 零水深 → 极巨 → 极微 → 正常；
     * 为什么这个顺序：无记录与全 NaN 是数据缺失，先于数值越界处理；
     * 负面积是录入符号错误，先于量级错误处理；零水深是状态缺失，先于量级钳制。
     */
    fun sanitize(input: BlankInput): BlankResult {
        val id = input.recordId?.trim().orEmpty()
        if (id.isEmpty()) {
            // 空盐田：连编号都没有，安全值给默认小池，id 补一个确定占位串。
            return BlankResult(
                kind = BlankKind.EMPTY_FIELD,
                recovered = true,
                safeArea = DEFAULT_AREA_M2,
                safeDepth = DEFAULT_DEPTH_M,
                safeEvapMmPerDay = DEFAULT_EVAP_MM,
                normalizedId = "未记名盐田-0001",
                message = BlankKind.EMPTY_FIELD.fallbackNote
            )
        }
        val areaNaN = !input.area.isFinite()
        val depthNaN = !input.depth.isFinite()
        val evapNaN = !input.evapMmPerDay.isFinite()
        if (areaNaN && depthNaN && evapNaN) {
            // 参数全 NaN：三个量同时失值，不做局部猜算，整体回退默认小池。
            return BlankResult(
                kind = BlankKind.ALL_NAN,
                recovered = true,
                safeArea = DEFAULT_AREA_M2,
                safeDepth = DEFAULT_DEPTH_M,
                safeEvapMmPerDay = DEFAULT_EVAP_MM,
                normalizedId = id,
                message = BlankKind.ALL_NAN.fallbackNote
            )
        }
        if (!areaNaN && input.area < 0.0) {
            // 负面积：符号录入错误，面积钳到下限；其余缺失量补默认。
            return BlankResult(
                kind = BlankKind.NEG_AREA,
                recovered = true,
                safeArea = AREA_MIN_M2,
                safeDepth = depthOrDefault(input.depth, depthNaN),
                safeEvapMmPerDay = evapOrDefault(input.evapMmPerDay, evapNaN),
                normalizedId = id,
                message = BlankKind.NEG_AREA.fallbackNote
            )
        }
        if (!depthNaN && input.depth == 0.0) {
            // 零卤深：池空见底，水深补默认值再交上层；面积与蒸发量按钳制口径保留。
            return BlankResult(
                kind = BlankKind.ZERO_DEPTH,
                recovered = true,
                safeArea = areaOrDefault(input.area, areaNaN),
                safeDepth = DEFAULT_DEPTH_M,
                safeEvapMmPerDay = evapOrDefault(input.evapMmPerDay, evapNaN),
                normalizedId = id,
                message = BlankKind.ZERO_DEPTH.fallbackNote
            )
        }
        if (isHuge(input)) {
            // 极巨：任一量超上限，分别钳到各自上限；缺失量补默认。
            return BlankResult(
                kind = BlankKind.HUGE,
                recovered = true,
                safeArea = clampAreaHuge(input.area, areaNaN),
                safeDepth = clampDepthHuge(input.depth, depthNaN),
                safeEvapMmPerDay = clampEvapHuge(input.evapMmPerDay, evapNaN),
                normalizedId = id,
                message = BlankKind.HUGE.fallbackNote
            )
        }
        if (isTiny(input, areaNaN, depthNaN, evapNaN)) {
            // 极微：正值低于下限或负值（除面积已在负面积桶处理），钳到下限。
            return BlankResult(
                kind = BlankKind.TINY,
                recovered = true,
                safeArea = clampAreaTiny(input.area, areaNaN),
                safeDepth = clampDepthTiny(input.depth, depthNaN),
                safeEvapMmPerDay = clampEvapTiny(input.evapMmPerDay, evapNaN),
                normalizedId = id,
                message = BlankKind.TINY.fallbackNote
            )
        }
        // 正常态：缺失的单个 NaN 补默认，有限值原样保留。
        return BlankResult(
            kind = BlankKind.VALID,
            recovered = false,
            safeArea = areaOrDefault(input.area, areaNaN),
            safeDepth = depthOrDefault(input.depth, depthNaN),
            safeEvapMmPerDay = evapOrDefault(input.evapMmPerDay, evapNaN),
            normalizedId = id,
            message = BlankKind.VALID.fallbackNote
        )
    }

    /** 批量兜底：入参列表为空或为空集合时返回空列表，绝不返回 null。 */
    fun sanitizeAll(inputs: List<BlankInput>?): List<BlankResult> {
        val list = inputs ?: emptyList()
        return list.map { sanitize(it) }
    }

    /** 极巨判定：任一有限量超过各自上限；NaN 不参与极巨判定，归缺失处理。 */
    private fun isHuge(input: BlankInput): Boolean {
        val areaHuge = input.area.isFinite() && input.area > AREA_MAX_M2
        val depthHuge = input.depth.isFinite() && input.depth > DEPTH_MAX_M
        val evapHuge = input.evapMmPerDay.isFinite() && input.evapMmPerDay > EVAP_MAX_MM
        return areaHuge || depthHuge || evapHuge
    }

    /** 极微判定：面积正值低于下限；水深为负；蒸发量为负；零水深已在前面桶截走。 */
    private fun isTiny(input: BlankInput, areaNaN: Boolean, depthNaN: Boolean, evapNaN: Boolean): Boolean {
        val areaTiny = !areaNaN && input.area >= 0.0 && input.area < AREA_MIN_M2
        val depthTiny = !depthNaN && input.depth < 0.0
        val evapTiny = !evapNaN && input.evapMmPerDay < 0.0
        return areaTiny || depthTiny || evapTiny
    }

    private fun areaOrDefault(v: Double, isNaN: Boolean): Double =
        if (isNaN) DEFAULT_AREA_M2 else v

    private fun depthOrDefault(v: Double, isNaN: Boolean): Double =
        if (isNaN) DEFAULT_DEPTH_M else v

    private fun evapOrDefault(v: Double, isNaN: Boolean): Double =
        if (isNaN) DEFAULT_EVAP_MM else v

    private fun clampAreaHuge(v: Double, isNaN: Boolean): Double =
        if (isNaN) DEFAULT_AREA_M2 else minOf(v, AREA_MAX_M2)

    private fun clampDepthHuge(v: Double, isNaN: Boolean): Double =
        if (isNaN) DEFAULT_DEPTH_M else minOf(v, DEPTH_MAX_M)

    private fun clampEvapHuge(v: Double, isNaN: Boolean): Double =
        if (isNaN) DEFAULT_EVAP_MM else minOf(v, EVAP_MAX_MM)

    private fun clampAreaTiny(v: Double, isNaN: Boolean): Double =
        if (isNaN) DEFAULT_AREA_M2 else maxOf(AREA_MIN_M2, v)

    private fun clampDepthTiny(v: Double, isNaN: Boolean): Double =
        if (isNaN) DEFAULT_DEPTH_M else maxOf(0.0, v)

    private fun clampEvapTiny(v: Double, isNaN: Boolean): Double =
        if (isNaN) DEFAULT_EVAP_MM else maxOf(0.0, v)

    /**
     * 只判类型不建安全值：复用同一套优先级分支，供 Stats 先分桶再取安全值；
     * 为什么抽出来：分桶与钳制解耦后，补录界面可以先只问“落在哪桶”。
     */
    fun peekKind(input: BlankInput): BlankKind {
        val id = input.recordId?.trim().orEmpty()
        if (id.isEmpty()) return BlankKind.EMPTY_FIELD
        val areaNaN = !input.area.isFinite()
        val depthNaN = !input.depth.isFinite()
        val evapNaN = !input.evapMmPerDay.isFinite()
        if (areaNaN && depthNaN && evapNaN) return BlankKind.ALL_NAN
        if (!areaNaN && input.area < 0.0) return BlankKind.NEG_AREA
        if (!depthNaN && input.depth == 0.0) return BlankKind.ZERO_DEPTH
        if (isHuge(input)) return BlankKind.HUGE
        if (isTiny(input, areaNaN, depthNaN, evapNaN)) return BlankKind.TINY
        return BlankKind.VALID
    }

    /** 编号规范化：去空白，空串给占位前缀；保证下游拿到非空确定编号。 */
    fun normalizeId(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.isEmpty()) "未记名盐田-0001" else trimmed
    }

    /** 批量编号清单：按结果顺序列出规范化编号，空批次返回空列表。 */
    fun normalizedIds(results: List<BlankResult>): List<String> {
        return results.map { it.normalizedId }
    }

    /** 是否属于待补录类：空盐田与全 NaN 都需要回到录入端补数据，不能只靠钳制。 */
    fun needsEntry(kind: BlankKind): Boolean {
        return kind == BlankKind.EMPTY_FIELD || kind == BlankKind.ALL_NAN
    }
}

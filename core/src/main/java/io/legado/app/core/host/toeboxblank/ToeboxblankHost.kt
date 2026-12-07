package io.legado.app.core.host.toeboxblank

/**
 * 六种兜底 Host：把坏输入折算成确定的合法结果对象。
 * 为什么分类与修复放同一类：归类决定兜底理由，修复值决定后续可用值，口径必须一次给出。
 * 适用条件：任意 Double 组合均可传入；全程无状态、不抛异常、不返回 null。
 */
class ToeboxblankHost {

    /**
     * 主入口：识别坏输入情形并返回兜底结果。
     * 为什么分类顺序固定：全 NaN 最特殊先挡；零长、负宽是明确硬伤；再判超上限与低于下限；正常放行。
     * 适用条件：三个标量任意取值；结果标量恒落在合法区间内。
     */
    fun resolve(lengthMm: Double, widthMm: Double, girthMm: Double): BlankResult {
        if (!lengthMm.isFinite() && !widthMm.isFinite() && !girthMm.isFinite()) {
            // 全 NaN：几何换算完全失去参照，整体回默认中段码。
            return fallback(BlankCase.ALL_NAN, "三项参数均为非有限值，按默认中段码兜底")
        }
        if (lengthMm == 0.0) {
            // 零脚长：鞋楦无长度参照，回默认脚长。
            return fallback(BlankCase.ZERO_LENGTH, "脚长为零，补默认脚长 ${ToeboxblankDefaults.LENGTH_MM}mm")
        }
        if (widthMm < 0.0) {
            // 负脚宽：宽度方向记录反向，回默认脚宽。
            return fallback(BlankCase.NEG_WIDTH, "脚宽为负，补默认脚宽 ${ToeboxblankDefaults.WIDTH_MM}mm")
        }
        if (!lengthMm.isFinite() || !widthMm.isFinite() || !girthMm.isFinite()) {
            // 单项非有限值：未到全 NaN 程度，同样无法几何换算，并入极微兜底分支修复。
            return fallback(BlankCase.TINY, "存在单项非有限值，按不足下限兜底")
        }
        if (isHuge(lengthMm, widthMm, girthMm)) {
            // 极巨：超上限按超大号误记处理，截断回默认中段码。
            return fallback(BlankCase.HUGE, "标量超出上限，按极巨误记兜底")
        }
        if (isTiny(lengthMm, widthMm, girthMm)) {
            // 极微：低于下限按超小号误记处理，截断回默认中段码。
            return fallback(BlankCase.TINY, "标量低于下限，按极微不足兜底")
        }
        // 正常记录：原值透传，不标记修复。
        return BlankResult(
            case = BlankCase.OK,
            repaired = false,
            lengthMm = lengthMm,
            widthMm = widthMm,
            girthMm = girthMm,
            reason = "量体记录在合法区间内"
        )
    }

    /**
     * 空鞋楦兜底：整条记录缺失时的入口。
     * 为什么单独成方法：空记录与坏数值不同，调用方拿不到任何标量时走此入口。
     */
    fun resolveEmpty(): BlankResult = fallback(BlankCase.EMPTY_LAST, "鞋楦记录缺失，补全套默认中段码")

    /**
     * 单项长度兜底：单字段校验场景使用。
     * 为什么返回二元组：字段级修复要知道原值是否被替换，供逐条留痕。
     */
    fun resolveLength(lengthMm: Double): Pair<Double, Boolean> {
        if (!lengthMm.isFinite() || lengthMm <= 0.0 || lengthMm < ToeboxblankBounds.LENGTH_MIN) {
            return ToeboxblankDefaults.LENGTH_MM to true
        }
        if (lengthMm > ToeboxblankBounds.LENGTH_MAX) {
            return ToeboxblankDefaults.LENGTH_MM to true
        }
        return lengthMm to false
    }

    /** 单项宽度兜底：负值与越界值统一回默认脚宽。 */
    fun resolveWidth(widthMm: Double): Pair<Double, Boolean> {
        if (!widthMm.isFinite() || widthMm < 0.0 ||
            widthMm < ToeboxblankBounds.WIDTH_MIN || widthMm > ToeboxblankBounds.WIDTH_MAX
        ) {
            return ToeboxblankDefaults.WIDTH_MM to true
        }
        return widthMm to false
    }

    /** 单项楦围兜底：越界与非有限值回默认楦围。 */
    fun resolveGirth(girthMm: Double): Pair<Double, Boolean> {
        if (!girthMm.isFinite() ||
            girthMm < ToeboxblankBounds.GIRTH_MIN || girthMm > ToeboxblankBounds.GIRTH_MAX
        ) {
            return ToeboxblankDefaults.GIRTH_MM to true
        }
        return girthMm to false
    }

    /** 是否极巨：任一项超过各自上限即判极巨。 */
    private fun isHuge(length: Double, width: Double, girth: Double): Boolean =
        length > ToeboxblankBounds.LENGTH_MAX ||
            width > ToeboxblankBounds.WIDTH_MAX ||
            girth > ToeboxblankBounds.GIRTH_MAX

    /** 是否极微：任一项低于各自下限即判极微；零长与负宽已在前面优先拦截。 */
    private fun isTiny(length: Double, width: Double, girth: Double): Boolean =
        length < ToeboxblankBounds.LENGTH_MIN ||
            width < ToeboxblankBounds.WIDTH_MIN ||
            girth < ToeboxblankBounds.GIRTH_MIN

    /**
     * 情形归类：与 resolve 同一套短路顺序，单独暴露供统计与测试直接核对归类。
     * 为什么归类可独立调用：批次复盘要先看情形分布再看修复值，不必每次构造完整结果。
     */
    fun classify(lengthMm: Double, widthMm: Double, girthMm: Double): BlankCase {
        if (!lengthMm.isFinite() && !widthMm.isFinite() && !girthMm.isFinite()) {
            return BlankCase.ALL_NAN
        }
        if (lengthMm == 0.0) {
            return BlankCase.ZERO_LENGTH
        }
        if (widthMm < 0.0) {
            return BlankCase.NEG_WIDTH
        }
        if (!lengthMm.isFinite() || !widthMm.isFinite() || !girthMm.isFinite()) {
            return BlankCase.TINY
        }
        if (isHuge(lengthMm, widthMm, girthMm)) {
            return BlankCase.HUGE
        }
        if (isTiny(lengthMm, widthMm, girthMm)) {
            return BlankCase.TINY
        }
        return BlankCase.OK
    }

    /**
     * 是否为坏情形：除 OK 外的六类都算需修复情形。
     * 为什么单独判定：统计修复率时要把六类坏情形与正常记录分开。
     */
    fun isBadCase(case: BlankCase): Boolean = case != BlankCase.OK

    /**
     * 修复字段数：结果里三项标量偏离默认值口径的计数，供定位是哪一项被补。
     * 为什么按字段计数：整体 repaired 只说修过，字段计数能看出坏在长度还是宽度。
     */
    fun repairedFieldCount(result: BlankResult): Int {
        var count = 0
        if (result.lengthMm == ToeboxblankDefaults.LENGTH_MM) count += 1
        if (result.widthMm == ToeboxblankDefaults.WIDTH_MM) count += 1
        if (result.girthMm == ToeboxblankDefaults.GIRTH_MM) count += 1
        return count
    }

    /**
     * 三字段修复明细：逐项给出原值、兜底值与修复标记。
     * 为什么返回明细列表：整批清洗要按字段统计缺失分布，不能只拿整体结论。
     */
    fun resolveFieldRepairs(
        lengthMm: Double,
        widthMm: Double,
        girthMm: Double
    ): List<FieldRepair> {
        val lengthPair = resolveLength(lengthMm)
        val widthPair = resolveWidth(widthMm)
        val girthPair = resolveGirth(girthMm)
        return listOf(
            FieldRepair("脚长", lengthMm, ToeboxblankDefaults.LENGTH_MM, lengthPair.second),
            FieldRepair("脚宽", widthMm, ToeboxblankDefaults.WIDTH_MM, widthPair.second),
            FieldRepair("楦围", girthMm, ToeboxblankDefaults.GIRTH_MM, girthPair.second)
        )
    }

    /**
     * 单字段归类：返回该字段是否越界、越界方向（超高/不足/正常）。
     * 为什么给方向：采集排查要分清是量大了还是量小了，两类误记原因不同。
     */
    fun classifyField(raw: Double, min: Double, max: Double): String = when {
        !raw.isFinite() -> "非有限值"
        raw < min -> "低于下限"
        raw > max -> "超过上限"
        else -> "正常"
    }

    /**
     * 钳制到合法区间：越界值截断到边界，非有限值回默认。
     * 为什么提供钳制：除兜底修复外，表单草稿也要一个可落库的边界值。
     */
    fun clampValue(raw: Double, min: Double, max: Double, fallback: Double): Double {
        if (!raw.isFinite()) {
            return fallback
        }
        return raw.coerceIn(min, max)
    }

    /**
     * 默认中段码三元组：供需要标量兜底的调用方一次取齐三项。
     * 为什么单独提供：避免调用方分别引用三个默认常量拼组。
     */
    fun defaultsTuple(): Triple<Double, Double, Double> = Triple(
        ToeboxblankDefaults.LENGTH_MM,
        ToeboxblankDefaults.WIDTH_MM,
        ToeboxblankDefaults.GIRTH_MM
    )

    /**
     * 构造兜底结果：三项统一回默认中段码，repaired 恒为 true。
     * 为什么默认值集中取常量：改默认码只动 Model 常量，Host 不复制字面量。
     */
    private fun fallback(case: BlankCase, reason: String): BlankResult = BlankResult(
        case = case,
        repaired = true,
        lengthMm = ToeboxblankDefaults.LENGTH_MM,
        widthMm = ToeboxblankDefaults.WIDTH_MM,
        girthMm = ToeboxblankDefaults.GIRTH_MM,
        reason = reason
    )
}

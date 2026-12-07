package io.legado.app.core.host.jacquardbarblank

/**
 * 六种兜底宿主。
 * 对空花板、零孔数、负板厚、全 NaN、极巨、极微六类输入分别落到确定对象；
 * 每支分支都给出清洗后的安全值、距上限余量与被钳制字段，全程不返回 null、不抛异常。
 */
class JacquardBarBlankHost {

    /**
     * 主入口：按优先级判定兜底类别并清洗数值。
     * 判定顺序为什么这样排：非有限值无法比较大小，必须最先拦截；
     * 超限与负值是硬边界，先于空白与极微；空白与零孔是孔位语义，极微是量纲下限。
     */
    fun analyze(raw: RawBoard): BlankResult {
        val lengthFinite = raw.length.isFinite()
        val thicknessFinite = raw.thickness.isFinite()

        // 分支一：参数全 NaN（含无穷）。两项尺寸都不可信时不做任何比值推断，
        // 直接回退默认板长与板厚，孔数记 0，保证下游拿到可渲染的安全对象。
        if (!lengthFinite && !thicknessFinite) {
            return BlankResult(
                caseCode = BlankCase.ALL_NAN.code,
                caseLabel = BlankCase.ALL_NAN.label,
                safeHoles = 0,
                safeLength = BlankLimits.DEFAULT_LENGTH,
                safeThickness = BlankLimits.DEFAULT_THICKNESS,
                lengthMargin = BlankLimits.MAX_LENGTH - BlankLimits.DEFAULT_LENGTH,
                thicknessMargin = BlankLimits.MAX_THICKNESS - BlankLimits.DEFAULT_THICKNESS,
                clampedFields = listOf(ClampField.HOLES, ClampField.LENGTH, ClampField.THICKNESS).join(),
                errorCode = BlankCase.ALL_NAN.fallbackCode,
                note = "尺寸全为非有限值，已回退默认规格"
            )
        }

        // 分支二：极巨超限。任一参数越过上限即归入本类；单项非有限值也按超限处理，
        // 钳到上限而不是留 Inf 进入后续计算，同时记录被钳字段。
        val oversize = raw.holes > BlankLimits.MAX_HOLES
            || (lengthFinite && raw.length > BlankLimits.MAX_LENGTH)
            || !lengthFinite
            || (thicknessFinite && raw.thickness > BlankLimits.MAX_THICKNESS)
            || !thicknessFinite
        if (oversize) {
            val safeHoles = raw.holes.coerceIn(0, BlankLimits.MAX_HOLES)
            val safeLength = clampLength(raw.length, BlankLimits.MAX_LENGTH)
            val safeThickness = clampThickness(raw.thickness, BlankLimits.MAX_THICKNESS)
            val fields = mutableListOf<String>()
            if (safeHoles != raw.holes) fields.add(ClampField.HOLES)
            if (safeLength != raw.length) fields.add(ClampField.LENGTH)
            if (safeThickness != raw.thickness) fields.add(ClampField.THICKNESS)
            return BlankResult(
                caseCode = BlankCase.OVERSIZE.code,
                caseLabel = BlankCase.OVERSIZE.label,
                safeHoles = safeHoles,
                safeLength = safeLength,
                safeThickness = safeThickness,
                lengthMargin = BlankLimits.MAX_LENGTH - safeLength,
                thicknessMargin = BlankLimits.MAX_THICKNESS - safeThickness,
                clampedFields = fields.ifEmpty { listOf(ClampField.NONE) }.join(),
                errorCode = BlankCase.OVERSIZE.fallbackCode,
                note = "参数超上限，已钳制到边界值"
            )
        }

        // 分支三：负板厚。厚度为负没有物理实体，钳到厚度下限；不自动取绝对值，
        // 保留“曾输入负值”的分类记录供回查；板长若低于下限一并钳制。
        if (raw.thickness < 0.0) {
            val safeLength = raw.length.coerceAtLeast(BlankLimits.MIN_LENGTH)
            return BlankResult(
                caseCode = BlankCase.NEG_THICKNESS.code,
                caseLabel = BlankCase.NEG_THICKNESS.label,
                safeHoles = raw.holes.coerceAtLeast(0),
                safeLength = safeLength,
                safeThickness = BlankLimits.MIN_THICKNESS,
                lengthMargin = BlankLimits.MAX_LENGTH - safeLength,
                thicknessMargin = BlankLimits.MAX_THICKNESS - BlankLimits.MIN_THICKNESS,
                clampedFields = listOf(ClampField.THICKNESS, ClampField.HOLES).join(),
                errorCode = BlankCase.NEG_THICKNESS.fallbackCode,
                note = "板厚为负，已钳制到厚度下限"
            )
        }

        // 分支四：空花板。三项全零视为尚未填纹样的空白板，安全值保持全零，无字段钳制。
        if (raw.holes == 0 && raw.length == 0.0 && raw.thickness == 0.0) {
            return BlankResult(
                caseCode = BlankCase.EMPTY.code,
                caseLabel = BlankCase.EMPTY.label,
                safeHoles = 0,
                safeLength = 0.0,
                safeThickness = 0.0,
                lengthMargin = BlankLimits.MAX_LENGTH,
                thicknessMargin = BlankLimits.MAX_THICKNESS,
                clampedFields = ClampField.NONE,
                errorCode = BlankCase.EMPTY.fallbackCode,
                note = "空白花板，无孔无尺寸"
            )
        }

        // 分支五：零孔数。板身有尺寸但未开孔，孔位记 0；负孔数一并归入本类并钳零，
        // 尺寸夹在合法区间内，防止极小尺寸流入排版。
        if (raw.holes == 0 || raw.holes < 0) {
            val safeLength = raw.length.coerceIn(BlankLimits.MIN_LENGTH, BlankLimits.MAX_LENGTH)
            val safeThickness = raw.thickness.coerceIn(
                BlankLimits.MIN_THICKNESS, BlankLimits.MAX_THICKNESS
            )
            return BlankResult(
                caseCode = BlankCase.ZERO_HOLES.code,
                caseLabel = BlankCase.ZERO_HOLES.label,
                safeHoles = 0,
                safeLength = safeLength,
                safeThickness = safeThickness,
                lengthMargin = BlankLimits.MAX_LENGTH - safeLength,
                thicknessMargin = BlankLimits.MAX_THICKNESS - safeThickness,
                clampedFields = ClampField.HOLES,
                errorCode = BlankCase.ZERO_HOLES.fallbackCode,
                note = "孔数为零或为负，已钳为零孔"
            )
        }

        // 分支六：极微。尺寸为正但低于量纲下限，钳到对应下限，避免过薄过短的板进入排版。
        val tiny = raw.length < BlankLimits.MIN_LENGTH || raw.thickness < BlankLimits.MIN_THICKNESS
        if (tiny) {
            val safeLength = raw.length.coerceAtLeast(BlankLimits.MIN_LENGTH)
            val safeThickness = raw.thickness.coerceAtLeast(BlankLimits.MIN_THICKNESS)
            val fields = mutableListOf<String>()
            if (safeLength != raw.length) fields.add(ClampField.LENGTH)
            if (safeThickness != raw.thickness) fields.add(ClampField.THICKNESS)
            return BlankResult(
                caseCode = BlankCase.TINY.code,
                caseLabel = BlankCase.TINY.label,
                safeHoles = raw.holes,
                safeLength = safeLength,
                safeThickness = safeThickness,
                lengthMargin = BlankLimits.MAX_LENGTH - safeLength,
                thicknessMargin = BlankLimits.MAX_THICKNESS - safeThickness,
                clampedFields = fields.ifEmpty { listOf(ClampField.NONE) }.join(),
                errorCode = BlankCase.TINY.fallbackCode,
                note = "参数低于下限，已钳制到边界值"
            )
        }

        // 正常分支：参数在界内，原样回传，错误码记 0，无钳制字段。
        return BlankResult(
            caseCode = BlankCase.NORMAL.code,
            caseLabel = BlankCase.NORMAL.label,
            safeHoles = raw.holes,
            safeLength = raw.length,
            safeThickness = raw.thickness,
            lengthMargin = BlankLimits.MAX_LENGTH - raw.length,
            thicknessMargin = BlankLimits.MAX_THICKNESS - raw.thickness,
            clampedFields = ClampField.NONE,
            errorCode = BlankCase.NORMAL.fallbackCode,
            note = "参数在界内"
        )
    }

    /** 批量入口：逐块兜底，保留原顺序；单块脏值不影响其余块的清洗结论。 */
    fun analyzeAll(boards: List<RawBoard>): List<BlankResult> {
        return boards.map { analyze(it) }
    }

    /** 板长钳制：非有限值先回上限，再夹到 [下限, 上限]。 */
    private fun clampLength(value: Double, max: Double): Double {
        val finite = if (value.isFinite()) value else max
        return finite.coerceIn(BlankLimits.MIN_LENGTH, max)
    }

    /** 板厚钳制：非有限值先回上限，再夹到 [下限, 上限]。 */
    private fun clampThickness(value: Double, max: Double): Double {
        val finite = if (value.isFinite()) value else max
        return finite.coerceIn(BlankLimits.MIN_THICKNESS, max)
    }

    /** 字段列表拼接：用逗号连接，便于日志与汇总层直接读取。 */
    private fun List<String>.join(): String {
        return this.joinToString(",")
    }
}

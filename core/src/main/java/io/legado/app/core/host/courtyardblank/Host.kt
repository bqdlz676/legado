package io.legado.app.core.host.courtyardblank

/**
 * 六种兜底编排层。
 * 判定优先级写死：NaN → 极巨 → 空围墙 → 零墙厚 → 负楼数 → 极微 → 正常。
 * 为什么 NaN 最先：NaN 参与大小比较恒为 false，不先摘出来会漏进大小分支；
 * 为什么极巨先于极微：同一参数不可能同时超上限和低于下限，先拦超界再抬下界；
 * 空围墙单列：墙长为 0 是"没有墙"，与"墙太短"的极微是两种建筑状态。
 * 全程不抛异常，任何入参都返回确定结果。
 */
class CourtyardBlankHost {

    /**
     * 对一组原始参数做兜底归一化。
     * 为什么六类判定与钳制收口在这一个入口：脏值优先级、上下限钳制与楼数取整只此一处确定，
     * 外部不另立兜底分支，避免各调用方对空围墙/极微/超界的归属口径不一致。
     */
    fun sanitize(input: BlankInput): BlankResult {
        val len = input.length
        val thick = input.thickness
        val tow = input.towers

        // 第一优先：NaN。任一参数为 NaN 即按全量兜底，缺失项回默认值，其余有限项保留。
        if (len.isNaN() || thick.isNaN() || tow.isNaN()) {
            val safeLen = if (len.isNaN()) BlankSpec.DEFAULT_LENGTH else len
            val safeThick = if (thick.isNaN()) BlankSpec.DEFAULT_THICKNESS else thick
            val safeTower = if (tow.isNaN()) BlankSpec.DEFAULT_TOWERS else tow.roundToTower()
            val normalized = normalize(safeLen, safeThick, safeTower.toDouble())
            return BlankResult(
                case = BlankCase.ALL_NAN,
                length = normalized.first,
                thickness = normalized.second,
                towers = normalized.third,
                clamped = true,
                code = BlankCode.FALLBACK_APPLIED,
                reason = "存在 NaN 参数，缺失项回退默认值并归一化",
            )
        }

        // 第二优先：极巨。含 ±Infinity 与超上限；超限值截断到上限，不保留溢出量。
        if (!len.isFinite() || len > BlankSpec.LENGTH_MAX ||
            !thick.isFinite() || thick > BlankSpec.THICK_MAX ||
            tow > BlankSpec.TOWER_MAX
        ) {
            val normalized = normalize(len, thick, tow)
            return BlankResult(
                case = BlankCase.EXTREME_HUGE,
                length = normalized.first,
                thickness = normalized.second,
                towers = normalized.third,
                clamped = true,
                code = BlankCode.FALLBACK_APPLIED,
                reason = "参数超上限或非有限，已截断到允许上限",
            )
        }

        // 第三：空围墙。墙长非正视为没有闭合轮廓，回退默认墙长。
        if (len <= 0.0) {
            val normalized = normalize(BlankSpec.DEFAULT_LENGTH, thick, tow)
            return BlankResult(
                case = BlankCase.EMPTY_WALL,
                length = normalized.first,
                thickness = normalized.second,
                towers = normalized.third,
                clamped = true,
                code = BlankCode.FALLBACK_APPLIED,
                reason = "墙长非正，按空围墙回退默认长度",
            )
        }

        // 第四：零墙厚。墙厚为 0 墙身不成立，抬到最小墙厚。
        if (thick <= 0.0) {
            val normalized = normalize(len, BlankSpec.THICK_MIN, tow)
            return BlankResult(
                case = BlankCase.ZERO_THICKNESS,
                length = normalized.first,
                thickness = normalized.second,
                towers = normalized.third,
                clamped = true,
                code = BlankCode.FALLBACK_APPLIED,
                reason = "墙厚为零，抬到最小墙厚",
            )
        }

        // 第五：负楼数。楼数为负属于录入错误，钳到 0，不取负翻转。
        if (tow < 0.0) {
            val normalized = normalize(len, thick, BlankSpec.TOWER_MIN.toDouble())
            return BlankResult(
                case = BlankCase.NEGATIVE_TOWERS,
                length = normalized.first,
                thickness = normalized.second,
                towers = normalized.third,
                clamped = true,
                code = BlankCode.FALLBACK_APPLIED,
                reason = "角楼数为负，钳到 0",
            )
        }

        // 第六：极微。正值但低于下限，抬到下限；楼数不足 1 座按 0 计。
        val tooSmall = len < BlankSpec.LENGTH_MIN ||
            thick < BlankSpec.THICK_MIN ||
            tow < 1.0
        if (tooSmall) {
            val normalized = normalize(len, thick, tow)
            return BlankResult(
                case = BlankCase.EXTREME_TINY,
                length = normalized.first,
                thickness = normalized.second,
                towers = normalized.third,
                clamped = true,
                code = BlankCode.FALLBACK_APPLIED,
                reason = "参数低于下限，抬到允许下限",
            )
        }

        // 正常态：三项都在合法区间，原样归一化（楼数取整），不标记钳制。
        val normalized = normalize(len, thick, tow)
        return BlankResult(
            case = BlankCase.NORMAL,
            length = normalized.first,
            thickness = normalized.second,
            towers = normalized.third,
            clamped = false,
            code = BlankCode.OK,
            reason = "参数在合法区间",
        )
    }

    /**
     * 统一归一化：把任意有限值钳到 [下限, 上限]，楼数四舍五入到整数再钳到楼数区间。
     * 为什么单独抽出来：六个分支共用同一套边界口径，避免各分支各写一份钳制规则。
     */
    private fun normalize(
        length: Double,
        thickness: Double,
        towers: Double,
    ): Triple<Double, Double, Int> {
        val safeLength = length.coerceIn(BlankSpec.LENGTH_MIN, BlankSpec.LENGTH_MAX)
        val safeThickness = thickness.coerceIn(BlankSpec.THICK_MIN, BlankSpec.THICK_MAX)
        val safeTowers = towers.roundToTower()
            .coerceIn(BlankSpec.TOWER_MIN, BlankSpec.TOWER_MAX)
        return Triple(safeLength, safeThickness, safeTowers)
    }

    /** 楼数取整：小数四舍五入；非有限值由上层分支拦截，这里只做整数化。 */
    private fun Double.roundToTower(): Int = Math.round(this).toInt()

    /** 批量兜底：逐条 sanitize，保持输入顺序；单条失败也不会中断整批。 */
    fun sanitizeAll(inputs: List<BlankInput>): List<BlankResult> =
        inputs.map { sanitize(it) }

    /**
     * 字段级审计：对照上下限标出每个字段是否越界。
     * 为什么保留原始值字符串：NaN 与 ±Infinity 直接打印可读，便于在报告里定位录入脏值。
     */
    fun auditField(input: BlankInput, result: BlankResult): List<FieldAudit> {
        val lengthAudit = FieldAudit(
            field = "墙长",
            raw = input.length.toString(),
            outOfRange = !input.length.isFinite() ||
                input.length < BlankSpec.LENGTH_MIN ||
                input.length > BlankSpec.LENGTH_MAX,
            normalized = "%.2f".format(result.length),
        )
        val thicknessAudit = FieldAudit(
            field = "墙厚",
            raw = input.thickness.toString(),
            outOfRange = !input.thickness.isFinite() ||
                input.thickness < BlankSpec.THICK_MIN ||
                input.thickness > BlankSpec.THICK_MAX,
            normalized = "%.2f".format(result.thickness),
        )
        val towerAudit = FieldAudit(
            field = "角楼数",
            raw = input.towers.toString(),
            outOfRange = !input.towers.isFinite() ||
                input.towers < BlankSpec.TOWER_MIN ||
                input.towers > BlankSpec.TOWER_MAX,
            normalized = result.towers.toString(),
        )
        return listOf(lengthAudit, thicknessAudit, towerAudit)
    }

    /** 批量审计汇总：总条数、兜底条数与全部字段审计明细。 */
    fun auditBatch(inputs: List<BlankInput>, results: List<BlankResult>): BatchAudit {
        val audits = inputs.zip(results).flatMap { (input, result) -> auditField(input, result) }
        return BatchAudit(
            total = results.size,
            fallbackCount = results.count { it.case != BlankCase.NORMAL },
            audits = audits,
        )
    }
}

package io.legado.app.core.host.anchorstockblank

/**
 * 空态兜底主机：把六类异常输入归成确定记录，安全值收拢到合法区间。
 * 归类顺序有优先级：全 NaN 最先判，其次空桅 / 零帆 / 负角，再判极巨、极微；
 * 顺序写死是为了同一组输入永远落到同一类，便于测试注记与事后回溯。
 */
class AnchorstockBlankHost {

    /**
     * 主入口：三路输入归类并出兜底记录。全程不抛异常；
     * 任何 NaN 在安全值计算时替换为对应下界。
     */
    fun resolve(
        mastHeight: Double,
        sailArea: Double,
        windAngleDeg: Double
    ): AnchorstockBlankRecord {
        // 第一类：三个参数全为 NaN，无法判方向也无法收拢，整体按缺测兜底。
        if (mastHeight.isNaN() && sailArea.isNaN() && windAngleDeg.isNaN()) {
            return build(
                AnchorstockBlankKind.ALL_NAN,
                mastHeight,
                sailArea,
                windAngleDeg,
                "三路参数均为非数值，按下界安全值兜底"
            )
        }
        // 第二类：桅杆为零，即空桅态；此时帆与角失去承力点，先归此类。
        if (!mastHeight.isNaN() && mastHeight == 0.0) {
            return build(
                AnchorstockBlankKind.EMPTY_MAST,
                mastHeight,
                sailArea,
                windAngleDeg,
                "桅杆高度为零，按空桅兜底"
            )
        }
        // 第三类：帆面积为零，即收帆态；有风也不产生推进面。
        if (!sailArea.isNaN() && sailArea == 0.0) {
            return build(
                AnchorstockBlankKind.ZERO_SAIL,
                mastHeight,
                sailArea,
                windAngleDeg,
                "帆面积为零，按收帆兜底"
            )
        }
        // 第四类：受风角为负，表示舷侧方向非法；先于越界判定，避免负角被极微吞掉。
        if (!windAngleDeg.isNaN() && windAngleDeg < 0.0) {
            return build(
                AnchorstockBlankKind.NEGATIVE_ANGLE,
                mastHeight,
                sailArea,
                windAngleDeg,
                "受风角为负，按零角度兜底"
            )
        }
        // 第五类：任一参数超过上限，属极巨；安全值收拢到上界。
        if (isTooHigh(mastHeight, sailArea, windAngleDeg)) {
            return build(
                AnchorstockBlankKind.EXTREME_HIGH,
                mastHeight,
                sailArea,
                windAngleDeg,
                "参数超出上限，按上界安全值收拢"
            )
        }
        // 第六类：桅高低于下限或面积为负，属极微；安全值收拢到下界。
        if (isTooLow(mastHeight, sailArea, windAngleDeg)) {
            return build(
                AnchorstockBlankKind.EXTREME_LOW,
                mastHeight,
                sailArea,
                windAngleDeg,
                "参数低于下限，按下界安全值收拢"
            )
        }
        // 正常态：输入在合法区间内，安全值即原值。
        return build(
            AnchorstockBlankKind.NORMAL,
            mastHeight,
            sailArea,
            windAngleDeg,
            "参数在合法区间内"
        )
    }

    /** 极巨判定：非 NaN 且越过任一上界即成立。 */
    private fun isTooHigh(mast: Double, area: Double, angle: Double): Boolean {
        return (!mast.isNaN() && mast > AnchorstockBlankRecord.MAST_MAX) ||
            (!area.isNaN() && area > AnchorstockBlankRecord.AREA_MAX) ||
            (!angle.isNaN() && angle > AnchorstockBlankRecord.ANGLE_MAX)
    }

    /** 极微判定：桅高低于下限，或面积为负；角度负值已在前面单独归类。 */
    private fun isTooLow(mast: Double, area: Double, angle: Double): Boolean {
        val mastLow = !mast.isNaN() && mast < AnchorstockBlankRecord.MAST_MIN
        val areaLow = !area.isNaN() && area < AnchorstockBlankRecord.AREA_MIN
        val angleLow = !angle.isNaN() && angle < AnchorstockBlankRecord.ANGLE_MIN
        return mastLow || areaLow || angleLow
    }

    /** 构造记录：先把 NaN 替成下界，再逐项夹到合法区间，保证安全值永不出界。 */
    private fun build(
        kind: AnchorstockBlankKind,
        mast: Double,
        area: Double,
        angle: Double,
        note: String
    ): AnchorstockBlankRecord {
        val safeMast = sanitize(mast, AnchorstockBlankRecord.MAST_MIN, AnchorstockBlankRecord.MAST_MAX)
        val safeArea = sanitize(area, AnchorstockBlankRecord.AREA_MIN, AnchorstockBlankRecord.AREA_MAX)
        val safeAngle = sanitize(angle, AnchorstockBlankRecord.ANGLE_MIN, AnchorstockBlankRecord.ANGLE_MAX)
        return AnchorstockBlankRecord(
            kind = kind,
            safeMastHeight = safeMast,
            safeSailArea = safeArea,
            safeAngleDeg = safeAngle,
            note = note
        )
    }

    /** 单点清洗：NaN 取下界，再夹到 [min, max]；不产生 NaN 与无穷大。 */
    private fun sanitize(value: Double, min: Double, max: Double): Double {
        val base = if (value.isNaN()) min else value
        return base.coerceIn(min, max)
    }

    /** 批量兜底：逐条归类，顺序与输入一致；单条异常不影响其余条目。 */
    fun resolveAll(inputs: List<Triple<Double, Double, Double>>): List<AnchorstockBlankRecord> {
        return inputs.map { (h, a, angle) -> resolve(h, a, angle) }
    }

    /**
     * 严重度分级：0 正常，1 提示态（空桅 / 零帆），2 警戒态（负角），
     * 3 危急态（全 NaN / 极巨 / 极微）。分级供展示层选配色与告警级别。
     */
    fun severity(kind: AnchorstockBlankKind): Int {
        return when (kind) {
            AnchorstockBlankKind.NORMAL -> 0
            AnchorstockBlankKind.EMPTY_MAST, AnchorstockBlankKind.ZERO_SAIL -> 1
            AnchorstockBlankKind.NEGATIVE_ANGLE -> 2
            AnchorstockBlankKind.ALL_NAN,
            AnchorstockBlankKind.EXTREME_HIGH,
            AnchorstockBlankKind.EXTREME_LOW -> 3
        }
    }

    /** 只归类不出记录：供需要先判类别再决定文案的调用方使用。 */
    fun classify(
        mastHeight: Double,
        sailArea: Double,
        windAngleDeg: Double
    ): AnchorstockBlankKind {
        return resolve(mastHeight, sailArea, windAngleDeg).kind
    }

    /** 桅高安全值：单独暴露清洗口径，供表单层在提交前预收拢数值。 */
    fun safeMastHeight(value: Double): Double {
        return sanitize(value, AnchorstockBlankRecord.MAST_MIN, AnchorstockBlankRecord.MAST_MAX)
    }

    /**
     * 帆面积安全值：单独暴露清洗口径。
     * 为什么单拎一径：表单提交前可只预收拢面积，不必构造三路完整兜底记录。
     */
    fun safeSailArea(value: Double): Double {
        return sanitize(value, AnchorstockBlankRecord.AREA_MIN, AnchorstockBlankRecord.AREA_MAX)
    }

    /**
     * 受风角安全值：单独暴露清洗口径。
     * 为什么与另两径同形：三路清洗规则一致，单列便于表单逐径校验与复用。
     */
    fun safeAngle(value: Double): Double {
        return sanitize(value, AnchorstockBlankRecord.ANGLE_MIN, AnchorstockBlankRecord.ANGLE_MAX)
    }
}

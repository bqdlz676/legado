package io.legado.app.core.host.carriageboxblank

/**
 * 空态兜底 Host：六种坏输入各返回确定对象，禁止 null、禁止抛异常。
 * 纯函数；同一输入多次调用结果逐字段一致（幂等）。
 */
object CarriageBoxBlankHost {

    /**
     * 兜底主入口：先判全 NaN，再逐字段清洗，最后定主类别。
     * 判定顺序固定：全 NaN 无法比大小必须最先；空车轮与零轮径先于量级判定，
     * 因为它们属于装配缺失而非数值越界。
     */
    fun normalize(input: BlankInput): BlankResult {
        val values = listOf(input.diameter, input.track, input.axle, input.load)
        if (values.all { it.isNaN() }) {
            val flags = listOf("四项参数均为 NaN，回退默认值")
            return BlankResult(
                diameter = BlankDefaults.DIAMETER,
                track = BlankDefaults.TRACK,
                axle = BlankDefaults.AXLE,
                load = BlankDefaults.LOAD,
                wheelCount = BlankDefaults.WHEEL_COUNT,
                kind = BlankKind.ALL_NAN,
                flags = flags
            )
        }

        val flags = mutableListOf<String>()
        val diameter = sanitizeDiameter(input.diameter, flags)
        val track = sanitizeTrack(input.track, flags)
        val axle = sanitizeAxle(input.axle, flags)
        val load = sanitizeLoad(input.load, flags)
        val wheelCount = sanitizeWheelCount(input.wheelCount, flags)

        val kind = primaryKind(input)
        return BlankResult(diameter, track, axle, load, wheelCount, kind, flags.toList())
    }

    /** 轮径清洗：NaN / 无穷回退默认；零值保留由主类别判，量级在此先夹住。 */
    private fun sanitizeDiameter(raw: Double, flags: MutableList<String>): Double {
        if (raw.isNaN() || raw.isInfinite()) {
            flags.add("轮径非有限值，回退默认")
            return BlankDefaults.DIAMETER
        }
        if (raw == 0.0) {
            flags.add("轮径为零，回退默认")
            return BlankDefaults.DIAMETER
        }
        return clampMagnitude(raw, "轮径", flags)
    }

    /** 轮距清洗：口径与轮径一致；负值回退默认，轮距不允许反向安装。 */
    private fun sanitizeTrack(raw: Double, flags: MutableList<String>): Double {
        if (raw.isNaN() || raw.isInfinite()) {
            flags.add("轮距非有限值，回退默认")
            return BlankDefaults.TRACK
        }
        if (raw < 0.0) {
            flags.add("轮距为负，回退默认")
            return BlankDefaults.TRACK
        }
        return clampMagnitude(raw, "轮距", flags)
    }

    /** 轴长清洗：负值回退默认；负轴长是独立坏输入类别，旗标写明来源。 */
    private fun sanitizeAxle(raw: Double, flags: MutableList<String>): Double {
        if (raw.isNaN() || raw.isInfinite()) {
            flags.add("轴长非有限值，回退默认")
            return BlankDefaults.AXLE
        }
        if (raw < 0.0) {
            flags.add("轴长为负，回退默认")
            return BlankDefaults.AXLE
        }
        return clampMagnitude(raw, "轴长", flags)
    }

    /** 轴载清洗：负值与非有限值回退零载重；载重下限天然为零。 */
    private fun sanitizeLoad(raw: Double, flags: MutableList<String>): Double {
        if (raw.isNaN() || raw.isInfinite()) {
            flags.add("载重非有限值，回退零")
            return BlankDefaults.LOAD
        }
        if (raw < 0.0) {
            flags.add("载重为负，回退零")
            return BlankDefaults.LOAD
        }
        return clampMagnitude(raw, "载重", flags)
    }

    /** 车轮数清洗：非正计数回退默认双轮；空车轮是独立类别。 */
    private fun sanitizeWheelCount(raw: Int, flags: MutableList<String>): Int {
        if (raw <= 0) {
            flags.add("车轮数为空，回退默认双轮")
            return BlankDefaults.WHEEL_COUNT
        }
        return raw
    }

    /** 量级夹取：极巨压到上限，极微抬到下限；常规值原样返回。 */
    private fun clampMagnitude(raw: Double, label: String, flags: MutableList<String>): Double {
        if (raw > BlankDefaults.HUGE_LIMIT) {
            flags.add("$label 极巨，压到量级上限")
            return BlankDefaults.HUGE_LIMIT
        }
        if (raw > 0.0 && raw < BlankDefaults.TINY_FLOOR) {
            flags.add("$label 极微，抬到量级下限")
            return BlankDefaults.TINY_FLOOR
        }
        return raw
    }

    /**
     * 主类别判定：取最高优先级的一支。
     * 优先级：空车轮 → 零轮径 → 负轴长 → 极巨 → 极微 → 正常；
     * 全 NaN 已在主入口提前返回，此处不再重复。
     */
    private fun primaryKind(input: BlankInput): BlankKind {
        if (input.wheelCount <= 0) return BlankKind.EMPTY_WHEELS
        if (input.diameter == 0.0 && input.diameter.isFinite()) return BlankKind.ZERO_DIAMETER
        if (input.axle < 0.0) return BlankKind.NEG_AXLE
        val rawValues = listOf(input.diameter, input.track, input.axle, input.load)
            .filter { it.isFinite() }
        val anyHuge = rawValues.any { it > BlankDefaults.HUGE_LIMIT }
        if (anyHuge) return BlankKind.HUGE
        val anyTiny = rawValues.any { it > 0.0 && it < BlankDefaults.TINY_FLOOR }
        if (anyTiny) return BlankKind.TINY
        return BlankKind.OK
    }

    /** 由兜底结果构造统计注记：摘要只拼接可读文案，不改字段。 */
    fun buildStats(result: BlankResult): CarriageBoxBlankStats {
        val summary = "${result.kind.label}｜轮径 ${result.diameter}｜车轮 ${result.wheelCount}"
        return CarriageBoxBlankStats(
            kind = result.kind,
            flagCount = result.flags.size,
            summary = summary
        )
    }

    /** 默认输入注记：上层空态渲染可直接取用，不必各自造默认对象。 */
    fun defaultInput(): BlankInput {
        return BlankInput(
            diameter = BlankDefaults.DIAMETER,
            track = BlankDefaults.TRACK,
            axle = BlankDefaults.AXLE,
            load = BlankDefaults.LOAD,
            wheelCount = BlankDefaults.WHEEL_COUNT
        )
    }

    /**
     * 逐字段清洗报告：原值与清洗值并列，触碰旗标由比对得出。
     * 为什么单列报告：结果对象只留清洗值，回显需要原值对照，报告补上这一层。
     */
    fun fieldReport(input: BlankInput, result: BlankResult): List<BlankFieldReport> {
        return listOf(
            BlankFieldReport(BlankField.DIAMETER, input.diameter, result.diameter, input.diameter != result.diameter),
            BlankFieldReport(BlankField.TRACK, input.track, result.track, input.track != result.track),
            BlankFieldReport(BlankField.AXLE, input.axle, result.axle, input.axle != result.axle),
            BlankFieldReport(BlankField.LOAD, input.load, result.load, input.load != result.load)
        )
    }

    /** 结果是否已回到全套默认值：用于判断兜底是否彻底，残留即需继续修。 */
    fun isDefaultResult(result: BlankResult): Boolean {
        return result.diameter == BlankDefaults.DIAMETER
            && result.track == BlankDefaults.TRACK
            && result.axle == BlankDefaults.AXLE
            && result.load == BlankDefaults.LOAD
            && result.wheelCount == BlankDefaults.WHEEL_COUNT
    }

    /** 六种坏输入类别清单：供遍历注记文案，新增类别时在此补登。 */
    fun degradedKinds(): List<BlankKind> {
        return listOf(
            BlankKind.EMPTY_WHEELS,
            BlankKind.ZERO_DIAMETER,
            BlankKind.NEG_AXLE,
            BlankKind.ALL_NAN,
            BlankKind.HUGE,
            BlankKind.TINY
        )
    }

    /** 输入是否命中任一坏类别：纯判定，不做清洗，供上层先分流再兜底。 */
    fun matchesDegraded(input: BlankInput): Boolean {
        val result = normalize(input)
        return result.kind != BlankKind.OK
    }
}

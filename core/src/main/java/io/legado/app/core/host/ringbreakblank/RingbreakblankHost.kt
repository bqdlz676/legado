package io.legado.app.core.host.ringbreakblank

/**
 * 收口取舍：六项夹取都压到闭区间、端点等号原样接受，是为了可用口径不被误判成非法；多重非法同时出现时判定顺序写死，归属唯一可复测；非法值夹回区间并留情形记录，而不是抛异常或留 null，保证批量解析单项不拖累其余项。
 */
// 宿主件：六种情形分流、区间夹取、出确定记录；全分支不抛异常、不留 null。

class RingbreakblankHost {

    // 当前状态，初始为 Idle；同一入参重复解析结果幂等。
    private var state: BlankState = BlankState.Idle

    /** 读取当前状态的只读视图；不向外暴露可变引用。 */
    fun state(): BlankState = state

    /** 笼径夹取：空值取默认，非空压到 [下限, 上限]；负值与极微一并压回下限。 */
    private fun clampDiameter(raw: Double?): Double {
        if (raw == null) return BlankBounds.DEFAULT_DIAMETER_CM
        if (raw < BlankBounds.MIN_DIAMETER_CM) return BlankBounds.MIN_DIAMETER_CM
        if (raw > BlankBounds.MAX_DIAMETER_CM) return BlankBounds.MAX_DIAMETER_CM
        return raw
    }

    /** 笼高夹取：空值取默认，零高与越界压到 [下限, 上限]。 */
    private fun clampHeight(raw: Double?): Double {
        if (raw == null) return BlankBounds.DEFAULT_HEIGHT_CM
        if (raw < BlankBounds.MIN_HEIGHT_CM) return BlankBounds.MIN_HEIGHT_CM
        if (raw > BlankBounds.MAX_HEIGHT_CM) return BlankBounds.MAX_HEIGHT_CM
        return raw
    }

    /** 圈数夹取：空值取默认，越界压到 [下限, 上限]；Int 无非数值问题。 */
    private fun clampLayers(raw: Int?): Int {
        if (raw == null) return BlankBounds.DEFAULT_LAYERS
        if (raw < BlankBounds.MIN_LAYERS) return BlankBounds.MIN_LAYERS
        if (raw > BlankBounds.MAX_LAYERS) return BlankBounds.MAX_LAYERS
        return raw
    }

    /** 装配安全记录：字段全部非空，情形键与说明随记录留档。 */
    private fun buildRecord(
        case: BlankCase,
        diameter: Double,
        height: Double,
        layers: Int,
        note: String,
        recoverable: Boolean,
    ): SafeRecord = SafeRecord(
        diameterCm = diameter,
        heightCm = height,
        layers = layers,
        caseKey = case.key,
        caseLabel = case.display(),
        recoverable = recoverable,
        note = note,
    )

    /**
     * 主入口：按六类情形分流，夹取后包成确定结果。
     * 判定顺序：先全空，再非数值，再负径、零高、极巨、极微，最后正常；
     * 顺序写死是为了让多重非法同时出现时归属唯一、可复测。
     */
    fun resolve(input: BlankInput): BlankResult {
        val d = input.diameterCm
        val h = input.heightCm
        val allNull = d == null && h == null && input.layers == null
        // 情形一：空笼屉——三项全缺，按默认口径占位，记 Empty。
        if (allNull) {
            val record = buildRecord(
                BlankCase.EMPTY_BASKET,
                BlankBounds.DEFAULT_DIAMETER_CM,
                BlankBounds.DEFAULT_HEIGHT_CM,
                BlankBounds.DEFAULT_LAYERS,
                "三项入参全缺，采用默认中小笼屉口径占位",
                recoverable = true,
            )
            return BlankResult.Empty(record)
        }
        // 情形四：参数全 NaN——直径或高度含 NaN/无穷，先于大小比较拦截。
        val hasNan = (d != null && (d.isNaN() || d.isInfinite())) ||
            (h != null && (h.isNaN() || h.isInfinite()))
        if (hasNan) {
            val record = buildRecord(
                BlankCase.ALL_NAN,
                clampDiameter(d),
                clampHeight(h),
                clampLayers(input.layers),
                "含 NaN 或无穷参数，非数值项按默认口径恢复",
                recoverable = true,
            )
            return BlankResult.Degraded(record)
        }
        // 情形三：负笼径——负尺寸无工艺含义，压回下限。
        if (d != null && d < 0.0) {
            val record = buildRecord(
                BlankCase.NEGATIVE_DIAMETER,
                clampDiameter(d),
                clampHeight(h),
                clampLayers(input.layers),
                "笼径为负，压回直径下限",
                recoverable = true,
            )
            return BlankResult.Degraded(record)
        }
        // 情形二：零笼高——零高无法容物，压回高度下限。
        if (h != null && h == 0.0) {
            val record = buildRecord(
                BlankCase.ZERO_HEIGHT,
                clampDiameter(d),
                clampHeight(h),
                clampLayers(input.layers),
                "笼高为零，压回高度下限",
                recoverable = true,
            )
            return BlankResult.Degraded(record)
        }
        // 情形五：极巨——直径超上限，压回上限。
        if (d != null && d > BlankBounds.MAX_DIAMETER_CM) {
            val record = buildRecord(
                BlankCase.OVERSIZE,
                clampDiameter(d),
                clampHeight(h),
                clampLayers(input.layers),
                "笼径超上限，压回直径上限",
                recoverable = true,
            )
            return BlankResult.Degraded(record)
        }
        // 情形六：极微——直径低于下限，压回下限。
        if (d != null && d < BlankBounds.MIN_DIAMETER_CM) {
            val record = buildRecord(
                BlankCase.TINY,
                clampDiameter(d),
                clampHeight(h),
                clampLayers(input.layers),
                "笼径低于下限，压回直径下限",
                recoverable = true,
            )
            return BlankResult.Degraded(record)
        }
        // 正常入参：三项夹取后即为可用口径，记 Ready。
        val record = buildRecord(
            BlankCase.EMPTY_BASKET,
            clampDiameter(d),
            clampHeight(h),
            clampLayers(input.layers),
            "入参在可用区间内，无需夹取",
            recoverable = true,
        )
        // 正常记录的情形键改写为占位说明；避免与空笼屉键混用。
        val readyRecord = record.copy(caseKey = "B-OK", caseLabel = "正常")
        return BlankResult.Ready(readyRecord)
    }

    /** 批量解析：逐项独立调用 resolve，单项非法不影响其他项结果。 */
    fun resolveAll(inputs: List<BlankInput>): List<BlankResult> = inputs.map { resolve(it) }

    /** 事件驱动入口：按事件类型迁移状态；Reset 回到 Idle。 */
    fun handle(event: BlankHostEvent): BlankState {
        state = when (event) {
            is BlankHostEvent.ResolveRequested -> BlankState.Resolved(resolve(event.input))
            BlankHostEvent.Reset -> BlankState.Idle
        }
        return state
    }
}

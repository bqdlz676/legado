package io.legado.app.core.host.splitedgeblank

/**
 * 六种兜底入口：空扇面、零扇面径、负柄长、参数全 NaN、极巨、极微。
 * 口径：每种输入都返回确定模型，回补值夹回量程；不抛异常、不返回 null。
 * 判定顺序先于数值比较：先识别空态与 NaN，再判极巨/零/负/极微，避免成因互相覆盖。
 */
class SplitedgeblankHost {

    // 统一兜底判定：按原始入参识别成因标签，回补后落模型。
    fun guard(diameter: Double, handle: Double, ribs: Int): SplitedgeblankModel {
        val emptyMarker = diameter.isNaN() && handle.isNaN() && ribs == EMPTY_RIB_MARKER
        if (emptyMarker) {
            return make(TAG_EMPTY, diameter, handle, ribs)
        }
        if (diameter.isNaN() || handle.isNaN() || ribs < 0) {
            return make(TAG_ALL_NAN, diameter, handle, ribs)
        }
        if (isHuge(diameter, handle, ribs)) {
            return make(TAG_HUGE, diameter, handle, ribs)
        }
        if (diameter == 0.0) {
            return make(TAG_ZERO, diameter, handle, ribs)
        }
        if (handle < 0.0) {
            return make(TAG_NEG_HANDLE, diameter, handle, ribs)
        }
        if (diameter < BLANK_DIAMETER_MIN) {
            return make(TAG_TINY, diameter, handle, ribs)
        }
        return make(TAG_NORMAL, diameter, handle, ribs)
    }

    // 工厂一：空扇面——信息完全缺失，原始值用 NaN 与负骨数占位，回补默认形制。
    fun emptyFan(): SplitedgeblankModel {
        return guard(Double.NaN, Double.NaN, EMPTY_RIB_MARKER)
    }

    // 工厂二：零扇面径——径为零无法成扇，抬回下限径。
    fun zeroDiameter(): SplitedgeblankModel {
        return guard(0.0, FALLBACK_HANDLE, FALLBACK_RIBS)
    }

    // 工厂三：负柄长——柄长负值夹回零位，径与骨数取默认值。
    fun negativeHandle(): SplitedgeblankModel {
        return guard(FALLBACK_DIAMETER, -3.0, FALLBACK_RIBS)
    }

    // 工厂四：参数全 NaN——三项脏值，按默认形制整体回补。
    fun allNaN(): SplitedgeblankModel {
        return guard(Double.NaN, Double.NaN, -1)
    }

    // 工厂五：极巨——径、柄、骨数任一超上限，夹回上限。
    fun huge(): SplitedgeblankModel {
        return guard(90.0, 72.0, 40)
    }

    // 工厂六：极微——径低于下限，抬回下限。
    fun tiny(): SplitedgeblankModel {
        return guard(0.4, FALLBACK_HANDLE, FALLBACK_RIBS)
    }

    // 六种兜底一次性取样：返回六件确定模型，供空态演示与批量回归对照。
    fun allFallbacks(): List<SplitedgeblankModel> {
        return listOf(
            emptyFan(),
            zeroDiameter(),
            negativeHandle(),
            allNaN(),
            huge(),
            tiny()
        )
    }

    // 批量兜底：逐条过 guard；批量结果始终为确定列表，单条成因不阻断其余条目。
    fun guardBatch(items: List<Triple<Double, Double, Int>>): List<SplitedgeblankModel> {
        val out = ArrayList<SplitedgeblankModel>()
        for (item in items) {
            out.add(guard(item.first, item.second, item.third))
        }
        return out
    }

    // 回补构造：按标签夹补三值；正常态直接沿用入参， recovered 取标签是否异常。
    private fun make(
        tag: String,
        rawDiameter: Double,
        rawHandle: Double,
        rawRibs: Int
    ): SplitedgeblankModel {
        val safeDiameter = clampDiameter(rawDiameter)
        val safeHandle = clampHandle(rawHandle)
        val safeRibs = clampRibs(rawRibs)
        val recovered = tag != TAG_NORMAL
        return SplitedgeblankModel(
            tag = tag,
            rawDiameter = rawDiameter,
            rawHandle = rawHandle,
            rawRibs = rawRibs,
            safeDiameter = safeDiameter,
            safeHandle = safeHandle,
            safeRibs = safeRibs,
            recovered = recovered,
            reason = blankReasonOf(tag)
        )
    }

    // 极巨判定：任一维越过上限即算极巨；NaN 已在前置分支拦走，这里只比有限值。
    private fun isHuge(diameter: Double, handle: Double, ribs: Int): Boolean {
        return diameter > BLANK_DIAMETER_MAX ||
            handle > BLANK_HANDLE_MAX ||
            ribs > BLANK_RIBS_MAX
    }

    // 径夹补：脏值（NaN/Inf）回落默认径；有限值压到 [min, max]。
    private fun clampDiameter(v: Double): Double {
        if (v.isNaN() || v.isInfinite()) return FALLBACK_DIAMETER
        if (v < BLANK_DIAMETER_MIN) return BLANK_DIAMETER_MIN
        return if (v > BLANK_DIAMETER_MAX) BLANK_DIAMETER_MAX else v
    }

    // 柄长夹补：脏值回落默认柄长；有限值压到 [0, max]。
    private fun clampHandle(v: Double): Double {
        if (v.isNaN() || v.isInfinite()) return FALLBACK_HANDLE
        if (v < BLANK_HANDLE_MIN) return BLANK_HANDLE_MIN
        return if (v > BLANK_HANDLE_MAX) BLANK_HANDLE_MAX else v
    }

    // 骨数夹补：非法值（负或超上限）回落到默认骨数区间内。
    private fun clampRibs(v: Int): Int {
        if (v < BLANK_RIBS_MIN) return FALLBACK_RIBS
        return if (v > BLANK_RIBS_MAX) BLANK_RIBS_MAX else v
    }
}

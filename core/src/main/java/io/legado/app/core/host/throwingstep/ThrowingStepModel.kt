package io.legado.app.core.host.throwingstep

/**
 * 拉坯分阶模型。
 *
 * 口径：本包只做瓮器成型的拉坯工序分阶注记，绕开陶碗、瓷枕、陶俑、窑变、蒸笼等
 * 既有四包，不复用它们的工序口径。分阶依据是坯壁厚度（mm）：从练泥到入窑，
 * 壁厚随减薄工序逐级下降，越往后坯壁越薄。
 */

/** 五道拉坯工序，按成型先后排序，index 越小工序越早。 */
enum class ThrowingStage(val index: Int, val label: String) {
    /** 练泥：泥团尚未出坯，壁厚最厚。 */
    CLAY_KNEAD(0, "练泥"),

    /** 拉坯：粗坯成型，保留较厚泥壁。 */
    WHEEL_THROW(1, "拉坯"),

    /** 修坯：逐车减薄，坯壁进入中档厚度。 */
    TRIM(2, "修坯"),

    /** 上釉：坯壁已修薄，待施釉。 */
    GLAZE_APPLY(3, "上釉"),

    /** 入窑：薄壁素坯，待装窑烧制。 */
    KILN_LOAD(4, "入窑");

    companion object {
        /** 按下标取工序，越界返回入窑兜底，绝不抛异常。 */
        fun byIndex(index: Int): ThrowingStage {
            return entries.firstOrNull { it.index == index } ?: KILN_LOAD
        }
    }
}

/**
 * 四档壁厚边界（mm）。
 *
 * 边界归属规则（写死）：每个边界值归较早工序（低阶）。
 * 理由：壁厚恰好等于边界，说明减薄尚未越过该档线，按保守口径留在前一道工序；
 * 若把边界划给后道，刚达标的坯件会被误判为已进入减薄工序，造成工序进度虚报。
 * 因此判定式一律取「含下界、不含上界」：[下边界, 上边界)。
 */
object ThrowingStepBounds {
    /** 练泥 / 拉坯 边界：≥ 18.0 留在练泥。 */
    const val EDGE_KNEAD_THROW = 18.0

    /** 拉坯 / 修坯 边界：≥ 12.0 且 < 18.0 为拉坯。 */
    const val EDGE_THROW_TRIM = 12.0

    /** 修坯 / 上釉 边界：≥ 7.0 且 < 12.0 为修坯。 */
    const val EDGE_TRIM_GLAZE = 7.0

    /** 上釉 / 入窑 边界：≥ 3.5 且 < 7.0 为上釉。 */
    const val EDGE_GLAZE_KILN = 3.5

    /** 壁厚合法下限：必须为正值；零或负值视为未出坯，返回错误码。 */
    const val THICKNESS_MIN = 0.0
}

/**
 * 分阶判定结果。
 *
 * 字段：
 *  - thicknessMm：输入壁厚。
 *  - stageIndex / stageLabel：落定工序下标与中文名。
 *  - boundaryHit：是否恰好落在某条边界值上，用于质检复核临界件。
 *  - errorCode / errorMessage：非法入参说明；合法件为 0。
 */
data class ThrowingStepModel(
    val thicknessMm: Double,
    val stageIndex: Int,
    val stageLabel: String,
    val boundaryHit: Boolean,
    val errorCode: Int,
    val errorMessage: String
) {
    val isValid: Boolean
        get() = errorCode == CODE_OK

    companion object {
        const val CODE_OK = 0
        const val CODE_NON_FINITE = 1
        const val CODE_NON_POSITIVE = 2
    }
}

/**
 * 单道工序的壁厚区间描述。
 *
 * @param stage 工序。
 * @param lowerMm 区间下界（含）。
 * @param upperMm 区间上界（不含）；练泥档上界记为无穷大语义，用 NaN 占位由展示层处理。
 * @param bandText 区间人话描述，供报表直接展示。
 */
data class StageBand(
    val stage: ThrowingStage,
    val lowerMm: Double,
    val upperMm: Double,
    val bandText: String
)

/**
 * 工序区间对照表。
 *
 * 为什么集中在此：四条边界在判定与展示两处都要引用，集中成对照表后，
 * 改阈值只需动 ThrowingStepBounds，区间描述自动跟随，避免两处口径漂移。
 */
object ThrowingStageBands {

    /** 取某道工序对应的壁厚区间。 */
    fun bandOf(stage: ThrowingStage): StageBand {
        return when (stage) {
            ThrowingStage.CLAY_KNEAD -> StageBand(
                stage = stage,
                lowerMm = ThrowingStepBounds.EDGE_KNEAD_THROW,
                upperMm = Double.POSITIVE_INFINITY,
                bandText = "壁厚不小于十八毫米，泥团待出坯"
            )
            ThrowingStage.WHEEL_THROW -> StageBand(
                stage = stage,
                lowerMm = ThrowingStepBounds.EDGE_THROW_TRIM,
                upperMm = ThrowingStepBounds.EDGE_KNEAD_THROW,
                bandText = "壁厚十二至十八毫米，粗坯成型"
            )
            ThrowingStage.TRIM -> StageBand(
                stage = stage,
                lowerMm = ThrowingStepBounds.EDGE_TRIM_GLAZE,
                upperMm = ThrowingStepBounds.EDGE_THROW_TRIM,
                bandText = "壁厚七至十二毫米，逐车减薄"
            )
            ThrowingStage.GLAZE_APPLY -> StageBand(
                stage = stage,
                lowerMm = ThrowingStepBounds.EDGE_GLAZE_KILN,
                upperMm = ThrowingStepBounds.EDGE_TRIM_GLAZE,
                bandText = "壁厚三点五至七毫米，待施釉"
            )
            ThrowingStage.KILN_LOAD -> StageBand(
                stage = stage,
                lowerMm = 0.0,
                upperMm = ThrowingStepBounds.EDGE_GLAZE_KILN,
                bandText = "壁厚不足三点五毫米，待装窑"
            )
        }
    }

    /** 五道工序的区间对照全表，按工序先后排序。 */
    fun all(): List<StageBand> {
        return ThrowingStage.entries.map { bandOf(it) }
    }

    /**
     * 工序进度：按下标归一到 [0,1]。
     * 适用条件：用于晾坯排产时估计整体进度；下标越界回退 1，不抛异常。
     */
    fun progressOf(stageIndex: Int): Double {
        val maxIndex = ThrowingStage.entries.size - 1
        if (maxIndex <= 0) return 1.0
        val clamped = stageIndex.coerceIn(0, maxIndex)
        return clamped.toDouble() / maxIndex
    }
}

package io.legado.app.core.host.paperpastestep

/**
 * 糊纸分阶注记（paperpastestep）：按纸层数判定灯笼工艺落在哪一阶。
 * 只做扎糊工艺的阶次与档位判定，不涉及灯烛点燃、伞面张拉等相邻工艺。
 */

/**
 * 五道工艺阶次，按扎糊先后排列：
 * 破篾 → 扎架 → 糊纸 → 描彩 → 上烛。
 * index 从 1 起，便于对外报阶次编号，与日常工序说法一致。
 */
enum class PasteStep(val index: Int, val label: String) {
    SPLIT(1, "破篾"),
    FRAME(2, "扎架"),
    PASTE(3, "糊纸"),
    PAINT(4, "描彩"),
    CANDLE(5, "上烛");

    companion object {
        /** 按编号反查阶次，越界回落 null，由 Host 层兜底，不抛异常。 */
        fun byIndex(index: Int): PasteStep? = entries.firstOrNull { it.index == index }
    }
}

/**
 * 四档纸层厚度档位。
 * 档位回答“这盏灯壁有多厚”，阶次回答“工艺走到哪一步”，两者口径分开。
 */
enum class PaperTier(val label: String, val low: Int, val high: Int) {
    THIN("薄面", 1, 1),
    REINFORCE("加固", 2, 2),
    GLARE("夹光", 3, 4),
    THICK("厚壁", 5, Int.MAX_VALUE),
    NONE("未上纸", Int.MIN_VALUE, 0);

    /** 该层数值是否落在本档闭区间内。 */
    fun contains(layers: Int): Boolean = layers in low..high
}

/**
 * 阶次判定边界值（写死，便于验收逐条对照）。
 * 边界归属规则：恰在边界上的层数归低阶。
 * 理由：层数刚达到阈值时，高阶工艺（如描彩、上烛）尚未动工，
 * 归低阶可避免同一层数被两阶重复统计；边界值在结果里用 onBoundary 标出。
 */
const val STEP_BOUNDARY_FRAME = 2
const val STEP_BOUNDARY_PASTE = 4
const val STEP_BOUNDARY_PAINT = 6

/** 层数下限：小于等于 0 视为未上纸。 */
const val STEP_LAYERS_MIN = 0

/** 层数上限：工艺标定值，超出按上烛阶与厚壁档兜底，不抛异常。 */
const val STEP_LAYERS_MAX = 20

/**
 * 分阶判定结果。
 *
 * @param layers 原始纸层数（可能为负，原样保留供追溯）。
 * @param stage 落定的工艺阶次。
 * @param tier 落定的厚度档位；未上纸时为 NONE。
 * @param onBoundary 是否恰落在 2/4/6 边界值上。
 * @param boundaryRule 边界归属说明，固定记录“归低阶”口径。
 */
data class StepResult(
    val layers: Int,
    val stage: PasteStep,
    val tier: PaperTier,
    val onBoundary: Boolean,
    val boundaryRule: String
) {
    companion object {
        /** 边界归属说明文案，集中一处便于改口径。 */
        const val RULE_BOUNDARY_LOW = "边界值归低阶：刚达阈值尚未动工高阶工艺"
    }
}

/**
 * 阶次边界条目：记录某个层数边界两侧各属哪一阶。
 * below 为边界值归属的低阶，above 为跨过边界后进入的高阶。
 */
data class StepBoundary(
    val value: Int,
    val below: PasteStep,
    val above: PasteStep
)

/**
 * 工序推进计划：从当前层数到目标层数还剩哪些阶。
 *
 * @param current 当前落阶。
 * @param next 下一阶；已到上烛时为 null。
 * @param remaining 尚未走完的阶次，按工序先后排列。
 * @param done 是否已走到最后一阶。
 */
data class StagePlan(
    val current: PasteStep,
    val next: PasteStep?,
    val remaining: List<PasteStep>,
    val done: Boolean
)

/** 各阶典型层数：工艺排产参考值，判定阶次不依赖此表。 */
val STAGE_TYPICAL_LAYERS: Map<PasteStep, Int> = mapOf(
    PasteStep.SPLIT to 0,
    PasteStep.FRAME to 2,
    PasteStep.PASTE to 4,
    PasteStep.PAINT to 6,
    PasteStep.CANDLE to 8
)

/**
 * 阶次说明条目：阶次编号、名称、典型层数与工序要点。
 * 供工序卡与进度界面直接成表，不在界面层拼字段。
 */
data class StageInfo(
    val stage: PasteStep,
    val typicalLayers: Int,
    val summary: String
)

/** 各阶工序要点：按扎糊顺序写死，口径与阶次枚举一一对应。 */
val STAGE_SUMMARIES: Map<PasteStep, String> = mapOf(
    PasteStep.SPLIT to "劈篾下料，理顺竹丝",
    PasteStep.FRAME to "绑扎骨架，围成筐体",
    PasteStep.PASTE to "糊纸蒙面，压实贴平",
    PasteStep.PAINT to "描彩勾纹，装饰灯面",
    PasteStep.CANDLE to "上烛封顶，待点验看"
)

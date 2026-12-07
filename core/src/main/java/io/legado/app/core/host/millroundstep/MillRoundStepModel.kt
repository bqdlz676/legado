package io.legado.app.core.host.millroundstep

/**
 * 凿齿分阶口径：石磨凿制五道工序阶次，按齿深落阶。
 *
 * 五阶为：选石 → 开料 → 凿齿 → 合盘 → 校轴。四档齿深边界把齿深轴切成五段。
 * 边界归属写死为“归高阶”：齿深恰等于某档边界时，划入以该边界为下界的那一阶。
 * 理由：临界深度已满足高阶工序的吃料要求，归高阶便于验收按较高标准把关，
 * 避免临界件被低阶口径掩盖齿沟不均、合盘缝隙等缺陷。
 */

/** 分阶错误码：0 正常；非有限值与负值分别命名，便于定位入参问题。 */
object StepError {
    const val OK = 0
    const val ERR_NON_FINITE = 1
    const val ERR_NEGATIVE = 2
}

/** 分阶口径常量：齿深合法范围与边界容差，供 Host 与测试统一引用。 */
object StepConstants {
    /** 齿深合法下界（mm）：小于 0 不构成物理齿深。 */
    const val DEPTH_MIN_MM = 0.0

    /** 齿深合法上界（mm）：超出视为工艺异常，仍入校轴阶但标记极巨。 */
    const val DEPTH_MAX_MM = 100.0

    /** 边界等值判定容差（mm）：浮点表示下 1.0 可能写成 0.9999999，按此容差视为命中。 */
    const val BOUNDARY_TOLERANCE = 1e-9
}

/**
 * 工序阶次之间的一档边界。
 *
 * @param value 边界齿深（mm）。
 * @param lower 边界下方（不含）所属阶。
 * @param upper 边界上方（含）所属阶，体现“归高阶”规则。
 */
data class StepBoundary(
    val value: Double,
    val lower: StepStage,
    val upper: StepStage
)

/**
 * 工序阶次。
 *
 * @param index 阶次序号，1 起按工艺先后排列。
 * @param label 工序中文名，仅作展示与注记。
 * @param low 本段齿深下界（含），单位 mm。
 * @param high 本段齿深上界（不含），最后一阶取正无穷表示无上界。
 * @param craftNote 该阶工艺要点注记，说明本段要解决的问题。
 */
enum class StepStage(
    val index: Int,
    val label: String,
    val low: Double,
    val high: Double,
    val craftNote: String
) {
    /** 一阶 选石：齿深 0.0（含）–1.0（不含），尚在选料看纹理阶段。 */
    SELECT_STONE(1, "选石", 0.0, 1.0, "察看石质纹理与绺裂，选定可凿磨盘的石料"),

    /** 二阶 开料：齿深 1.0（含）–2.5（不含），开粗齿路。 */
    ROUGH_BLOCK(2, "开料", 1.0, 2.5, "开出齿路毛坯，定齿沟走向与大致深浅"),

    /** 三阶 凿齿：齿深 2.5（含）–4.0（不含），凿出正式齿沟。 */
    CHISEL_TOOTH(3, "凿齿", 2.5, 4.0, "逐齿凿出可用齿沟，控制齿深均匀与沟形"),

    /** 四阶 合盘：齿深 4.0（含）–5.5（不含），上下盘配咬磨合。 */
    MATE_PAIR(4, "合盘", 4.0, 5.5, "上下盘配咬磨合，校正齿面贴合与缝隙"),

    /** 五阶 校轴：齿深 5.5（含）及以上，校轴定隙收尾。 */
    TRUE_AXIS(5, "校轴", 5.5, Double.POSITIVE_INFINITY, "校轴定隙，收尾验收盘面转动与咬合");

    /**
     * 判断齿深是否落在本段。
     * 下界含、上界不含：恰等于 low 归本段（高阶归属规则的体现），恰等于 high 归下一段。
     */
    fun contains(depthMm: Double): Boolean {
        if (depthMm < low) return false
        return high.isInfinite() || depthMm < high
    }

    /** 本段齿深区间的可读描述，用于注记与结果说明。 */
    fun rangeText(): String {
        val highText = if (high.isInfinite()) "∞" else high.toString()
        return "[${low}, ${highText})"
    }

    companion object {
        /** 按序号取阶；序号越界返回 null，调用方不得假设一定命中。 */
        fun byIndex(index: Int): StepStage? = entries.firstOrNull { it.index == index }

        /** 四档边界值（mm）：依次为各阶之间的分界，顺序与工艺先后一致。 */
        fun boundaries(): List<Double> = listOf(1.0, 2.5, 4.0, 5.5)

        /** 边界结构化列表：每档边界带上下相邻阶，便于核对归高阶归属。 */
        fun boundaryList(): List<StepBoundary> {
            val values = boundaries()
            return values.mapIndexed { i, value ->
                StepBoundary(
                    value = value,
                    lower = entries[i],
                    upper = entries[i + 1]
                )
            }
        }

        /** 按齿深落阶；未命中返回 null（非法值由 Host 先行拦截）。 */
        fun stageAt(depthMm: Double): StepStage? =
            entries.firstOrNull { it.contains(depthMm) }
    }
}

/** 分阶入参：只含齿深 mm；阶次由齿深落定。 */
data class StepInput(val toothDepthMm: Double)

/**
 * 分阶结果。
 *
 * code=0 时 stage 非空；code 非 0 时 stage 为 null。
 * boundaryHit 记录命中的边界值（恰等于某档边界时），普通段内判定为 null，
 * 供上层核对“边界归高阶”规则是否被正确执行。
 */
data class StepResult(
    val code: Int,
    val stage: StepStage?,
    val depthMm: Double,
    val message: String,
    val boundaryHit: Double?
)

/** 分阶批次汇总的入参/出参注记：批次只做逐条落阶，不跨条合并齿深。 */
data class StepBatchSummary(
    val total: Int,
    val success: Int,
    val errorCount: Int,
    val stages: List<StepResult>
)

/**
 * 阶次配套工具与动作注记。
 *
 * @param stage 所属阶次。
 * @param tool 该阶主要工具。
 * @param action 工具在该阶完成的动作。
 */
data class StageTool(
    val stage: StepStage,
    val tool: String,
    val action: String
)

/** 各阶工具配置：按工艺先后排列，供注记与工序对照使用。 */
object StepTooling {

    /** 五阶配套工具清单；与 StepStage 一一对应，新增阶次时同步补全。 */
    fun tools(): List<StageTool> = listOf(
        StageTool(StepStage.SELECT_STONE, "錾子与铁锤", "敲辨石声，剔除绺裂石料"),
        StageTool(StepStage.ROUGH_BLOCK, "宽錾", "开粗齿路，定沟槽走向"),
        StageTool(StepStage.CHISEL_TOOTH, "窄錾", "凿修齿沟，控制齿深均匀"),
        StageTool(StepStage.MATE_PAIR, "合盘木架", "上下盘配咬，磨合齿面"),
        StageTool(StepStage.TRUE_AXIS, "校轴枕木", "校正轴隙，定盘心与转动")
    )

    /** 按阶次取工具；未登记返回 null。 */
    fun toolOf(stage: StepStage): StageTool? =
        tools().firstOrNull { it.stage == stage }
}

/** 齿深区间注记：把一阶的上下界打包成可比较的区间。 */
data class DepthBand(val low: Double, val high: Double) {

    /** 区间长度；上界为无穷时返回约定的极大值，避免算术溢出。 */
    fun width(): Double {
        if (high.isInfinite()) return StepConstants.DEPTH_MAX_MM - low
        return high - low
    }

    /** 判断另一区间是否与本段相邻（首尾相接）。 */
    fun adjacentTo(other: DepthBand): Boolean {
        return low == other.high || high == other.low
    }
}

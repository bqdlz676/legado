package io.legado.app.core.host.weftinsertstep

/**
 * 投纬分阶注记（weftinsertstep）。
 *
 * 沿织锦工艺流程切五阶：上机 → 开口 → 投纬 → 打纬 → 卷取；
 * 按纬密（根/cm）落阶，给出四档边界与判定结果。
 * 本模块只做工艺阶段注记，不驱动织机，不触碰 loomshuttle / heddle / beater / warp 四包。
 */

/** 分阶错误码：越界以码返回，不抛异常 */
object StepCode {
    /** 落阶通过 */
    const val OK = 0

    /** 入参为 NaN / 无穷 */
    const val ERR_NAN = 1

    /** 纬密为负，物理上不可成立 */
    const val ERR_NEGATIVE = 2

    /** 纬密超过本注记上限 */
    const val ERR_OVERFLOW = 3
}

/** 纬密上限（根/cm）：与锦幅形制模块同一口径，超出交回特殊工艺单 */
const val STEP_MAX_DENSITY = 500.0

/** 第一档边界：达到 5 根/cm 即离开上机档 */
const val BOUNDARY_1 = 5.0

/** 第二档边界：达到 15 根/cm 即进入投纬档 */
const val BOUNDARY_2 = 15.0

/** 第三档边界：达到 30 根/cm 即进入打纬档 */
const val BOUNDARY_3 = 30.0

/** 第四档边界：达到 50 根/cm 即进入卷取档 */
const val BOUNDARY_4 = 50.0

/**
 * 五阶枚举。
 * @param index 阶序，0 起，对应工艺流程先后
 * @param code 阶段代号
 * @param label 中文阶段名
 */
enum class StepStage(val index: Int, val code: String, val label: String) {
    SHANGJI(0, "shangji", "上机"),
    KAIKOU(1, "kaikou", "开口"),
    TOUWEI(2, "touwei", "投纬"),
    DAWEL(3, "dawel", "打纬"),
    JUANQU(4, "juanqu", "卷取");

    /** 该档的负荷描述，供上层注记展示 */
    fun loadNote(): String = when (this) {
        SHANGJI -> "经纱上机布置，密度尚疏"
        KAIKOU -> "开口作筘，纬密渐升"
        TOUWEI -> "正式投纬，常规密度区间"
        DAWEL -> "打纬压紧，密纬区间"
        JUANQU -> "密纬卷取，高密度区间"
    }

    /** 工艺流程上的下一阶；卷取档无下一阶，返回 null 占位由上层判空 */
    fun next(): StepStage? = entries.getOrNull(index + 1)

    /** 工艺流程上的上一阶；上机档无上一阶，返回 null */
    fun previous(): StepStage? = entries.getOrNull(index - 1)

    /** 是否为工艺流程的首阶 */
    fun isFirst(): Boolean = index == 0

    /** 是否为工艺流程的末阶 */
    fun isLast(): Boolean = index == entries.size - 1
}

/** 五阶按工艺流程顺序排列，供标尺与批次遍历复用 */
val STEP_ORDER: List<StepStage> = StepStage.entries.toList()

/** 工艺阶数：固定五阶，供遍历与口径断言 */
const val STEP_STAGE_COUNT = 5

/** 纬密单位说明：根/cm，沿经向每厘米投纬根数 */
const val STEP_DENSITY_UNIT = "根/cm"

/** 分档边界条数：四档边界切五阶，供口径断言 */
const val STEP_BOUNDARY_COUNT = 4

/** 上限口径说明：超过 500 根/cm 不在本注记分档范围内 */
const val STEP_MAX_NOTE = "超过 500 根/cm 交回特殊工艺单"

/** 是否处于密纬区间：打纬档及以后视为密纬，供批次疏密分组 */
fun StepStage.isDense(): Boolean = index >= StepStage.DAWEL.index

/** 是否处于疏纬区间：上机与开口视为疏纬 */
fun StepStage.isLoose(): Boolean = index < StepStage.TOUWEI.index

/**
 * 落阶结果。
 *
 * @param density 原始纬密（根/cm）
 * @param stage 落入的阶段；非法入参回落到 [StepStage.SHANGJI] 作安全占位
 * @param lower 所在档下限（含），上机档下限记 0
 * @param upper 所在档上限（不含），卷取档上限记 [STEP_MAX_DENSITY] 的镜像无穷标记
 * @param boundaryHit 命中的边界值；未命中记 0
 */
data class StepResult(
    val density: Double,
    val stage: StepStage,
    val lower: Double,
    val upper: Double,
    val boundaryHit: Double
) {
    /** 是否恰好压在某条边界上 */
    fun onBoundary(): Boolean = boundaryHit != 0.0

    /** 所在档宽度（上限减下限）；卷取档无上界，记 -1 作标记 */
    fun bandWidth(): Double = if (stage == StepStage.JUANQU) -1.0 else upper - lower
}

/** 空态结果：失败分支的安全占位 */
val STEP_EMPTY_RESULT = StepResult(
    density = 0.0,
    stage = StepStage.SHANGJI,
    lower = 0.0,
    upper = BOUNDARY_1,
    boundaryHit = 0.0
)

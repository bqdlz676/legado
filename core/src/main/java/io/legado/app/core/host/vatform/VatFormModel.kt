package io.legado.app.core.host.vatform

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.pow

/**
 * 瓮身形制注记模型。
 *
 * 口径：本包只做瓮器成型工艺注记，绕开陶碗四包 bowl、瓷枕四包 pillow、陶俑四包
 * claymodelstep、窑变四包 glaze、蒸笼四包 steamer，不引用上述包的任何模型与常量，
 * 避免不同器类的形制口径互相污染。
 *
 * 字段含义：
 *  - bellyDiameter / mouthDiameter / height：腹径、口沿径、器高，单位毫米（mm）。
 *  - wallSlopeDeg：器壁收分坡度，单位度；正值表示口沿向内收，负值表示口沿外撇。
 *  - capacityMl：容水量，单位毫升（mL），由鼓腹圆台体积折算。
 *  - wetWeightG：坯体湿重，单位克（g），由壁体积乘湿泥密度折算。
 *  - errorCode / errorMessage：越界或非法入参的错误码与说明；合法件 errorCode 为 0。
 *
 * 设计约束：所有推算只在入参通过边界校验后进行；校验不通过时计算字段归零，
 * 绝不抛异常，也不返回 null，调用方凭 errorCode 判断是否可用。
 */
data class VatFormModel(
    val bellyDiameter: Double,
    val mouthDiameter: Double,
    val height: Double,
    val wallSlopeDeg: Double,
    val capacityMl: Double,
    val wetWeightG: Double,
    val errorCode: Int,
    val errorMessage: String
) {
    /** 合法件判定：错误码为 0 才算形制可用，其余码一律视为注记失败。 */
    val isValid: Boolean
        get() = errorCode == CODE_OK

    companion object {
        /** 合法：三项量纲均在区间内且结构自洽。 */
        const val CODE_OK = 0

        /** 腹径越界：低于下限或高于上限。 */
        const val CODE_BELLY_OUT = 1

        /** 口沿径越界：低于下限或高于上限。 */
        const val CODE_MOUTH_OUT = 2

        /** 器高越界：低于下限或高于上限。 */
        const val CODE_HEIGHT_OUT = 3

        /** 含 NaN 或无穷大：无法参与几何推算，先于区间校验拦截。 */
        const val CODE_NON_FINITE = 4

        /** 口沿径大于腹径：结构上瓮口不应鼓出鼓腹，判为形制不自洽。 */
        const val CODE_MOUTH_OVER_BELLY = 5
    }
}

/**
 * 形制边界与工艺经验系数。
 *
 * 为什么把系数集中在这里：腹径、口沿径、器高的允许区间来自常见陶瓮器型统计，
 * 壁厚、湿泥密度、鼓腹加成属于工艺经验值，集中放置便于后续按窑口实测数据校准，
 * 而不必散落在推算函数里。
 */
object VatFormBounds {
    /** 腹径允许区间（mm）：过小不成瓮，过大超出拉坯机成型能力。 */
    const val BELLY_MIN = 60.0
    const val BELLY_MAX = 600.0

    /** 口沿径允许区间（mm）：小于腹径，保证敛口瓮的基本轮廓。 */
    const val MOUTH_MIN = 20.0
    const val MOUTH_MAX = 400.0

    /** 器高允许区间（mm）：与腹径配套，过矮成罐、过高易塌坯。 */
    const val HEIGHT_MIN = 60.0
    const val HEIGHT_MAX = 800.0

    /** 无壁厚输入时的典型坯壁厚度（mm），用于壁体积与湿重估算。 */
    const val DEFAULT_WALL_MM = 8.0

    /** 湿泥密度（g/cm³）：练泥含水状态下的经验密度，干坯烧失另计，不在本包范围。 */
    const val WET_MUD_DENSITY = 1.8

    /** 鼓腹加成系数：圆台模型偏瘦，鼓腹瓮实际容量再乘该系数补偿外鼓弧度。 */
    const val BELLY_BULGE_FACTOR = 1.08

    /** 底径与腹径之比：瓮底略收，底半径按腹半径乘该系数估算。 */
    const val BASE_RATIO = 0.85

    /** 毫米立方折算毫升的换算系数：1 mL = 1000 mm³。 */
    const val MM3_PER_ML = 1000.0

    /** 毫米立方折算立方厘米：1 cm³ = 1000 mm³，湿重按克计。 */
    const val MM3_PER_CM3 = 1000.0

    /** 弧度转角度系数：180 / π。 */
    const val RAD_TO_DEG = 180.0 / PI

    /** 壁厚相对器壁过厚时，壁体积占外形体积的经验兜底比例。 */
    const val WALL_VOLUME_FALLBACK_RATIO = 0.12
}

/**
 * 几何推算的纯函数集合。
 *
 * 为什么单独成块：坡度、容量、湿重都是无状态的几何换算，抽成纯函数便于单测逐式核对，
 * 也避免 Host 层把校验逻辑和计算逻辑混在一起。
 */
object VatFormGeometry {

    /**
     * 圆台台体体积（mm³）。
     *
     * 适用条件：上下截面均为圆，半径分别为 rTop、rBottom，高为 h。
     * 公式 V = π h / 3 · (rBottom² + rBottom·rTop + rTop²)，是截锥体积标准式。
     * 为什么用圆台而不是圆柱：敛口瓮口小肚大，截面半径随高度变化，圆柱会高估口部容量。
     */
    fun frustumVolume(rBottom: Double, rTop: Double, h: Double): Double {
        if (h <= 0.0) return 0.0
        val rb = rBottom.coerceAtLeast(0.0)
        val rt = rTop.coerceAtLeast(0.0)
        return PI * h / 3.0 * (rb.pow(2) + rb * rt + rt.pow(2))
    }

    /**
     * 器壁收分坡度（度）。
     *
     * 取腹半径与口沿半径之差除以器高，得到收分斜角的正切，再用反正切换算成角度。
     * 适用条件：器高大于 0；若器高为 0 直接返回 0，避免除零。
     * 口沿半径大于腹半径时差值为负，坡度随之记为负，表示口沿外撇。
     */
    fun slopeDeg(bellyRadius: Double, mouthRadius: Double, height: Double): Double {
        if (height <= 0.0) return 0.0
        val tangent = (bellyRadius - mouthRadius) / height
        return atan(tangent) * VatFormBounds.RAD_TO_DEG
    }

    /**
     * 腹高比：腹径与器高之比。
     * 适用条件：器高为正；器高非正时返回 0，避免除零。
     * 该比值用于判断瓮型偏矮胖还是偏瘦高，是形制目测的辅助量纲。
     */
    fun bellyHeightRatio(bellyDiameter: Double, height: Double): Double {
        if (height <= 0.0) return 0.0
        return bellyDiameter / height
    }

    /**
     * 口腹比：口沿径与腹径之比。
     * 适用条件：腹径为正；腹径非正时返回 0，避免除零。
     * 比值越小口越敛，越大口越敞，用于区分敛口瓮与敞口瓮。
     */
    fun mouthBellyRatio(mouthDiameter: Double, bellyDiameter: Double): Double {
        if (bellyDiameter <= 0.0) return 0.0
        return mouthDiameter / bellyDiameter
    }

    /** 底径估算：瓮底略收，按腹径乘底腹比得到。 */
    fun baseDiameter(bellyDiameter: Double): Double {
        return bellyDiameter * VatFormBounds.BASE_RATIO
    }

    /**
     * 内腔直径估算：外径两侧各减一个壁厚。
     * 适用条件：外径大于两倍壁厚；否则内腔记零，避免出现负内径。
     */
    fun innerDiameter(outerDiameter: Double): Double {
        val inner = outerDiameter - 2.0 * VatFormBounds.DEFAULT_WALL_MM
        return inner.coerceAtLeast(0.0)
    }

    /**
     * 壁厚占外径比例：用于判断壁体是否偏厚。
     * 适用条件：外径为正；外径非正时返回 0，避免除零。
     */
    fun wallThicknessRatio(outerDiameter: Double): Double {
        if (outerDiameter <= 0.0) return 0.0
        return VatFormBounds.DEFAULT_WALL_MM / outerDiameter
    }
}

/**
 * 容量档级：按容水量把瓮分为小、中、大三档。
 *
 * 为什么分档：同一套成型工艺下，容量档级影响晾坯时长与装窑排布，
 * 分档后便于排产；阈值为经验分界，可按窑口实测调整。
 */
enum class VatSizeClass(val label: String, val lowerBoundMl: Double) {
    /** 小瓮：容量低于中档阈值。 */
    SMALL("小瓮", 0.0),

    /** 中瓮：容量达到中档阈值但未到大瓮阈值。 */
    MEDIUM("中瓮", 1500.0),

    /** 大瓮：容量达到大瓮阈值及以上。 */
    LARGE("大瓮", 5000.0);

    companion object {
        /** 按容量落档；容量非正时归小瓮兜底，不抛异常。 */
        fun of(capacityMl: Double): VatSizeClass {
            if (capacityMl >= LARGE.lowerBoundMl) return LARGE
            if (capacityMl >= MEDIUM.lowerBoundMl) return MEDIUM
            return SMALL
        }
    }
}

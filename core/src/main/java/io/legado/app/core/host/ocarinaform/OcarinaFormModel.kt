package io.legado.app.core.host.ocarinaform

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 陶哨形制模块 —— 数据模型与工艺常量。
 * 口径：输入哨腔容积、壁厚、哨口面积，估计基频、可数音孔与需泥量；
 * 越界一律返回错误码，不抛异常，且任何分支不得出现除零。
 */

/** 错误码枚举：每个码对应一条可回源的判据，上层可按码落位提示。 */
enum class FormErrorCode {
    /** 入参合法，计算完成。 */
    OK,
    /** 哨腔容积不是有限数（NaN 或正负无穷），公式无法取值。 */
    VOLUME_NAN,
    /** 容积低于工艺下限，坯体过小无法掏腔成形。 */
    VOLUME_LOW,
    /** 容积超过上限，已超出手作陶哨体量范围。 */
    VOLUME_HIGH,
    /** 壁厚不是有限数。 */
    WALL_NAN,
    /** 壁厚非正，腔体没有壁，结构不成立。 */
    WALL_LOW,
    /** 壁厚超过上限，膛内空气无法参与振动。 */
    WALL_HIGH,
    /** 哨口面积不是有限数。 */
    MOUTH_NAN,
    /** 哨口面积非正，无法导气成哨。 */
    MOUTH_LOW,
    /** 哨口面积超上限，哨口撕裂失稳。 */
    MOUTH_HIGH
}

/** 工艺常量区：按中小型陶哨手作经验区间标定，单位写在字段注释里。 */
object FormBounds {
    /** 容积下限 cm³：约拇指盖大小坯体，再小无法留腔。 */
    const val VOLUME_MIN_CM3 = 1.0
    /** 容积上限 cm³：超出即大件陶器，不再按哨体处理。 */
    const val VOLUME_MAX_CM3 = 5000.0
    /** 壁厚下限 mm：再薄烧裂漏气。 */
    const val WALL_MIN_MM = 0.5
    /** 壁厚上限 mm：再厚腔气不振。 */
    const val WALL_MAX_MM = 20.0
    /** 哨口面积下限 mm²。 */
    const val MOUTH_MIN_MM2 = 1.0
    /** 哨口面积上限 mm²。 */
    const val MOUTH_MAX_MM2 = 500.0
    /** 室温声速 mm/s，供赫尔姆霍兹共振公式取用。 */
    const val SOUND_SPEED_MM_S = 343000.0
    /** 湿陶泥密度 g/cm³，需泥量折算用。 */
    const val CLAY_DENSITY_G_CM3 = 1.8
    /** 单手陶哨开孔硬上限，超出按工艺不可排指计。 */
    const val MAX_HOLES = 8
    /** 单音孔标称孔径 mm，用于孔位占地估算。 */
    const val HOLE_DIAMETER_MM = 5.0
}

/** 入参三元组：哨腔容积 cm³、腔壁壁厚 mm、哨口面积 mm²。 */
data class FormInput(
    val cavityVolumeCm3: Double,
    val wallThicknessMm: Double,
    val mouthAreaMm2: Double
)

/**
 * 计算结果对象。错误码优先于数值：非法码下数值全部落零，
 * 便于上层空态直接兜底，不依赖抛异常走分支。
 */
data class FormResult(
    val code: FormErrorCode,
    val baseFreqHz: Double,
    val feasibleHoleCount: Int,
    val clayMassGrams: Double,
    val innerSurfaceAreaMm2: Double,
    val notes: List<String>
) {
    /** 是否合法完成计算，供统计层分流。 */
    val ok: Boolean
        get() = code == FormErrorCode.OK
}

/** 校验工具：纯函数，只判有限性与区间，不做任何数值修改。 */
object FormValidator {

    /**
     * 按容积→壁厚→哨口顺序取第一个错误码。
     * 适用条件：任一入参先过有限性判断，避免 NaN 参与比较后静默落入区间分支。
     */
    fun validate(input: FormInput): FormErrorCode {
        val volumeCode = checkVolume(input.cavityVolumeCm3)
        if (volumeCode != FormErrorCode.OK) {
            return volumeCode
        }
        val wallCode = checkWall(input.wallThicknessMm)
        if (wallCode != FormErrorCode.OK) {
            return wallCode
        }
        return checkMouth(input.mouthAreaMm2)
    }

    /** 容积判据：先有限性，再上下限。 */
    private fun checkVolume(v: Double): FormErrorCode {
        if (!v.isFinite()) {
            return FormErrorCode.VOLUME_NAN
        }
        if (v < FormBounds.VOLUME_MIN_CM3) {
            return FormErrorCode.VOLUME_LOW
        }
        if (v > FormBounds.VOLUME_MAX_CM3) {
            return FormErrorCode.VOLUME_HIGH
        }
        return FormErrorCode.OK
    }

    /** 壁厚判据：下限取非正即拒，避免零壁厚进入壳体体积公式。 */
    private fun checkWall(t: Double): FormErrorCode {
        if (!t.isFinite()) {
            return FormErrorCode.WALL_NAN
        }
        if (t < FormBounds.WALL_MIN_MM) {
            return FormErrorCode.WALL_LOW
        }
        if (t > FormBounds.WALL_MAX_MM) {
            return FormErrorCode.WALL_HIGH
        }
        return FormErrorCode.OK
    }

    /** 哨口判据：面积为正方可导气。 */
    private fun checkMouth(a: Double): FormErrorCode {
        if (!a.isFinite()) {
            return FormErrorCode.MOUTH_NAN
        }
        if (a < FormBounds.MOUTH_MIN_MM2) {
            return FormErrorCode.MOUTH_LOW
        }
        if (a > FormBounds.MOUTH_MAX_MM2) {
            return FormErrorCode.MOUTH_HIGH
        }
        return FormErrorCode.OK
    }

    /** 把 cm³ 换算为 mm³，供共振公式统一到毫米量纲。 */
    fun toCubicMm(volumeCm3: Double): Double {
        return volumeCm3 * 1000.0
    }

    /** 由容积反推内切球半径 cm，用于内壁面积与壳体体积估算。 */
    fun innerRadiusCm(volumeCm3: Double): Double {
        val ratio = 3.0 * volumeCm3 / (4.0 * PI)
        if (ratio <= 0.0) {
            return 0.0
        }
        return ratio.pow(1.0 / 3.0)
    }

    /** 内壁面积 mm²：按球形近似 S=4πr²，r 由容积反推；零容积兜底为零。 */
    fun innerSurfaceMm2(volumeCm3: Double): Double {
        val r = innerRadiusCm(volumeCm3)
        if (r <= 0.0) {
            return 0.0
        }
        val surfaceCm2 = 4.0 * PI * r.pow(2.0)
        return surfaceCm2 * 100.0
    }

    /** 单孔占地 mm²：圆孔面积，孔径取常量；除零由半径非正分支挡住。 */
    fun holeFootprintMm2(): Double {
        val radiusMm = FormBounds.HOLE_DIAMETER_MM / 2.0
        return PI * radiusMm.pow(2.0)
    }

    /** 安全开方：输入非正返回零，避免负号进根号得 NaN。 */
    fun safeSqrt(v: Double): Double {
        if (!v.isFinite() || v <= 0.0) {
            return 0.0
        }
        return sqrt(v)
    }
}

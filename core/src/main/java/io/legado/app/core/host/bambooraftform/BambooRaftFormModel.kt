package io.legado.app.core.host.bambooraftform

import kotlin.math.PI

/**
 * 竹筏筏身形制模型（bambooraftform）。
 *
 * 本包只做竹筏扎制工艺注记，绕开舟楫（barge）、舟桥（bridge）、帆樯（rigging）、渔具（fishnet）
 * 四套既有口径；输入为排长、排宽、竹径，输出竹根数、排水体积、额定载重。
 *
 * 为什么把输入与结果拆成两个数据类：Host 层要对越界入参返回错误码而不是抛异常，
 * 结果类必须能携带“非法但确定”的兜底数值，不能让调用方靠判空去猜。
 */

/** 输入形制：排长（米）、排宽（米）、竹径（厘米）。字段保持原始读数，校验在 Host 层做。 */
data class BambooRaftFormModel(
    val lengthM: Double,
    val widthM: Double,
    val diameterCm: Double,
) {
    companion object {
        // 排长合理区间：短于 0.1 米不称筏，长于 100 米已属浮桥范畴，不在本工艺注记内。
        const val LENGTH_MIN: Double = 0.1
        const val LENGTH_MAX: Double = 100.0

        // 排宽合理区间：窄于 0.1 米成单列竹杆，宽于 30 米需横向龙骨加强，超出本模型假设。
        const val WIDTH_MIN: Double = 0.1
        const val WIDTH_MAX: Double = 30.0

        // 竹径合理区间：1 厘米以下为细竹篾，30 厘米以上接近原木，均不按筏竹处理。
        const val DIAMETER_MIN: Double = 1.0
        const val DIAMETER_MAX: Double = 30.0

        // 清水密度 1000 kg/m³；毛竹湿密度取 400 kg/m³（经验中值，竹腔含气故远小于水）。
        const val WATER_DENSITY: Double = 1000.0
        const val BAMBOO_DENSITY: Double = 400.0

        // 额定载重只取净浮力的六成：留两成吃水余量应对浪涌与载荷偏置，另两成留作竹材吸水增重。
        const val SAFETY_FACTOR: Double = 0.6

        // 错误码：0 正常；1 排长非法；2 排宽非法；3 竹径非法；4 除零兜底（理论上被 3 拦截）。
        const val CODE_OK: Int = 0
        const val CODE_LENGTH: Int = 1
        const val CODE_WIDTH: Int = 2
        const val CODE_DIAMETER: Int = 3
        const val CODE_DIVZERO: Int = 4
    }
}

/**
 * 形制计算结果。
 *
 * 即便入参非法，本类也返回确定数值：竹根数取 0，体积与载重取 0.0，错误码与文案说明原因。
 * 这样上层排序、汇总等下游环节拿到的永远是可计算对象，不会出现 null 穿透。
 */
data class BambooRaftFormResult(
    val poleCount: Int,
    val displacementM3: Double,
    val ratedLoadKg: Double,
    val errorCode: Int,
    val message: String,
) {
    companion object {
        /** 构造一个非法兜底结果：数值全部归零，只保留错误码与说明。 */
        fun invalid(code: Int, message: String): BambooRaftFormResult =
            BambooRaftFormResult(poleCount = 0, displacementM3 = 0.0, ratedLoadKg = 0.0, errorCode = code, message = message)

        /** 构造一个合法结果；体积与载重由 Host 层按公式算好后传入。 */
        fun valid(poleCount: Int, displacementM3: Double, ratedLoadKg: Double): BambooRaftFormResult =
            BambooRaftFormResult(poleCount, displacementM3, ratedLoadKg, BambooRaftFormModel.CODE_OK, "形制核定通过")
    }
}

/** 单维度检查结果：字段名、是否合法、原始读数、区间文案、说明，供逐字段排错。 */
data class DimensionCheck(
    val field: String,
    val ok: Boolean,
    val raw: Double,
    val bound: String,
    val message: String,
)

/**
 * 载重分档：按额定载重把筏次归入轻 / 中 / 重三档，供备料分组与排程对照。
 * 档界取 150 千克与 400 千克：对应两人轻筏、家常中筏与多人重载筏的经验分界。
 */
enum class LoadClass(val label: String, val minKg: Double, val maxKg: Double) {
    LIGHT("轻载", 0.0, 150.0),
    MEDIUM("中载", 150.0, 400.0),
    HEAVY("重载", 400.0, Double.POSITIVE_INFINITY);

    companion object {
        /** 按载重落档；负载重归入轻载并由 Host 层另行标记非法，不在此抛异常。 */
        fun of(loadKg: Double): LoadClass = when {
            loadKg < LIGHT.maxKg -> LIGHT
            loadKg < MEDIUM.maxKg -> MEDIUM
            else -> HEAVY
        }
    }
}

/**
 * 单根竹杆的几何参数（内部换算用）。
 *
 * 为什么单独成类：竹径输入是厘米，体积公式用米，换算口径在一处收敛，
 * 避免 Host 与 Stats 各自写一遍 /100 而出现单位漂移。
 */
data class PoleGeometry(
    val radiusM: Double,
    val crossSectionM2: Double,
) {
    companion object {
        /** 由竹径（厘米）换算半径（米）；竹径非正时返回 null，由调用方走非法分支。 */
        fun fromDiameterCm(diameterCm: Double): PoleGeometry? {
            if (!diameterCm.isFinite() || diameterCm <= 0.0) return null
            val diameterM = diameterCm / 100.0
            val radiusM = diameterM / 2.0
            return PoleGeometry(radiusM = radiusM, crossSectionM2 = PI * radiusM * radiusM)
        }
    }
}

package io.legado.app.core.host.gildfinishstep

/**
 * 髹金分阶模块：按灰层厚度把匾额髹饰工序判入五阶。
 * 本文件承载阶次口径、边界常量与注记结构；判定逻辑在 Host，汇总在 Stats。
 */

/** 五阶工序的固定口径集中声明，边界以毫米计，便于对照传统漆作厚度档。 */
object GildfinishStepSpec {
    /** 第一档边界：刮灰与披麻分界。 */
    const val BOUNDARY_1 = 0.30
    /** 第二档边界：披麻与打底分界。 */
    const val BOUNDARY_2 = 0.60
    /** 第三档边界：打底与贴金分界。 */
    const val BOUNDARY_3 = 0.90
    /** 第四档边界：贴金与罩油分界。 */
    const val BOUNDARY_4 = 1.20

    /** 一阶：刮灰，补平木胎凹处。 */
    const val STAGE_1 = "刮灰"
    /** 二阶：披麻，糊麻布抗开裂。 */
    const val STAGE_2 = "披麻"
    /** 三阶：打底，找平底坯。 */
    const val STAGE_3 = "打底"
    /** 四阶：贴金，上金箔。 */
    const val STAGE_4 = "贴金"
    /** 五阶：罩油，封护面层。 */
    const val STAGE_5 = "罩油"

    /** 错误码：厚度合法且落阶成功。 */
    const val CODE_OK = 0

    /** 错误码：厚度不是有限值（NaN 或无穷），不能参与分阶。 */
    const val CODE_NON_FINITE = 1

    /** 错误码：厚度为负，灰层厚度不可能为负。 */
    const val CODE_NEGATIVE = 2

    /** 阶次下限：刮灰从 0 起算。 */
    const val LOWER_ZERO = 0.0
}

/**
 * 一条髹金分阶注记。
 * 非法厚度回退阶次为 0、名称为空，错误码保留；禁止以 null 向上传递。
 */
data class GildfinishStepModel(
    /** 原始灰层厚度（毫米），原样留存。 */
    val thickness: Double,
    /** 落阶序号 1–5；非法时为 0。 */
    val stageIndex: Int,
    /** 落阶工序名；非法时为空串。 */
    val stageName: String,
    /** 本阶厚度下限（毫米），含边界。 */
    val lowerBound: Double,
    /** 本阶厚度上限（毫米），不含边界；末阶为正无穷。 */
    val upperBound: Double,
    /** 厚度是否恰好命中某档边界值。 */
    val isBoundaryHit: Boolean,
    /** 错误码，0 表示落阶成功。 */
    val errorCode: Int,
    /** 判定说明：落阶理由或越界原因。 */
    val note: String
) {
    /** 便捷判定：本条是否成功落阶。 */
    val isClassified: Boolean
        get() = errorCode == GildfinishStepSpec.CODE_OK

    companion object {
        /** 构造非法注记：阶次与边界全部回退，避免下游把 0 阶当成真实工序。 */
        fun invalid(thickness: Double, errorCode: Int, note: String): GildfinishStepModel {
            return GildfinishStepModel(
                thickness = thickness,
                stageIndex = 0,
                stageName = "",
                lowerBound = GildfinishStepSpec.LOWER_ZERO,
                upperBound = GildfinishStepSpec.LOWER_ZERO,
                isBoundaryHit = false,
                errorCode = errorCode,
                note = note
            )
        }
    }
}

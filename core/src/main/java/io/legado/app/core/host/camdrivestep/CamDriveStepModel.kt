package io.legado.app.core.host.camdrivestep

// 本包口径：水碓抬锤分阶（引水 / 冲轮 / 抬杆 / 落锤 / 起碓），按抬锤角切五阶。
// 只做工艺注记，不接界面、不接随机数与系统钟。

/** 第一阶下界（度）：角度从此处起算，低于此值归引水。 */
const val CAM_DRIVE_STEP_BOUND_1 = 15.0

/** 第二阶边界（度）：冲轮与抬杆的分界。 */
const val CAM_DRIVE_STEP_BOUND_2 = 30.0

/** 第三阶边界（度）：抬杆与落锤的分界。 */
const val CAM_DRIVE_STEP_BOUND_3 = 45.0

/** 第四阶边界（度）：落锤与起碓的分界。 */
const val CAM_DRIVE_STEP_BOUND_4 = 60.0

/** 角度上限（度）：超过 90 度杠杆几何不成立，判非法。 */
const val CAM_DRIVE_STEP_ANGLE_MAX = 90.0

/**
 * 五阶枚举。
 * @param index 阶序，0 起单调递增，便于上层按序绘制阶道；
 * @param label 工艺名；
 * @param note 该阶在水碓流程里的动作要点，供注记层直读；
 * @param lowerDeg 本阶下界（含），上界由下一阶下界给出；
 * @param upperDeg 本阶上界（不含），末阶取角度上限。
 */
enum class CamDriveStep(
    val index: Int,
    val label: String,
    val note: String,
    val lowerDeg: Double,
    val upperDeg: Double
) {
    INTAKE(0, "引水", "闸板开水，水流趋近水轮，碓杆尚未受力", 0.0, CAM_DRIVE_STEP_BOUND_1),
    WHEEL(1, "冲轮", "水流冲击轮叶，水轮开始回转蓄势", CAM_DRIVE_STEP_BOUND_1, CAM_DRIVE_STEP_BOUND_2),
    LIFT(2, "抬杆", "凸轮顶起碓杆尾端，碓头沿圆弧抬升", CAM_DRIVE_STEP_BOUND_2, CAM_DRIVE_STEP_BOUND_3),
    FALL(3, "落锤", "凸轮脱扣，碓头借自重下落舂击碓窝", CAM_DRIVE_STEP_BOUND_3, CAM_DRIVE_STEP_BOUND_4),
    RESET(4, "起碓", "一舂完毕，碓杆回平，等待下一循环", CAM_DRIVE_STEP_BOUND_4, CAM_DRIVE_STEP_ANGLE_MAX);

    /** 本阶窗口是否闭合于下界：边界值统一归高阶，故下界含、上界不含。 */
    val leftClosed: Boolean get() = true
}

/**
 * 阶道表：五阶的有序清单托管在此，Host 与测试共用同一份顺序。
 * 为什么单独成对象：避免各处手写 values().toList() 后有人调换顺序。
 */
object CamDriveStepTable {

    /** 五阶按阶序返回。 */
    fun all(): List<CamDriveStep> = CamDriveStep.values().toList()

    /** 阶数固定为五，供上层绘制阶道刻度。 */
    fun count(): Int = CamDriveStep.values().size

    /** 按阶序取阶，越界回 null 由调用方判；本方法只做查表。 */
    fun at(index: Int): CamDriveStep? = CamDriveStep.values().getOrNull(index)
}

/**
 * 边界清单：四道阶界按升序托管，Host 与测试共用同一份刻度。
 * 为什么单独对象：边界数值在枚举里以常量出现，刻度绘制需要一份有序列表，集中取一次避免散落。
 */
object CamDriveStepBoundaries {

    /** 四道边界：引水/冲轮、冲轮/抬杆、抬杆/落锤、落锤/起碓。 */
    fun list(): List<Double> = listOf(
        CAM_DRIVE_STEP_BOUND_1,
        CAM_DRIVE_STEP_BOUND_2,
        CAM_DRIVE_STEP_BOUND_3,
        CAM_DRIVE_STEP_BOUND_4
    )

    /** 边界条数固定为四，阶数因此为五。 */
    fun count(): Int = list().size
}

/**
 * 阶窗数据：把某阶的开闭方向单独成件，供上层组装阶道表格。
 * @param closedLeft 下界是否含本阶；本包口径恒为含；
 * @param closedRight 上界是否含本阶；本包口径恒为不含。
 */
data class CamDriveStepWindow(
    val step: CamDriveStep,
    val closedLeft: Boolean,
    val closedRight: Boolean
)

/**
 * 阶内进度快照：阶位、角度与走到阶内几成，供进度条层直读。
 * @param ratio 阶内进度，夹在 [0,1]；
 * @param angleDeg 原始角度。
 */
data class CamDriveStepProgress(
    val step: CamDriveStep,
    val ratio: Double,
    val angleDeg: Double
)

/** 边界归属理由的固定措辞，注记层与测试共用同一句，避免口径两处漂移。 */
const val CAM_DRIVE_STEP_OWNERSHIP_TEXT = "恰在边界值归高阶，窗口左闭右开"

/** 分阶错误码：与 Form 包同构，只出码不抛。 */
enum class CamDriveStepCode(val label: String) {
    OK("分阶成立"),
    NOT_FINITE("角度含 NaN 或无穷"),
    NEGATIVE("角度为负"),
    OVER_MAX("角度超上限");

    val valid: Boolean get() = this == OK
}

/** 宿主状态：命中某阶 / 非法说明 / 空态。 */
sealed interface CamDriveStepState {

    /** 命中阶：附当前角度与阶窗，供界面高亮当前段。 */
    data class Ready(val step: CamDriveStep, val angleDeg: Double) : CamDriveStepState

    /** 非法入参：错误码 + 原因，不返回半成品阶位。 */
    data class Invalid(val code: CamDriveStepCode, val reason: String) : CamDriveStepState

    /** 空态：无角度入参时占位，非 null。 */
    data object Empty : CamDriveStepState
}

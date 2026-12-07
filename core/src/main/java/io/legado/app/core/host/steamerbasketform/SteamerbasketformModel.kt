package io.legado.app.core.host.steamerbasketform

// 形制包口径：输入笼径（cm）、笼高（cm）、圈数（叠层），
// 输出单层容积、需篾总长、蒸汽通量；越界一律返回带错误码的确定对象，不抛异常。

/** 形制校验与折算所用常量；集中在此，便于日后按匠作实测回改阈值。 */
object FormBounds {
    // 笼径下限：小于该尺寸已不构成可蒸物的单层笼屉，按非法入参处理。
    const val MIN_DIAMETER_CM: Double = 1.0
    // 笼径上限：超过该值超出家庭与作坊常用笼具尺度，判极巨非法。
    const val MAX_DIAMETER_CM: Double = 120.0
    // 笼高下限：单层屉高低于该值无法容物，按薄屉非法处理。
    const val MIN_HEIGHT_CM: Double = 0.1
    // 笼高上限：单层屉高超过该值蒸汽已无法贯通，判非法。
    const val MAX_HEIGHT_CM: Double = 60.0
    // 圈数下限：至少一层才算一件笼屉。
    const val MIN_LAYERS: Int = 1
    // 圈数上限：叠层过高会压塌底层，作坊经验值封顶。
    const val MAX_LAYERS: Int = 20
    // 底盘径向篾折算系数：按径长折算根数，与叠层无关。
    const val BASE_RIB_PER_DM: Double = 2.0
    // 蒸汽通透率：笼屉上下贯通的开孔比例，匠作经验常数。
    const val OPENNESS: Double = 0.62
}

/** 形制入参：直径与高度用 Double，圈数用 Int；入参本身可为非法，由宿主件判。 */
data class FormInput(
    val diameterCm: Double,
    val heightCm: Double,
    val layers: Int,
)

/** 形制规格快照：把上下限打包成不可变对象，便于上层按规格复核而非散落常量。 */
data class FormSpec(
    val minDiameterCm: Double,
    val maxDiameterCm: Double,
    val minHeightCm: Double,
    val maxHeightCm: Double,
    val minLayers: Int,
    val maxLayers: Int,
) {
    companion object {
        /** 默认规格：与 FormBounds 常量逐字对齐，改阈值只需改一处。 */
        val Default: FormSpec = FormSpec(
            minDiameterCm = FormBounds.MIN_DIAMETER_CM,
            maxDiameterCm = FormBounds.MAX_DIAMETER_CM,
            minHeightCm = FormBounds.MIN_HEIGHT_CM,
            maxHeightCm = FormBounds.MAX_HEIGHT_CM,
            minLayers = FormBounds.MIN_LAYERS,
            maxLayers = FormBounds.MAX_LAYERS,
        )
    }
}

/** 错误码枚举：每个码对应一种越界情形，宿主件据此返回确定对象而非抛异常。 */
enum class FormErrorCode(val code: String, val label: String) {
    DIAMETER_NOT_A_NUMBER("E-D-NAN", "笼径非数值"),
    DIAMETER_OUT_OF_RANGE("E-D-RANGE", "笼径越界"),
    HEIGHT_NOT_A_NUMBER("E-H-NAN", "笼高非数值"),
    HEIGHT_OUT_OF_RANGE("E-H-RANGE", "笼高越界"),
    LAYERS_NOT_A_NUMBER("E-L-NAN", "圈数非法"),
    LAYERS_OUT_OF_RANGE("E-L-RANGE", "圈数越界"),
    ZERO_DIVISION_GUARD("E-ZERO", "除零保护拦截"),
    ;

    /** 是否属于可兜底折算的软错误；本包形制计算不自动兜底，留作上层状态区分。 */
    fun recoverable(): Boolean = this == ZERO_DIVISION_GUARD
}

/** 计算结果密封类：Ready 装成品指标，Invalid 装错误码与原始入参回显。 */
sealed class FormResult {
    /** 有效形制：三项指标齐备，层数与入参一致。 */
    data class Ready(
        val diameterCm: Double,
        val heightCm: Double,
        val layers: Int,
        val volumePerLayer: Double,
        val bambooTotal: Double,
        val steamFlux: Double,
    ) : FormResult() {
        // 半径由直径派生：只做一次取半，供面积与周长类复核复用。
        val radiusCm: Double get() = diameterCm / 2.0

        // 单层底面积：π·r²，与容积口径一致，便于反推高径比。
        val baseArea: Double get() = Math.PI * radiusCm * radiusCm

        // 每层均分篾长：Ready 层数至少为 1，此处除法分母有下界，不会除零。
        val bambooPerLayer: Double get() = bambooTotal / layers

        // 高径比：屉高除以笼径，用于判断屉身是否矮扁或过高。
        val heightDiameterRatio: Double get() = heightCm / diameterCm
    }

    /** 非法形制：错误码 + 说明 + 原始入参回显，便于上层定位是哪一项越界。 */
    data class Invalid(
        val errorCode: FormErrorCode,
        val reason: String,
        val raw: FormInput,
    ) : FormResult()
}

/** 批次汇总：一批形制入参折算后的合计口径，供宿主件批量出口径。 */
data class FormBatchSummary(
    val readyCount: Int,
    val invalidCount: Int,
    val totalVolume: Double,
    val totalBamboo: Double,
    val totalFlux: Double,
) {
    /** 空批次：全零起点，与统计件 Empty 口径对应。 */
    companion object {
        val Empty: FormBatchSummary = FormBatchSummary(0, 0, 0.0, 0.0, 0.0)
    }
}

/** 宿主状态密封类：Idle 初始，Resolved 承载最近一次结果，Failed 仅记错误码。 */
sealed class FormState {
    /** 初始空态：尚未收到任何计算请求。 */
    data object Idle : FormState()

    /** 已出结果：保存最近一次完整结果，便于快照统计。 */
    data class Resolved(val result: FormResult.Ready) : FormState()

    /** 失败态：入参非法被拦截，只保留错误码与原因。 */
    data class Failed(val errorCode: FormErrorCode, val reason: String) : FormState()
}

/** 宿主事件密封类：计算请求带原始入参；Reset 回到 Idle。 */
sealed class FormHostEvent {
    /** 请求计算形制；nowMs 由调用方注入，宿主件不自取系统钟。 */
    data class ComputeRequested(val input: FormInput, val nowMs: Long) : FormHostEvent()

    /** 复位事件：清空最近结果，回到 Idle。 */
    data object Reset : FormHostEvent()
}

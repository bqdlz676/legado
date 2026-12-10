package io.legado.app.core.host.beadcurtainform

// 帘格口径：输入整幅帘宽、帘高与横纵格数，反推单格尺寸、面积、透光率与遮蔽比，
// 供室内界面做帘面注记。本包只做纯 JVM 几何计算，不依赖平台类型、系统时钟与随机源。

/**
 * 计算错误码。
 * 为什么用枚举码而不是抛异常：界面注记链路需要对脏入参做确定性降级，
 * 抛异常会打断调用方流程；返回错误码后由宿主按码选择保底展示。
 */
enum class BeadcurtainFormErr {
    // 入参合法，几何计算完成
    OK,
    // 帘宽 ≤ 0：整幅面积失去几何意义，继续参与除法会得到负面积或除零
    WIDTH_NON_POSITIVE,
    // 帘高 ≤ 0：与宽度同因，单列错误码便于界面分别提示
    HEIGHT_NON_POSITIVE,
    // 横向格数 ≤ 0：格数是分母，零格数必然除零，负值无物理意义
    COLS_NON_POSITIVE,
    // 纵向格数 ≤ 0：与横向同因，单列便于定位是哪一维格数非法
    ROWS_NON_POSITIVE,
    // 宽或高为 NaN / 无穷：浮点脏值不可参与面积运算，必须先拦下来
    SIZE_NAN
}

/**
 * 格面疏密标注。
 * 为什么按密度分三档：注记界面除了给数值，还需要一个粗粒度词供快速浏览；
 * 档位只由格数密度决定，与透光率解耦，避免一档误传两个口径。
 */
enum class BeadcurtainFormLabel {
    // 稀疏：单位面积格数少，单格偏大
    SPARSE,
    // 匀称：密度落在中段区间
    EVEN,
    // 细密：单位面积格数多，单格偏小
    DENSE
}

/**
 * 帘格规格（不可变）。
 * 为什么字段用 Double/Int 而非可空：规格在入口处定型，非法值由错误码承载，
 * 内部链路不再出现空值判断；不可变也保证同一规格复算结果幂等。
 */
data class BeadcurtainFormSpec(
    // 整幅帘宽，单位 cm
    val widthCm: Double,
    // 整幅帘高，单位 cm
    val heightCm: Double,
    // 横向格数（沿宽度方向分格数）
    val cols: Int,
    // 纵向格数（沿高度方向分格数）
    val rows: Int
)

/**
 * 单格几何派生量（内部中间结构）。
 * 为什么单独成类：宿主在校验通过后先算一次派生量，再折叠成对外结果；
 * 中间结构不暴露给界面，便于后续调整口径时只改派生层。
 */
data class BeadcurtainFormDerived(
    // 单格宽（cm）
    val cellWidthCm: Double,
    // 单格高（cm）
    val cellHeightCm: Double,
    // 单格总面积（cm²，含线材占位）
    val cellAreaCm2: Double,
    // 净透光宽（cm，已截断到 0）
    val clearWidthCm: Double,
    // 净透光高（cm，已截断到 0）
    val clearHeightCm: Double,
    // 格数密度：总格数 / 整幅面积（格/cm²）
    val densityPerCm2: Double
)

/**
 * 帘格计算结果。
 * 非法入参时面积/透光/遮蔽字段给安全保底值，错误码标明原因；
 * 调用方只看 err 是否为 OK，不需要捕获异常。
 */
data class BeadcurtainFormResult(
    // 单格宽（cm）
    val cellWidthCm: Double,
    // 单格高（cm）
    val cellHeightCm: Double,
    // 单个帘格的总面积（含线材占位），单位 cm²
    val cellAreaCm2: Double,
    // 整幅面积（cm²）
    val gridAreaCm2: Double,
    // 格数密度（格/cm²）
    val densityPerCm2: Double,
    // 透光率：单格净透光面积 / 单格总面积，区间 0..1，越大越透光
    val transparency: Double,
    // 遮蔽比：1 - 透光率，区间 0..1，越大遮挡越重，供后续遮蔽阶口径消费
    val occlusion: Double,
    // 疏密档位标注
    val label: BeadcurtainFormLabel,
    // 本次计算的错误码；OK 表示结果可用
    val err: BeadcurtainFormErr
)

/**
 * 宿主状态机。
 * sealed 限定只有本文件定义的三态，界面分支判断时不会漏态；
 * 状态只承载规格与结果，不持有副作用。
 */
sealed class BeadcurtainFormState {
    // 待输入：尚无规格参与计算
    data object Idle : BeadcurtainFormState()

    // 已出结果：规格与结果成对保留，便于界面回显当时的输入
    data class Computed(
        val spec: BeadcurtainFormSpec,
        val result: BeadcurtainFormResult
    ) : BeadcurtainFormState()

    // 入参非法：保留原规格便于定位，错误码给出降级原因
    data class Failed(
        val spec: BeadcurtainFormSpec,
        val err: BeadcurtainFormErr
    ) : BeadcurtainFormState()
}

/**
 * 宿主动作（外部事件）。
 * 为什么动作与状态分开：宿主只负责把动作折叠成新状态，
 * 计算规则收敛在本包内，调用方无法绕过校验直接写结果。
 */
sealed class BeadcurtainFormAction {
    // 给定规格触发一次复算
    data class SetSpec(val spec: BeadcurtainFormSpec) : BeadcurtainFormAction()

    // 复位回空态，清空上一次规格与结果
    data object Reset : BeadcurtainFormAction()
}

/** 几何标定常量集中处：改口径只动本对象，不散落进算法分支。 */
object BeadcurtainFormConstants {
    // 帘线/珠串在单格内的占位直径（cm）。取室内布艺帘常见线径量级，
    // 仅作注记估算；若实测线径不同，替换此值即可，判定流程不变。
    const val WIRE_DIAMETER_CM: Double = 0.30

    // 整幅面积上限（cm²）。超过视为极巨入参：几何仍可算，但结果标注为失真注记，
    // 不抛异常，由统计件记录供界面提示。
    const val MAX_AREA_CM2: Double = 1.0e12

    // 单格面积保底下限（cm²）。低于此值视为退化格，透光率按 0 处理，避免除零。
    const val MIN_CELL_AREA_CM2: Double = 1.0e-12

    // 密度稀疏档上限（格/cm²）：低于此值标 SPARSE
    const val SPARSE_DENSITY: Double = 0.05

    // 密度细密档下限（格/cm²）：高于此值标 DENSE，中间为 EVEN
    const val DENSE_DENSITY: Double = 0.20
}

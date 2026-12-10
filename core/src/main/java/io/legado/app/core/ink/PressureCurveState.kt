package io.legado.app.core.ink

/**
 * 压感值 → 笔宽曲线映射状态机冻结纯 JVM 内核（core 侧只落不可变状态与封闭事件）。
 *
 * 〔干什么〕把画板上报的压感（∈ [0,1]）按选定曲线档映射到配置笔宽区间 [minWidth, maxWidth]，
 * 输出显式 sealed 结论：已映射 / 钳到下限 / 钳到上限 / 拒绝（带原因码）。只算数值标量，
 * 不碰 `Canvas`、不建 `Path`、不读时钟、不接平台随机源，着色与路径绘制接线另单。
 *
 * 〔分工划界〕轨迹采样与速度反比笔宽归 [InkStrokeSampler]（管采样准入与速度项）；
 * 几何抽稀与骨架归 [StrokeSmoother]；一笔剖面（起收笔锋、顿笔加粗、抖动）归 render 侧
 * `InkStrokeSnapshot`。本件只承担「压感项 → 曲线档 → 笔宽」的纯函数映射与钳制留痕，
 * 速度口径与几何口径互不污染。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；压感越界、非有限值、宽档倒挂、零宽、曲线参数非法
 * 各落显式分支并带原因码，禁 `null` 兜底、禁裸抛、禁静默降级；阈值集中在 [PressureCurveConfig]，
 * 改口径只动这一处。core 侧不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */

/**
 * 曲线档枚举：四档，映射分数随压感单调不减；除 [CONSTANT] 外分数在 0 → 1 之间随压感递增。
 */
enum class CurveTier {

    /** 线性档：分数 y = x，压感与笔宽等比例变化。 */
    LINEAR,

    /** 轻压感档：前段更陡，低压感即出较宽（平方根型，指数 < 1）。 */
    SOFT,

    /** 重压感档：后段更陡，高压感才放宽（平方型，指数 > 1）。 */
    HEAVY,

    /** 恒定档：忽略压感，恒取区间中宽；用于不支持压感或强制等宽的场景。 */
    CONSTANT,
}

/**
 * 映射配置：最小宽、最大宽、曲线档与曲线参数集中一处；上层只引用本对象，函数体内不散落魔法数。
 *
 * 〔回源〕笔宽区间锚到既有件与规格；曲线档指数规格未给，取兜底值并在配套报告 §交付 记明理由。
 */
data class PressureCurveConfig(
    /** 笔宽下限（直径语义，坐标单位）；压感 0 钳到此宽。须 > 0 且 ≤ [maxWidth]。 */
    val minWidth: Double = DEFAULT_MIN_WIDTH,
    /** 笔宽上限（直径语义，坐标单位）；压感 1 钳到此宽。须 > 0 且 ≥ [minWidth]。 */
    val maxWidth: Double = DEFAULT_MAX_WIDTH,
    /** 当前曲线档；档切换即按新档同压感重算，纯函数幂等。 */
    val tier: CurveTier = CurveTier.LINEAR,
    /** 曲线参数：SOFT / HEAVY 档为幂指数；LINEAR / CONSTANT 档不参与计算。 */
    val curveParam: Double = DEFAULT_CURVE_PARAM,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: PressureCurveConfig = PressureCurveConfig()

        /**
         * 默认笔宽上限 8.0：对齐 render 侧 `InkStrokeProfile.kt:420`
         * `DEFAULT_BASE_WIDTH = 8.0`（基准笔宽）。
         */
        const val DEFAULT_MAX_WIDTH: Double = 8.0

        /**
         * 默认笔宽下限 2.4：取上限 8.0 × 0.3，对齐规格 `docs/落文-设计规格.md:429`
         * 有压感公式 `线宽 = base × (0.3 + pressure × 0.7)` 的低压端 0.3。
         */
        const val DEFAULT_MIN_WIDTH: Double = 2.4

        /** 默认曲线参数 1.0：LINEAR 档幂指数为 1，即线性 y = x。 */
        const val DEFAULT_CURVE_PARAM: Double = 1.0

        /** SOFT 档兜底指数 0.5：平方根型前段更陡；规格未给压感曲线档位，取常见轻压感曲线。 */
        const val SOFT_EXPONENT: Double = 0.5

        /** HEAVY 档兜底指数 2.0：平方型后段更陡；规格未给压感曲线档位，取常见重压感曲线。 */
        const val HEAVY_EXPONENT: Double = 2.0

        /** CONSTANT 档恒定分数 0.5：恒取区间中宽。 */
        const val CONSTANT_FRACTION: Double = 0.5
    }
}

/** 拒绝态原因码；每一条对应一条独立校验分支，不共用一条笼统失败。 */
enum class PressureCurveFailureReason {

    /** 压感落在 [0,1] 区间之外；越界不静默钳位，随拒绝态回显原值。 */
    PRESSURE_OUT_OF_RANGE,

    /** 压感为 NaN 或 ±Infinity 等非有限值；宽度链无法在其上保持确定性。 */
    NON_FINITE_INPUT,

    /** 宽档倒挂：minWidth > maxWidth，区间为空，无法映射。 */
    WIDTH_RANGE_INVERTED,

    /** 配置非法：宽度非有限 / ≤ 0（零宽）/ 曲线参数非有限或越档区间。 */
    CONFIG_INVALID,
}

/**
 * 映射事件；封闭分支，上层事件驱动映射器推进。
 */
sealed class PressureCurveEvent {

    /**
     * 应用压感事件：按当前配置把 [pressure] 映射为笔宽结论。
     *
     * @param pressure 压感；须 ∈ [0,1] 且为有限值。
     */
    data class Apply(val pressure: Double) : PressureCurveEvent()

    /**
     * 切换曲线档事件：同压感按新档重算；纯函数，重复切换回原档结果复现。
     *
     * @param tier 目标曲线档。
     */
    data class SelectTier(val tier: CurveTier) : PressureCurveEvent()
}

/**
 * 映射结论（sealed 四分支；每个边界态都带非空原因码或已算宽值，禁 `null` 兜底）。
 *
 * 上层 `when(state)` 须穷尽四分支，不允许把任一结论读成默认空宽或空占位。
 */
sealed class PressureCurveState {

    /**
     * 已映射态：压感落在区间内部，按曲线档算出笔宽。
     *
     * @param pressure 原始压感（∈ (0,1)，有限）。
     * @param width 映射笔宽（直径语义，坐标单位），严格落在 [minWidth, maxWidth] 内。
     * @param tier 本次映射所用曲线档。
     * @param fraction 曲线分数 ∈ (0,1)，供上层复核曲线形状。
     */
    data class Mapped(
        val pressure: Double,
        val width: Double,
        val tier: CurveTier,
        val fraction: Double,
    ) : PressureCurveState()

    /**
     * 钳到下限态：压感恰为 0，笔宽显式钳到 [PressureCurveConfig.minWidth]；
     * 钳位留痕，上层可复核哪些点被钳过。
     *
     * @param pressure 原始压感（0.0）。
     * @param width 钳后笔宽，等于配置下限。
     * @param tier 本次映射所用曲线档。
     */
    data class ClampedLow(
        val pressure: Double,
        val width: Double,
        val tier: CurveTier,
    ) : PressureCurveState()

    /**
     * 钳到上限态：压感恰为 1，笔宽显式钳到 [PressureCurveConfig.maxWidth]；
     * 钳位留痕，上层可复核哪些点被钳过。
     *
     * @param pressure 原始压感（1.0）。
     * @param width 钳后笔宽，等于配置上限。
     * @param tier 本次映射所用曲线档。
     */
    data class ClampedHigh(
        val pressure: Double,
        val width: Double,
        val tier: CurveTier,
    ) : PressureCurveState()

    /**
     * 拒绝态：校验未过；[detail] 非空带非法值或定位说明，供上层留痕。
     *
     * @param reason 拒绝原因码。
     * @param detail 非空定位说明，带非法值或原配置，不静默降级。
     * @param pressure 被拒压感；配置类非法时为 `null`（无压感可回显）。
     */
    data class Rejected(
        val reason: PressureCurveFailureReason,
        val detail: String,
        val pressure: Double?,
    ) : PressureCurveState()
}

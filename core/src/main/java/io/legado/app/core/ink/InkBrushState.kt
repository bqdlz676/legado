package io.legado.app.core.ink

/**
 * 墨迹笔色与线宽档位状态机冻结纯 JVM 内核（core 侧只落不可变档模型、封闭状态与事件）。
 *
 * 〔干什么〕把画板工具栏选定的「色键 + 线宽」绑定成一张封闭档表：按档序号定位档位，
 * 校验色键非空、线宽为正有限且落在 [MIN_WIDTH, MAX_WIDTH] 内，输出显式 sealed 结论：
 * 已选档 / 下限夹取（回带原值与生效值）/ 拒绝（带原因码）。只算档位与数值标量，
 * 不碰 `Canvas`、不建 `Path`、不读时钟、不接平台随机源，着色与绘制接线另单。
 *
 * 〔分工划界〕轨迹采样与速度反比笔宽归 [InkStrokeSampler]；压感 → 曲线档 → 笔宽映射归
 * [PressureCurveMapper]；图层换位与不透明度归 [InkLayerMachine]；折返方向抑制归
 * [StrokeDirectionFilter]；命中擦除与切段归 [InkEraser]。本件只承担「档表封闭集内
 * 选档、线宽下限夹取留痕、超上限与非法输入拒绝」，采样口径、几何口径与擦除分域互不污染。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；档未知、线宽非正、色键为空、档表为空、
 * 超上限、非有限值各落显式分支并带原因码，禁 `null` 兜底、禁裸抛、禁静默降级；阈值集中在
 * [InkBrushDefaults]，改口径只动这一处。core 侧不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`。
 */

/**
 * 档位条目：档序号、线宽、色键三者绑定，档表为封闭集；条目不可变，选择器不在表内补条目。
 *
 * @property index 档序号；须在档表内唯一且可被定位，选择器按序号查表。
 * @property width 档位默认线宽（直径语义，坐标单位）；调用方未覆盖时取此宽。
 * @property colorKey 色键（规格色板名，如「朱砂」）；空串 / 纯空白落拒绝态，不在内核解析色值。
 */
data class InkBrushTier(
    val index: Int,
    val width: Double,
    val colorKey: String,
)

/**
 * 阈值与默认档表集中一处；上层只引用本对象，函数体内不散落魔法数。
 *
 * 〔回源〕线宽下限锚 `docs/落文-设计规格.md:429` 有压感公式低压端口径；上限对齐 render 侧
 * `core/src/main/java/io/legado/app/core/render/InkStrokeProfile.kt:420` 基准笔宽 8.0；
 * 六色色键锚 `docs/落文-设计规格.md:411`（`docs/落文-规格切片/切片-12-画板InkSlate.md:11` 同列）。
 * 逐档线宽规格未给条目，取区间内六档等距兜底，理由见配套报告 §交付。
 */
object InkBrushDefaults {

    /**
     * 线宽下限 2.4（直径语义，坐标单位）：锚 `docs/落文-设计规格.md:429`
     * 有笔公式 `线宽 = base × (0.3 + pressure × 0.7)` 的低压端 0.3 口径。
     */
    const val MIN_WIDTH: Double = 2.4

    /**
     * 线宽上限 8.0（直径语义，坐标单位）：对齐
     * `core/src/main/java/io/legado/app/core/render/InkStrokeProfile.kt:420`
     * `DEFAULT_BASE_WIDTH = 8.0`（基准笔宽）。
     */
    const val MAX_WIDTH: Double = 8.0

    /** 兜底档间距：六档在 [2.4, 8.0] 内等距，步长 (8.0 − 2.4) / 5 = 1.12；规格未给逐档宽。 */
    private const val FALLBACK_STEP: Double = 1.12

    /** 默认档表：六色色键按 `docs/落文-设计规格.md:411` 序排列，线宽为区间内兜底等距值。 */
    val DEFAULT_TABLE: List<InkBrushTier> = listOf(
        InkBrushTier(index = 0, width = MIN_WIDTH, colorKey = "朱砂"),
        InkBrushTier(index = 1, width = MIN_WIDTH + FALLBACK_STEP, colorKey = "墨灰"),
        InkBrushTier(index = 2, width = MIN_WIDTH + 2 * FALLBACK_STEP, colorKey = "花青"),
        InkBrushTier(index = 3, width = MIN_WIDTH + 3 * FALLBACK_STEP, colorKey = "藤黄"),
        InkBrushTier(index = 4, width = MIN_WIDTH + 4 * FALLBACK_STEP, colorKey = "暖金"),
        InkBrushTier(index = 5, width = MAX_WIDTH, colorKey = "石青"),
    )
}

/** 拒绝态原因码；每一条对应一条独立校验分支，不共用一条笼统失败。 */
enum class BrushFailureReason {

    /** 档序号不在档表封闭集内；越界不就近替选，随拒绝态回显请求序号。 */
    UNKNOWN_TIER,

    /** 线宽非正（≤ 0）；零宽出墨不可见，负宽无几何意义。 */
    WIDTH_NON_POSITIVE,

    /** 档位色键为空串或纯空白；内核不解析色值，但空色键无法绑定着色层。 */
    EMPTY_COLOR_KEY,

    /** 档表为空：封闭集无条目可选，拒绝而非默认落第一档。 */
    EMPTY_TABLE,

    /** 线宽超上限；上限之上不出墨，拒绝而非静默夹到上限。 */
    WIDTH_ABOVE_MAX,

    /** 线宽为 NaN 或 ±Infinity 等非有限值；宽度链无法在其上保持确定性。 */
    NON_FINITE_INPUT,
}

/**
 * 档位事件；封闭分支，上层事件驱动选择器推进。选档与切档走同一裁决口径，
 * 切档结果可与上一档逐项比对，重复切回原档结论复现。
 */
sealed class InkBrushEvent {

    /**
     * 选档事件：按 [tierIndex] 在档表内定位档位。
     *
     * @param tierIndex 目标档序号；须落在档表封闭集内。
     * @param requestedWidth 调用方覆盖线宽；`null` 时取档位默认线宽。
     */
    data class Select(
        val tierIndex: Int,
        val requestedWidth: Double? = null,
    ) : InkBrushEvent()

    /**
     * 切档事件：同口径按新档重算；与 [Select] 的差别只在事件语义，裁决分支一致。
     *
     * @param tierIndex 目标档序号；须落在档表封闭集内。
     * @param requestedWidth 调用方覆盖线宽；`null` 时取档位默认线宽。
     */
    data class SwitchTier(
        val tierIndex: Int,
        val requestedWidth: Double? = null,
    ) : InkBrushEvent()
}

/**
 * 档位结论（sealed 三分支；每个边界态都带非空原因码或已算宽值，禁 `null` 兜底）。
 *
 * 上层 `when(state)` 须穷尽三分支，不允许把任一结论读成默认档位或空占位。
 */
sealed class InkBrushState {

    /**
     * 已选档态：档位命中、色键非空、线宽落在 [MIN_WIDTH, MAX_WIDTH] 内。
     *
     * @param tier 命中的档位条目（序号、默认线宽、色键）。
     * @param width 生效线宽（直径语义，坐标单位），严格落在上下限闭区间内。
     */
    data class Selected(
        val tier: InkBrushTier,
        val width: Double,
    ) : InkBrushState()

    /**
     * 下限夹取态：请求线宽低于 [InkBrushDefaults.MIN_WIDTH]，显式夹到下限并留痕；
     * 夹取不静默，[originalWidth] 原样回带，上层可复核哪些请求被夹过。
     *
     * @param tier 命中的档位条目。
     * @param originalWidth 夹取前的原始请求线宽（< 下限，有限且为正）。
     * @param effectiveWidth 夹取后生效线宽，等于 [InkBrushDefaults.MIN_WIDTH]。
     */
    data class Clamped(
        val tier: InkBrushTier,
        val originalWidth: Double,
        val effectiveWidth: Double,
    ) : InkBrushState()

    /**
     * 拒绝态：校验未过；[detail] 非空带非法值或定位说明，供上层留痕。
     *
     * @param reason 拒绝原因码。
     * @param detail 非空定位说明，带非法值或请求序号，不静默降级。
     * @param requestedIndex 被拒档序号；档表为空等无序号可回显时为 `null`。
     */
    data class Rejected(
        val reason: BrushFailureReason,
        val detail: String,
        val requestedIndex: Int?,
    ) : InkBrushState()
}

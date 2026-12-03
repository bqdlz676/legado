package io.legado.app.ui.video

/**
 * 字幕背景条 / 描边尺寸适配的纯状态集合（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕上屏前要按字号 sp、行数、可用宽高、安全区与是否描边，算出背景条横纵
 * 内边距、描边宽度、圆角半径与文本可用区矩形；「输入 → 适配度量 / 拒绝（带原因）」的裁决收口在
 * [SubtitleBackdropFitter]，本文件只登记阈值表、几何值对象、封闭状态与拒绝原因码。纯 Kotlin，
 * 无平台依赖、无 IO、无协程。
 *
 * 〔单位口径〕`fontSp` 为 sp；可用宽高、安全区内边距与本件全部输出尺寸为同一抽象布局单位
 * （接线层先按屏幕密度把 sp 换算成 px 后再注入）。本件不做 sp→px 密度换算，不读时钟、不落盘。
 *
 * 〔职责边界〕字号 / 衬托 / 颜色档位与对比比闸归 WB63 [SubtitleStyleState]，预设参数校验与
 * 命名预设集合归 [SubtitlePresetState]，文本折行归 [SubtitleWrapState] /
 * [SubtitleLineWrapState]；本件只管「字号 × 行数 × 可用区 × 安全区 × 描边开关 → 背景条几何
 * 度量与文本可用区矩形」，不判对比比、不存预设、不切文本。
 */
object SubtitleBackdropPolicy {

    /**
     * 字号下限（sp，含）：低于本值判 [SubtitleBackdropRejectReason.FontOutOfRange]。
     *
     * 锚点：`app/src/main/java/io/legado/app/ui/video/SubtitlePresetState.kt:33`
     * `SubtitlePresetPolicy.FONT_SP_MIN = 12`；与预设层字号硬边界同口径，不在本件另立一档。
     */
    const val FONT_SP_MIN: Int = 12

    /**
     * 字号上限（sp，含）：高于本值判 [SubtitleBackdropRejectReason.FontOutOfRange]。
     *
     * 锚点：`app/src/main/java/io/legado/app/ui/video/SubtitlePresetState.kt:41`
     * `SubtitlePresetPolicy.FONT_SP_MAX = 32`；与预设层字号硬边界同口径。
     */
    const val FONT_SP_MAX: Int = 32

    /**
     * 行距系数：行高 = 字号 × 本系数。
     *
     * 锚点：`docs/落文-规格切片/切片-09-阅读页竖排.md:7`「字号：18sp，行距 = 字号 × 1.8」；
     * 阅读页行距系数沿用到字幕背景条纵向度量，B 段可按真机字幕样本复核。
     */
    const val LINE_SPACING_RATIO: Double = 1.8

    /**
     * 背景条横向内边距系数：横内边距 = 字号 × 本系数。
     *
     * 兜底取值理由：规格切片 01–27 与设计 token 均无字幕背景条内边距条文；通行银幕字幕左右
     * 内边距约半字身，取 0.5 字身；B 段按真机字幕样本复核后只改本表一处。
     */
    const val PAD_RATIO_X: Double = 0.5

    /**
     * 背景条纵向内边距系数：纵内边距 = 字号 × 本系数。
     *
     * 兜底取值理由：同 [PAD_RATIO_X]；纵向内边距略窄于横向，取 0.4 字身，避免两行字幕背景条
     * 过高压盖画面；B 段复核。
     */
    const val PAD_RATIO_Y: Double = 0.4

    /**
     * 描边宽度系数：派生描边宽 = 字号 × 本系数（仅描边开启时）。
     *
     * 兜底取值理由：规格无字幕描边宽度条文；取约 1/8 字身，保证外缘可见又不压过字面；
     * 接线层也可注入实测描边宽覆盖派生值；B 段复核。
     */
    const val STROKE_RATIO: Double = 0.12

    /**
     * 圆角半径系数：基础圆角 = 字号 × 本系数，再受 [RADIUS_MAX] 封顶。
     *
     * 兜底取值理由：规格无字幕背景条圆角条文；基础圆角取半字身，随字号缩放；上限沿用全 App
     * 卡片圆角 token（见 [RADIUS_MAX]），避免大字号下圆角失控。
     */
    const val RADIUS_RATIO: Double = 0.5

    /**
     * 圆角半径上限（布局单位，含）。
     *
     * 锚点：`docs/落文-规格切片/切片-25-卡片设计规格.md:13`「圆角 16dp」；字幕条非卡片，
     * 仅沿用全 App 既有圆角上限 token，不自造更大圆角。
     */
    const val RADIUS_MAX: Double = 16.0

    /**
     * 内边距收缩下限（布局单位，含）：可用区被描边与内边距叠加压窄时，内边距向本值收缩，
     * 低于本值仍放不下即判可用区拒绝。
     *
     * 兜底取值理由：规格无条文；内边距至少保留 1 个布局单位，再窄背景条即失去衬托意义；
     * 下限不为 0，避免收缩后描边直接贴字面。
     */
    const val PAD_FLOOR: Double = 1.0
}

/**
 * 屏幕安全区内边距（同布局单位）：四边距画面边缘的距离。
 *
 * @param left 距左边缘
 * @param top 距顶边
 * @param right 距右边缘
 * @param bottom 距底边
 */
data class SubtitleBackdropSafeArea(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
)

/**
 * 文本可用区矩形（同布局单位）；左上偏移 [x] / [y]，宽 [width] / 高 [height]，均非负。
 *
 * @param x 距可用区左缘的水平偏移（安全区 + 横内边距 + 描边）
 * @param y 距可用区上缘的纵向偏移（安全区 + 纵内边距 + 描边）
 * @param width 文本可落字的水平宽度
 * @param height 文本可落字的纵向高度
 */
data class SubtitleBackdropRect(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
)

/**
 * 背景条度量结果：内边距、描边宽与圆角。
 *
 * @param padHorizontal 背景条横向内边距（叠加收缩后的值）
 * @param padVertical 背景条纵向内边距（叠加收缩后的值）
 * @param strokeWidth 描边宽度；描边关闭时为 0
 * @param cornerRadius 圆角半径（已按 [SubtitleBackdropPolicy.RADIUS_MAX] 封顶）
 */
data class SubtitleBackdropMetrics(
    val padHorizontal: Double,
    val padVertical: Double,
    val strokeWidth: Double,
    val cornerRadius: Double,
)

/**
 * 字幕背景条适配裁决的封闭状态集合；两个分支覆盖「适配完成 / 拒绝」。
 *
 * 〔共同口径〕边界一律走显式分支，不用 null / 默认值静默兜底；拒绝态携带可读原因与受阻细节；
 * 同一输入多次裁决必得同一结果（幂等、确定）。
 */
sealed class SubtitleBackdropState {

    /**
     * 适配完成：输入全部合法，描边与内边距叠加后文本可用区非负。
     *
     * @param fontSp 入参字号 sp
     * @param lineCount 入参行数
     * @param metrics 背景条度量（内边距 / 描边 / 圆角）
     * @param textRect 文本可用区矩形，宽高非负
     * @param shrunkPad 是否因可用区偏窄收缩过内边距；false 表示内边距取基准值
     * @param shrinkNote 收缩说明；未收缩为 null，收缩时记录收缩方向与原因，不静默改值
     */
    data class Fitted(
        val fontSp: Double,
        val lineCount: Int,
        val metrics: SubtitleBackdropMetrics,
        val textRect: SubtitleBackdropRect,
        val shrunkPad: Boolean,
        val shrinkNote: String?,
    ) : SubtitleBackdropState()

    /**
     * 拒绝：六类非法输入之一；[reason] 携带非空可读原因与受阻细节，不降级出背景条。
     */
    data class Rejected(val reason: SubtitleBackdropRejectReason) : SubtitleBackdropState()
}

/**
 * 背景条适配拒绝原因码封闭集合；六类边界各占一个分支，不用 null 兜底。
 */
sealed class SubtitleBackdropRejectReason {

    /** 字号非正或非有限值；[attempted] 为被拒字号，[detail] 说明方向。 */
    data class IllegalFontSize(
        val attempted: Double,
        val detail: String,
    ) : SubtitleBackdropRejectReason()

    /** 行数为 0 或负值；[attempted] 为被拒行数，[detail] 说明方向。 */
    data class IllegalLineCount(
        val attempted: Int,
        val detail: String,
    ) : SubtitleBackdropRejectReason()

    /** 可用宽高非正或非有限值；[attemptedWidth] / [attemptedHeight] 为被拒尺寸，[detail] 说明方向。 */
    data class IllegalUsableArea(
        val attemptedWidth: Double,
        val attemptedHeight: Double,
        val detail: String,
    ) : SubtitleBackdropRejectReason()

    /** 安全区大于可用区（含安全区内边距为负）；[safeArea] 为被拒安全区，[detail] 说明越界方向。 */
    data class SafeAreaExceedsUsable(
        val safeArea: SubtitleBackdropSafeArea,
        val usableWidth: Double,
        val usableHeight: Double,
        val detail: String,
    ) : SubtitleBackdropRejectReason()

    /** 字号越出 [SubtitleBackdropPolicy.FONT_SP_MIN]…[SubtitleBackdropPolicy.FONT_SP_MAX]；[attempted] 为被拒字号，[detail] 说明越界方向。 */
    data class FontOutOfRange(
        val attempted: Double,
        val detail: String,
    ) : SubtitleBackdropRejectReason()

    /** 描边宽度超过背景条内边距（描边会压过字面或溢出背景条）；[attemptedStroke] 为被拒描边宽，[attemptedPad] 为对应内边距，[detail] 说明方向。 */
    data class OutlineStrokeOverPad(
        val attemptedStroke: Double,
        val attemptedPad: Double,
        val detail: String,
    ) : SubtitleBackdropRejectReason()
}

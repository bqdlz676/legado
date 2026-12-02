package io.legado.app.ui.card

/**
 * 封面降级色板键：只取规格冻结色板的 token 名，本件不持有 ARGB 色值；
 * 真值由接线层按 [tokenName] 回 ComponentPalette / CardTokens 取，禁止在本域自造色值（P1）。
 */
enum class CoverPaletteKey(
    /** 契约 token 符号名，与 docs/契约-设计token.json 的 symbol 一一对应。 */
    val tokenName: String,
) {
    /** 墨色 TEXT_PRIMARY（契约 text-primary）；最深前景 / 深色色块。 */
    INK("TEXT_PRIMARY"),

    /** 石青 STONE_BLUE（契约 stone-blue）；冷调次级色块。 */
    STONE_BLUE("STONE_BLUE"),

    /** 落文金 BRAND_GOLD（契约 brand-gold）；暖色强调色块。 */
    BRAND_GOLD("BRAND_GOLD"),

    /** 绢帛底 BG_SURFACE（契约 bg-surface）；浅暖底面色块。 */
    BG_SURFACE("BG_SURFACE"),

    /** 纸白 BG_PAGE（契约 bg-page）；最浅纸面色块。 */
    PAPER_WHITE("BG_PAGE"),
}

/**
 * 封面裁剪长宽比档：宽 : 高；档值锚定卡片规格，规格未单列的横 / 宽幅档记兜底理由（W21）。
 */
enum class CoverAspectTier(
    /** 比例分子（宽）。 */
    val ratioWidth: Int,
    /** 比例分母（高）。 */
    val ratioHeight: Int,
) {
    /** 竖幅 2:3：书架卡 宽=屏宽×0.28、高=屏高×0.42（切片-25:20）折算 2:3；典籍竖卡同档（切片-25:27）。 */
    PORTRAIT_2_3(2, 3),

    /** 正方 1:1：兜底档；规格未单列封面方档，供人物 / 分享 / 空态类无固定竖幅的卡型。 */
    SQUARE_1_1(1, 1),

    /** 横幅 4:3：战役横卡 0.85 屏宽 × 96dp（切片-25:24）等横条卡兜底档。 */
    LANDSCAPE_4_3(4, 3),

    /** 宽幅 16:9：兜底档；规格未单列封面宽幅，供超宽横条卡预留。 */
    WIDE_16_9(16, 9);

    /** 目标长宽比（宽 / 高），供裁剪框等比换算。 */
    val ratio: Float
        get() = ratioWidth.toFloat() / ratioHeight.toFloat()
}

/**
 * 封面失败原因码：每个边界一支 sealed 分支，禁 `null` 兜底、禁静默降级。
 */
enum class CoverFailureCode {
    /** 缺图：无封面资源可展示，走色块降级或占位字方案。 */
    MissingImage,

    /** 解码失败：资源存在但位图解码 / 加载报错。 */
    DecodeFailure,

    /** 零尺寸：宽或高 ≤ 0，位图几何非法。 */
    ZeroDimension,

    /** 空书名：缺图兜底时书名与作者均为空，无法生成稳定取色种子。 */
    EmptyTitle,

    /** 未知卡型：类型键名未命中 12 类规格。 */
    UnknownKind,

    /** 来源缺失：封面引用为空且相位不允许落占位。 */
    SourceMissing,
}

/**
 * 封面加载阶段：决定判定器落在哪个族；加载中不允许提前出降级色块。
 */
enum class CoverPhase {
    /** 未发起请求。 */
    UNLOADED,

    /** 请求已发起、位图未回；此态只显示骨架，不产生色块降级。 */
    LOADING,

    /** 位图已解码，带有效宽高进入裁剪 / 尺寸闸。 */
    DECODED,

    /** 确认缺图：无封面资源，进入稳定取色降级路径。 */
    MISSING,

    /** 加载 / 解码报错，进入失败态并留原因。 */
    FAILED,
}

/**
 * 居中等比裁剪框（不拉伸）：源图按目标档长宽比居中裁去多余边；坐标为源图像素口径。
 *
 * @param sourceWidth 源图宽（px）。
 * @param sourceHeight 源图高（px）。
 * @param cropX 裁剪框左边界（含，px）。
 * @param cropY 裁剪框上边界（含，px）。
 * @param cropWidth 裁剪框宽（px），≤ [sourceWidth]。
 * @param cropHeight 裁剪框高（px），≤ [sourceHeight]。
 * @param tier 命中的长宽比档。
 */
data class CoverCrop(
    val sourceWidth: Int,
    val sourceHeight: Int,
    val cropX: Int,
    val cropY: Int,
    val cropWidth: Int,
    val cropHeight: Int,
    val tier: CoverAspectTier,
)

/**
 * 封面槽位封闭状态族：未加载 / 加载中 / 已显示 / 降级色块 / 失败 / 超尺寸拒绝六态互斥，
 * 边界态各带原因或载荷，禁 `null` 兜底、禁回退到空白占位。
 */
sealed class CoverFallbackState {

    /** 未加载：尚未发起封面请求，槽位不展示任何图面。 */
    object Unloaded : CoverFallbackState()

    /** 加载中：请求已发起、位图未回；只走骨架屏，不提前出降级色块。 */
    object Loading : CoverFallbackState()

    /**
     * 已显示：位图通过尺寸闸并按档等比裁剪。
     * @param imageRef 封面引用标识（非空串）。
     * @param sourceWidth 源图宽（px）。
     * @param sourceHeight 源图高（px）。
     * @param crop 居中等比裁剪框。
     */
    data class Shown(
        val imageRef: String,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val crop: CoverCrop,
    ) : CoverFallbackState()

    /**
     * 降级色块：缺图时按书名 / 作者稳定取规格色板键；必须给出色块键，禁止空白兜底。
     * @param paletteKey 规格色板键（只取 [CoverPaletteKey] 内枚举）。
     * @param seed 参与取色的稳定种子（书名优先，书名空时取作者）。
     * @param tier 槽位长宽比档，供接线层对齐色块外形。
     */
    data class FallbackBlock(
        val paletteKey: CoverPaletteKey,
        val seed: String,
        val tier: CoverAspectTier,
    ) : CoverFallbackState()

    /**
     * 失败：输入非法或解码报错，原因码 + 中文短句成对留痕。
     * @param code 失败原因码。
     * @param reason 失败成因与处置方向（中文短句，可直接展示核对）。
     */
    data class Failed(
        val code: CoverFailureCode,
        val reason: String,
    ) : CoverFallbackState()

    /**
     * 超尺寸拒绝：位图任一边超上限，不进内存解码展示；给双边实测值与上限值留痕。
     * @param pixelWidth 实测宽（px）。
     * @param pixelHeight 实测高（px）。
     * @param maxWidthPx 宽上限（px）。
     * @param maxHeightPx 高上限（px）。
     */
    data class RejectedTooLarge(
        val pixelWidth: Int,
        val pixelHeight: Int,
        val maxWidthPx: Int,
        val maxHeightPx: Int,
    ) : CoverFallbackState()
}

/**
 * 封面槽位事件流：状态迁移的输入记录；事件只描述发生了什么，不持平台位图句柄。
 */
sealed class CoverFallbackEvent {

    /** 发起封面请求。 */
    object LoadRequested : CoverFallbackEvent()

    /** 请求进入加载中。 */
    object LoadStarted : CoverFallbackEvent()

    /**
     * 位图解码完成。
     * @param imageRef 封面引用标识。
     * @param width 位图宽（px）。
     * @param height 位图高（px）。
     */
    data class ImageDecoded(
        val imageRef: String,
        val width: Int,
        val height: Int,
    ) : CoverFallbackEvent()

    /**
     * 加载 / 解码失败。
     * @param code 失败原因码。
     * @param reason 中文短句成因。
     */
    data class LoadFailed(
        val code: CoverFailureCode,
        val reason: String,
    ) : CoverFallbackEvent()

    /**
     * 确认缺图。
     * @param title 书名（可能空白）。
     * @param author 作者（可能空白）。
     */
    data class CoverMissing(
        val title: String,
        val author: String,
    ) : CoverFallbackEvent()

    /** 触发重试：由上层重新发起加载。 */
    object RetryRequested : CoverFallbackEvent()
}

/**
 * 封面判定输入（纯数据，不持平台位图 / Compose 类型）。
 *
 * @param phase 封面加载阶段。
 * @param kindKey 卡片类型规格键名，须命中 12 类卡片 specKey。
 * @param title 书名；缺图时为稳定取色主种子。
 * @param author 作者；书名空时替补为种子。
 * @param imageRef 封面引用；`null` 或空白表示缺图。
 * @param pixelWidth 位图宽（px）；未解码记 0。
 * @param pixelHeight 位图高（px）；未解码记 0。
 */
data class CoverInput(
    val phase: CoverPhase,
    val kindKey: String,
    val title: String,
    val author: String,
    val imageRef: String?,
    val pixelWidth: Int,
    val pixelHeight: Int,
)

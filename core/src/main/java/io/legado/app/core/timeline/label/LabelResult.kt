package io.legado.app.core.timeline.label

/**
 * 标签避让结果数据模型（纯 JVM，封闭状态互斥，禁 `null` 出层）。
 *
 * 为什么成功态分 placed / hidden 两份：避让失败不是错误输入，而是画布内确实摆不下；
 * 上层需要把隐藏标签连同原因一起回查（「为什么这条没显示」），不能静默丢弃。
 */

/** 标签相对锚点的摆放方位。 */
enum class LabelSide {
    /** 锚点右侧。 */
    RIGHT,

    /** 锚点左侧。 */
    LEFT,

    /** 锚点上方。 */
    ABOVE,

    /** 锚点下方。 */
    BELOW,
}

/**
 * 已摆放标签（不可变纯数据）。
 *
 * @param id 回查键，同入参 [LabelSpec.id]
 * @param x 盒子左上角像素 x（已钳到画布内）
 * @param y 盒子左上角像素 y（已钳到画布内）
 * @param side 实际命中的方位
 * @param width 估算宽度（像素）
 * @param height 估算高度（像素）
 */
data class PlacedLabel(
    val id: String,
    val x: Double,
    val y: Double,
    val side: LabelSide,
    val width: Double,
    val height: Double,
)

/**
 * 被隐藏的标签（不可变纯数据）。
 *
 * @param id 回查键
 * @param reason 隐藏原因短句（中文，可回源展示；如「标签宽于画布」「画布内无可避让位置」）
 */
data class HiddenLabel(val id: String, val reason: String)

/**
 * 避让封闭结果：成功 / 空输入 / 非法参数，三态互斥。
 */
sealed interface LabelLayoutResult {

    /**
     * 成功：摆放与隐藏清单都已收口；placed 内两两不相交。
     *
     * @param placed 已摆放标签，按避让处理顺序排列
     * @param hidden 避让失败降级隐藏的标签，附原因
     * @param canvasWidth 画布宽度（像素，回传供上层核对钳边口径）
     * @param canvasHeight 画布高度（像素）
     */
    data class Success(
        val placed: List<PlacedLabel>,
        val hidden: List<HiddenLabel>,
        val canvasWidth: Double,
        val canvasHeight: Double,
    ) : LabelLayoutResult

    /**
     * 空输入：标签表为空；出空结果而非崩溃。
     *
     * @param reason 原因短句（中文）
     */
    data class Empty(val reason: String) : LabelLayoutResult

    /**
     * 非法参数：空 id、重复 id、字号 / 画布尺寸非法等；坏 id 去重升序。
     *
     * @param reason 非法原因短句（中文）
     * @param badIds 命中问题的标签 id 清单（尺寸非法时为空）
     */
    data class Invalid(val reason: String, val badIds: List<String>) : LabelLayoutResult
}

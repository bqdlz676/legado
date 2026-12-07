package io.legado.app.core.scrollletter.seal

/**
 * 落款印章 · 排布快照与封闭结果模型（不可变纯数据）。
 * 为什么结果分三态：排入 / 占位 / 数据不足互斥，禁 `null` 兜底；印面颜色、朱钤肌理、
 * 辉光不在本件，归接线层另单。
 */

/**
 * 单枚印章落位（不可变）。
 * @param index 在输入序列中的序号。
 * @param label 折叠后的落款文字。
 * @param xCells 左缘 x（格）。
 * @param yCells 上缘 y（格）。
 * @param row 所在行序（0 起）。
 * @param widthCells 避让宽度（格）。
 * @param dropped 因超宽或重叠下移到次行的留痕标记；首行首枚恒为 false。
 */
data class SealBand(
    val index: Int,
    val label: String,
    val xCells: Float,
    val yCells: Float,
    val row: Int,
    val widthCells: Float,
    val dropped: Boolean,
)

/**
 * 印章排布快照（不可变）。
 * @param spec 输入规格原值回传。
 * @param bands 落位序列，与输入序号对应。
 * @param rowsUsed 实际占用行数（行序最大值 + 1）。
 * @param wrapped 是否发生过下移换行；`true` 时 [bands] 中含 dropped 带。
 */
data class SealSnapshot(
    val spec: SealPlannerSpec,
    val bands: List<SealBand>,
    val rowsUsed: Int,
    val wrapped: Boolean,
)

/** 印章排布封闭结果：排入 / 占位 / 数据不足 三态互斥，禁 `null`。 */
sealed class SealResult {

    /**
     * 已排入：印章序列完成避让落位；可能含下移留痕（[SealSnapshot.wrapped]）。
     * @param snapshot 落定的排布决策。
     */
    data class Laid(
        val snapshot: SealSnapshot,
    ) : SealResult()

    /**
     * 占位：印章列表为空。按规格给占位标记而非崩溃；占位文案由接线层渲染，本件只回传标记与成因。
     * @param placeholderText 占位展示文案（固定常量，不依输入猜字）。
     * @param reason 占位成因（中文短句，可直接展示核对）。
     */
    data class Placeholder(
        val placeholderText: String,
        val reason: String,
    ) : SealResult()

    /**
     * 数据不足 / 规格非法：版心宽非正、行高非正、锚点负、印面边长非正、单枚超版心等；
     * 上层须先补数据再排，不得猜默认位置兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : SealResult()
}

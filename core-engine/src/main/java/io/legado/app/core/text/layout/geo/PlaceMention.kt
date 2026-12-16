package io.legado.app.core.text.layout.geo

/**
 * 书中地名提及：正文里点到的一个旧地名。
 *
 * 〔为什么带锚年〕「朝代区间覆盖」需要一个可比较的年代坐标；朝代标签只作留痕与标签对照，
 * 真正落区间的是 [anchorYear]。二者查不到都记 null，打分侧按信息缺失处理，不猜默认朝代。
 *
 * @property raw 提及原文（书内写法，未归一）；空白串表示提取失败，打分侧按未命中处理。
 * @property dynasty 朝代标签（如「唐」「汉」），查不到为 null。
 * @property level 行政 / 地貌级别；无法判定记 [PlaceLevel.UNKNOWN]。
 * @property anchorYear 本章锚年（公历年，公元前为负），查不到为 null。
 * @property context 提及处上下文串（同章相邻文），用于同名异地区分；空串表示无上下文。
 */
data class PlaceMention(
    val raw: String,
    val dynasty: String?,
    val level: PlaceLevel,
    val anchorYear: Int? = null,
    val context: String = "",
)

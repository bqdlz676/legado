package io.legado.app.core.timeline.label

/**
 * 标签避让输入规格（不可变纯数据，纯 JVM）。
 *
 * 为什么归 core：标签摆在哪一侧、推移到哪一行，是给定锚点坐标、文案与画布尺寸后的纯
 * 几何判定；不接视图、不读时钟。锚点坐标一律 [Double] 像素入参。
 *
 * 〔口径〕
 * - [anchorX] / [anchorY] 为标签所指事件的锚点像素；允许越出画布，摆放时由避让器钳边。
 * - [text] 只做宽度估算，不做文案改写；空文案宽度按 0 计，仍参与避让。
 */
data class LabelSpec(
    /** 回查键，摆放结果与上层回查都用它；判重由避让器收口。 */
    val id: String,
    /** 锚点像素 x（数值入参）。 */
    val anchorX: Double,
    /** 锚点像素 y（数值入参）。 */
    val anchorY: Double,
    /** 标签文案；宽度估算按字符宽表折算。 */
    val text: String,
)

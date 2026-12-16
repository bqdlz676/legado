package io.legado.app.core.text.layout.layer

/**
 * 小字层种类：注音、着重号、专名线、校记、批语、夹注、圈点。
 *
 * 〔为什么 kind 只做标签与共存判据〕落位排序读 side/depth/order；kind 供策略层裁决互斥，
 * 以及上层回贴小字时辨认是哪一类注记，排序算法本身不按 kind 合并。
 */
enum class LayerKind {

    /** 注音：拼音 / 反切小字，常规挂字上。 */
    PHONETIC,

    /** 着重号：字下圆点或三角，标记强调字。 */
    EMPHASIS,

    /** 专名线：人名 / 地名 / 书名下划线。 */
    PROPER_NAME_LINE,

    /** 校记：异文校勘小字，与批语同级互斥择新。 */
    COLLATION_NOTE,

    /** 批语：读者 / 评家批点，与校记同级互斥择新。 */
    COMMENT,

    /** 夹注：双行小字夹注，随正文同行排。 */
    INTERLINEAR,

    /** 圈点：墨圈 / 圆点标记，与着重号互斥取着重号。 */
    CIRCLE_MARK,
}

/**
 * 层挂落方位：字上 / 字下 / 字左 / 字右。
 *
 * 〔为什么分侧〕不同侧沿各自轴向占空间，互不挤压；错开算法按侧分桶，桶间互不影响。
 */
enum class LayerSide {
    ABOVE,
    BELOW,
    LEFT,
    RIGHT,
}

/**
 * 一条小字层（输入描述，不可变）。
 *
 * [depth] 离字面距离，以字宽为倍数：0 表示贴字面，数值沿该侧向外。
 * [order] 同侧叠放序：数值越大优先级越高；厚度超限裁层时先裁 order 小者。
 * [thickness] 本层沿该侧占用厚度，字宽倍数；用于区间重叠检验与外推量算。
 * [stamp] 写入时序戳：数值越大越新；同级互斥「择新」时按它比新旧。
 */
data class OverlayLayer(
    val id: String,
    val kind: LayerKind,
    val side: LayerSide,
    val depth: Float,
    val order: Int,
    val thickness: Float,
    val stamp: Long = 0L,
)

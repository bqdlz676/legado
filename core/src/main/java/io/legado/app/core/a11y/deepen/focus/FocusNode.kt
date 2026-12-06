package io.legado.app.core.a11y.deepen.focus

/**
 * 候选焦点节点（不可变）：阅读序档位 + 视觉坐标 + 可聚焦标记，规划层据此生成焦点链。
 *
 * 为什么坐标用 Float：排版引擎给到的视觉位置是浮点偏移，纯计算层不做像素取整；
 * 非法坐标（NaN / 负值）在规划时兜底为 0，不抛异常、不回退默认节点。
 */
data class FocusNode(
    /** 节点唯一标识：焦点链回源与成环锚点都靠它；空白标识由规划层补默认序号。 */
    val id: String,
    /** 阅读序档位：标题层 0、正文层 1、辅助层 2；档位越小越先聚焦。 */
    val layer: Int,
    /** 视觉横坐标（距左，dp 等效）；NaN / 负坐标规划时兜底 0。 */
    val x: Float,
    /** 视觉纵坐标（距顶，dp 等效）；NaN / 负坐标规划时兜底 0。 */
    val y: Float,
    /** 是否可聚焦：禁用 / 不可见 / 装饰性节点置 false，整项跳过不进链。 */
    val focusable: Boolean,
    /** 朗读标签；空白标签由规划层补默认短名，不留空字。 */
    val label: String,
)

package io.legado.app.core.text.layout.assembly

import java.util.Locale

/**
 * 一页排版的总装输入。
 *
 * 为什么字段全给默认值：总装层被各内核并行填充，任一字段暂缺时不得抛异常，
 * 缺字段走空默认值，由下游阶段按空态兜底；本层不做输入合法性校验，校验归 QA 阶段。
 *
 * 为什么 style / pageSpec / notes / floats / figures 用松散结构而非强类型：
 * 兄弟包（style、figure、floatbox、footnote 等）模型各自独立演进，本总装层若直接引用
 * 其强类型，会被钉死在一次内核改型上；松散 Map / 列表只约定键位口径，类型随阶段自取。
 */
data class AssemblyInput(
    /** 正文文本；空串表示本页无正文。 */
    val text: String = "",
    /** 样式键值表（字号 / 行距 / 缩进等口径由样式阶段解释）；空表走阶段默认。 */
    val style: Map<String, Any> = emptyMap(),
    /** 版式键值表（页宽 / 页高 / 边距等口径由分页阶段解释）；空表走阶段默认。 */
    val pageSpec: Map<String, Any> = emptyMap(),
    /** 注文条目；键位口径由批注阶段解释。 */
    val notes: List<Map<String, Any>> = emptyList(),
    /** 浮动元素条目（题图 / 旁批位等）；键位口径由浮动阶段解释。 */
    val floats: List<Map<String, Any>> = emptyList(),
    /** 插图条目；键位口径由图版阶段解释。 */
    val figures: List<Map<String, Any>> = emptyList(),
    /** 语言环境；缺省取 JVM 默认，不抛。 */
    val locale: Locale = Locale.getDefault(),
)

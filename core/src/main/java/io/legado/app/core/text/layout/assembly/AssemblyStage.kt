package io.legado.app.core.text.layout.assembly

/**
 * 排版总装流水线的阶段枚举。
 *
 * 顺序即执行顺序（[declaredOrder]）：先量尺寸、再归类、断行、对齐、分页，
 * 随后挂注、摆版心家具，最后质检。阶段顺序错会让质检跑在分页之前，
 * 故顺序在此单点声明，装配器只认这份表，不在别处另排。
 */
enum class AssemblyStage {

    /** 度量：字号、行宽、字距等基础尺寸测算。 */
    MEASURE,

    /** 归类：把正文切成段 / 句 / 诗行 / 引文等语义块。 */
    CLASSIFY,

    /** 断行：按字符与规则把语义块切成行。 */
    BREAK,

    /** 对齐：行内字距 / 两端对齐调整。 */
    JUSTIFY,

    /** 分页：把行序列切成页。 */
    PAGINATE,

    /** 批注：把注文 / 锚点挂到对应行页。 */
    ANNOTATE,

    /** 家具：页眉页脚 / 边注 / 浮动图版等版心外构件。 */
    FURNITURE,

    /** 质检：寡行孤行、标点顶头、拥挤等问题巡检。 */
    QA;

    companion object {
        /** 枚举声明顺序即流水线顺序；装配器按此表逐段推进。 */
        val declaredOrder: List<AssemblyStage> = entries.toList()
    }
}

/**
 * 单个阶段的产出摘要。
 *
 * @property lineCount 本阶段产出行数；未产行记 0。
 * @property pageCount 本阶段产出页数；未产页记 0。
 * @property issueCount 本阶段报告问题数；无问题记 0。
 * @property skipped 本阶段执行时连带登记的下游跳过阶段；正常路径留空。
 * @property payload 本阶段向下游交接的松散键值表；键位口径见 [Assembler.Keys]。
 * @property message 可选备注（阶段名 / 说明），不参与统计。
 */
data class StageOutput(
    val lineCount: Int = 0,
    val pageCount: Int = 0,
    val issueCount: Int = 0,
    val skipped: List<AssemblyStage> = emptyList(),
    val payload: Map<String, Any> = emptyMap(),
    val message: String? = null,
)

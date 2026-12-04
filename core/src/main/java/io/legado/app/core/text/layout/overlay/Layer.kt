package io.legado.app.core.text.layout.overlay

/**
 * 叠放五层：正文 / 小字注 / 圈点 / 批语 / 印章。
 *
 * 〔层序口径〕后者压前者：枚举序号即层号，序号越大越在上层；顺序固定，不得按素材
 * 到达顺序临时排队。正文恒在最底，印章恒在最顶，中间三层由小字注 → 圈点 → 批语
 * 逐级抬升。
 */
enum class Layer {

    /** 正文：古籍原文，叠放基准层，恒在最底。 */
    BODY,

    /** 双行小字 / 夹注：紧贴正文的缩注，压在正文之上、圈点之下。 */
    SMALLNOTE,

    /** 旁圈点：人名地名线、着重圈点，贴字身落位。 */
    MARK,

    /** 朱笔批语：眉批 / 旁批，压在圈点之上。 */
    COMMENT,

    /** 印章：藏印 / 句读印，恒在最顶。 */
    SEAL,
}

/**
 * 层名解析结果：原值可识别时 [invalid] / [assumed] 均 false；
 * 无法识别时归到 [Layer.COMMENT] 并双标留痕。
 *
 * @property layer 归到的层；未知层兜底 COMMENT。
 * @property invalid 原值缺失或不在五层清单内。
 * @property assumed 层位为兜底推定，非素材原始标注。
 */
data class ResolvedLayer(
    val layer: Layer,
    val invalid: Boolean,
    val assumed: Boolean,
)

/**
 * 层号与层名解析：只做整数次序与名称映射，不参与几何。
 *
 * 〔为什么未知层归批语〕批语是五层里最接近「旁注」的位置：宁可把认不出的标注先当
 * 批语挂在中层留痕，交上层人工 / 后验校正，也不让它落到正文底下被压没。
 */
object ZOrder {

    /** 层号下限（正文）；上限为 [Layer.SEAL] 的序号。 */
    const val BODY_Z: Int = 0

    /**
     * 给整数层号：序号即层号，越大越在上。
     *
     * @param layer 已解析层。
     * @return 稳定整数层号，同层恒同号。
     */
    fun of(layer: Layer): Int = layer.ordinal

    /**
     * 按层名解析原始标注；空串 / null / 拼写不在清单内均走兜底。
     *
     * @param raw 素材原始层名（大小写、首尾空白不敏感）。
     * @return 解析结果；未知层归 [Layer.COMMENT]，标 [ResolvedLayer.invalid] 与
     *         [ResolvedLayer.assumed]。
     */
    fun resolve(raw: String?): ResolvedLayer {
        val name = raw?.trim()?.uppercase().orEmpty()
        return enumValues<Layer>().firstOrNull { it.name == name }
            ?.let { ResolvedLayer(it, invalid = false, assumed = false) }
            ?: ResolvedLayer(Layer.COMMENT, invalid = true, assumed = true)
    }
}

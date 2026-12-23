package io.legado.app.core.searchexpand.synonym

/**
 * 待扩展的一条词面（检索扩展包输入模型，纯 JVM 不可变值）。
 *
 * 〔分工边界〕本件只承载原始字段；繁简 / 异体折叠、同义词挂接、上限截断都在 [SynonymExpander]
 * 内完成，本类不做任何加工，便于上游按字典 / 历史逐条喂入后统一扩展。
 *
 * @param originalIndex 在原始序列中的下标；空白剔除 / 截断留痕都凭它回源，重排后不许丢
 * @param surface 词面（字 / 词）；`null`、纯半角 / 全角空白在扩展时剔入留痕、不占位
 * @param sourceTag 来源标记（如 `dict` / `history`）；仅随结果回传供上游回源，不参与归一比较
 */
data class SynonymTerm(
    val originalIndex: Int,
    val surface: String?,
    val sourceTag: String,
)

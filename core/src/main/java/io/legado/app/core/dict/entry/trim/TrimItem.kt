package io.legado.app.core.dict.entry.trim

/**
 * 释义裁剪包的原始义项输入（纯 JVM 不可变值）。
 *
 * 〔分工边界〕本件只承载单条释义的原始字段；句界截断、省略号补挂、首义项保留、
 * 空白剔除都在 [SenseTrimmer] 内完成，本类不做加工。
 *
 * @param originalIndex 在原始义项序列中的下标；空白剔除 / 截断留痕都凭它回源，重排后不许丢
 * @param text 释义正文；`null` 或全空白按空白条目剔除并留痕
 */
data class TrimItem(
    val originalIndex: Int,
    val text: String?,
)

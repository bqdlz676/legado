package io.legado.app.core.quotecanvas.type

/**
 * 字号夹紧器：只夹字号与行高，不改动每行字数。
 * 行高恒=夹紧后字号×1.5，保证字号与行高始终成比例、不会出现脱节。
 */
object TypeClamp {

    /**
     * 将规格字号夹紧到 [minSize, maxSize]，并重算行高。
     * 适用条件：外部反解出的字号可能越界（极端画布/极端字数），夹紧后回到可读区间。
     */
    fun apply(spec: TypeSpec, minSize: Float = 18f, maxSize: Float = 64f): TypeSpec {
        val size = spec.size.coerceIn(minSize, maxSize)
        // 行高跟随夹紧后字号重算：避免保留旧行高导致字号/行高比例失真。
        return spec.copy(size = size, lineHeight = size * 1.5f)
    }
}

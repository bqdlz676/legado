package io.legado.app.core.text.layout.glyphrun

/**
 * 指令字符分类：正文 / 注文 / 标点 / 空白 / 占位。
 *
 * 为什么分五档：绘制层照着指令画，字号与字形走哪一档由 kind 决定；
 * 空白不画字形只占宽，占位画框不画字，两类不能混进正文字数与占比。
 */
enum class GlyphKind {
    BODY, NOTE, PUNCT, SPACE, PLACEHOLDER
}

/**
 * 单个逐字绘制指令（不可变）。
 *
 * @property ordinal 在本行原文中的序号（0 起）；越界回查原文、预留区间定位都用它。
 * @property char 原文对应字符（UTF-16 单元，代理对拆两个单元，不在这里成组）。
 * @property x 左缘取整后的横座标（px）；浮点累积宽在构建层取整，指令流只留整数座标。
 * @property y 基线取整后的纵座标（px）。
 * @property fontSize 该字字号（px）；注文可与正文不同字号。
 * @property kind 字符分类，决定绘制档位与计数归哪一桶。
 */
data class GlyphRun(
    val ordinal: Int,
    val char: Char,
    val x: Int,
    val y: Int,
    val fontSize: Float,
    val kind: GlyphKind,
)

/**
 * 一行的逐字指令流：装配后只读。
 *
 * 〔口径〕
 *  - 总字数 = 指令条数；占位 / 空白同样各占一条，字数守恒按条数对原文长度。
 *  - 按 kind 计数只数本流内指令，不去重、不合并相邻同档。
 *  - 入参列表经防御性拷贝：外部随后改动原列表，不回流到本流。
 */
class GlyphRunList private constructor(source: List<GlyphRun>) {

    private val entries: List<GlyphRun> = source.toList()

    /** 指令总数（守恒后口径：等于本行原文字数）。 */
    val size: Int get() = entries.size

    /** 空指令流判定；空行产物为真。 */
    val isEmpty: Boolean get() = entries.isEmpty()

    /** 按下标取指令；越界由 List 抛 IndexOutOfBoundsException，不造静默兜底。 */
    operator fun get(index: Int): GlyphRun = entries[index]

    /** 只读快照视图；返回拷贝，调用方改快照不影响内部。 */
    fun entries(): List<GlyphRun> = entries.toList()

    /** 单档计数；未出现的档记 0。 */
    fun countOf(kind: GlyphKind): Int = entries.count { it.kind == kind }

    /** 各 kind 指令数；五档键齐全，未出现的档记 0，供统计层直接取比值。 */
    fun countByKind(): Map<GlyphKind, Int> {
        val out = LinkedHashMap<GlyphKind, Int>()
        for (kind in GlyphKind.entries) out[kind] = 0
        for (run in entries) out[run.kind] = out[run.kind]!! + 1
        return out
    }

    /** 顺序遍历，供绘制层逐条消费。 */
    fun forEach(action: (GlyphRun) -> Unit) = entries.forEach(action)

    override fun equals(other: Any?): Boolean =
        other is GlyphRunList && other.entries == entries

    override fun hashCode(): Int = entries.hashCode()

    override fun toString(): String = "GlyphRunList(size=$size)"

    companion object {
        /** 由指令序列装配；入参被拷贝，后续改动不回流。 */
        fun of(runs: List<GlyphRun>): GlyphRunList = GlyphRunList(runs)

        /** 空指令流（空行产物）。 */
        val EMPTY: GlyphRunList = GlyphRunList(emptyList())
    }
}

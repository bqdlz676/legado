package io.legado.app.core.text.layout.reflow

/**
 * 单测夹具：可显式注入段行数、段首页/页内行号、段内行号换算的版式表。
 *
 * 为什么不直接造真实分页器：本层只消费 [ReflowLayoutModel] 四件事实，夹具把每段事实
 * 钉死，断言口径可逐句回源；真实排版产物的接线由上层单测另验。
 */
internal class FakeLayout(
    private val perPage: Int,
    private val lines: List<Int>,
    private val startPage: Map<Int, Int>,
    private val startLine: Map<Int, Int>,
    private val lineOf: (paragraphIndex: Int, charOffset: Int) -> Int,
) : ReflowLayoutModel {

    override fun paragraphCount(): Int = lines.size

    override fun paragraphLines(paragraphIndex: Int): Int = lines.getOrElse(paragraphIndex) { 0 }

    override fun linesPerPage(): Int = perPage

    override fun paragraphStartPage(paragraphIndex: Int): Int = startPage[paragraphIndex] ?: -1

    override fun paragraphStartLineInPage(paragraphIndex: Int): Int = startLine[paragraphIndex] ?: -1

    override fun lineInParagraph(paragraphIndex: Int, charOffset: Int): Int =
        lineOf(paragraphIndex, charOffset)

    companion object {
        /** 按段行数累计推算段首页/页内行号；段内行号换算由 [lineOf] 注入。 */
        fun computed(
            perPage: Int,
            lines: List<Int>,
            lineOf: (paragraphIndex: Int, charOffset: Int) -> Int,
        ): FakeLayout {
            var before = 0
            val startPage = mutableMapOf<Int, Int>()
            val startLine = mutableMapOf<Int, Int>()
            lines.forEachIndexed { index, _ ->
                startPage[index] = before / perPage
                startLine[index] = before % perPage
                before += lines[index]
            }
            return FakeLayout(perPage, lines, startPage, startLine, lineOf)
        }
    }
}

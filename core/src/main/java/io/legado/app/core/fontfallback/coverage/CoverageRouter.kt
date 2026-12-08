package io.legado.app.core.fontfallback.coverage

import io.legado.app.core.fontfallback.chain.FontCandidate

// 覆盖路由：按覆盖率从高到低排出候选字体名；零覆盖候选保留在末尾但不丢弃，保证链不缩水。
object CoverageRouter {

    fun route(chain: List<FontCandidate>, text: String): List<String> {
        // 携带原始下标作为并列时的稳定排序键：同覆盖率保持链内先后顺序。
        return chain
            .mapIndexed { index, font -> index to font }
            .sortedWith(
                compareByDescending<Pair<Int, FontCandidate>> {
                    CoverageScore.score(it.second, text)
                }.thenBy { it.first }
            )
            .map { it.second.name } // 全量映射，零覆盖字体仍保留在结果末尾
    }
}

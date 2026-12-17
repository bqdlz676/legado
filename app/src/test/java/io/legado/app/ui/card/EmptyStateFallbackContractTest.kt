package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 空态卡回落链 · 源码文本级契约断言（纯 JVM，非行为级）。
 *
 * 说明：EmptyStateCard 是 Compose 组件，没有可直接执行的纯函数；本测试不拉起 Compose 运行时，
 * 只读 main 源码文本做条款级回证。下列断言全部是源码文本级，不验证组件运行时的渲染行为，
 * 也不替代后续真机或 Compose 场景验收。
 *
 * 回源锚点（BASE 逐字核对）：
 *  - EmptyStateCard.kt：推荐词经 resolveEmptyRecommendations(recommendations) 接入；
 *    副文案缺省走 `detailText ?:` 兜底句；离线册数句经 offlineBookCountText 由宿主注入装配。
 *  - EmptyStateData.kt：候选清洗后为空回落 fallbackSearchGuides 三行引导语；非空取前三行；
 *    上限常量 EMPTY_RECOMMENDATION_LIMIT 固定为 3。
 */
class EmptyStateFallbackContractTest {

    private val emptyCardFile: File by lazy {
        File(sourceRoot, "io/legado/app/ui/card/EmptyStateCard.kt")
    }
    private val emptyStateDataFile: File by lazy {
        File(sourceRoot, "io/legado/app/ui/components/EmptyStateData.kt")
    }

    private val cardCodeLines: List<String> by lazy { codeLines(emptyCardFile) }
    private val dataCodeLines: List<String> by lazy { codeLines(emptyStateDataFile) }

    // ─────────────────────────── ① 空表回落三行文本存在且顺序固定 ───────────────────────────

    @Test
    fun `空候选回落三行引导语 顺序固定 与源码逐字一致`() {
        val guides = fallbackGuides()
        assertEquals(
            listOf(
                "去搜索页换个书名",
                "按作者或朝代再找",
                "清空筛选查看全部",
            ),
            guides,
        )
    }

    // ─────────────────────────── ② 回落链存在 前三行截断上限仍生效 ───────────────────────────

    @Test
    fun `空表回落链与前三行截断上限并存`() {
        val dataText = dataCodeLines.joinToString("\n")
        assertTrue(
            "清洗后为空必须回落 fallbackSearchGuides",
            dataText.contains("cleaned.isEmpty()") && dataText.contains("fallbackSearchGuides"),
        )
        assertTrue(
            "非空候选仍按上限取前三行",
            dataText.contains("cleaned.take(EMPTY_RECOMMENDATION_LIMIT)"),
        )
        assertTrue(
            "推荐词上限常量固定为三行",
            dataText.contains("EMPTY_RECOMMENDATION_LIMIT: Int = 3"),
        )
        val cardText = cardCodeLines.joinToString("\n")
        assertTrue(
            "卡片推荐词必须经解析器接入回落链",
            cardText.contains("resolveEmptyRecommendations(recommendations)"),
        )
    }

    // ─────────────────────────── ③ 占位句只走 detailText 问号缺省位兜底 ───────────────────────────

    @Test
    fun `副文案兜底句只在 detailText 问号缺省位出现`() {
        val detailTextFallbackLines = cardCodeLines.filter { it.contains("detailText ?:") }
        assertTrue(
            "卡片必须存在 detailText 问号缺省兜底形态",
            detailTextFallbackLines.isNotEmpty(),
        )
        assertTrue(
            "问号缺省位兜底句为未找到引导语 逐字一致",
            detailTextFallbackLines.any {
                it.contains("\"没有找到相关内容，换个说法试试\"")
            },
        )
        assertFalse(
            "卡片不得把离线册数句写死成裸文本 册数须经装配函数注入",
            cardCodeLines.any { it.contains("text = \"本地已有") },
        )
    }

    /** 从解析器源码中按出现顺序抽出 fallbackSearchGuides 三行字面量。 */
    private fun fallbackGuides(): List<String> {
        val lines = dataCodeLines
        val start = lines.indexOfFirst { it.contains("private val fallbackSearchGuides") }
        assertTrue("源码必须存在 fallbackSearchGuides 兜底列表", start >= 0)
        val slice = lines.subList(start + 1, lines.size)
        val end = slice.indexOfFirst { it.trim() == ")" }
        val body = if (end >= 0) slice.subList(0, end) else slice
        return body.flatMap { line ->
            Regex("\"([^\"]*)\"").findAll(line).map { match -> match.groupValues[1] }
        }
    }

    /** 抽取可执行代码行：剥掉 KDoc 星号行、双斜杠注释行与行尾注释，避免注释文案污染文本断言。 */
    private fun codeLines(file: File): List<String> =
        file.readText().lines()
            .filterNot {
                it.trimStart().startsWith("*") ||
                    it.trimStart().startsWith("//") ||
                    it.trimStart().startsWith("/*")
            }
            .map { it.substringBefore("//") }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}

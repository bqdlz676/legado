package io.legado.app.ui.config.preview

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 搜索与推荐域入口接线收口断言：两个预览入口必须落在既有设置分区文件上，
 * 桥接持有 core Host 并经 `accept` 调用，面板槽位与目标枚举一一对应；
 * 字符串键在资源文件内有定义。本仓单测 classpath 不挂 kotlin-reflect，
 * 按仓内既有口径（见 Patch142WiringContractTest）走源码文本断言。
 */
class SearchEntryWiringContractTest {

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .firstOrNull { it.isDirectory } ?: File("app/src/main/java")
    }

    private fun source(rel: String): String = File(sourceRoot, rel).readText()

    /** 剥离 KDoc / 注释行，避免文档面提到类型名造成恒真。 */
    private fun codeLines(src: String): List<String> =
        src.lines().filterNot {
            it.trimStart().startsWith("//") || it.trimStart().startsWith("*")
        }

    @Test
    fun `other section registers recall and facet rows dispatching to their sheets`() {
        val lines = codeLines(
            source("io/legado/app/ui/config/sections/OtherSection.kt"),
        )
        assertTrue("导入 RecallPreviewSheet", lines.any { it.contains("import io.legado.app.ui.config.preview.RecallPreviewSheet") })
        assertTrue("导入 FacetPreviewSheet", lines.any { it.contains("import io.legado.app.ui.config.preview.FacetPreviewSheet") })
        assertTrue("召回行登记 Recall 目标", lines.any { it.contains("previewTarget = PreviewTarget.Recall") })
        assertTrue("分面行登记 Facet 目标", lines.any { it.contains("previewTarget = PreviewTarget.Facet") })
        assertTrue("召回分发指向 RecallPreviewSheet", lines.any { it.contains("PreviewTarget.Recall -> RecallPreviewSheet(") })
        assertTrue("分面分发指向 FacetPreviewSheet", lines.any { it.contains("PreviewTarget.Facet -> FacetPreviewSheet(") })
        assertTrue("目标枚举含 Recall", lines.any { it.trim() == "Recall," })
        assertTrue("目标枚举含 Facet", lines.any { it.trim() == "Facet," })
    }

    @Test
    fun `recall bridge constructs core host and dispatches accept events`() {
        val lines = codeLines(
            source("io/legado/app/ui/config/preview/RecallPreviewBridge.kt"),
        )
        assertTrue("桥接持有 core SearchrecallHost", lines.any { it.contains("SearchrecallHost") })
        assertTrue("默认构造起 core Host", lines.any { it.contains("SearchrecallHost(") })
        assertTrue("事件经 host.accept 投递", lines.any { it.contains("host.accept(") })
    }

    @Test
    fun `facet bridge constructs core host and dispatches accept events`() {
        val lines = codeLines(
            source("io/legado/app/ui/config/preview/FacetPreviewBridge.kt"),
        )
        assertTrue("桥接持有 core SearchfacetHost", lines.any { it.contains("SearchfacetHost") })
        assertTrue("默认构造起 core Host", lines.any { it.contains("SearchfacetHost(") })
        assertTrue("事件经 host.accept 投递", lines.any { it.contains("host.accept(") })
    }

    @Test
    fun `sheets instantiate bridges and call submit and reset`() {
        val lines = codeLines(
            source("io/legado/app/ui/config/preview/SearchPreviewSheets.kt"),
        )
        assertTrue("召回面板起 RecallPreviewBridge", lines.any { it.contains("RecallPreviewBridge()") })
        assertTrue("分面面板起 FacetPreviewBridge", lines.any { it.contains("FacetPreviewBridge()") })
        assertTrue("面板回桥 submit", lines.any { it.contains(".submit(") })
        assertTrue("面板回桥 reset", lines.any { it.contains(".reset()") })
    }

    @Test
    fun `new string keys are defined in resources`() {
        val resCandidates = sequenceOf(
            File("src/main/res/values/strings.xml"),
            File("app/src/main/res/values/strings.xml"),
        ).firstOrNull { it.isFile }
        val res = resCandidates?.readText() ?: ""
        val keys = listOf(
            "recall_preview_title", "recall_preview_summary",
            "recall_action_rank", "recall_action_sample", "recall_action_reset",
            "recall_label_ranking", "recall_label_score", "recall_label_sources",
            "recall_hint_draft", "recall_empty_draft", "recall_rule_legend",
            "facet_preview_title", "facet_preview_summary",
            "facet_action_compile", "facet_action_sample", "facet_action_reset",
            "facet_label_sources", "facet_label_categories", "facet_label_years",
            "facet_hint_draft", "facet_empty_draft", "facet_rule_legend",
            "search_preview_label_stage", "search_preview_label_mark",
            "search_preview_label_reason", "search_preview_label_stats",
        )
        keys.forEach { key ->
            assertTrue("字符串键 $key 已定义", res.contains("<string name=\"$key\">"))
        }
    }
}

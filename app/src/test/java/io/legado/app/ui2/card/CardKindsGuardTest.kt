package io.legado.app.ui2.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 切片-25「卡片设计规格（12 类）」防回归守卫。
 *
 * 为什么存在：规格 12 类卡片与空态三变体必须各有实现承接。本测在运行时从 docs 切片解析
 * 类型全集，再到 `app/src/main/java/io/legado/app/ui/card` 下按 KDoc 里的规格章节引文
 * （`切片-25「一、…十二、…」`）回锚实现；规格改类 / 加变体后本测必须跟着红。
 *
 * 锚定方式：按内容引文回锚，不按文件名——仓内存在文件名与符号错位的历史包袱（详见交付报告
 * 偏差条目），靠文件名匹配会误红。
 */
class CardKindsGuardTest {

    private val repoRoot: File = resolveRepoRoot()
    private val specMd: File = File(repoRoot, "docs/落文-规格切片/切片-25-卡片设计规格.md")
    private val cardDir: File = resolveCardDir(repoRoot)
    private val emptyStateCard: File = File(cardDir, "EmptyStateCard.kt")

    /** 规格章节：序号（一..十二）→ 标题原文。 */
    private val specSections: Map<String, String> = parseSpecSections(specMd)

    /** 空状态三变体规格 token：empty / notFound / offline。 */
    private val specVariants: List<String> = parseSpecVariants(specMd)

    /** 实现文件回锚到的规格序号 → 引用它的文件名列表。 */
    private val implBySection: Map<String, List<String>> = scanImplCitations(cardDir)

    /** 空态变体 token → 实现枚举项名（EmptyKind）。 */
    private val variantToEntry: Map<String, String> = mapOf(
        "empty" to "EmptyShelf",
        "notFound" to "NotFound",
        "offline" to "Offline",
    )

    @Test
    fun `规格解析出十二类卡片且每类都有实现承接`() {
        // 元断言：规格章节非空，避免规格路径漂移 / 正则失效后测试空壳通过。
        assertTrue("切片-25 未解析出任何卡片章节", specSections.isNotEmpty())

        // 规格明确写「卡片总类：12 类」；实现承接序号集合必须与规格序号集合逐一对齐。
        assertEquals("规格卡片类型数与实现承接数不一致", specSections.keys, implBySection.keys)

        val missing = specSections.keys - implBySection.keys
        assertTrue("规格章节缺实现承接: $missing", missing.isEmpty())

        val unknown = implBySection.keys - specSections.keys
        assertTrue("实现引用了规格外章节序号: $unknown", unknown.isEmpty())
    }

    @Test
    fun `实现卡片目录可扫描且每类至少一个组件文件`() {
        assertTrue("卡片实现目录不可读: ${cardDir.path}", cardDir.isDirectory)
        val hostFiles = implBySection.values.flatten().toSet()
        assertTrue("未扫描到任何规格卡片实现文件", hostFiles.isNotEmpty())
        implBySection.forEach { (section, files) ->
            assertTrue("章节 $section 没有实现文件: $files", files.isNotEmpty())
        }
    }

    @Test
    fun `空状态三变体在 EmptyKind 枚举中各有对应项`() {
        assertTrue("空态规格变体未解析出来", specVariants.isNotEmpty())
        assertEquals(3, specVariants.size)

        val enumEntries = parseEmptyKindEntries(emptyStateCard)
        assertTrue("EmptyKind 枚举未解析到条目: $enumEntries", enumEntries.isNotEmpty())

        specVariants.forEach { token ->
            val expectedEntry = variantToEntry[token]
            assertTrue("规格变体 $token 缺映射枚举项", expectedEntry != null)
            assertTrue(
                "EmptyKind 缺少 $token 对应的 $expectedEntry，现有条目: $enumEntries",
                enumEntries.contains(expectedEntry),
            )
        }
    }

    /** 解析 `## 一、标题` … `## 十二、标题`，序号保留中文数字原文。 */
    private fun parseSpecSections(md: File): Map<String, String> {
        val text = md.readText()
        return Regex("^## (十[一二]?|[一二三四五六七八九十])、(.+)$", RegexOption.MULTILINE)
            .findAll(text)
            .associate { it.groupValues[1] to it.groupValues[2].trim() }
    }

    /** 解析十一章内 `- `empty`` / `- `notFound`` / `- `offline`` 三个变体 token。 */
    private fun parseSpecVariants(md: File): List<String> =
        Regex("- `(empty|notFound|offline)`")
            .findAll(md.readText())
            .map { it.groupValues[1] }
            .distinct()
            .toList()

    /** 扫描卡片目录所有 .kt，按 `切片-25「序号、…」` 引文回锚章节。 */
    private fun scanImplCitations(dir: File): Map<String, List<String>> {
        if (!dir.isDirectory) return emptyMap()
        val result = linkedMapOf<String, MutableList<String>>()
        dir.listFiles { f -> f.isFile && f.name.endsWith(".kt") }?.forEach { file ->
            val text = file.readText()
            Regex("切片-25[「 ]?(十[一二]?|[一二三四五六七八九十])、?")
                .findAll(text)
                .map { it.groupValues[1] }
                .distinct()
                .forEach { section ->
                    result.getOrPut(section) { mutableListOf() }.add(file.name)
                }
        }
        return result.mapValues { it.value.distinct() }
    }

    /** 解析 `enum class EmptyKind { EmptyShelf, NotFound, Offline }` 的枚举项名。 */
    private fun parseEmptyKindEntries(file: File): Set<String> {
        if (!file.isFile) return emptySet()
        val match = Regex("enum class EmptyKind\\s*\\{([^}]*)}").find(file.readText()) ?: return emptySet()
        return match.groupValues[1]
            .split(",")
            .map { it.trim().substringBefore("//").trim() }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    private fun resolveRepoRoot(): File {
        // canonicalFile：Gradle 单测工作目录是模块目录 app/，File(".").absoluteFile 带 /. 尾缀，parentFile 会回到 app 而不是仓库根
        var dir = File(".").canonicalFile
        repeat(6) {
            if (File(dir, "docs/落文-规格切片").isDirectory) return dir
            if (File(dir, "app/src/main/java/io/legado/app/ui/card").isDirectory) return dir
            if (File(dir, "src/main/java/io/legado/app/ui/card").isDirectory) return dir.parentFile?.canonicalFile ?: dir
            dir = dir.parentFile ?: return dir
        }
        return File(".")
    }

    private fun resolveCardDir(root: File): File = when {
        File(root, "app/src/main/java/io/legado/app/ui/card").isDirectory ->
            File(root, "app/src/main/java/io/legado/app/ui/card")
        File(root, "src/main/java/io/legado/app/ui/card").isDirectory ->
            File(root, "src/main/java/io/legado/app/ui/card")
        else -> File(root, "app/src/main/java/io/legado/app/ui/card")
    }
}

package io.legado.app.data.dao

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 高亮规则 DAO 的作用域、替换与排序契约守卫（源码静态闸门）。
 *
 * 守的边界：书名 / 来源为空时不能匹配所有作用域规则（字段非空且 instr 命中）；恢复规则在事务内整体替换一套；
 * 位置相同时按 sortOrder、id 双键稳定排序，避免同序规则随插入顺序漂移。
 */
class HighlightRuleDaoContractTest {

    @Test
    fun `empty book fields cannot match every scoped rule`() {
        val source = projectFile(
            "src/main/java/io/legado/app/data/dao/HighlightRuleDao.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(source.contains("(:name != '' AND instr(scope, :name) > 0)"))
        assertTrue(source.contains("(:origin != '' AND instr(scope, :origin) > 0)"))
    }

    @Test
    fun `restored rules replace one complete rule set`() {
        val source = projectFile(
            "src/main/java/io/legado/app/data/dao/HighlightRuleDao.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(source.contains("@Transaction"))
        assertTrue(source.contains("fun replaceAll(rules: List<HighlightRule>)"))
        assertTrue(source.contains("deleteAll()"))
    }

    @Test
    fun `reader uses stable order when positions match`() {
        val source = projectFile(
            "src/main/java/io/legado/app/data/dao/HighlightRuleDao.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val query = source.substringBefore("fun findEnabledByBook")
            .substringAfterLast("@Query(")

        assertTrue(query.contains("ORDER BY sortOrder ASC, id ASC"))
    }

    private fun projectFile(pathInApp: String): File =
        sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .first(File::isFile)
}

package io.legado.app.data.dao

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 规则订阅追加排序的契约守卫（DAO + Activity 源码静态闸门）。
 *
 * 守的边界：新订阅排在当前最高 customOrder 之后——库内取 MAX(customOrder)、空表回 0，应用层 +1；
 * 不靠 limit 截断取序，避免并列或删除后序号冲突。
 */
class RuleSubOrderContractTest {

    @Test
    fun `new subscriptions append after the highest order`() {
        val dao = projectFile(
            "src/main/java/io/legado/app/data/dao/RuleSubDao.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val activity = projectFile(
            "src/main/java/io/legado/app/ui/rss/subscription/RuleSubActivity.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(dao.contains("SELECT COALESCE(MAX(customOrder), 0) FROM ruleSubs"))
        assertFalse(dao.contains("order by customOrder limit"))
        assertTrue(activity.contains("appDb.ruleSubDao.maxOrder + 1"))
    }

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp")).first { it.isFile }
}

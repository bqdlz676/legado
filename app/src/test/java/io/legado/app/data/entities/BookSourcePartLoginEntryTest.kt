package io.legado.app.data.entities

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书源分片登录入口判定与库版本迁移契约守卫（源码静态闸门）。
 *
 * 守的边界：登录入口覆盖 JS 表单源——mainJs 非空且 loginUi 去空白后既非空也非 `[]`；
 * 该视图改动对应一次显式迁移（版本 ≥ 95，AutoMigration 94→95），不靠静默改库。
 */
class BookSourcePartLoginEntryTest {

    private val partSource =
        File("src/main/java/io/legado/app/data/entities/BookSourcePart.kt").readText()
    private val normalizedPartSource = partSource.replace(Regex("\\s+"), " ")
    private val databaseSource =
        File("src/main/java/io/legado/app/data/AppDatabase.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

    @Test
    fun `login entry covers js form sources`() {
        assertTrue(
            normalizedPartSource.contains(
                "or (mainJs is not null and trim(mainJs) <> '' " +
                    "and loginUi is not null " +
                    "and replace(replace(replace(replace(loginUi, ' ', ''), char(9), ''), char(10), ''), char(13), '') " +
                    "not in ('', '[]'))) hasLoginUrl"
            )
        )
    }

    @Test
    fun `database view change has migration`() {
        val databaseVersion = Regex("""version = (\d+)""")
            .find(databaseSource)
            ?.groupValues
            ?.get(1)
            ?.toInt()
        assertTrue(requireNotNull(databaseVersion) { "数据库版本号应解析为整数" } >= 95)
        assertTrue(databaseSource.contains("AutoMigration(from = 94, to = 95)"))
    }
}

package io.legado.app.data.dao

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RssSourceDaoGroupFilterContractTest {

    private val daoSource by lazy {
        normalizedSource("src/main/java/io/legado/app/data/dao/RssSourceDao.kt")
    }

    private val activitySource by lazy {
        normalizedSource(
            "src/main/java/io/legado/app/ui/rss/source/manage/RssSourceActivity.kt"
        )
    }

    private val legacySubscriptionFragment: File? by lazy {
        listOf(
            File("src/main/java/io/legado/app/ui/main/rss/RssFragment.kt"),
            File("app/src/main/java/io/legado/app/ui/main/rss/RssFragment.kt"),
        ).firstOrNull { it.isFile }
    }

    private val groupQuery by lazy {
        queryBefore("fun flowGroupSearch(sourceGroup: String)")
    }

    private val enabledGroupQuery by lazy {
        queryBefore("fun flowEnabledByGroup(sourceGroup: String)")
    }

    private val groupFilter by lazy {
        val start = daoSource.indexOf("private const val RSS_SOURCE_GROUP_FILTER")
        val end = daoSource.indexOf("@Dao", start)
        require(start >= 0 && end > start)
        daoSource.substring(start, end)
    }

    @Test
    fun `rss group filters match complete normalized members`() {
        listOf(groupQuery, enabledGroupQuery).forEach { query ->
            assertTrue(query.contains("rssSources AS t2"))
            assertTrue(query.contains("+ RSS_SOURCE_GROUP_FILTER +"))
            assertFalse(query.contains("sourceGroup like", ignoreCase = true))
        }
        assertTrue(enabledGroupQuery.contains("t2.enabled = 1"))

        assertTrue(groupFilter.contains("trim(:sourceGroup, \$GROUP_TRIM_CHARACTERS) <> ''"))
        assertTrue(
            groupFilter.contains("with recursive rss_source_groups(group_name, rest) as (")
        )
        assertTrue(
            groupFilter.contains(
                "replace(replace(replace(coalesce(t2.sourceGroup, ''), ';', ','), " +
                    "'\uFF0C', ','), '\uFF1B', ',') || ','"
            )
        )
        assertTrue(
            groupFilter.contains(
                "trim(substr(rest, 1, instr(rest, ',') - 1), \$GROUP_TRIM_CHARACTERS)"
            )
        )
        assertTrue(groupFilter.contains("where rest <> ''"))
        assertTrue(
            groupFilter.contains(
                "group_name = trim(:sourceGroup, \$GROUP_TRIM_CHARACTERS)"
            )
        )
        assertFalse(groupFilter.contains(" like ", ignoreCase = true))

        // 源管理宿主：group: 前缀剥离后直查分组源流，不拼 like 通配。
        assertTrue(activitySource.contains("searchKey.startsWith(\"group:\")"))
        assertTrue(activitySource.contains("flowGroupSearch(searchKey.substringAfter(\"group:\"))"))
        assertFalse(activitySource.contains("flowGroupSearch(\"%"))
        // 缺口（见报告）：新 Compose 壳未提供可点的分组条目，旧「点分组把 group:标题 回写搜索框」
        // 的交互（searchView.setQuery）暂无承接件。

        // 订阅宿主旧 RssFragment 已随 D2 死壳批次删除：启用分组源流 flowEnabledByGroup 的
        // 调用侧接线待 Compose 订阅宿主回填；DAO 侧 SQL 契约由 enabledGroupQuery 继续钉住，
        // 此处只守「旧壳不得残留回潮」。
        assertTrue(legacySubscriptionFragment == null)
    }

    private fun queryBefore(functionMarker: String): String {
        val end = daoSource.indexOf(functionMarker)
        val start = daoSource.lastIndexOf("@Query(", end)
        require(start >= 0 && end > start)
        return daoSource.substring(start, end)
    }

    private fun normalizedSource(pathInApp: String): String {
        return projectFile(pathInApp)
            .readText()
            .replace("\r\n", "\n")
            .replace(Regex("\\s+"), " ")
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}

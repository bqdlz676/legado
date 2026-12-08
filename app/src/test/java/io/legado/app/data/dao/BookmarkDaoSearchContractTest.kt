package io.legado.app.data.dao

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * 书签搜索谓词的作用域契约守卫（DAO 源码静态闸门）。
 *
 * 守的边界：章节名 / 正文关键词匹配必须同时受 bookName + bookAuthor 双条件约束，不能跨书命中；
 * 结果按 chapterIndex 排序；该作用域谓词在查询内出现两处（流式与普通查询各一）。
 */
class BookmarkDaoSearchContractTest {

    private val source by lazy {
        projectFile("src/main/java/io/legado/app/data/dao/BookmarkDao.kt")
            .readText()
            .replace("\r\n", "\n")
    }

    @Test
    fun `search predicates keep content matches within the selected book`() {
        val normalized = source.replace(Regex("\\s+"), " ")
        val scopedPredicate =
            "where bookName = :bookName and bookAuthor = :bookAuthor " +
                "and ( chapterName like '%'||:key||'%' " +
                "or content like '%'||:key||'%' ) order by chapterIndex"

        assertEquals(2, normalized.countOccurrences(scopedPredicate))
    }

    private fun String.countOccurrences(value: String): Int {
        var count = 0
        var index = indexOf(value)
        while (index >= 0) {
            count++
            index = indexOf(value, index + value.length)
        }
        return count
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}

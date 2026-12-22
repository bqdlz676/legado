package io.legado.app.ui.book.group

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BookGroupCreationLimitContractTest {

    @Test
    fun `only 63 positive group ids can be created`() {
        val daoSource = projectFile("src/main/java/io/legado/app/data/dao/BookGroupDao.kt")
            .readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val manageSource = projectFile(
            "src/main/java/io/legado/app/ui/book/group/GroupManageDialog.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val editSource = projectFile(
            "src/main/java/io/legado/app/ui/book/group/GroupEditDialog.kt"
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        assertTrue(
            daoSource.contains(
                "select count(*) < 63 from book_groups where groupId > 0"
            )
        )
        // 上限提示已资源化：两个对话框均引 R.string.group_limit_reached，文案在 strings.xml 收口
        assertTrue(manageSource.contains("R.string.group_limit_reached"))
        assertTrue(
            editSource.contains("bookGroup == null && !appDb.bookGroupDao.canAddGroup")
        )
        assertTrue(editSource.contains("R.string.group_limit_reached"))
    }

    private fun projectFile(pathInApp: String): File =
        listOf(File(pathInApp), File("app/$pathInApp")).first { it.isFile }
}

package io.legado.app.data.entities

import io.legado.app.utils.GSON
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 阅读记录展示元数据的身份保留契约守卫。
 *
 * 守的边界：旧 JSON 与空白作者保留原身份——展示作者取 resolvedAuthor、原始 author 留空、编辑时间戳为 0；
 * 恢复旧备份不能撤销已落库的改名 / 改作者，也不能把本地累计时长重复叠加。
 */
class ReadRecordMetadataTest {
    @Test fun oldJsonAndBlankAuthorsKeepTheirOriginalIdentity() {
        val old = GSON.fromJson("""{"deviceId":"phone","bookName":"Old","author":"","readTime":100,"resolvedAuthor":"A"}""", ReadRecord::class.java)
        val display = old.withDisplayMetadata()
        assertEquals("Old", display.displayBookName)
        assertEquals("A", display.displayAuthor)
        assertEquals("", display.author)
        assertEquals(0L, display.metadataEditedAt)
    }

    @Test fun restoringOldBackupsCannotUndoAnEditOrDoubleTheLocalDuration() {
        val original = ReadRecord(deviceId = "phone", bookName = "Old", author = "A", readTime = 100, lastRead = 10)
        val edited = original.copy(displayBookName = "New", displayAuthor = "", metadataEditedAt = 20)
        val restored = mergeRestoredReadRecord(mergeRestoredReadRecord(edited, original, true), original, true)
        assertEquals(edited, restored)
        val newBackup = GSON.fromJson(GSON.toJson(edited), ReadRecord::class.java)
        assertEquals(edited, newBackup)
        val updated = mergeRestoredReadRecord(original, newBackup, true)
        assertEquals("New", updated.displayBookName)
        assertEquals("", updated.displayAuthor)
        assertEquals("Old", updated.bookName)
        assertEquals("A", updated.author)
        assertEquals(100L, updated.readTime)
    }
}

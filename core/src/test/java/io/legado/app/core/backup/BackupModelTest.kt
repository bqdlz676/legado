package io.legado.app.core.backup

import io.legado.app.core.backup.model.BackupCategory
import io.legado.app.core.backup.model.BackupEntry
import io.legado.app.core.backup.model.BackupManifest
import io.legado.app.core.backup.model.BackupPlan
import io.legado.app.core.backup.model.categoryOf
import io.legado.app.core.backup.model.crc32
import io.legado.app.core.backup.model.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * model 包单测：类别判定、清单统计、CRC-32 自实现与条目校验、计划体积估算。
 *
 * 纯 JVM，只用 org.junit；每条用例标注「改坏哪条生产规则会让它红」。
 */
class BackupModelTest {

    /** 夹具快捷构造条目。 */
    private fun entry(path: String, size: Long, crc: Long, category: BackupCategory) =
        BackupEntry(path = path, sizeBytes = size, crc32 = crc, category = category)

    // —— 类别判定：前缀规则 ——

    @Test
    fun `books 前缀判定为 Books`() {
        assertEquals(BackupCategory.Books, categoryOf("books/三体.json"))
    }

    @Test
    fun `progress 前缀判定为 Progress`() {
        assertEquals(BackupCategory.Progress, categoryOf("progress/1001"))
    }

    @Test
    fun `marks 前缀判定为 Marks`() {
        assertEquals(BackupCategory.Marks, categoryOf("marks/chapter-3"))
    }

    @Test
    fun `settings 前缀判定为 Settings`() {
        assertEquals(BackupCategory.Settings, categoryOf("settings/preferences"))
    }

    @Test
    fun `sources 前缀判定为 Sources`() {
        assertEquals(BackupCategory.Sources, categoryOf("sources/rules.json"))
    }

    @Test
    fun `covers 前缀判定为 Covers`() {
        assertEquals(BackupCategory.Covers, categoryOf("covers/1001.jpg"))
    }

    // —— 类别判定：扩展名规则与兜底 ——

    @Test
    fun `图片扩展名判定为 Covers`() {
        assertEquals(BackupCategory.Covers, categoryOf("thumbs/1001.png"))
    }

    @Test
    fun `未知路径兜底为 Other`() {
        assertEquals(BackupCategory.Other, categoryOf("misc/archive.dat"))
    }

    // —— 清单统计 ——

    @Test
    fun `totalBytes 求和全部条目字节量`() {
        val manifest = BackupManifest(
            version = 1,
            createdAtMs = 1000L,
            appVersion = "test",
            entries = listOf(
                entry("a", 120, 0L, BackupCategory.Books),
                entry("b", 240, 0L, BackupCategory.Marks),
            ),
        )
        assertEquals(360L, manifest.totalBytes())
    }

    @Test
    fun `byCategory 按类别计数`() {
        val manifest = BackupManifest(
            version = 1,
            createdAtMs = 1000L,
            appVersion = "test",
            entries = listOf(
                entry("a", 1, 0L, BackupCategory.Books),
                entry("b", 1, 0L, BackupCategory.Books),
                entry("c", 1, 0L, BackupCategory.Covers),
            ),
        )
        assertEquals(2, manifest.byCategory()[BackupCategory.Books])
        assertEquals(1, manifest.byCategory()[BackupCategory.Covers])
    }

    // —— CRC-32 自实现 ——

    @Test
    fun `空数组校验值返回 0`() {
        assertEquals(0L, crc32(ByteArray(0)))
    }

    @Test
    fun `已知标准向量校验值相符`() {
        // CRC-32 标准校验向量：ASCII "123456789" 的 CRC-32 为 0xCBF43926。
        assertEquals(0xCBF43926L, crc32("123456789".toByteArray()))
    }

    @Test
    fun `不同输入校验值不同`() {
        assertFalse(crc32("书甲".toByteArray()) == crc32("书乙".toByteArray()))
    }

    // —— 条目校验 ——

    @Test
    fun `verify 内容相符返回 true`() {
        val bytes = "Legado".toByteArray()
        val item = entry("x", bytes.size.toLong(), crc32(bytes), BackupCategory.Other)
        assertTrue(verify(item, bytes))
    }

    @Test
    fun `verify 内容被篡改返回 false`() {
        val bytes = "Legado".toByteArray()
        val item = entry("x", bytes.size.toLong(), crc32(bytes), BackupCategory.Other)
        val tampered = "Legado!".toByteArray()
        assertFalse(verify(item, tampered))
    }

    // —— 计划体积估算 ——

    @Test
    fun `压缩开启按 0 6 系数估算并取整`() {
        val plan = BackupPlan(
            entries = listOf(
                entry("a", 100, 0L, BackupCategory.Books),
                entry("b", 200, 0L, BackupCategory.Books),
            ),
            includeCovers = true,
            compress = true,
        )
        assertEquals(180L, plan.estimatedBytes())
    }

    @Test
    fun `不压缩时估算等于原始字节量`() {
        val plan = BackupPlan(
            entries = listOf(entry("a", 120, 0L, BackupCategory.Books)),
            includeCovers = true,
            compress = false,
        )
        assertEquals(120L, plan.estimatedBytes())
    }
}

package io.legado.app.ui.font

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

/**
 * WB232 回归 pin2 · 字体导入落盘 / 安装失败分类未钉分支现状锁定（只钉既有行为，不新增口径）。
 *
 * 被钉对象：[installFontFile]（FontImport.kt）/ [FontInstallClassifier] / [FontInstallState]。
 * 既有行为由 [FontSelectionStyleTest] 覆盖同名去重 / 不同内容后缀 / 非法扩展名 / 校验失败主路径，
 * 由 [FontInstallClassifierTest] 覆盖五原因映射 / 聚合去重 / 拒绝三态 / 重试转终局主路径；
 * 本件只补钉既有件未钉的分支：扩展名大小写、空流落失败、目录占位为普通文件、后缀递增到 (2)、
 * 显示名去路径与空白、显式重试计数触顶、拒绝闸优先级、二次重试跳终局、聚合拒绝组排在原因组之后。
 * 断言逐条注释注明源码行号；纯 JVM 驱动，不引用 Android 类型。
 */
class FontPin2ImportInstallContractTest {

    private companion object {
        const val SAMPLE_PATH = "fonts/imported-song.ttf"
        const val SAMPLE_SIZE = 80_000L
    }

    private fun failure(
        path: String = SAMPLE_PATH,
        size: Long = SAMPLE_SIZE,
        reason: FontInstallReason?,
    ) = FontInstallFailure(path = path, sizeBytes = size, reason = reason)

    private fun asRejected(state: FontInstallState) = state as FontInstallState.Rejected

    // ---------- 导入落盘：文件名与落盘分支 ----------

    @Test
    fun `pin uppercase extension passes file name gate`() {
        // 钉现状：FontImport.kt:12 文件名正则 (?i) 忽略大小写，.TTF / .OTF 同口径过闸
        // 钉现状：FontImport.kt:25 正则匹配才落盘，不按扩展名小写改写文件名
        val root = Files.createTempDirectory("font-pin2-upper").toFile()
        try {
            val fonts = root.resolve("font")
            val bytes = "font-upper".encodeToByteArray()

            val target = installFontFile(
                ByteArrayInputStream(bytes),
                "FONT.TTF",
                fonts,
            ) { true }

            assertEquals("FONT.TTF", target.name)
            assertTrue(target.isFile)
            assertArrayEquals(bytes, target.readBytes())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `pin empty input stream rejected invalid font file`() {
        // 钉现状：FontImport.kt:33 落盘件长度必须 > 0 且 isValid 成立，空流落 IllegalArgumentException
        // 钉现状：FontImport.kt:41-43 finally 清理临时件，不留 .part 残件
        val root = Files.createTempDirectory("font-pin2-empty").toFile()
        try {
            val fonts = root.resolve("font")

            assertThrows(IllegalArgumentException::class.java) {
                installFontFile(ByteArrayInputStream(ByteArray(0)), "empty.ttf", fonts) { true }
            }

            assertTrue(fonts.listFiles()?.none { it.name.endsWith(".part") } == true)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `pin directory occupied by regular file throws io exception`() {
        // 钉现状：FontImport.kt:26-28 目录既不存在又建不出、或占位为普通文件时落 IOException
        val root = Files.createTempDirectory("font-pin2-dir").toFile()
        try {
            val blocker = root.resolve("font")
            assertTrue(blocker.createNewFile())

            assertThrows(java.io.IOException::class.java) {
                installFontFile(
                    ByteArrayInputStream("x".encodeToByteArray()),
                    "blocked.ttf",
                    blocker,
                ) { true }
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `pin same name distinct content increments suffix to two`() {
        // 钉现状：FontImport.kt:48-49 同名同内容复用既有件；FontImport.kt:51-59 同名不同内容按序后缀递增
        val root = Files.createTempDirectory("font-pin2-suffix").toFile()
        try {
            val fonts = root.resolve("font")
            val alpha = "alpha".encodeToByteArray()
            val beta = "beta".encodeToByteArray()
            val gamma = "gamma".encodeToByteArray()

            val first = installFontFile(ByteArrayInputStream(alpha), "Demo.ttf", fonts) { true }
            val second = installFontFile(ByteArrayInputStream(beta), "Demo.ttf", fonts) { true }
            val third = installFontFile(ByteArrayInputStream(gamma), "Demo.ttf", fonts) { true }

            assertEquals("Demo.ttf", first.name)
            assertEquals("Demo (1).ttf", second.name)
            assertEquals("Demo (2).ttf", third.name)
            assertArrayEquals(alpha, first.readBytes())
            assertArrayEquals(beta, second.readBytes())
            assertArrayEquals(gamma, third.readBytes())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `pin display name strips path separators and whitespace`() {
        // 钉现状：FontImport.kt:21-24 反斜杠归一为斜杠、取末段文件名并 trim 首尾空白
        val root = Files.createTempDirectory("font-pin2-name").toFile()
        try {
            val fonts = root.resolve("font")
            val bytes = "named".encodeToByteArray()

            val target = installFontFile(
                ByteArrayInputStream(bytes),
                "  sub\\Demo Serif.otf  ",
                fonts,
            ) { true }

            assertEquals("Demo Serif.otf", target.name)
        } finally {
            root.deleteRecursively()
        }
    }

    // ---------- 安装失败分类：重试计数与拒绝闸 ----------

    @Test
    fun `pin explicit retry count at ceiling becomes unrecoverable`() {
        // 钉现状：FontInstallClassifier.kt:86-87 nextCount = retryCount + 1，超过 MAX_RETRY_COUNT 转终局
        // 钉现状：FontInstallState.kt:176 MAX_RETRY_COUNT = 2；:115-124 Unrecoverable 带回原因与动作
        val state = FontInstallClassifier.classify(
            failure(reason = FontInstallReason.PERMISSION_DENIED),
            retryCount = FontInstallThresholds.MAX_RETRY_COUNT,
        )

        assertTrue(state is FontInstallState.Unrecoverable)
        val unrecoverable = state as FontInstallState.Unrecoverable
        assertEquals(FontInstallReason.PERMISSION_DENIED, unrecoverable.reason)
        assertEquals(FontInstallAction.OPEN_PERMISSION_SETTINGS, unrecoverable.action)
    }

    @Test
    fun `pin retry count one below ceiling stays retriable`() {
        // 钉现状：FontInstallClassifier.kt:87 仅 nextCount > 上限才终局；等于上限仍 Retriable
        // 钉现状：FontInstallClassifier.kt:95-102 Retriable 回传累计次数 nextCount
        val state = FontInstallClassifier.classify(
            failure(reason = FontInstallReason.PERMISSION_DENIED),
            retryCount = FontInstallThresholds.MAX_RETRY_COUNT - 1,
        )

        assertTrue(state is FontInstallState.Retriable)
        assertEquals(FontInstallThresholds.MAX_RETRY_COUNT, (state as FontInstallState.Retriable).retryCount)
    }

    @Test
    fun `pin blank path outranks non positive size in reject gate`() {
        // 钉现状：FontInstallClassifier.kt:53 空路径闸先于 :61 非正体积闸，闸顺序固定不调换
        val state = FontInstallClassifier.classify(
            failure(path = "   ", size = -1L, reason = FontInstallReason.OVERSIZE),
        )

        val rejected = asRejected(state)
        assertEquals(FontInstallRejectReason.EMPTY_PATH, rejected.rejectReason)
        assertEquals(-1L, rejected.sizeBytes)
    }

    @Test
    fun `pin second retry hop crosses ceiling to unrecoverable`() {
        // 钉现状：FontInstallClassifier.kt:129-137 retry 逐次 +1；nextCount 超上限由 Retriable 转 Unrecoverable
        val first = FontInstallClassifier.classify(
            failure(reason = FontInstallReason.PERMISSION_DENIED),
        )
        val second = FontInstallClassifier.retry(first)
        val third = FontInstallClassifier.retry(second)

        assertTrue(second is FontInstallState.Retriable)
        assertEquals(2, (second as FontInstallState.Retriable).retryCount)
        assertTrue(third is FontInstallState.Unrecoverable)
        assertEquals(FontInstallReason.PERMISSION_DENIED, (third as FontInstallState.Unrecoverable).reason)
    }

    @Test
    fun `pin aggregate reject groups follow reason groups in order`() {
        // 钉现状：FontInstallClassifier.kt:163-166 拒绝分组槽位排在全部合法原因之后
        // 钉现状：FontInstallClassifier.kt:118-120 分组按槽位稳定排序，组内路径字典序去重
        val inputs = listOf(
            failure(path = "fonts/a.ttf", reason = FontInstallReason.OVERSIZE),
            failure(path = "", reason = FontInstallReason.OVERSIZE),
        )

        val aggregate = FontInstallClassifier.aggregate(inputs)

        assertEquals(2, aggregate.groups.size)
        assertTrue(aggregate.groups[0].reason != null)
        assertTrue(aggregate.groups[1].rejectReason != null)
        assertEquals(FontInstallRejectReason.EMPTY_PATH, aggregate.groups[1].rejectReason)
        assertEquals(2, aggregate.total)
    }
}

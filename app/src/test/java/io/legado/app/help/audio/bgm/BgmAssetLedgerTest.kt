package io.legado.app.help.audio.bgm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D26 推演 BGM 台账单测（纯 JVM）。把守 22-7④：合计 <60s、逐段非零或待核、来源字段
 * 齐全与缺出处单列、台账五键与注册表一一对应。
 */
class BgmAssetLedgerTest {

    private val validation: BgmAssetLedger.Validation = BgmAssetLedger.validate()

    @Test
    fun `五段台账合计时长小于 60 秒红线`() {
        assertTrue(validation.withinDurationLimit)
        assertTrue(validation.totalSeconds < BgmAssetLedger.LIMIT_SECONDS)
        // 实测口径：五段各 11.4s，合计 57.0s（parse-bgm-ogg-duration.py 离线解析）。
        assertEquals(57.0, validation.totalSeconds, 1e-6)
    }

    @Test
    fun `逐段时长非零；解析缺失段标待核而不是按零时长放行`() {
        assertEquals(5, BgmAssetLedger.ENTRIES.size)
        for (entry in BgmAssetLedger.ENTRIES) {
            assertTrue("段 ${entry.fileName} 时长应已解析", entry.durationVerified)
            assertTrue("段 ${entry.fileName} 时长必须为正", (entry.durationSeconds ?: 0.0) > 0.0)
        }
        assertTrue(validation.unverified.isEmpty())
        assertTrue(validation.nonPositive.isEmpty())
    }

    @Test
    fun `来源字段齐全；出处未在册条目单列并进诊断文本`() {
        for (entry in BgmAssetLedger.ENTRIES) {
            assertTrue("段 ${entry.fileName} 来源字段齐全", entry.sourceComplete)
        }
        // 缺出处条目必须与台账 needsSource 标记一一对应，不多列不漏列。
        assertEquals(
            BgmAssetLedger.ENTRIES.filter { it.needsSource }.map { it.assetKey },
            validation.missingSource.map { it.assetKey },
        )
        assertTrue(validation.incompleteSource.isEmpty())
        for (entry in validation.missingSource) {
            assertTrue(
                "诊断文本须点名段 ${entry.fileName}",
                validation.problems.any { it.contains(entry.fileName) },
            )
        }
    }

    @Test
    fun `台账五键与注册表条目一一对应且不重复`() {
        assertEquals(
            BgmAssetRegistry.ALL.map { it.assetKey },
            BgmAssetLedger.ENTRIES.map { it.assetKey },
        )
        assertEquals(
            BgmAssetLedger.ENTRIES.size,
            BgmAssetLedger.ENTRIES.map { it.assetKey }.distinct().size,
        )
    }
}

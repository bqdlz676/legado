package io.legado.app.ui.map.crossing.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

/**
 * 壳层资产装配适配单测（纯 JVM，无 Robolectric / Android 依赖）。
 *
 * 把守：并发读取 / 枚举失败时诊断台账追加不丢条；诊断快照 getter 返回独立新表，
 * 不把内部可变引用泄给调用方。key 归一化、文件枚举与兜底三路径由 CampaignPickerTest
 * 既有用例锁定，本件不重复断言。
 */
class CampaignShellAssetsTest {

    @Test
    fun `并发读取失败追加诊断台账不丢失 快照不泄内部引用`() {
        // 台账挂在 object 上跨测试类共享，不能假定起手为空：按本次增量断言。
        val before = CampaignShellAssets.assetDiagnostics().size
        val reader = CampaignAssetReader { throw IllegalStateException("disk-broken") }
        val lister = CampaignAssetLister { arrayOf("a.json", "b.json") }
        val jsonSource = CampaignShellAssets.jsonSource(reader)
        val catalogSource = CampaignShellAssets.catalogSource(reader, lister)

        val threads = 8
        val perThread = 25
        val workers = (1..threads).map {
            Thread {
                repeat(perThread) {
                    jsonSource.read("missing")
                    catalogSource.load()
                }
            }.apply { start() }
        }
        workers.forEach { it.join() }

        // 每线程每轮：JSON 源一次失败记 1 条；目录源枚举两条各失败记 2 条，合计 3 条。
        val expected = threads * perThread * 3
        assertEquals(before + expected, CampaignShellAssets.assetDiagnostics().size)

        // getter 快照是独立新表：每次取都是新实例，内容与内部台账一致。
        val snapshot = CampaignShellAssets.assetDiagnostics()
        assertNotSame(snapshot, CampaignShellAssets.assetDiagnostics())
        assertEquals(snapshot, CampaignShellAssets.assetDiagnostics())
        assertEquals(before + expected, CampaignShellAssets.assetDiagnostics().size)
    }
}

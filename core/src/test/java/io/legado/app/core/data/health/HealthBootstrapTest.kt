package io.legado.app.core.data.health

import io.legado.app.core.data.source.AssetResolver
import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.core.data.source.ManifestCatalog
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * [HealthBootstrap] 接线引导单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：boot 返入口并落首轮报告、摘要可读；重复 boot 沿用既有实例、不覆盖后装实例；
 * entry() 与已登记入口同一引用。
 * 注意：entry 是进程内全局态，本测不假定「未启动为 null」——同进程其他用例可能已 boot。
 */
class HealthBootstrapTest {

    /** 造一个接空内存源的探针：清单落空目录、在场全缺，探针只走解析接缝，不读业务表。 */
    private fun probe(): DataHealthProbe {
        val source = MapAssetSource { null }
        val resolver = AssetResolver(source, ManifestCatalog.load(source))
        return DataHealthProbe(resolver, source)
    }

    @Test
    fun `boot 返入口并落首轮报告 摘要可读`() {
        val entry = HealthBootstrap.boot(probe())
        assertNotNull("boot 应返已登记入口", entry)
        val report = entry.lastReport()
        assertNotNull("首轮 refresh 应落存最近报告", report)
        assertNotNull("摘要应能从最近报告读出", entry.oneLineSummary())
    }

    @Test
    fun `重复 boot 沿用既有实例 不覆盖后装入口`() {
        val first = HealthBootstrap.boot(probe())
        val second = HealthBootstrap.boot(probe())
        assertSame("二次 boot 不替换已登记实例", first, second)
        assertSame("entry() 与已登记入口同一引用", first, HealthBootstrap.entry())
    }
}

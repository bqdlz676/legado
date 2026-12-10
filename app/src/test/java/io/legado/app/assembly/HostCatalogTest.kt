package io.legado.app.assembly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 装配运行时目录表自检（纯 JVM，不依赖 Android 类）。
 *
 * 口径：
 * - [EXPECTED_PACKAGE_COUNT] 来自生成脚本对 ``core/src/main/java/io/legado/app/core/host``
 *   的扫描结果（data_scripts/host-catalog-summary.json 的 totalPackages）；
 * - ② 每条已解析出的 FQCN 都尝试 ``Class.forName`` 加载；非 Android 依赖包加载失败硬断言，
 *   ``dependsOnAndroid=true`` 的包只做可加载探测，失败仅打印警告（纯 JVM 缺平台类属预期）；
 * - ③ 抽样实例化直到至少 30 个 Host 成功；Android 依赖包不参与实例化断言；
 *   不全量实例化，避免单测过慢，失败包名逐条打印。
 */
class HostCatalogTest {

    companion object {
        /** 脚本扫描到的 host 包总数；来源：gen-host-catalog.py 输出 totalPackages。 */
        private const val EXPECTED_PACKAGE_COUNT = 2236

        /** 实例化断言下限：抽样 30 个即足以证明反射装配链路打通。 */
        private const val MIN_INSTANTIABLE = 30
    }

    @Test
    fun catalogCountEqualsScannedPackageCount() {
        assertEquals(
            "目录条数必须等于脚本扫描到的 core/host 包数",
            EXPECTED_PACKAGE_COUNT,
            HostCatalog.count()
        )
    }

    @Test
    fun everyResolvedFqcnIsLoadable() {
        val unloaded = mutableListOf<String>()
        val androidWarnings = mutableListOf<String>()

        for (entry in HostCatalog.entries) {
            val fqcns = listOfNotNull(entry.hostFqcn, entry.statsFqcn, entry.modelFqcn)
            for (fqcn in fqcns) {
                try {
                    Class.forName(fqcn, false, javaClass.classLoader)
                } catch (t: Throwable) {
                    val record = "${entry.pkg} :: $fqcn (${t.javaClass.simpleName}: ${t.message ?: ""})"
                    if (entry.dependsOnAndroid) {
                        androidWarnings += record
                    } else {
                        unloaded += record
                    }
                }
            }
        }

        androidWarnings.forEach { println("Android 依赖包加载警告（纯 JVM 可缺平台类）: $it") }
        unloaded.forEach { println("FQCN 加载失败: $it") }
        assertTrue("存在无法加载的 FQCN：\n${unloaded.joinToString("\n")}", unloaded.isEmpty())
    }

    @Test
    fun atLeastThirtyHostsCanInstantiate() {
        var instantiated = 0
        val failures = mutableListOf<String>()
        var skippedAndroid = 0

        for (entry in HostCatalog.entries) {
            if (instantiated >= MIN_INSTANTIABLE) break
            if (entry.dependsOnAndroid) {
                skippedAndroid += 1
                continue
            }
            when (val result = HostRuntime.instantiate(entry.pkg)) {
                is HostRuntime.HostInstantiation.Ok -> instantiated += 1
                is HostRuntime.HostInstantiation.Failed ->
                    failures += "${entry.pkg} [${result.stage}] ${result.reason}"
            }
        }

        if (skippedAndroid > 0) println("跳过 Android 依赖包实例化: $skippedAndroid 个")
        failures.forEach { println("instantiate 失败: $it") }
        assertTrue(
            "可实例化 Host 数 $instantiated 低于下限 $MIN_INSTANTIABLE",
            instantiated >= MIN_INSTANTIABLE
        )
    }
}

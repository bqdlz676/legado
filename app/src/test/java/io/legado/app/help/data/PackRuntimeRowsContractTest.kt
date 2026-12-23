package io.legado.app.help.data

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 数据馆清单装配性能守卫（纯 JVM，只读源码字面量断言）。
 *
 * 覆盖：缺失集在一轮快照内只算一次（提到 map 外），成员路径转 Set 做 O(1) 包含；
 * 旧的「每行 healthMissingPaths() 重算 + List 线性 in」写法不得回流。
 */
class PackRuntimeRowsContractTest {

    // 提前声明：Kotlin 属性按声明顺序初始化，晚于使用方会报 must be initialized。
    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private val runtime = File(repositoryRoot, RUNTIME_PATH).readText()

    @Test
    fun `missing set computed once outside spec map`() {
        assertTrue(runtime.contains("val missing = healthMissingPaths()"))
        assertTrue(runtime.contains("spec.memberPaths.toSet()"))
        assertTrue(runtime.contains("missing.any { it in memberSet }"))
        // 旧写法：map 内行内重读缺失集，不得回流。
        assertTrue(!runtime.contains("healthMissingPaths().any { it in spec.memberPaths }"))
    }


    private companion object {
        const val RUNTIME_PATH = "app/src/main/java/io/legado/app/help/data/PackRuntime.kt"
    }
}

package io.legado.app.core.data.volume

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.File

/**
 * 预算口径三源守卫（纯 JVM，只用 org.junit 与 java.io，不引 Android / ui 类型）。
 *
 * 红点：Kotlin 常量、Python 门禁脚本、JSON 基线三处 160 MiB 目标字节数任一被改动而其余未同步，
 * 本测即红；三处解析值必须全等且等于 160 * 1024 * 1024 = 167,772,160 字节。
 * 本测只读源文件做核对，不改阈值、不动棘轮 epsilon，不碰既有体积判定断言。
 * 〔禁跳过〕core aggregate 闸口禁止任何 skipped：三源任一在检出树缺位时本测直接红并给出
 * 缺位路径，不 Assume 跳过（此前稀疏检出漏 data_scripts 两件被静默跳过，导致 aggregate 判红）。
 */
class PackageBudgetTripleSourceGuardTest {

    /** 期望值：160 MiB（1024 口径），与三源回源值逐项对照。 */
    private val expectedBytes: Long = 160L * 1024L * 1024L

    /** Kotlin 源文件模块前缀双候选：core 模块与 app 模块并列，命中其一即认。 */
    private val kotlinSourceCandidates = listOf(
        "core/src/main/java/io/legado/app/core/data/volume/PackageBudget.kt",
        "app/src/main/java/io/legado/app/core/data/volume/PackageBudget.kt",
    )

    /**
     * 依次从 user.dir、GITHUB_WORKSPACE、当前目录绝对路径、PWD 环境变量等候选起点，各自向上最多
     * 八级找仓库根；命中根的判据是 Python 脚本、基线 JSON 与 Kotlin 源双候选之一同时就位。
     * 找不到返回 null，由调用方直接报错（不再静默跳过）。
     */
    private fun locateRepoRoot(): File? {
        val rawStarts = listOfNotNull(
            System.getProperty("user.dir")?.takeIf { it.isNotBlank() },
            System.getenv("GITHUB_WORKSPACE")?.takeIf { it.isNotBlank() },
            File("").absoluteFile.path,
            System.getenv("PWD")?.takeIf { it.isNotBlank() },
        )
        val starts = rawStarts.map { File(it).absoluteFile }.distinctBy { it.absolutePath }

        val visited = HashSet<String>()
        for (start in starts) {
            var dir: File? = start
            repeat(8) {
                val current = dir ?: return@repeat
                if (visited.add(current.absolutePath)) {
                    val kotlinPresent = kotlinSourceCandidates.any { File(current, it).isFile }
                    val pythonPresent = File(current, PYTHON_REL).isFile
                    val jsonPresent = File(current, JSON_REL).isFile
                    if (kotlinPresent && pythonPresent && jsonPresent) return current
                }
                dir = current.parentFile
            }
        }
        return null
    }

    /** 三源预算字节数全等一百六十 MiB。 */
    @Test
    fun `三源预算字节数全等一百六十 MiB`() {
        // 红点：Kotlin 常量与脚本、基线各写各的，后续减重口径互相漂移，CI 门禁失锚。
        val located = locateRepoRoot()
        assertNotNull(
            "仓内预算源文件未就位（需 core/src/main/.../PackageBudget.kt、$PYTHON_REL、$JSON_REL 同根）：cwd=${System.getProperty("user.dir")}",
            located,
        )
        val root = located!!

        val kotlinBytes = PackageBudget.LIMIT_BYTES

        val pythonText = File(root, PYTHON_REL).readText(Charsets.UTF_8)
        val pythonBytes = parsePythonBudget(pythonText)

        val jsonText = File(root, JSON_REL).readText(Charsets.UTF_8)
        val jsonBytes = parseJsonBudget(jsonText)

        assertEquals(expectedBytes, kotlinBytes)
        assertEquals(expectedBytes, pythonBytes)
        assertEquals(expectedBytes, jsonBytes)
        assertEquals(kotlinBytes, pythonBytes)
        assertEquals(pythonBytes, jsonBytes)
    }

    /** 解析 Python 行 TARGET_BUDGET_BYTES = 160 * 1024 * 1024，三因子相乘得字节数。 */
    private fun parsePythonBudget(text: String): Long {
        val match = Regex("""TARGET_BUDGET_BYTES\s*=\s*(\d+)\s*\*\s*(\d+)\s*\*\s*(\d+)""")
            .find(text)
        requireNotNull(match) { "Python 脚本未找到 TARGET_BUDGET_BYTES 三因子表达式" }
        return match.groupValues[1].toLong() * match.groupValues[2].toLong() * match.groupValues[3].toLong()
    }

    /** 解析基线 JSON 字段 target_budget_bytes 的十进制字节数。 */
    private fun parseJsonBudget(text: String): Long {
        val match = Regex(""""target_budget_bytes"\s*:\s*(\d+)""")
            .find(text)
        requireNotNull(match) { "基线 JSON 未找到 target_budget_bytes 字段" }
        return match.groupValues[1].toLong()
    }

    private companion object {
        const val PYTHON_REL = "data_scripts/check-apk-budget.py"
        const val JSON_REL = "data_scripts/apk-budget-baseline.json"
    }
}

package io.legado.app.help.bubble

import io.legado.app.help.bubble.contract.Action
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.lang.reflect.Constructor

/**
 * A5 条件 C1 · 冻结动作「主键参」机械断言（唯一冻结声明
 * `app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractModels.kt:44` 起）。
 *
 * 锁定面：五子类逐个在本文件写全期望快照（不做 sealedSubclasses 枚举式自我印证），
 * 每个主键参锁五项——声明顺序、参数名、类型简单名、是否可空、是否有默认值；
 * 另用 Java 反射交叉核对主构造器 JVM 参数类型与顺序。改名 / 改变类型 / 改可空性 /
 * 调顺序 / 给主键参加默认值，任一发生对应断言即红。
 *
 * 为什么不走 KClass.primaryConstructor / KParameter：本仓单测 classpath 不挂 kotlin-reflect
 * （见 `app/src/test/java/io/legado/app/help/bubble/BubbleResolverTest.kt:539`、
 * `app/src/test/java/io/legado/app/ui/main/discover/DiscoverViewModelTest.kt:295`；
 * `app/build.gradle:274` reflect 实现依赖注释关闭，`app/build.gradle:385` 起三处传递依赖显式排除），
 * Kotlin 反射 API 运行期抛 KotlinReflectionNotSupportedError。可空性与默认值 Java 反射不可见，
 * 由源码切片快照锁定；JVM 类型与顺序由 `java.lang.reflect.Constructor` 交叉核对。
 *
 * 本类不重复 `ActionContractConsolidationTest` / `BubbleResolverTest` 已覆盖的
 * 「子类名集合 / 子类计数 5 / 可赋值父类型」面。
 */
class ActionPrimaryParamFreezeTest {

    @Test
    fun `OpenMap 主键参 placeId 与 placeName 快照及构造器类型冻结`() {
        assertFrozen(
            className = "OpenMap",
            clazz = Action.OpenMap::class.java,
            jvmTypes = listOf(String::class.java, String::class.java),
            expectedSnapshot = """
                #0 placeId: String, nullable=false, default=none
                #1 placeName: String, nullable=true, default=null
            """.trimIndent(),
        )
    }

    @Test
    fun `OpenPerson 主键参 name 与 personId 快照及构造器类型冻结`() {
        assertFrozen(
            className = "OpenPerson",
            clazz = Action.OpenPerson::class.java,
            jvmTypes = listOf(String::class.java, String::class.java),
            expectedSnapshot = """
                #0 name: String, nullable=false, default=none
                #1 personId: String, nullable=true, default=null
            """.trimIndent(),
        )
    }

    @Test
    fun `OpenTimeline 主键参 year 与 label 快照及构造器类型冻结`() {
        assertFrozen(
            className = "OpenTimeline",
            clazz = Action.OpenTimeline::class.java,
            jvmTypes = listOf(Integer.TYPE, String::class.java),
            expectedSnapshot = """
                #0 year: Int, nullable=false, default=none
                #1 label: String, nullable=true, default=null
            """.trimIndent(),
        )
    }

    @Test
    fun `OpenRelation 主键参 name 快照及构造器类型冻结`() {
        assertFrozen(
            className = "OpenRelation",
            clazz = Action.OpenRelation::class.java,
            jvmTypes = listOf(String::class.java),
            expectedSnapshot = """
                #0 name: String, nullable=false, default=none
            """.trimIndent(),
        )
    }

    @Test
    fun `OpenArtifact 双主键参 artifactId 与 type 快照及构造器类型冻结`() {
        assertFrozen(
            className = "OpenArtifact",
            clazz = Action.OpenArtifact::class.java,
            jvmTypes = listOf(String::class.java, String::class.java),
            expectedSnapshot = """
                #0 artifactId: String, nullable=false, default=none
                #1 type: String, nullable=false, default=none
            """.trimIndent(),
        )
    }

    // ---------- 切片快照 + Java 反射交叉核对 ----------

    private fun assertFrozen(
        className: String,
        clazz: Class<*>,
        jvmTypes: List<Class<*>>,
        expectedSnapshot: String,
    ) {
        val actualParams = parseConstructorParams(contractSource(), className)
        val actualSnapshot = actualParams.joinToString("\n") { render(it) }
        assertEquals(
            "主键参冻结快照不符（子类 $className）\n期望快照：\n$expectedSnapshot\n实际快照：\n$actualSnapshot",
            expectedSnapshot,
            actualSnapshot,
        )

        val ctor = primaryConstructor(clazz)
        assertEquals(
            "$className 主构造器参数个数不符；期望 ${jvmTypes.size}，实际 ${ctor.parameterCount}",
            jvmTypes.size,
            ctor.parameterCount,
        )
        assertEquals(
            "$className 主构造器 JVM 参数类型顺序不符；" +
                "期望 ${jvmTypes.joinToString { it.name }}，实际 ${ctor.parameterTypes.joinToString { it.name }}",
            jvmTypes,
            ctor.parameterTypes.toList(),
        )
    }

    private data class FrozenParam(
        val index: Int,
        val name: String,
        val type: String,
        val nullable: Boolean,
        val hasDefault: Boolean,
        val defaultValue: String?,
    )

    private fun contractSource(): String {
        var root = File(requireNotNull(System.getProperty("user.dir")))
        repeat(6) {
            val candidate = File(root, CONTRACT_SOURCE_PATH)
            if (candidate.isFile) return candidate.readText()
            root = root.parentFile ?: error("Project root not found: $CONTRACT_SOURCE_PATH")
        }
        error("Project file not found: $CONTRACT_SOURCE_PATH")
    }

    private fun parseConstructorParams(source: String, className: String): List<FrozenParam> {
        val head = "data class $className("
        val start = source.indexOf(head)
        check(start >= 0) { "源码中未找到声明头 $head" }
        val block = balancedBlock(source, start + head.length - 1)
        return splitTopLevel(block).mapIndexed { index, fragment -> parseParam(fragment, index) }
    }

    private fun balancedBlock(source: String, openIndex: Int): String {
        var depth = 0
        var i = openIndex
        while (i < source.length) {
            when (source[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return source.substring(openIndex + 1, i)
                }
            }
            i++
        }
        error("构造括号未配平（源码偏移 $openIndex）")
    }

    private fun splitTopLevel(block: String): List<String> {
        val parts = mutableListOf<String>()
        val sb = StringBuilder()
        var depth = 0
        for (ch in block) {
            when (ch) {
                '(', '<' -> {
                    depth++
                    sb.append(ch)
                }
                ')', '>' -> {
                    depth--
                    sb.append(ch)
                }
                ',' -> if (depth == 0) {
                    parts.add(sb.toString().trim())
                    sb.clear()
                } else {
                    sb.append(ch)
                }
                else -> sb.append(ch)
            }
        }
        if (sb.isNotBlank()) parts.add(sb.toString().trim())
        return parts.filter { it.isNotEmpty() }
    }

    private fun parseParam(fragment: String, index: Int): FrozenParam {
        val noVal = fragment.removePrefix("val ").trim()
        val colon = noVal.indexOf(':')
        check(colon > 0) { "参数声明缺冒号: $fragment" }
        val name = noVal.substring(0, colon).trim()
        val typePart = noVal.substring(colon + 1).trim()
        val eq = typePart.indexOf('=')
        val typeDecl: String
        val hasDefault: Boolean
        val defaultValue: String?
        if (eq >= 0) {
            typeDecl = typePart.substring(0, eq).trim()
            hasDefault = true
            defaultValue = typePart.substring(eq + 1).trim()
        } else {
            typeDecl = typePart
            hasDefault = false
            defaultValue = null
        }
        val nullable = typeDecl.endsWith('?')
        val type = if (nullable) typeDecl.removeSuffix("?").trim() else typeDecl
        return FrozenParam(index, name, type, nullable, hasDefault, defaultValue)
    }

    private fun render(param: FrozenParam): String {
        val default = if (param.hasDefault) "default=${param.defaultValue}" else "default=none"
        return "#${param.index} ${param.name}: ${param.type}, nullable=${param.nullable}, $default"
    }

    private fun primaryConstructor(clazz: Class<*>): Constructor<*> =
        clazz.declaredConstructors.firstOrNull { ctor ->
            ctor.parameterTypes.none { it.name == DEFAULT_CONSTRUCTOR_MARKER }
        } ?: error("${clazz.simpleName} 未找到主构造器")

    private companion object {
        const val CONTRACT_SOURCE_PATH =
            "app/src/main/java/io/legado/app/help/bubble/contract/BubbleContractModels.kt"

        /** Kotlin 合成默认构造器最末参数类型名；按类型名串匹配，不直接引用内部类。 */
        const val DEFAULT_CONSTRUCTOR_MARKER = "kotlin.jvm.internal.DefaultConstructorMarker"
    }
}

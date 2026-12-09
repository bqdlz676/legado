package io.legado.app.help.artifact

import org.junit.Assert.assertTrue

/**
 * JUnit 4 兼容断言：断言 [actual] 是 [expectedType] 的实例，并返回强转后的值。
 *
 * 为什么需要它：`org.junit.Assert`（JUnit 4.13.2）没有 `assertInstanceOf`；
 * 该方法是 JUnit 5 的 `org.junit.jupiter.api.Assertions` 才有。本模块测试只依赖 JUnit 4，
 * 故在本包内提供等价的顶层函数，供同包测试直接调用（无需 import）。
 *
 * 唯一性：本包内 `assertInstanceOf` 只在此处声明一份；不要再新建同名顶层垫片文件，
 * 否则编译器报 Conflicting overloads，并让全部调用点级联出 Overload resolution ambiguity /
 * Unresolved reference。若需调整断言口径，只改本件，不另起副本。
 */
fun <T> assertInstanceOf(expectedType: Class<T>, actual: Any?): T {
    val actualName = actual?.let { it.javaClass.name } ?: "null"
    assertTrue(
        "expected instance of ${expectedType.name} but was $actualName",
        expectedType.isInstance(actual)
    )
    return expectedType.cast(actual)
}

package io.legado.app.help.artifact

import org.junit.Assert

/**
 * JUnit4 体系下等价于 JUnit Jupiter `Assertions.assertInstanceOf` 的类型断言。
 *
 * 背景：本仓测试依赖为 JUnit 4.13.2（`junit:junit`），没有 Jupiter 的
 * `Assertions.assertInstanceOf`；21 个验收测试按 Jupiter 写法静态引用了该符号，
 * 测试源编译全部报 Unresolved reference。本 helper 在不放宽断言强度的前提下补齐等价物：
 *
 * - 类型不符（含 actual 为 null）必须失败，失败消息同时保留期望类型与实际类型；
 * - 返回值为实参按期望类型收窄，调用方可直接赋值给具体分支类型（与 Jupiter 签名一致），
 *   下游成员访问不会退化成非空判断。
 *
 * 禁止退化为 `assertNotNull`：那只判空、不判类型，类型不符也会放行，属断言强度红线。
 */
fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
    if (!expected.isInstance(actual)) {
        val actualType = actual?.let { it::class.java.simpleName } ?: "null"
        Assert.fail("期望类型 ${expected.simpleName}，但实际是 $actualType")
    }
    @Suppress("UNCHECKED_CAST")
    return actual as T
}

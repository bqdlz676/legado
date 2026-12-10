package io.legado.app.help.artifact

import org.junit.Assert.fail

/**
 * JUnit4 版 `assertInstanceOf`：本仓 app 测试源集只有 JUnit4（`org.junit.Assert`），
 * 而 W77 名物图谱的验收用例统一写的是 JUnit5 才有的 `Assertions.assertInstanceOf`。
 * 为什么放在同包顶层：21 个用例文件都在 `io.legado.app.help.artifact` 包内，
 * 删掉那行不存在的 import 后，同包顶层函数即可直接解析，不必为一个断言引入 JUnit5 依赖树。
 * 适用条件：只用于「断言实际类型并取回已转换的值」，失败信息带期望与实际类名，便于定位。
 */
fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
    if (!expected.isInstance(actual)) {
        fail("expected instance of ${expected.name} but was ${actual?.javaClass?.name ?: "null"}")
    }
    // 上面已判定 isInstance，cast 不会抛 ClassCastException。
    return expected.cast(actual) as T
}

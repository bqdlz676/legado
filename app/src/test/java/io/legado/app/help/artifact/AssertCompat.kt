package io.legado.app.help.artifact

/**
 * JUnit 4 兼容断言占位。
 *
 * 类型断言 `assertInstanceOf` 的规范实现见同包 [AssertInstanceHelper]；本文件曾提供一份
 * 同签名顶层函数，与另外两份重复定义导致 Kotlin 报 Conflicting overloads，故去函数化保留
 * 文件（不删文件）。测试用例直接调用同包顶层 `assertInstanceOf(...)` 即可解析到规范实现。
 */

package io.legado.app.core.source.rulecheck

import io.legado.app.core.source.rulecheck.field.FieldReason
import io.legado.app.core.source.rulecheck.field.FieldRule
import io.legado.app.core.source.rulecheck.field.FieldType
import io.legado.app.core.source.rulecheck.field.FieldValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字段校验单测（纯 JVM，只用 org.junit，不引 Android / androidx / 协程 / IO）。
 * 覆盖必填、类型形态、互斥组合、脏规则自洁；每条用例标注「改坏哪条口径会红」。
 */
class FieldTest {

    @Test
    fun `必填与类型均通过时报告有效`() {
        val rules = listOf(FieldRule("name", FieldType.STRING, required = true))
        val report = FieldValidator.validate(rules, mapOf("name" to "剑来"))
        assertTrue(report.valid)
        assertEquals(0, report.issues.size)
    }

    @Test
    fun `必填缺失报 REQUIRED_MISSING`() {
        val rules = listOf(FieldRule("name", FieldType.STRING, required = true))
        val report = FieldValidator.validate(rules, emptyMap())
        assertEquals(1, report.issues.size)
        assertEquals(FieldReason.REQUIRED_MISSING, report.issues[0].reason)
        assertEquals("name", report.issues[0].key)
    }

    @Test
    fun `INT 合法形态通过`() {
        assertTrue(FieldType.INT.matches("42"))
        assertTrue(FieldType.INT.matches("-7"))
    }

    @Test
    fun `INT 非法形态判负`() {
        assertFalse(FieldType.INT.matches("1.5"))
        assertFalse(FieldType.INT.matches("abc"))
        assertFalse(FieldType.INT.matches(""))
    }

    @Test
    fun `BOOLEAN 仅小写字面量`() {
        assertTrue(FieldType.BOOLEAN.matches("true"))
        assertTrue(FieldType.BOOLEAN.matches("false"))
        assertFalse(FieldType.BOOLEAN.matches("True"))
        assertFalse(FieldType.BOOLEAN.matches("1"))
    }

    @Test
    fun `REGEX 合法与非法形态`() {
        assertTrue(FieldType.REGEX.matches("第(.+)章"))
        assertFalse(FieldType.REGEX.matches("([0-9)"))
    }

    @Test
    fun `SELECTOR 非空白判定`() {
        assertTrue(FieldType.SELECTOR.matches("@css:a"))
        assertFalse(FieldType.SELECTOR.matches("  "))
    }

    @Test
    fun `JSON 配平粗检`() {
        assertTrue(FieldType.JSON.matches("{\"a\":[1,2]}"))
        // 粗检只看花/方括号配平、不校验冒号后取值：`{"a":}` 括号配平，按粗检口径判正。
        assertTrue(FieldType.JSON.matches("{\"a\":}"))
        assertFalse(FieldType.JSON.matches("}["))
    }

    @Test
    fun `互斥组双命中报冲突`() {
        val rules = listOf(
            FieldRule("url", FieldType.STRING, required = false, mutexGroup = "src"),
            FieldRule("path", FieldType.STRING, required = false, mutexGroup = "src"),
        )
        val report = FieldValidator.validate(rules, mapOf("url" to "http://x", "path" to "a.js"))
        assertEquals(1, report.issues.size)
        assertEquals(FieldReason.MUTEX_CONFLICT, report.issues[0].reason)
        assertEquals("src", report.issues[0].key)
    }

    @Test
    fun `互斥组单命中通过`() {
        val rules = listOf(
            FieldRule("url", FieldType.STRING, required = false, mutexGroup = "src"),
            FieldRule("path", FieldType.STRING, required = false, mutexGroup = "src"),
        )
        val report = FieldValidator.validate(rules, mapOf("path" to "a.js"))
        assertTrue(report.valid)
    }

    @Test
    fun `空键规则报 EMPTY_KEY`() {
        val rules = listOf(FieldRule("", FieldType.STRING, required = true))
        val report = FieldValidator.validate(rules, emptyMap())
        assertEquals(1, report.issues.size)
        assertEquals(FieldReason.EMPTY_KEY, report.issues[0].reason)
    }

    @Test
    fun `空白值按缺失处理`() {
        val rules = listOf(FieldRule("name", FieldType.STRING, required = true))
        val report = FieldValidator.validate(rules, mapOf("name" to "   "))
        assertEquals(FieldReason.REQUIRED_MISSING, report.issues[0].reason)
    }

    @Test
    fun `可选字段未提供不报错`() {
        val rules = listOf(FieldRule("note", FieldType.STRING, required = false))
        val report = FieldValidator.validate(rules, emptyMap())
        assertTrue(report.valid)
    }
}

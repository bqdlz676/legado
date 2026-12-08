package io.legado.app.core.settings.items

import io.legado.app.core.settings.items.model.SettingItem
import io.legado.app.core.settings.items.model.SettingKey
import io.legado.app.core.settings.items.model.SettingType
import io.legado.app.core.settings.items.model.SettingValue
import io.legado.app.core.settings.items.rule.BoundPolicy
import io.legado.app.core.settings.items.rule.OffPolicy
import io.legado.app.core.settings.items.rule.SettingCoerce
import io.legado.app.core.settings.items.rule.SettingDepend
import io.legado.app.core.settings.items.rule.SettingRange
import io.legado.app.core.settings.items.rule.SettingValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * items/rule 层单测（纯 JVM，只用 org.junit）。
 * 覆盖：夹取 / 拒绝两策略越界收口、步进对齐、区间构造校验、类型校验、枚举集合校验、
 * 脏数据解析回落与留痕、依赖关闭只读 / 重置 / 非布尔裁决 / 缺键不捏造。
 */
class ItemsRuleTest {

    private fun intKey(name: String) = SettingKey("reader", name, SettingType.INT)

    // ---- SettingRange ----

    @Test
    fun `CLAMP 低于下界夹取下界`() {
        val range = SettingRange(0.0, 10.0, 1.0, BoundPolicy.CLAMP)
        val result = range.resolve(-3.0)
        assertEquals(true, result is SettingRange.RangeResult.Clamped)
        assertEquals(0.0, (result as SettingRange.RangeResult.Clamped).value, 1e-9)
    }

    @Test
    fun `CLAMP 高于上界夹取上界`() {
        val range = SettingRange(0.0, 10.0, 1.0, BoundPolicy.CLAMP)
        val result = range.resolve(99.0)
        assertEquals(true, result is SettingRange.RangeResult.Clamped)
        assertEquals(10.0, (result as SettingRange.RangeResult.Clamped).value, 1e-9)
    }

    @Test
    fun `REJECT 低于下界判拒绝`() {
        val range = SettingRange(0.0, 10.0, 1.0, BoundPolicy.REJECT)
        assertEquals(true, range.resolve(-3.0) is SettingRange.RangeResult.Rejected)
    }

    @Test
    fun `REJECT 高于上界判拒绝`() {
        val range = SettingRange(0.0, 10.0, 1.0, BoundPolicy.REJECT)
        assertEquals(true, range.resolve(99.0) is SettingRange.RangeResult.Rejected)
    }

    @Test
    fun `界内值 Accepted 并按步进对齐`() {
        val range = SettingRange(0.0, 10.0, 2.0, BoundPolicy.CLAMP)
        val result = range.resolve(3.0)
        assertEquals(true, result is SettingRange.RangeResult.Accepted)
        assertEquals(4.0, (result as SettingRange.RangeResult.Accepted).value, 1e-9)
    }

    @Test
    fun `下界大于上界构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            SettingRange(10.0, 0.0, 1.0, BoundPolicy.CLAMP)
        }
    }

    @Test
    fun `步进非正构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            SettingRange(0.0, 10.0, 0.0, BoundPolicy.CLAMP)
        }
    }

    // ---- SettingValidator ----

    @Test
    fun `类型不符判 Invalid`() {
        val result = SettingValidator.validate(
            key = intKey("nightStart"),
            value = SettingValue.BoolValue(true),
        )
        assertEquals(true, result is SettingValidator.ValidationResult.Invalid)
    }

    @Test
    fun `类型匹配判 Valid`() {
        val result = SettingValidator.validate(
            key = intKey("nightStart"),
            value = SettingValue.IntValue(9),
        )
        assertEquals(true, result is SettingValidator.ValidationResult.Valid)
    }

    @Test
    fun `REJECT 区间越界判 Invalid`() {
        val range = SettingRange(0.0, 23.0, 1.0, BoundPolicy.REJECT)
        val result = SettingValidator.validate(intKey("nightStart"), SettingValue.IntValue(99), range)
        assertEquals(true, result is SettingValidator.ValidationResult.Invalid)
    }

    @Test
    fun `CLAMP 区间越界夹取后判 Valid`() {
        val range = SettingRange(0.0, 23.0, 1.0, BoundPolicy.CLAMP)
        val result = SettingValidator.validate(intKey("nightStart"), SettingValue.IntValue(99), range)
        assertEquals(true, result is SettingValidator.ValidationResult.Valid)
    }

    @Test
    fun `枚举在允许集合内 Valid 不在则 Invalid`() {
        val enumKey = SettingKey("reader", "pageAnim", SettingType.ENUM)
        val allowed = setOf("slide", "curl")
        val inSet = SettingValidator.validate(
            enumKey, SettingValue.EnumValue("curl", "pageAnim"), allowedEnum = allowed,
        )
        val outSet = SettingValidator.validate(
            enumKey, SettingValue.EnumValue("none", "pageAnim"), allowedEnum = allowed,
        )
        assertEquals(true, inSet is SettingValidator.ValidationResult.Valid)
        assertEquals(true, outSet is SettingValidator.ValidationResult.Invalid)
    }

    // ---- SettingCoerce ----

    @Test
    fun `布尔 true 串解析成功`() {
        val key = SettingKey("reader", "keepScreenOn", SettingType.BOOLEAN)
        val coerced = SettingCoerce.coerce(key, "true", SettingValue.BoolValue(false))
        assertEquals(true, (coerced.value as SettingValue.BoolValue).value)
        assertEquals(0, coerced.trace.size)
    }

    @Test
    fun `布尔乱串回落默认并留痕`() {
        val key = SettingKey("reader", "keepScreenOn", SettingType.BOOLEAN)
        val coerced = SettingCoerce.coerce(key, "maybe", SettingValue.BoolValue(false))
        assertEquals(false, (coerced.value as SettingValue.BoolValue).value)
        assertEquals(1, coerced.trace.size)
        assertEquals(true, coerced.trace.first() is SettingCoerce.CoerceTrace.FallbackToDefault)
    }

    @Test
    fun `整数解析失败回落留痕`() {
        val key = intKey("nightStart")
        val coerced = SettingCoerce.coerce(key, "twenty-two", SettingValue.IntValue(22))
        assertEquals(22, (coerced.value as SettingValue.IntValue).value)
        assertEquals(1, coerced.trace.size)
    }

    @Test
    fun `null 入参回落留痕`() {
        val key = intKey("nightStart")
        val coerced = SettingCoerce.coerce(key, null, SettingValue.IntValue(22))
        assertEquals(22, (coerced.value as SettingValue.IntValue).value)
        assertEquals(1, coerced.trace.size)
    }

    @Test
    fun `枚举不在集合回落默认`() {
        val key = SettingKey("reader", "pageAnim", SettingType.ENUM)
        val fallback = SettingValue.EnumValue("slide", "pageAnim")
        val coerced = SettingCoerce.coerce(key, "none", fallback, allowedEnum = setOf("slide", "curl"))
        assertEquals("slide", (coerced.value as SettingValue.EnumValue).raw)
        assertEquals(1, coerced.trace.size)
    }

    // ---- SettingDepend ----

    private fun depend(policy: OffPolicy) = SettingDepend(
        switchKey = "reader.autoNight",
        childKeys = listOf("reader.nightStart", "reader.nightEnd"),
        offPolicy = policy,
    )

    private fun nightItems(): Map<String, SettingItem> {
        val startKey = SettingKey("reader", "nightStart", SettingType.INT)
        val start = SettingItem(
            key = startKey,
            current = SettingValue.IntValue(22),
            default = SettingValue.IntValue(22),
            overridden = true,
        )
        return mapOf("reader.nightStart" to start)
    }

    @Test
    fun `开关开启子项 Active`() {
        val outcome = depend(OffPolicy.READ_ONLY)
            .evaluate(SettingValue.BoolValue(true), nightItems())
        assertEquals(true, outcome is SettingDepend.DependOutcome.Active)
    }

    @Test
    fun `开关关闭只读策略子项 ReadOnly`() {
        val outcome = depend(OffPolicy.READ_ONLY)
            .evaluate(SettingValue.BoolValue(false), nightItems())
        assertEquals(true, outcome is SettingDepend.DependOutcome.ReadOnly)
        assertEquals(2, (outcome as SettingDepend.DependOutcome.ReadOnly).children.size)
    }

    @Test
    fun `开关关闭重置策略子项回默认且缺键不捏造`() {
        val outcome = depend(OffPolicy.RESET_TO_DEFAULT)
            .evaluate(SettingValue.BoolValue(false), nightItems())
        assertEquals(true, outcome is SettingDepend.DependOutcome.Reset)
        val reset = outcome as SettingDepend.DependOutcome.Reset
        // nightEnd 不在项表中，不补默认项；只重置存在的 nightStart。
        assertEquals(1, reset.resetItems.size)
        assertFalse(reset.resetItems.first().overridden)
    }

    @Test
    fun `开关非布尔裁决 InvalidSwitch`() {
        val outcome = depend(OffPolicy.READ_ONLY)
            .evaluate(SettingValue.IntValue(1), nightItems())
        assertEquals(true, outcome is SettingDepend.DependOutcome.InvalidSwitch)
    }
}

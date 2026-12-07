package io.legado.app.core.settings.items

import io.legado.app.core.settings.items.model.SettingGroup
import io.legado.app.core.settings.items.model.SettingItem
import io.legado.app.core.settings.items.model.SettingKey
import io.legado.app.core.settings.items.model.SettingType
import io.legado.app.core.settings.items.model.SettingValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * items/model 层单测（纯 JVM，只用 org.junit，禁 kotlin.test）。
 * 覆盖：空键拒绝、全角空白拒绝、path 拼接与反拆、六型类型标记、类型不符拒绝、
 * 写入 / 重置 / 默认判定、组内重名与跨组混入拒绝、查找与追加。
 */
class ItemsModelTest {

    private fun boolKey(name: String, group: String = "reader") =
        SettingKey(group, name, SettingType.BOOLEAN)

    private fun boolItem(
        name: String,
        group: String = "reader",
        current: Boolean = false,
        overridden: Boolean = false,
    ): SettingItem {
        val key = boolKey(name, group)
        return SettingItem(
            key = key,
            current = SettingValue.BoolValue(current),
            default = SettingValue.BoolValue(false),
            overridden = overridden,
        )
    }

    @Test
    fun `空分组构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            SettingKey("", "fontScale", SettingType.FLOAT)
        }
    }

    @Test
    fun `空名构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            SettingKey("reader", "  ", SettingType.BOOLEAN)
        }
    }

    @Test
    fun `全角空白名拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            SettingKey("reader", "　", SettingType.BOOLEAN)
        }
    }

    @Test
    fun `path 拼接为 group 点 name`() {
        assertEquals("reader.fontScale", boolKey("fontScale").path)
    }

    @Test
    fun `parse 全限定名成功`() {
        val parsed = SettingKey.parse("reader.fontScale", SettingType.FLOAT)
        assertNotNull(parsed)
        assertEquals("reader", parsed!!.group)
        assertEquals("fontScale", parsed.name)
    }

    @Test
    fun `parse 段不足返 null`() {
        assertNull(SettingKey.parse("fontScale", SettingType.FLOAT))
    }

    @Test
    fun `parse 点在首尾返 null`() {
        assertNull(SettingKey.parse(".reader", SettingType.FLOAT))
        assertNull(SettingKey.parse("reader.", SettingType.FLOAT))
    }

    @Test
    fun `布尔值类型标记为 BOOLEAN`() {
        assertEquals(SettingType.BOOLEAN, SettingValue.BoolValue(true).type)
    }

    @Test
    fun `整数与长整数类型标记各自正确`() {
        assertEquals(SettingType.INT, SettingValue.IntValue(1).type)
        assertEquals(SettingType.LONG, SettingValue.LongValue(1L).type)
    }

    @Test
    fun `浮点字符串枚举类型标记各自正确`() {
        assertEquals(SettingType.FLOAT, SettingValue.FloatValue(1f).type)
        assertEquals(SettingType.STRING, SettingValue.StringValue("x").type)
        assertEquals(SettingType.ENUM, SettingValue.EnumValue("slide", "pageAnim").type)
    }

    @Test
    fun `current 类型不符构造拒绝`() {
        val key = SettingKey("reader", "keepScreenOn", SettingType.BOOLEAN)
        assertThrows(IllegalArgumentException::class.java) {
            SettingItem(
                key = key,
                current = SettingValue.IntValue(1),
                default = SettingValue.BoolValue(false),
                overridden = false,
            )
        }
    }

    @Test
    fun `default 类型不符构造拒绝`() {
        val key = SettingKey("reader", "keepScreenOn", SettingType.BOOLEAN)
        assertThrows(IllegalArgumentException::class.java) {
            SettingItem(
                key = key,
                current = SettingValue.BoolValue(false),
                default = SettingValue.StringValue("x"),
                overridden = false,
            )
        }
    }

    @Test
    fun `set 后置为已改`() {
        val item = boolItem("keepScreenOn").set(SettingValue.BoolValue(true))
        assertTrue(item.overridden)
        assertEquals(true, (item.current as SettingValue.BoolValue).value)
    }

    @Test
    fun `reset 回默认且未改`() {
        val item = boolItem("keepScreenOn", current = true, overridden = true).reset()
        assertFalse(item.overridden)
        assertEquals(false, (item.current as SettingValue.BoolValue).value)
    }

    @Test
    fun `isDefault 按内容比较与 overridden 无关`() {
        val item = boolItem("keepScreenOn", current = false, overridden = true)
        assertTrue(item.isDefault())
    }

    @Test
    fun `组内重名拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            SettingGroup(
                id = "reader",
                title = "阅读",
                items = listOf(boolItem("fontScale"), boolItem("fontScale")),
            )
        }
    }

    @Test
    fun `混入别组项拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            SettingGroup(
                id = "reader",
                title = "阅读",
                items = listOf(boolItem("keepScreenOn", group = "sync")),
            )
        }
    }

    @Test
    fun `find 命中与未命中`() {
        val group = SettingGroup(
            id = "reader",
            title = "阅读",
            items = listOf(boolItem("keepScreenOn")),
        )
        assertNotNull(group.find("keepScreenOn"))
        assertNull(group.find("autoNight"))
    }

    @Test
    fun `plus 追加成功且重名拒绝`() {
        val group = SettingGroup(
            id = "reader",
            title = "阅读",
            items = listOf(boolItem("keepScreenOn")),
        )
        val extended = group.plus(boolItem("autoNight"))
        assertEquals(2, extended.size())
        assertThrows(IllegalArgumentException::class.java) {
            extended.plus(boolItem("keepScreenOn"))
        }
    }
}

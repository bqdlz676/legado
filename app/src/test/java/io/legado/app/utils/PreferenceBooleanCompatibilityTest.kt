package io.legado.app.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 旧版偏好布尔值兼容解析的契约守卫。
 *
 * 守的边界：字符串布尔去首尾空格后识别 true / false；既不是合法布尔、类型也不符的值回落默认值；null 同样回落默认，
 * 不让脏偏好把开关判成意外的一侧。
 */
class PreferenceBooleanCompatibilityTest {

    @Test
    fun `parse legacy string booleans`() {
        assertTrue(parseBooleanPreference("true", false))
        assertFalse(parseBooleanPreference(" false ", true))
    }

    @Test
    fun `invalid legacy value uses default`() {
        assertTrue(parseBooleanPreference("invalid", true))
        assertFalse(parseBooleanPreference(1, false))
    }

    @Test
    fun `null value falls back to default`() {
        assertTrue(parseBooleanPreference(null, true))
        assertFalse(parseBooleanPreference(null, false))
    }
}

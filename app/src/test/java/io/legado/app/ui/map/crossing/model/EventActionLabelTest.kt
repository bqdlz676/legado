package io.legado.app.ui.map.crossing.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * EventAction 标签解析单测：主标签 camelCase 与历史别名兼容口径。
 *
 * 把守：① 主标签 siegeEngine 解析到 SIEGE_ENGINE；② 旧素材 / 已落库旧战役遗留标签
 * "siege" 同义落到同一枚举；③ 别名解析大小写不敏感；④ 未知 / 空标签返回 null，不抛异常。
 */
class EventActionLabelTest {

    @Test
    fun `主标签 siegeEngine 解析为 SIEGE_ENGINE`() {
        assertEquals(EventAction.SIEGE_ENGINE, EventAction.fromLabel("siegeEngine"))
    }

    @Test
    fun `遗留别名 siege 同义落到 SIEGE_ENGINE`() {
        assertEquals(EventAction.SIEGE_ENGINE, EventAction.fromLabel("siege"))
        assertEquals(EventAction.SIEGE_ENGINE, EventAction.fromLabel("SIEGE"))
    }

    @Test
    fun `未知与空标签返回 null`() {
        assertNull(EventAction.fromLabel("noSuchAction"))
        assertNull(EventAction.fromLabel(null))
        assertNull(EventAction.fromLabel(""))
    }
}

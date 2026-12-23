package io.legado.app.ui.main.explore

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 发现页分组查询纯函数契约（从旧 `ExploreFragment` 壳层摘出的无状态收口件，见 [ExploreGroupMenuState]）。
 *
 * 〔搬迁口径〕旧壳的分组菜单勾选态、全部分组菜单、书源管理工具栏按钮属于已退役 View 壳行为；
 * 新发现 Compose 屏 [ExploreScreenHost] 的行级跳转经 [ExploreNavigation] 收口，旧壳菜单源码契约
 * 随壳移除。旧壳分组勾选 / 快速滚动条 / 分组菜单等行为在新屏无等价承接，缺口登记接线-TR2 回执。
 * 本测试只钉住仍被保留的纯解析语义，强度不降。
 */
class ExploreGroupMenuStateTest {

    @Test
    fun `group query parsing preserves exact group names`() {
        assertNull(exploreGroupFromQuery(null))
        assertNull(exploreGroupFromQuery("keyword"))
        assertEquals("", exploreGroupFromQuery("group:"))
        assertEquals("all", exploreGroupFromQuery("group:all"))
        assertEquals("manage", exploreGroupFromQuery("group:manage"))

        assertTrue(isExploreAllQuery(null))
        assertTrue(isExploreAllQuery("keyword"))
        assertFalse(isExploreAllQuery("group:"))
        assertFalse(isExploreAllQuery("group:missing"))
    }

    @Test
    fun `only existing groups remain selected`() {
        val groups = linkedSetOf("all", "manage", "novel")

        assertNull(selectedExploreGroup("keyword", groups))
        assertNull(selectedExploreGroup("group:missing", groups))
        assertEquals("all", selectedExploreGroup("group:all", groups))
        assertEquals("manage", selectedExploreGroup("group:manage", groups))
        assertEquals("novel", selectedExploreGroup("group:novel", groups))
    }
}

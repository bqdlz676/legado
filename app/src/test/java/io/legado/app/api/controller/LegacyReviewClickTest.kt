package io.legado.app.api.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 旧版段评 / 章评点击脚本的白名单契约守卫。
 *
 * 只放行段评 `getDP(段,章)` 与章评 `getZP(章)`：点击字段优先于同串里的 `js` 片段取用；
 * `getZS` 及其它脚本、以及参数不全的 `getDP` 一律解析为 null，避免旧链接挂到未登记的动作上。
 */
class LegacyReviewClickTest {

    @Test
    fun `only legacy paragraph and chapter review clicks are accepted`() {
        assertEquals(
            "getDP(12,3)",
            parseLegacyReviewClickScript(
                "http://,{\"style\":\"text\",\"js\":\"getDPSvg(3,0)\",\"click\":\"getDP(12,3)\"}"
            )
        )
        assertEquals(
            "getZP(3)",
            parseLegacyReviewClickScript(
                "http://,{'style':'full','click':'getZP(3)'}"
            )
        )
        assertNull(
            parseLegacyReviewClickScript(
                "http://,{\"style\":\"text\",\"click\":\"getZS(3)\"}"
            )
        )
        assertNull(
            parseLegacyReviewClickScript(
                "http://,{\"style\":\"text\",\"click\":\"getDP(3)\"}"
            )
        )
    }
}

package io.legado.app.help.artifact.provider

import io.legado.app.help.artifact.ArtifactCategory
import io.legado.app.help.artifact.registry.ArtifactRegistry
import io.legado.app.help.bubble.contract.MISSING_SOURCE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * D16 名食可达性回归（N-002 定案的守护测试）。
 *
 * 为什么需要这条测试：food 表下有 wine / dish 两条独立登记，适配层只按 slot.schemaType="wine"
 * 传代表 type；修复前 `query` 只查首条登记，名食 4 条永远点不到，且没有任何报错——静默缺口。
 * 本测试锁住三件事：dish 归属 FOOD 类、按 wine 入口能查到名食、查不到时仍是兜底壳而不是崩溃。
 */
class ArtifactFoodMultiRegistrationTest {

    /** 名食归属：dish 登记的 category 必须是 FOOD，否则同类并查不会把它带上。 */
    @Test
    fun dishRegistrationBelongsToFoodCategory() {
        val dish = ArtifactRegistry.byId("dish")
        assertEquals(ArtifactCategory.FOOD, dish?.category)
    }

    /** 并查可达：以适配层的代表 type（wine）查询名食条目，必须命中「八珍」本名。 */
    @Test
    fun dishEntryReachableThroughWineType() {
        val provider = RegistryEntityProvider()
        val content = provider.query("八珍", "wine", null)
        assertEquals("八珍", content.token)
        assertNotEquals(MISSING_SOURCE, content.source)
    }

    /** 名酒自身不被并查串类：查「杜康」仍返回杜康，不能因为并查把同名逻辑带偏。 */
    @Test
    fun wineStillResolvesItsOwnEntry() {
        val provider = RegistryEntityProvider()
        val content = provider.query("杜康", "wine", null)
        assertEquals("杜康", content.token)
    }

    /** 跨类别不串：名剑 type 查名食名称，必须走兜底（同表 artifact 与 food 不同表，不该命中）。 */
    @Test
    fun crossCategoryQueryFallsBack() {
        val provider = RegistryEntityProvider()
        val content = provider.query("八珍", "sword", null)
        assertEquals(MISSING_SOURCE, content.source)
    }
}

package io.legado.app.model.analyzeRule

import org.junit.Assert.assertEquals
import org.junit.Test
import io.legado.app.RhinoEvalTest
import org.junit.experimental.categories.Category

/**
 * JS 数组规则结果归一为元素列表的契约守卫。
 *
 * 守的边界：脚本返回的数组结果要转成可用元素列表，空槽被剔除、数值原样保留，规则侧拿到的是干净列表而非裸 JS 数组。
 */
@Category(RhinoEvalTest::class)
class AnalyzeRuleElementsNormalizationTest {

    @Test
    fun javascriptArrayResultsBecomeUsableElementLists() {
        val analyzeRule = AnalyzeRule().setContent("ignored")

        assertEquals(
            listOf(1, 2.0),
            analyzeRule.getElements("@js:[1, null, 2]"),
        )
    }
}

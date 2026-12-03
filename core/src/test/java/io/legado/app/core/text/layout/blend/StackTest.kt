package io.legado.app.core.text.layout.blend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Stack] 图层链顺序、空层跳过、空链回落与上限截断单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：空图层列表返底层标 noLayer；超上限截断标 overCap；alpha=0 空层
 * 被跳过不计入 applied；自下而上序逐层合成。
 */
class StackTest {

    /** ⑩空图层链返底层标 noLayer：不抛空指针，输出逐位等于底层。 */
    @Test
    fun `空图层链返回底层标 noLayer`() {
        val bottom = listOf(40, 80, 120)
        val result = Stack().stack(bottom, emptyList())
        assertTrue(result.noLayer)
        assertFalse(result.overCap)
        assertEquals(bottom, result.rgb)
        assertEquals(0, result.inputCount)
        assertEquals(0, result.appliedCount)
    }

    /** ⑩图层数超上限截断标 overCap：只保留自下而上前 N 层，计数回灌。 */
    @Test
    fun `超上限截断标 overCap`() {
        val layers = (1..5).map {
            Layer.of(listOf(it * 40, it * 20, 10), 0.5, BlendMode.NORMAL)
        }
        val result = Stack(maxLayers = 2).stack(listOf(0, 0, 0), layers)
        assertTrue(result.overCap)
        assertFalse(result.noLayer)
        assertEquals(5, result.inputCount)
        assertEquals(2, result.appliedCount)
    }

    /** ⑩补：默认上限 64；65 层截断标 overCap，只合成前 64 层，计数回灌。 */
    @Test
    fun `默认链长上限为六十四超层截断`() {
        assertEquals(64, Stack.DEFAULT_MAX_LAYERS)
        val layers = (1..65).map {
            Layer.of(listOf(it, it, it), 1.0, BlendMode.NORMAL)
        }
        val result = Stack().stack(listOf(0, 0, 0), layers)
        assertTrue(result.overCap)
        assertFalse(result.noLayer)
        assertEquals(65, result.inputCount)
        assertEquals(64, result.appliedCount)
    }

    /** ⑨空层在链中被跳过：不计 applied，结果等同底层。 */
    @Test
    fun `空层被跳过不参与合成`() {
        val bottom = listOf(60, 60, 60)
        val layers = listOf(
            Layer.of(listOf(200, 100, 50), 0.0, BlendMode.NORMAL),
            Layer.of(listOf(200, 100, 50), 0.0, BlendMode.NORMAL),
        )
        val result = Stack().stack(bottom, layers)
        assertEquals(2, result.inputCount)
        assertEquals(0, result.appliedCount)
        assertEquals(2, result.skippedEmpty)
        assertEquals(bottom, result.rgb)
    }

    /** 自下而上序：首元素贴底层，末元素在最上；两层 NORMAL 半透合成可复算。 */
    @Test
    fun `自下而上逐层合成`() {
        val layers = listOf(
            Layer.of(listOf(100, 100, 100), 0.5, BlendMode.NORMAL),
            Layer.of(listOf(200, 100, 0), 1.0, BlendMode.NORMAL),
        )
        val result = Stack().stack(listOf(0, 0, 0), layers)
        assertEquals(2, result.appliedCount)
        // 第一层半透：0.5*(100,100,100)=(50,50,50)；第二层不透覆盖为 (200,100,0)。
        assertEquals(listOf(200, 100, 0), result.rgb)
    }
}

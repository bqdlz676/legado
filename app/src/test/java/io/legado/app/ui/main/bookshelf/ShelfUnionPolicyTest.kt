package io.legado.app.ui.main.bookshelf

import io.legado.app.ui.motion.contract.GlyphFrame
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [ShelfUnionPolicy] 纯 JVM 单测：覆盖书架并集三条语义——
 * 1. `gridSpanCount` 保留后网格列数按桥推值原样生效（不再退回 198 硬编码两列，也不设上限）；
 * 2. `reduceMotion` 打开时动效整层关闭；
 * 3. 书名单一渲染路径：帧缺失处取恒等帧（offset 0 / alpha 1），无第二条"无帧"分支。
 *
 * 不依赖 Compose / Context / Dispatcher；每条用例至少一处真断言。
 */
class ShelfUnionPolicyTest {

    @Test
    fun `gridSpanCount 保留后网格列数按桥推值生效 不硬编码两列`() {
        assertEquals(3, ShelfUnionPolicy.effectiveGridColumns(3))
        assertEquals(2, ShelfUnionPolicy.effectiveGridColumns(2))
        assertEquals(4, ShelfUnionPolicy.effectiveGridColumns(4))
    }

    @Test
    fun `网格列数不设上限 宽屏该多少列就多少列`() {
        // 上限截断属于能力降级：9 列 / 100 列必须原样透传，而不是被压回某个常量
        assertEquals(9, ShelfUnionPolicy.effectiveGridColumns(9))
        assertEquals(100, ShelfUnionPolicy.effectiveGridColumns(100))
    }

    @Test
    fun `网格列数非正时顶到物理下限一列`() {
        assertEquals(ShelfUnionPolicy.MIN_COLUMNS, ShelfUnionPolicy.effectiveGridColumns(0))
        assertEquals(ShelfUnionPolicy.MIN_COLUMNS, ShelfUnionPolicy.effectiveGridColumns(-5))
        assertEquals(1, ShelfUnionPolicy.MIN_COLUMNS)
    }

    @Test
    fun `reduceMotion 打开时前倾散字墨滴三层一律停用`() {
        assertEquals(false, ShelfUnionPolicy.motionEnabled(reduceMotion = true, gateEnabled = true))
        assertEquals(false, ShelfUnionPolicy.motionEnabled(reduceMotion = true, gateEnabled = false))
    }

    @Test
    fun `reduceMotion 关闭且单闸放行时动效启用`() {
        assertEquals(true, ShelfUnionPolicy.motionEnabled(reduceMotion = false, gateEnabled = true))
        assertEquals(false, ShelfUnionPolicy.motionEnabled(reduceMotion = false, gateEnabled = false))
    }

    @Test
    fun `无帧时书名逐字取恒等帧 与198原件getOrElse同义 不是另一条渲染路径`() {
        val title = "山海经疏"
        val frames = emptyList<GlyphFrame>()
        title.forEachIndexed { index, _ ->
            val frame = ShelfUnionPolicy.titleFrame(index, frames)
            assertEquals(GlyphFrame.Identity, frame)
            assertEquals(0f, frame.x, 0f)
            assertEquals(0f, frame.y, 0f)
            assertEquals(1f, frame.alpha, 0f)
        }
    }

    @Test
    fun `有帧时逐字取对应帧 越界部分取恒等帧`() {
        val moved = GlyphFrame(0.1f, 0.2f, 0.9f, settled = false)
        val frames = listOf(moved, GlyphFrame(0.3f, 0.3f, 1f, settled = true))
        assertEquals(moved, ShelfUnionPolicy.titleFrame(0, frames))
        assertEquals(1f, ShelfUnionPolicy.titleFrame(1, frames).alpha, 0f)
        assertEquals(GlyphFrame.Identity, ShelfUnionPolicy.titleFrame(2, frames))
    }

    @Test
    fun `帧表为空或越界一律不抛异常`() {
        assertEquals(GlyphFrame.Identity, ShelfUnionPolicy.titleFrame(0, emptyList()))
        assertEquals(GlyphFrame.Identity, ShelfUnionPolicy.titleFrame(7, emptyList()))
        assertEquals(GlyphFrame.Identity, ShelfUnionPolicy.titleFrame(-1, emptyList()))
    }
}

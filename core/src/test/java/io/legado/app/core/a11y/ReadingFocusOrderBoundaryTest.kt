package io.legado.app.core.a11y

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReadingFocusOrder] 接线竖切边界单测（纯 JVM，只用 org.junit，不依赖 Android / 平台）。
 *
 * 本文件聚焦本单要求的四类边界：横排方向、竖排方向、空列表、单元素，并补一条「输出索引
 * 不越界」收口：经剔除 / 合并后，每个保留项的 [FocusItem.originIndex] 必须落在原始输入下标
 * 区间内，不出现负数或越界序号。断言口径回源生产件 KDoc：视觉顺序优先、空序列闸、
 * 全等坐标回退插入序号稳定序。本文件不改生产件，不跑编译、不接渲染层。
 */
class ReadingFocusOrderBoundaryTest {

    /** 取就绪态；非 Ready 态先由类型断言卡住，避免对空序取字段。 */
    private fun ready(result: FocusOrder): FocusOrder.Ready = result as FocusOrder.Ready

    /** 元素构造捷径：默认非装饰、不可交互、坐标原点；逐用例覆盖差异字段。 */
    private fun el(
        id: String,
        type: FocusElementType,
        x: Int = 0,
        y: Int = 0,
        text: String? = null,
        decorative: Boolean = false,
        interactive: Boolean = false,
        level: Int = 0,
    ) = FocusElement(
        id = id,
        type = type,
        decorative = decorative,
        interactive = interactive,
        point = VisualPoint(x, y),
        semanticText = text,
        headingLevel = level,
    )

    @Test
    fun `横排方向先上后下同行先左后右`() {
        // 红点：行序 / 列序颠倒，或同行左右错序，本用例红。
        val elements = listOf(
            el("p1", FocusElementType.BODY_PARAGRAPH, x = 10, y = 20, text = "乙"),
            el("h1", FocusElementType.CHAPTER_HEADING, x = 10, y = 0, text = "章", level = 1),
            el("p2", FocusElementType.BODY_PARAGRAPH, x = 80, y = 20, text = "丙"),
            el("p3", FocusElementType.BODY_PARAGRAPH, x = 10, y = 40, text = "丁"),
        )
        val items = ready(ReadingFocusOrder.plan(elements, ReadingDirection.HORIZONTAL)).mainFlow
        assertEquals(listOf("h1", "p1", "p2", "p3"), items.map { it.elementId })
    }

    @Test
    fun `竖排方向先右后左同列先上后下`() {
        // 红点：竖排主轴仍按横向，或同列上下错序，本用例红。
        val elements = listOf(
            el("b", FocusElementType.BODY_PARAGRAPH, x = 40, y = 10, text = "乙"),
            el("a", FocusElementType.BODY_PARAGRAPH, x = 100, y = 10, text = "甲"),
            el("c", FocusElementType.BODY_PARAGRAPH, x = 100, y = 60, text = "丙"),
        )
        val items = ready(ReadingFocusOrder.plan(elements, ReadingDirection.VERTICAL)).mainFlow
        assertEquals(listOf("a", "c", "b"), items.map { it.elementId })
    }

    @Test
    fun `空列表落入空输入态不崩`() {
        // 红点：空表抛异常、产出空 Ready 或其它分型，本用例红。
        val result = ReadingFocusOrder.plan(emptyList())
        assertTrue(result is FocusOrder.EmptyInput)
    }

    @Test
    fun `单元素就绪且索引落零`() {
        // 红点：单元素未进 Ready 态、朗读文本为空，或 originIndex 非 0，本用例红。
        val elements = listOf(
            el("only", FocusElementType.BODY_PARAGRAPH, x = 10, y = 20, text = "唯一正文段"),
        )
        val readyOrder = ready(ReadingFocusOrder.plan(elements))
        val item = readyOrder.mainFlow.single()
        assertEquals("only", item.elementId)
        assertEquals(0, item.originIndex)
        assertTrue(item.readableText.isNotEmpty())
    }

    @Test
    fun `剔除合并后输出索引全部落在原始下标区间内`() {
        // 红点：任一保留项 originIndex 为负、超出原始输入上界，或指向不存在的序号，本用例红。
        val elements = listOf(
            el("p1", FocusElementType.BODY_PARAGRAPH, x = 10, y = 0, text = "首段"),
            el("decor", FocusElementType.IMAGE, decorative = true),
            el("p2", FocusElementType.BODY_PARAGRAPH, x = 10, y = 20, text = "次段"),
            el("dup", FocusElementType.BODY_PARAGRAPH, x = 10, y = 40, text = "重复首现"),
            el("dup", FocusElementType.BODY_PARAGRAPH, x = 10, y = 60, text = "重复后续"),
            el("dead", FocusElementType.FLOAT_ACTION_BAR, interactive = false),
        )
        val readyOrder = ready(ReadingFocusOrder.plan(elements))
        val retained = readyOrder.mainFlow + readyOrder.floating
        val size = elements.size
        retained.forEach { item ->
            assertTrue("originIndex 不得为负：${item.originIndex}", item.originIndex >= 0)
            assertTrue(
                "originIndex 不得越出原始下标上界 $size：${item.originIndex}",
                item.originIndex < size,
            )
        }
        // 下标与原始插入位置对应：首段序号 0、次段序号 2、重复首现序号 3。
        val byId = retained.associate { it.elementId to it.originIndex }
        assertEquals(0, byId["p1"])
        assertEquals(2, byId["p2"])
        assertEquals(3, byId["dup"])
    }
}

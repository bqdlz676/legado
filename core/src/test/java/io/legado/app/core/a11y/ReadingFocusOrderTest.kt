package io.legado.app.core.a11y

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReadingFocusOrder] 无障碍朗读焦点顺序与语义角色单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：视觉顺序优先、装饰性跳过、浮动条后置；批注脚注就近归组、
 * 嵌套继承；坐标全等回退插入序号稳定序；重复 id 首现保留；图片 / 文本缺失按类型兜底；
 * 浮层相邻小按钮合并不超上限；长段只标切块不切。每条用例标注「改坏哪条规则会让它红」。
 * 本文件不改动生产件，不跑编译、不接渲染层；字符级切块交 voice 件，本件不重复实现。
 */
class ReadingFocusOrderTest {

    /** 取就绪态；非 Ready 态由类型断言先卡住，避免对空序取字段。 */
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
        parentId: String? = null,
        childIds: List<String> = emptyList(),
        alt: String? = null,
    ) = FocusElement(
        id = id,
        type = type,
        decorative = decorative,
        interactive = interactive,
        point = VisualPoint(x, y),
        semanticText = text,
        headingLevel = level,
        parentId = parentId,
        childIds = childIds,
        altText = alt,
    )

    @Test
    fun `空元素序列返回空输入态`() {
        // 红点：空表未落 EmptyInput，或抛异常，本用例红。
        val result = ReadingFocusOrder.plan(emptyList())
        assertTrue(result is FocusOrder.EmptyInput)
    }

    @Test
    fun `全装饰性产出空序不崩`() {
        // 红点：全装饰时仍产出焦点项，或抛异常，本用例红。
        val elements = listOf(
            el("d1", FocusElementType.BODY_PARAGRAPH, decorative = true, text = "甲"),
            el("d2", FocusElementType.IMAGE, decorative = true),
        )
        val result = ReadingFocusOrder.plan(elements)
        assertTrue(result is FocusOrder.AllDecorative)
        val all = result as FocusOrder.AllDecorative
        assertEquals(2, all.skipped.size)
        assertTrue(all.skipped.all { it.reason == SkipReason.DECORATIVE })
    }

    @Test
    fun `横排先上后下同行先左后右`() {
        // 红点：行序 / 列序颠倒，或同行左右错序，本用例红。
        val elements = listOf(
            el("p1", FocusElementType.BODY_PARAGRAPH, x = 10, y = 20, text = "乙"),
            el("h1", FocusElementType.CHAPTER_HEADING, x = 10, y = 0, text = "章", level = 1),
            el("p2", FocusElementType.BODY_PARAGRAPH, x = 80, y = 20, text = "丙"),
            el("p3", FocusElementType.BODY_PARAGRAPH, x = 10, y = 40, text = "丁"),
        )
        val items = ready(ReadingFocusOrder.plan(elements)).mainFlow
        assertEquals(listOf("h1", "p1", "p2", "p3"), items.map { it.elementId })
    }

    @Test
    fun `竖排先右后左同列先上后下`() {
        // 红点：竖排主轴仍按横向，或同列上下错序，本用例红。
        val elements = listOf(
            el("b", FocusElementType.BODY_PARAGRAPH, x = 40, y = 10, text = "乙"),
            el("a", FocusElementType.BODY_PARAGRAPH, x = 100, y = 10, text = "甲"),
            el("c", FocusElementType.BODY_PARAGRAPH, x = 100, y = 60, text = "丙"),
        )
        val items = ready(
            ReadingFocusOrder.plan(elements, ReadingDirection.VERTICAL),
        ).mainFlow
        assertEquals(listOf("a", "c", "b"), items.map { it.elementId })
    }

    @Test
    fun `坐标全等回退插入序号稳定序`() {
        // 红点：全等坐标顺序依赖哈希 / 不确定量，两次结果可能颠倒，本用例红。
        val elements = listOf(
            el("first", FocusElementType.BODY_PARAGRAPH, x = 5, y = 5, text = "甲"),
            el("second", FocusElementType.BODY_PARAGRAPH, x = 5, y = 5, text = "乙"),
        )
        val items = ready(ReadingFocusOrder.plan(elements)).mainFlow
        assertEquals(listOf("first", "second"), items.map { it.elementId })
        assertEquals(0, items[0].originIndex)
        assertEquals(1, items[1].originIndex)
    }

    @Test
    fun `装饰性元素跳过不进焦点树`() {
        // 红点：装饰项混入朗读序，或跳过原因标错，本用例红。
        val elements = listOf(
            el("p1", FocusElementType.BODY_PARAGRAPH, text = "正文"),
            el(" deco", FocusElementType.IMAGE, decorative = true, alt = "花纹"),
        )
        val result = ready(ReadingFocusOrder.plan(elements))
        assertEquals(listOf("p1"), result.mainFlow.map { it.elementId })
        assertEquals(1, result.skipped.size)
        assertEquals(" deco", result.skipped[0].elementId)
        assertEquals(SkipReason.DECORATIVE, result.skipped[0].reason)
    }

    @Test
    fun `章标题映射标题角色带层级hotword`() {
        // 红点：标题角色串成段落，或层级 hotword 缺失，本用例红。
        val elements = listOf(
            el("h1", FocusElementType.CHAPTER_HEADING, text = "林黛玉进贾府", level = 1),
        )
        val item = ready(ReadingFocusOrder.plan(elements)).mainFlow.single()
        assertEquals(FocusRole.HEADING, item.role)
        assertTrue(item.readableText.startsWith("标题（第 1 级）"))
        assertTrue(item.readableText.contains("林黛玉进贾府"))
    }

    @Test
    fun `批注就近归组到最近正文段`() {
        // 红点：批注挂错锚点，或组内注排到锚点之前，本用例红。
        val elements = listOf(
            el("p1", FocusElementType.BODY_PARAGRAPH, x = 10, y = 20, text = "甲段"),
            el("note1", FocusElementType.ANNOTATION, x = 12, y = 25, text = "眉批"),
            el("p2", FocusElementType.BODY_PARAGRAPH, x = 10, y = 120, text = "乙段"),
        )
        val result = ready(ReadingFocusOrder.plan(elements))
        val note = result.mainFlow.first { it.elementId == "note1" }
        assertEquals("p1", note.groupId)
        assertEquals(listOf("p1", "note1", "p2"), result.mainFlow.map { it.elementId })
        assertEquals(listOf("note1"), result.groups.single().noteIds)
    }

    @Test
    fun `脚注注角色与批注按子类区分`() {
        // 红点：脚注角色串类，或 noteKind 丢失，本用例红。
        val elements = listOf(
            el("p1", FocusElementType.BODY_PARAGRAPH, x = 10, y = 20, text = "正文"),
            el("fn1", FocusElementType.FOOTNOTE, x = 12, y = 24, text = "出处"),
        )
        val fn = ready(ReadingFocusOrder.plan(elements)).mainFlow.last()
        assertEquals(FocusRole.NOTE, fn.role)
        assertEquals(NoteKind.FOOTNOTE, fn.noteKind)
        assertTrue(fn.readableText.startsWith("脚注："))
    }

    @Test
    fun `嵌套批注继承父注所在组`() {
        // 红点：子注未继承父注组，另挂远处锚点，本用例红。
        val elements = listOf(
            el("p1", FocusElementType.BODY_PARAGRAPH, x = 10, y = 20, text = "正文"),
            el("noteParent", FocusElementType.ANNOTATION, x = 12, y = 25, text = "父批"),
            el("noteChild", FocusElementType.ANNOTATION, x = 14, y = 26, text = "子批", parentId = "noteParent"),
        )
        val result = ready(ReadingFocusOrder.plan(elements))
        val child = result.mainFlow.first { it.elementId == "noteChild" }
        assertEquals("p1", child.groupId)
    }

    @Test
    fun `父注被剔除时子注降级挂就近锚点`() {
        // 红点：父注装饰剔除后子注悬空无组，或抛异常，本用例红。
        val elements = listOf(
            el("p1", FocusElementType.BODY_PARAGRAPH, x = 10, y = 20, text = "正文"),
            el("parent", FocusElementType.ANNOTATION, decorative = true, text = "父批"),
            el("child", FocusElementType.ANNOTATION, x = 12, y = 25, text = "子批", parentId = "parent"),
        )
        val result = ready(ReadingFocusOrder.plan(elements))
        val child = result.mainFlow.first { it.elementId == "child" }
        assertEquals("p1", child.groupId)
        assertEquals(SkipReason.DECORATIVE, result.skipped.single().reason)
    }

    @Test
    fun `浮动条整体后置到正文流之后`() {
        // 红点：浮层混入正文流序，或浮层排在正文之前，本用例红。
        val elements = listOf(
            el("fab", FocusElementType.FLOAT_ACTION_BAR, x = 500, y = 10, interactive = true, text = "目录"),
            el("p1", FocusElementType.BODY_PARAGRAPH, x = 10, y = 20, text = "正文"),
            el("pager", FocusElementType.PAGER_BAR, x = 500, y = 400, interactive = true, text = "翻页"),
        )
        val result = ready(ReadingFocusOrder.plan(elements))
        assertEquals(listOf("p1"), result.mainFlow.map { it.elementId })
        assertEquals(listOf("fab", "pager"), result.floating.map { it.elementId })
    }

    @Test
    fun `不可交互浮层按装饰性浮层跳过`() {
        // 红点：不可交互浮层仍进焦点树，或跳过原因标成装饰性，本用例红。
        val elements = listOf(
            el("p1", FocusElementType.BODY_PARAGRAPH, text = "正文"),
            el("deadFab", FocusElementType.FLOAT_ACTION_BAR, interactive = false),
        )
        val result = ready(ReadingFocusOrder.plan(elements))
        assertTrue(result.floating.isEmpty())
        assertEquals(SkipReason.NON_INTERACTIVE_FLOAT, result.skipped.single().reason)
    }

    @Test
    fun `图片无替代文本走兜底词`() {
        // 红点：缺 alt 缺语义时抛异常或读出空串，本用例红。
        val elements = listOf(el("img1", FocusElementType.IMAGE, x = 10, y = 20))
        val item = ready(ReadingFocusOrder.plan(elements)).mainFlow.single()
        assertEquals(FocusRole.IMAGE, item.role)
        assertEquals(ReadingFocusOrder.IMAGE_MISSING_ALT, item.readableText)
    }

    @Test
    fun `图片有替代文本优先使用alt`() {
        // 红点：alt 被语义文本覆盖，或优先级颠倒，本用例红。
        val elements = listOf(
            el("img1", FocusElementType.IMAGE, x = 10, y = 20, text = "文件名残留", alt = "绢帛底纹"),
        )
        val item = ready(ReadingFocusOrder.plan(elements)).mainFlow.single()
        assertEquals("绢帛底纹", item.readableText)
    }

    @Test
    fun `表格映射列表角色并标注格数`() {
        // 红点：表格角色串成段落，或格数提示缺失，本用例红。
        val elements = listOf(
            el("tbl1", FocusElementType.TABLE, x = 10, y = 20, text = "年表", childIds = listOf("c1", "c2", "c3", "c4")),
        )
        val item = ready(ReadingFocusOrder.plan(elements)).mainFlow.single()
        assertEquals(FocusRole.LIST, item.role)
        assertTrue(item.readableText.contains("4 格"))
        assertTrue(item.readableText.contains("年表"))
    }

    @Test
    fun `相邻小按钮合并保留子id不超上限`() {
        // 红点：相邻按钮未合并 / 子 id 丢失，或远隔按钮被误并入组，本用例红。
        val elements = listOf(
            el("b1", FocusElementType.FLOAT_ACTION_BAR, x = 10, y = 10, interactive = true, text = "书签"),
            el("b2", FocusElementType.FLOAT_ACTION_BAR, x = 30, y = 10, interactive = true, text = "目录"),
            el("b3", FocusElementType.FLOAT_ACTION_BAR, x = 50, y = 10, interactive = true, text = "夜间"),
            el("b4", FocusElementType.FLOAT_ACTION_BAR, x = 200, y = 10, interactive = true, text = "设置"),
        )
        val floating = ready(ReadingFocusOrder.plan(elements)).floating
        assertEquals(2, floating.size)
        val merged = floating.first()
        assertEquals(FocusRole.BUTTON, merged.role)
        assertEquals(listOf("b1", "b2", "b3"), merged.mergedIds)
        assertTrue(merged.readableText.startsWith("操作组："))
        assertEquals("b4", floating.last().elementId)
        assertTrue(floating.last().mergedIds.isEmpty())
    }

    @Test
    fun `重复id首现保留后续跳过`() {
        // 红点：重复 id 双双进序，或首现被剔除，本用例红。
        val elements = listOf(
            el("dup", FocusElementType.BODY_PARAGRAPH, y = 0, text = "首现"),
            el("dup", FocusElementType.BODY_PARAGRAPH, y = 20, text = "重复"),
        )
        val result = ready(ReadingFocusOrder.plan(elements))
        assertEquals(listOf("dup"), result.mainFlow.map { it.elementId })
        assertEquals(SkipReason.DUPLICATE_ID, result.skipped.single().reason)
    }

    @Test
    fun `长段标记切块短段不标`() {
        // 红点：长段漏标切块提示，或短段误标，本用例红。
        val long = "字".repeat(ReadingFocusOrder.LONG_PARAGRAPH_CHARS + 1)
        val elements = listOf(
            el("long", FocusElementType.BODY_PARAGRAPH, y = 0, text = long),
            el("short", FocusElementType.BODY_PARAGRAPH, y = 20, text = "短段"),
        )
        val items = ready(ReadingFocusOrder.plan(elements)).mainFlow
        assertTrue(items.first { it.elementId == "long" }.needsChunk)
        assertFalse(items.first { it.elementId == "short" }.needsChunk)
    }

    @Test
    fun `语义文本缺失正文段兜底不崩`() {
        // 红点：缺文本抛异常或读出 null，本用例红。
        val elements = listOf(el("p1", FocusElementType.BODY_PARAGRAPH, x = 10, y = 20))
        val item = ready(ReadingFocusOrder.plan(elements)).mainFlow.single()
        assertEquals(FocusRole.PARAGRAPH, item.role)
        assertTrue(item.readableText.isNotEmpty())
        assertNull(item.groupId)
    }

    @Test
    fun `浮条压在正文坐标上方仍后置`() {
        // 红点：浮层因坐标靠上被排进正文流前部，本用例红。
        val elements = listOf(
            el("fab", FocusElementType.FLOAT_ACTION_BAR, x = 500, y = 0, interactive = true, text = "工具"),
            el("p1", FocusElementType.BODY_PARAGRAPH, x = 10, y = 30, text = "正文"),
        )
        val result = ready(ReadingFocusOrder.plan(elements))
        assertEquals(listOf("p1"), result.mainFlow.map { it.elementId })
        assertEquals(listOf("fab"), result.floating.map { it.elementId })
    }

    @Test
    fun `十万级规模两次规划逐字段一致不崩`() {
        // 红点：规模放大后超时崩溃，或两次结果不确定 / 顺序漂移，本用例红。
        val elements = buildLargeSet(100_000)
        val first = ReadingFocusOrder.plan(elements)
        val second = ReadingFocusOrder.plan(elements)
        val a = ready(first)
        val b = ready(second)
        assertEquals(a.mainFlow.map { it.elementId }, b.mainFlow.map { it.elementId })
        assertEquals(a.floating.map { it.elementId }, b.floating.map { it.elementId })
        assertEquals(a.skipped.map { it.elementId }, b.skipped.map { it.elementId })
        // 相邻浮层按钮已归并为同一焦点组：合并组按 mergedIds 记账（已含首项 id），
        // 单项按 elementId 记账，不重复计首项；而非按焦点条目数。
        val accounted = a.mainFlow.map { it.elementId } +
            a.floating.flatMap {
                if (it.mergedIds.isEmpty()) listOf(it.elementId) else it.mergedIds
            } +
            a.skipped.map { it.elementId }
        assertEquals(100_000, accounted.size)
    }

    /** 规模夹具：99_990 正文段 + 5 注 + 5 浮层；坐标按行列铺开，id 唯一。 */
    private fun buildLargeSet(total: Int): List<FocusElement> {
        val list = mutableListOf<FocusElement>()
        for (i in 0 until total) {
            val type = when {
                i % 20_000 == 19_999 -> FocusElementType.FOOTNOTE
                i >= total - 5 -> FocusElementType.FLOAT_ACTION_BAR
                else -> FocusElementType.BODY_PARAGRAPH
            }
            val interactive = type == FocusElementType.FLOAT_ACTION_BAR
            list += FocusElement(
                id = "e$i",
                type = type,
                interactive = interactive,
                point = VisualPoint(x = i % 1_000, y = i / 1_000),
                semanticText = "段$i",
            )
        }
        return list
    }
}

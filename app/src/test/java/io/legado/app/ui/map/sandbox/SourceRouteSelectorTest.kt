package io.legado.app.ui.map.sandbox

import io.legado.app.ui.map.MapShellEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 恒在「回原文」控件路由选择单测（MAP-ENTER-01 F4；纯 JVM，不引 Android / Compose 运行时）。
 *
 * 覆盖：选中卡优先取卡内载荷；无选中卡回落场景首处地点；场景也缺省时回落 bookKey、章节引文为 null。
 */
class SourceRouteSelectorTest {

    private fun place(
        id: String,
        chapter: Int?,
        quote: String?,
    ): LiteraturePlace = LiteraturePlace(
        id = id,
        name = id,
        type = "garden",
        x = 50.0,
        y = 50.0,
        elevation = 0.0,
        parentId = null,
        patchRef = null,
        sourceChapter = chapter,
        sourceQuote = quote,
        tags = emptyList(),
    )

    private fun sceneOf(places: List<LiteraturePlace>): LiteratureScene = LiteratureScene(
        bookKey = "honglou",
        bookTitle = "红楼梦",
        places = places,
        persons = emptyList(),
        events = emptyList(),
        report = LiteratureLoadReport(
            bookKey = "honglou",
            placeCount = places.size,
            personCount = 0,
            eventCount = 0,
            dropped = 0,
            danglingRefs = 0,
            unknownTypes = 0,
            synthetic = true,
        ),
    )

    private fun card(
        placeId: String,
        chapter: Int?,
        quote: String?,
    ): LiteraturePlaceCard = LiteraturePlaceCard(
        placeId = placeId,
        name = placeId,
        type = "garden",
        sourceChapter = chapter,
        sourceQuote = quote,
        tags = emptyList(),
        persons = emptyList(),
        events = emptyList(),
    )

    @Test
    fun `选中地点卡优先携带卡内章节与引文`() {
        val scene = sceneOf(listOf(place("p_root", 16, "root引文"), place("p_yihong", 17, "怡红引文")))
        val route = SourceRouteSelector.resolve(
            card = card("p_yihong", 17, "怡红引文"),
            scene = scene,
            bookKey = "honglou",
        )
        assertEquals("p_yihong", route.placeId)
        assertEquals(17, route.sourceChapter)
        assertEquals("怡红引文", route.sourceQuote)
    }

    @Test
    fun `无选中卡片回落场景首处地点锚点`() {
        val scene = sceneOf(listOf(place("p_root", 16, "root引文"), place("p_yihong", 17, "怡红引文")))
        val route = SourceRouteSelector.resolve(card = null, scene = scene, bookKey = "honglou")
        assertEquals("p_root", route.placeId)
        assertEquals(16, route.sourceChapter)
        assertEquals("root引文", route.sourceQuote)
    }

    @Test
    fun `场景也为空回落 bookKey 且章节引文为 null`() {
        val route = SourceRouteSelector.resolve(card = null, scene = null, bookKey = "honglou")
        assertEquals("honglou", route.placeId)
        assertNull(route.sourceChapter)
        assertNull(route.sourceQuote)
    }
}

package io.legado.app.ui.main.discover

import io.legado.app.ui.card.HeroKind
import io.legado.app.ui.card.SourceLicense
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Q-855 马恩党史区骨架单测（纯 JVM，不引 Android / Compose 运行时）。
 *
 * 覆盖：
 * 1. [OfflineEmptyHeroSource] 离线空实现恒返空列表，不联网、不写死条目；
 * 2. [HeroSource] 新槽位字段经映射透传到 [HeroCardDraft]；
 * 3. 新字段全 null 的组合映射不崩，列表归一为空列表、许可保留 null。
 *
 * 样例全部为合成串，无语料种子依赖、无真实史实条目。
 */
class HeroSkeletonTest {

    @Test
    fun `offline empty hero source returns empty list without entries`() {
        val items = OfflineEmptyHeroSource.load()
        assertEquals(emptyList<HeroSource>(), items)
    }

    @Test
    fun `hero draft passes through new slot fields and license`() {
        val license = SourceLicense(
            sourceName = "synthetic-source",
            licenseType = "CC0-synthetic",
            licenseUrl = "https://example.invalid/license",
            cacheableOffline = false,
        )
        val source = HeroSource(
            kind = HeroKind.Marx,
            title = "  synthetic-title ",
            events = listOf("  evt-a ", "evt-b"),
            works = listOf("work-a"),
            concepts = listOf("concept-a"),
            tracks = listOf("track-a"),
            license = license,
        )

        val draft = source.toHeroDraft()
        assertEquals("synthetic-title", draft.title)
        assertEquals(listOf("evt-a", "evt-b"), draft.events)
        assertEquals(listOf("work-a"), draft.works)
        assertEquals(listOf("concept-a"), draft.concepts)
        assertEquals(listOf("track-a"), draft.tracks)
        assertEquals(license, draft.license)
    }

    @Test
    fun `hero draft with all new fields null normalizes empty without crash`() {
        val source = HeroSource(
            kind = HeroKind.Cpc,
            title = "synthetic-title",
            subtitle = null,
            yearStart = null,
            yearEnd = null,
            events = null,
            works = null,
            concepts = null,
            tracks = null,
            license = null,
        )

        val draft = source.toHeroDraft()
        assertEquals(emptyList<String>(), draft.events)
        assertEquals(emptyList<String>(), draft.works)
        assertEquals(emptyList<String>(), draft.concepts)
        assertEquals(emptyList<String>(), draft.tracks)
        assertNull(draft.license)
        assertEquals("", draft.subtitle)
        assertEquals("", draft.yearStart)
        assertEquals("", draft.yearEnd)
    }
}

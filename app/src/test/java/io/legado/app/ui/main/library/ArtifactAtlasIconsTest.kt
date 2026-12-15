package io.legado.app.ui.main.library

import io.legado.app.help.artifact.registry.ArtifactRegistry
import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 名物图鉴类目图标映射单测（切片-24 `NAME_CATEGORIES` 落点）。
 *
 * 为什么测这条：类目横排本轮按登记 id 落 16 枚 `CAT_*` 矢量图；断言已落位集合 =
 * `NAME_CATEGORIES` 去掉尚无入口的典故枚，名酒 / 名食拆类各挂一枚，名锦名瓷服饰、神仙
 * 两类回落纯文字。注册表扩类时本测会钉住「新类要么有图、要么显式 null」，不静默漏挂。
 * 纯 JVM：不构造 Context、不测像素。
 */
class ArtifactAtlasIconsTest {

    /** 本轮图鉴页无入口、暂未落位的类目图标（典故归典故名录宿主）。 */
    private val unwiredHere = setOf(InkIconSet.CAT_ALLUSION)

    @Test
    fun pinned_covers_name_categories_excluding_unwired() {
        val expected = InkIconSet.NAME_CATEGORIES.filterNot { it in unwiredHere }.toSet()
        assertEquals(expected, ArtifactAtlasIcons.pinned.toSet())
        assertEquals(16, ArtifactAtlasIcons.pinned.size)
        assertEquals(16, ArtifactAtlasIcons.pinned.toSet().size)
        assertTrue(ArtifactAtlasIcons.pinned.all { it > 0 })
    }

    @Test
    fun wine_and_dish_split_into_two_icons() {
        // F-07 名酒 / 名食拆两条登记：酒壶挂 wine，碗食挂 dish，不共用一枚。
        assertEquals(InkIconSet.CAT_WINE, ArtifactAtlasIcons.iconFor("wine"))
        assertEquals(InkIconSet.CAT_FOOD, ArtifactAtlasIcons.iconFor("dish"))
    }

    @Test
    fun every_registration_resolves_either_icon_or_explicit_null() {
        // 无图标的两类（textile 名锦名瓷服饰 / deity 神仙）显式 null，其余登记都必须有图。
        val nullIds = ArtifactRegistry.REGISTRATIONS
            .filter { ArtifactAtlasIcons.iconFor(it.id) == null }
            .map { it.id }
            .toSet()
        assertEquals(setOf("textile", "deity"), nullIds)
        ArtifactRegistry.REGISTRATIONS.forEach { registration ->
            if (registration.id !in nullIds) {
                assertTrue(ArtifactAtlasIcons.iconFor(registration.id)!! > 0)
            }
        }
    }

    @Test
    fun unknown_registration_id_falls_back_null() {
        assertNull(ArtifactAtlasIcons.iconFor("__not_registered__"))
    }
}

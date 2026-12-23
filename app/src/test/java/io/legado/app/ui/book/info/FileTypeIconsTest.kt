package io.legado.app.ui.book.info

import io.legado.app.ui.components.InkIconSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文件类型图标映射单测（切片-24 `FILE_TYPES` 落点）。
 *
 * 为什么测这条：详情页徽章按后缀取图标，后缀大小写/前导点号写法不一，归一化口径必须统一；
 * 断言 epub/txt/pdf 三枚齐全、不重复，未知格式回落 null。纯 JVM，不测像素。
 */
class FileTypeIconsTest {

    @Test
    fun three_types_map_to_three_distinct_icons() {
        assertEquals(3, FileTypeIcons.ordered.size)
        assertEquals(3, FileTypeIcons.ordered.toSet().size)
        assertTrue(FileTypeIcons.ordered.all { it > 0 })
    }

    @Test
    fun each_suffix_maps_to_expected_icon() {
        assertEquals(InkIconSet.TYPE_EPUB, FileTypeIcons.iconFor("epub"))
        assertEquals(InkIconSet.TYPE_TXT, FileTypeIcons.iconFor("txt"))
        assertEquals(InkIconSet.TYPE_PDF, FileTypeIcons.iconFor("pdf"))
    }

    @Test
    fun suffix_normalization_is_case_insensitive_and_dot_tolerant() {
        assertEquals(InkIconSet.TYPE_EPUB, FileTypeIcons.iconFor("EPUB"))
        assertEquals(InkIconSet.TYPE_PDF, FileTypeIcons.iconFor(".pdf"))
        assertEquals(InkIconSet.TYPE_TXT, FileTypeIcons.iconFor(".TXT"))
    }

    @Test
    fun unknown_or_blank_suffix_falls_back_to_null() {
        assertNull(FileTypeIcons.iconFor(null))
        assertNull(FileTypeIcons.iconFor(""))
        assertNull(FileTypeIcons.iconFor("umd"))
        assertNull(FileTypeIcons.iconFor("mobi"))
    }
}

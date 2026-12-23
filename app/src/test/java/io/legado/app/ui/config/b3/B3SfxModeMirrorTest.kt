package io.legado.app.ui.config.b3

import io.legado.app.audio.SfxMode
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * D27 设置镜像行 · 三态摘要纯函数单测（纯 JVM）。
 *
 * 口径：设置页镜像行与 D29 设置行卡都经同一 [SfxMode.fromCode] 反查枚举读三态文案；
 * 未知 / 越界码回落默认全响，不在页面各自解析（路线-D27 §2.3）。
 */
class B3SfxModeMirrorTest {

    @Test
    fun `三态码映射到对应 toast 文案`() {
        assertEquals("全响", SfxMode.fromCode(0).toastLabel)
        assertEquals("仅音效", SfxMode.fromCode(1).toastLabel)
        assertEquals("已静音", SfxMode.fromCode(2).toastLabel)
    }

    @Test
    fun `越界未知码回落默认全响文案`() {
        assertEquals("全响", SfxMode.fromCode(-1).toastLabel)
        assertEquals("全响", SfxMode.fromCode(99).toastLabel)
    }
}

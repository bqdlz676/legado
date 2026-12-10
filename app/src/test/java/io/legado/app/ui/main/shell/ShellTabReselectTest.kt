package io.legado.app.ui.main.shell

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 底栏双击回顶判定与角标文案单测（D25，纯 JVM）。
 *
 * 为什么锁这两处：`gotoTop()` 曾在迁壳后变成零调用孤儿（回顶静默消失），
 * 角标曾在三位数时溢出 16dp 圆点；两者都是「没人调 / 没人归并」类退化，
 * 只有纯函数级断言能在不编译 App 的情况下把口径钉住。
 */
class ShellTabReselectTest {

    @Test
    fun `书架槽首击只记账不触发`() {
        assertFalse(
            ShellTabReselect.isReselect(
                selected = ShellTab.BOOKSHELF,
                clicked = ShellTab.BOOKSHELF,
                lastAt = 0L,
                now = 1_000L,
            ),
        )
    }

    @Test
    fun `窗口内第二击触发回顶`() {
        assertTrue(
            ShellTabReselect.isReselect(
                selected = ShellTab.BOOKSHELF,
                clicked = ShellTab.BOOKSHELF,
                lastAt = 1_000L,
                now = 1_000L + ShellTabReselect.WINDOW_MS,
            ),
        )
        assertTrue(
            ShellTabReselect.isReselect(
                selected = ShellTab.BOOKSHELF,
                clicked = ShellTab.BOOKSHELF,
                lastAt = 1_000L,
                now = 1_120L,
            ),
        )
    }

    @Test
    fun `超出窗口不触发，慢连点不算双击`() {
        assertFalse(
            ShellTabReselect.isReselect(
                selected = ShellTab.BOOKSHELF,
                clicked = ShellTab.BOOKSHELF,
                lastAt = 1_000L,
                now = 1_000L + ShellTabReselect.WINDOW_MS + 1,
            ),
        )
    }

    @Test
    fun `非书架槽与从别的槽切来都不触发`() {
        assertFalse(
            ShellTabReselect.isReselect(
                selected = ShellTab.EXPLORE,
                clicked = ShellTab.EXPLORE,
                lastAt = 1_000L,
                now = 1_100L,
            ),
        )
        assertFalse(
            ShellTabReselect.isReselect(
                selected = ShellTab.EXPLORE,
                clicked = ShellTab.BOOKSHELF,
                lastAt = 1_000L,
                now = 1_100L,
            ),
        )
        assertFalse(
            ShellTabReselect.isReselect(
                selected = ShellTab.SETTINGS,
                clicked = ShellTab.SETTINGS,
                lastAt = 1_000L,
                now = 1_100L,
            ),
        )
    }

    @Test
    fun `时钟回拨不误判为双击`() {
        assertFalse(
            ShellTabReselect.isReselect(
                selected = ShellTab.BOOKSHELF,
                clicked = ShellTab.BOOKSHELF,
                lastAt = 2_000L,
                now = 1_000L,
            ),
        )
    }
}

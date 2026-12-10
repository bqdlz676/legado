package io.legado.app.ui.main.bookshelf

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 落文 · 书架六态推导单测（U4，纯 JVM）。
 *
 * 锁的是「阶段 × 有无书 × 有无网」三真源到七态的映射，尤其两条边界：
 *  - 空库 + 断网 → EMPTY（不是 OFFLINE：空架要给出可行动出口，离线提示由画面层另挂）；
 *  - 有书 + 断网 → OFFLINE（本地缓存照读，只是不可联网更新）。
 */
class ShelfStateDeriverTest {

    @Test
    fun `读取失败与禁用态最优先，压过有没有书`() {
        assertEquals(
            ShelfState.ERROR,
            ShelfStateDeriver.derive(bookCount = 12, networkAvailable = true, phase = ShelfLoadPhase.ERROR),
        )
        assertEquals(
            ShelfState.ERROR,
            ShelfStateDeriver.derive(bookCount = 0, networkAvailable = false, phase = ShelfLoadPhase.ERROR),
        )
        assertEquals(
            ShelfState.DISABLED,
            ShelfStateDeriver.derive(bookCount = 3, networkAvailable = true, phase = ShelfLoadPhase.DISABLED),
        )
    }

    @Test
    fun `加载中空库出骨架，有旧内容则保留内容态不闪骨架`() {
        assertEquals(
            ShelfState.INIT_LOADING,
            ShelfStateDeriver.derive(bookCount = 0, networkAvailable = true, phase = ShelfLoadPhase.LOADING),
        )
        assertEquals(
            ShelfState.CONTENT,
            ShelfStateDeriver.derive(bookCount = 5, networkAvailable = true, phase = ShelfLoadPhase.LOADING),
        )
    }

    @Test
    fun `空库断网仍报空架，不给离线误导`() {
        assertEquals(
            ShelfState.EMPTY,
            ShelfStateDeriver.derive(bookCount = 0, networkAvailable = false, phase = ShelfLoadPhase.LOADED),
        )
    }

    @Test
    fun `有书断网报离线，有书联网报内容`() {
        assertEquals(
            ShelfState.OFFLINE,
            ShelfStateDeriver.derive(bookCount = 7, networkAvailable = false, phase = ShelfLoadPhase.LOADED),
        )
        assertEquals(
            ShelfState.CONTENT,
            ShelfStateDeriver.derive(bookCount = 7, networkAvailable = true, phase = ShelfLoadPhase.LOADED),
        )
    }

    @Test
    fun `负册数按空库处理，不落内容态`() {
        assertEquals(
            ShelfState.EMPTY,
            ShelfStateDeriver.derive(bookCount = -3, networkAvailable = true, phase = ShelfLoadPhase.LOADED),
        )
    }
}

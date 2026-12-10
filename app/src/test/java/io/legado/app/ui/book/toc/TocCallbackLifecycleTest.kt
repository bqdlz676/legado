package io.legado.app.ui.book.toc

import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * 目录回调归属清理单测（纯 JVM）：属主清自身回调、陈旧属主不动新回调、缺回调保持缺失。
 */
class TocCallbackLifecycleTest {

    @Test
    fun ownerClearsItsOwnCallback() {
        val owner = Any()

        assertNull(clearCallbackIfOwned(owner, owner))
    }

    @Test
    fun staleOwnerDoesNotClearNewCallback() {
        val staleOwner = Any()
        val newCallback = Any()

        assertSame(newCallback, clearCallbackIfOwned(newCallback, staleOwner))
    }

    @Test
    fun missingCallbackRemainsMissing() {
        assertNull(clearCallbackIfOwned(null, Any()))
    }
}

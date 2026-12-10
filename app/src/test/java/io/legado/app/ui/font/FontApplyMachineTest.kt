package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * 字体应用状态机单测：主路径（首次应用 / 重复应用 / 回退逐级下降）与
 * 边界（超预算 / 缺资产 / 加载失败 / 非法角色 / 空路径 / 链耗尽）。
 * 纯 JVM 驱动 [FontApplyMachine.reduce]，不依赖 Robolectric 与 Android 框架。
 */
class FontApplyMachineTest {

    private companion object {
        val HANDLE = Any()
        const val BODY_ASSET = "fonts/NotoSerifSC-Regular.otf"
        const val IMPORTED_PATH = "fonts/imported-song.ttf"
    }

    // ---------- 主路径 ----------

    @Test
    fun `valid request from idle enters parsing`() {
        val event = FontApplyEvent.ApplyRequested(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            path = BODY_ASSET,
        )

        val next = FontApplyMachine.reduce(FontApplyState.Idle, event)

        assertTrue(next is FontApplyState.Parsing)
        val parsing = next as FontApplyState.Parsing
        assertEquals(FontRole.BODY_SERIF, parsing.role)
        assertEquals(FontSourceKind.BUILTIN_ASSET, parsing.source)
        assertEquals(BODY_ASSET, parsing.path)
    }

    @Test
    fun `first successful apply lands applied with handle and bytes`() {
        val requested = FontApplyMachine.reduce(
            FontApplyState.Idle,
            FontApplyEvent.ApplyRequested(FontRole.BODY_SERIF, FontSourceKind.BUILTIN_ASSET, BODY_ASSET),
        )
        val succeeded = FontApplyEvent.LoadSucceeded(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            assetName = "NotoSerifSC-Regular.otf",
            handle = HANDLE,
            bytes = 40_000L,
        )

        val next = FontApplyMachine.reduce(requested, succeeded)

        assertTrue(next is FontApplyState.Applied)
        val applied = next as FontApplyState.Applied
        assertSame(HANDLE, applied.handle)
        assertEquals("NotoSerifSC-Regular.otf", applied.assetName)
        assertEquals(40_000L, applied.bytes)
        assertEquals(FontSourceKind.BUILTIN_ASSET, applied.source)
    }

    @Test
    fun `repeat apply of same role and source stays applied idempotent`() {
        val applied = FontApplyState.Applied(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            assetName = "NotoSerifSC-Regular.otf",
            handle = HANDLE,
            bytes = 40_000L,
        )
        val repeat = FontApplyEvent.ApplyRequested(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            path = BODY_ASSET,
        )

        val next = FontApplyMachine.reduce(applied, repeat)

        assertSame(applied, next)
    }

    @Test
    fun `applied state requesting another role re-enters parsing`() {
        val applied = FontApplyState.Applied(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            assetName = "NotoSerifSC-Regular.otf",
            handle = HANDLE,
            bytes = 40_000L,
        )
        val other = FontApplyEvent.ApplyRequested(
            role = FontRole.TITLE_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            path = "fonts/NotoSerifSC-SemiBold.otf",
        )

        val next = FontApplyMachine.reduce(applied, other)

        assertTrue(next is FontApplyState.Parsing)
        assertEquals(FontRole.TITLE_SERIF, (next as FontApplyState.Parsing).role)
    }

    // ---------- 回退链逐级下降 ----------

    @Test
    fun `builtin missing asset falls back to imported file`() {
        val parsing = FontApplyState.Parsing(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            path = BODY_ASSET,
        )
        val missing = FontApplyEvent.AssetMissing(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            detail = "候选名均未出现在资产目录",
        )

        val next = FontApplyMachine.reduce(parsing, missing)

        assertTrue(next is FontApplyState.FallingBack)
        val fallback = next as FontApplyState.FallingBack
        assertEquals(FontSourceKind.BUILTIN_ASSET, fallback.fromSource)
        assertEquals(FontSourceKind.IMPORTED_FILE, fallback.nextSource)
        assertTrue(fallback.failure is FontApplyFailure.MissingAsset)
    }

    @Test
    fun `builtin oversize rejected falls back to imported with budget recorded`() {
        val parsing = FontApplyState.Parsing(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            path = BODY_ASSET,
        )
        val oversize = FontApplyEvent.OversizeRejected(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            assetName = "NotoSerifSC-Regular.otf",
            bytes = FontRole.BODY_SUBSET_BUDGET_BYTES + 1L,
            budgetBytes = FontRole.BODY_SUBSET_BUDGET_BYTES,
        )

        val next = FontApplyMachine.reduce(parsing, oversize)

        assertTrue(next is FontApplyState.FallingBack)
        val failure = (next as FontApplyState.FallingBack).failure
        assertTrue(failure is FontApplyFailure.Oversize)
        val rejected = failure as FontApplyFailure.Oversize
        assertEquals(FontRole.BODY_SUBSET_BUDGET_BYTES, rejected.budgetBytes)
        assertEquals(FontRole.BODY_SUBSET_BUDGET_BYTES + 1L, rejected.bytes)
    }

    @Test
    fun `builtin load failure falls back to imported and retains cause`() {
        val parsing = FontApplyState.Parsing(
            role = FontRole.MONO,
            source = FontSourceKind.BUILTIN_ASSET,
            path = "fonts/JetBrainsMono-Regular.ttf",
        )
        val cause = IOException("broken font")
        val failed = FontApplyEvent.LoadFailed(
            role = FontRole.MONO,
            source = FontSourceKind.BUILTIN_ASSET,
            assetName = "JetBrainsMono-Regular.ttf",
            cause = cause,
        )

        val next = FontApplyMachine.reduce(parsing, failed)

        assertTrue(next is FontApplyState.FallingBack)
        val failure = (next as FontApplyState.FallingBack).failure
        assertTrue(failure is FontApplyFailure.LoadFailure)
        assertSame(cause, (failure as FontApplyFailure.LoadFailure).cause)
    }

    @Test
    fun `imported missing continues down to system font`() {
        val fallingBack = FontApplyState.FallingBack(
            role = FontRole.BODY_SERIF,
            fromSource = FontSourceKind.BUILTIN_ASSET,
            nextSource = FontSourceKind.IMPORTED_FILE,
            failure = FontApplyFailure.MissingAsset(FontSourceKind.BUILTIN_ASSET, "builtin 缺失"),
        )
        val missing = FontApplyEvent.AssetMissing(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.IMPORTED_FILE,
            detail = "导入目录无匹配字体",
        )

        val next = FontApplyMachine.reduce(fallingBack, missing)

        assertTrue(next is FontApplyState.FallingBack)
        val fallback = next as FontApplyState.FallingBack
        assertEquals(FontSourceKind.IMPORTED_FILE, fallback.fromSource)
        assertEquals(FontSourceKind.SYSTEM_FONT, fallback.nextSource)
    }

    @Test
    fun `imported oversize continues down to system font`() {
        val fallingBack = FontApplyState.FallingBack(
            role = FontRole.NUMBER_TABULAR,
            fromSource = FontSourceKind.BUILTIN_ASSET,
            nextSource = FontSourceKind.IMPORTED_FILE,
            failure = FontApplyFailure.MissingAsset(FontSourceKind.BUILTIN_ASSET, "builtin 缺失"),
        )
        val oversize = FontApplyEvent.OversizeRejected(
            role = FontRole.NUMBER_TABULAR,
            source = FontSourceKind.IMPORTED_FILE,
            assetName = "Inter-Nums.ttf",
            bytes = FontRole.NUMBER_SUBSET_BUDGET_BYTES + 1L,
            budgetBytes = FontRole.NUMBER_SUBSET_BUDGET_BYTES,
        )

        val next = FontApplyMachine.reduce(fallingBack, oversize)

        assertTrue(next is FontApplyState.FallingBack)
        assertEquals(FontSourceKind.SYSTEM_FONT, (next as FontApplyState.FallingBack).nextSource)
    }

    @Test
    fun `system font success degrades instead of applying custom subset`() {
        val fallingBack = FontApplyState.FallingBack(
            role = FontRole.BODY_SERIF,
            fromSource = FontSourceKind.IMPORTED_FILE,
            nextSource = FontSourceKind.SYSTEM_FONT,
            failure = FontApplyFailure.MissingAsset(FontSourceKind.IMPORTED_FILE, "导入缺失"),
        )
        val succeeded = FontApplyEvent.LoadSucceeded(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.SYSTEM_FONT,
            assetName = "system-serif",
            handle = HANDLE,
            bytes = 0L,
        )

        val next = FontApplyMachine.reduce(fallingBack, succeeded)

        assertTrue(next is FontApplyState.Degraded)
        val degraded = next as FontApplyState.Degraded
        assertEquals(FontSourceKind.SYSTEM_FONT, degraded.appliedSource)
        assertEquals(FontFallbackKind.SERIF, degraded.fallback)
        assertTrue(degraded.failure is FontApplyFailure.MissingAsset)
    }

    @Test
    fun `fallback success at imported file applies normally`() {
        val fallingBack = FontApplyState.FallingBack(
            role = FontRole.BODY_SERIF,
            fromSource = FontSourceKind.BUILTIN_ASSET,
            nextSource = FontSourceKind.IMPORTED_FILE,
            failure = FontApplyFailure.MissingAsset(FontSourceKind.BUILTIN_ASSET, "builtin 缺失"),
        )
        val succeeded = FontApplyEvent.LoadSucceeded(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.IMPORTED_FILE,
            assetName = "imported-song.ttf",
            handle = HANDLE,
            bytes = 88_000L,
        )

        val next = FontApplyMachine.reduce(fallingBack, succeeded)

        assertTrue(next is FontApplyState.Applied)
        assertEquals(FontSourceKind.IMPORTED_FILE, (next as FontApplyState.Applied).source)
    }

    @Test
    fun `default font success degrades on fallback default`() {
        val fallingBack = FontApplyState.FallingBack(
            role = FontRole.MONO,
            fromSource = FontSourceKind.SYSTEM_FONT,
            nextSource = FontSourceKind.FALLBACK_DEFAULT,
            failure = FontApplyFailure.MissingAsset(FontSourceKind.SYSTEM_FONT, "系统等宽缺失"),
        )
        val succeeded = FontApplyEvent.LoadSucceeded(
            role = FontRole.MONO,
            source = FontSourceKind.FALLBACK_DEFAULT,
            assetName = "platform-default",
            handle = HANDLE,
            bytes = 0L,
        )

        val next = FontApplyMachine.reduce(fallingBack, succeeded)

        assertTrue(next is FontApplyState.Degraded)
        assertEquals(FontSourceKind.FALLBACK_DEFAULT, (next as FontApplyState.Degraded).appliedSource)
        assertEquals(FontFallbackKind.MONO, (next as FontApplyState.Degraded).fallback)
    }

    @Test
    fun `default font failure exhausts chain into failed state`() {
        val fallingBack = FontApplyState.FallingBack(
            role = FontRole.BODY_SERIF,
            fromSource = FontSourceKind.SYSTEM_FONT,
            nextSource = FontSourceKind.FALLBACK_DEFAULT,
            failure = FontApplyFailure.MissingAsset(FontSourceKind.SYSTEM_FONT, "系统衬线缺失"),
        )
        val failed = FontApplyEvent.LoadFailed(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.FALLBACK_DEFAULT,
            assetName = "platform-default",
            cause = IOException("default unavailable"),
        )

        val next = FontApplyMachine.reduce(fallingBack, failed)

        assertTrue(next is FontApplyState.Failed)
        val failure = (next as FontApplyState.Failed).failure
        assertTrue(failure is FontApplyFailure.ChainExhausted)
        assertEquals(FontSourceKind.FALLBACK_DEFAULT, (failure as FontApplyFailure.ChainExhausted).source)
    }

    // ---------- 边界 ----------

    @Test
    fun `null role request fails with invalid role branch`() {
        val event = FontApplyEvent.ApplyRequested(
            role = null,
            source = FontSourceKind.BUILTIN_ASSET,
            path = BODY_ASSET,
        )

        val next = FontApplyMachine.reduce(FontApplyState.Idle, event)

        assertTrue(next is FontApplyState.Failed)
        val failed = next as FontApplyState.Failed
        assertNull(failed.role)
        assertTrue(failed.failure is FontApplyFailure.InvalidRole)
    }

    @Test
    fun `blank path fails with empty path branch`() {
        val event = FontApplyEvent.ApplyRequested(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.IMPORTED_FILE,
            path = "   ",
        )

        val next = FontApplyMachine.reduce(FontApplyState.Idle, event)

        assertTrue(next is FontApplyState.Failed)
        val failure = (next as FontApplyState.Failed).failure
        assertTrue(failure is FontApplyFailure.EmptyPath)
        assertEquals(FontSourceKind.IMPORTED_FILE, (failure as FontApplyFailure.EmptyPath).source)
    }

    @Test
    fun `non-request event in idle fails invalid role branch`() {
        val succeeded = FontApplyEvent.LoadSucceeded(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            assetName = "x.otf",
            handle = HANDLE,
            bytes = 1L,
        )

        val next = FontApplyMachine.reduce(FontApplyState.Idle, succeeded)

        assertTrue(next is FontApplyState.Failed)
        assertNull((next as FontApplyState.Failed).role)
    }

    @Test
    fun `failed state accepts valid retry into parsing`() {
        val failed = FontApplyState.Failed(
            role = FontRole.BODY_SERIF,
            failure = FontApplyFailure.ChainExhausted(FontSourceKind.FALLBACK_DEFAULT, "链耗尽"),
        )
        val retry = FontApplyEvent.ApplyRequested(
            role = FontRole.BODY_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            path = BODY_ASSET,
        )

        val next = FontApplyMachine.reduce(failed, retry)

        assertTrue(next is FontApplyState.Parsing)
        assertEquals(FontRole.BODY_SERIF, (next as FontApplyState.Parsing).role)
    }

    @Test
    fun `degraded state accepts retry request into parsing`() {
        val degraded = FontApplyState.Degraded(
            role = FontRole.TITLE_SERIF,
            appliedSource = FontSourceKind.SYSTEM_FONT,
            fallback = FontFallbackKind.SERIF_BOLD,
            failure = FontApplyFailure.MissingAsset(FontSourceKind.IMPORTED_FILE, "导入缺失"),
        )
        val retry = FontApplyEvent.ApplyRequested(
            role = FontRole.TITLE_SERIF,
            source = FontSourceKind.BUILTIN_ASSET,
            path = "fonts/NotoSerifSC-SemiBold.otf",
        )

        val next = FontApplyMachine.reduce(degraded, retry)

        assertTrue(next is FontApplyState.Parsing)
        assertEquals(FontRole.TITLE_SERIF, (next as FontApplyState.Parsing).role)
    }

    @Test
    fun `parsing re-request with blank path fails empty path branch`() {
        val parsing = FontApplyState.Parsing(
            role = FontRole.LABEL_SANS,
            source = FontSourceKind.BUILTIN_ASSET,
            path = "fonts/NotoSansSC-Light.otf",
        )
        val blank = FontApplyEvent.ApplyRequested(
            role = FontRole.LABEL_SANS,
            source = FontSourceKind.IMPORTED_FILE,
            path = "",
        )

        val next = FontApplyMachine.reduce(parsing, blank)

        assertTrue(next is FontApplyState.Failed)
        assertTrue((next as FontApplyState.Failed).failure is FontApplyFailure.EmptyPath)
    }

    @Test
    fun `fallback chain order matches builtin imported system default`() {
        assertEquals(4, FontApplyMachine.FALLBACK_CHAIN.size)
        assertEquals(FontSourceKind.BUILTIN_ASSET, FontApplyMachine.FALLBACK_CHAIN[0])
        assertEquals(FontSourceKind.IMPORTED_FILE, FontApplyMachine.FALLBACK_CHAIN[1])
        assertEquals(FontSourceKind.SYSTEM_FONT, FontApplyMachine.FALLBACK_CHAIN[2])
        assertEquals(FontSourceKind.FALLBACK_DEFAULT, FontApplyMachine.FALLBACK_CHAIN[3])
    }

    @Test
    fun `title degraded fallback is serif bold per role contract`() {
        val fallingBack = FontApplyState.FallingBack(
            role = FontRole.TITLE_SERIF,
            fromSource = FontSourceKind.IMPORTED_FILE,
            nextSource = FontSourceKind.SYSTEM_FONT,
            failure = FontApplyFailure.MissingAsset(FontSourceKind.IMPORTED_FILE, "导入缺失"),
        )
        val succeeded = FontApplyEvent.LoadSucceeded(
            role = FontRole.TITLE_SERIF,
            source = FontSourceKind.SYSTEM_FONT,
            assetName = "system-serif-bold",
            handle = HANDLE,
            bytes = 0L,
        )

        val next = FontApplyMachine.reduce(fallingBack, succeeded)

        assertTrue(next is FontApplyState.Degraded)
        assertEquals(FontFallbackKind.SERIF_BOLD, (next as FontApplyState.Degraded).fallback)
    }
}

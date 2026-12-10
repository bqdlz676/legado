package io.legado.app.help.audio.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 音效面板视图模型单测（纯 JVM，假播放器 / 假存储 / 假解析器注入）。
 *
 * 覆盖：试听走注入播放器端口（不直接持 SoundPool）、缺失 / 无声 / 关闭 / 未登记静默 no-op、
 * 逐条开关与三态持久化往返、行视图 previewable 标记、缺失计数、空态兜底。
 */
class SoundPanelModelTest {

    private class FakeStore : SoundSettingStore {
        private var mode: SoundMode = SoundMode.DEFAULT
        private val enabled = mutableMapOf<String, Boolean>()

        override fun mode(): SoundMode = mode

        override fun setMode(mode: SoundMode) {
            this.mode = mode
        }

        override fun isEntryEnabled(key: String): Boolean = enabled[key] ?: true

        override fun setEntryEnabled(key: String, enabled: Boolean) {
            this.enabled[key] = enabled
        }
    }

    private class FakePlayer : SoundPlayer {
        val played = mutableListOf<SoundEffect>()

        override fun preload() = Unit

        override fun play(effect: SoundEffect) {
            played.add(effect)
        }

        override fun release() = Unit
    }

    private class FakeResolver(private val present: Set<String>) : SoundAssetResolver {
        override fun rawResourceExists(rawName: String): Boolean = rawName in present
    }

    private fun newModel(
        store: FakeStore = FakeStore(),
        player: FakePlayer = FakePlayer(),
        resolver: FakeResolver = FakeResolver(emptySet()),
        entries: List<SoundRegistryEntry> = SoundRegistry.entries,
    ) = SoundPanelModel(entries, store, player, resolver)

    @Test
    fun previewPlaysThroughInjectedPlayerWhenPresent() {
        val player = FakePlayer()
        val model = newModel(player = player, resolver = FakeResolver(setOf("ink_tap")))
        model.preview("tap_button")
        assertEquals(listOf(SoundEffect.TAP_BUTTON), player.played)
    }

    @Test
    fun previewDoesNotTouchPlayerWhenMissing() {
        val player = FakePlayer()
        val model = newModel(player = player, resolver = FakeResolver(emptySet()))
        model.preview("tap_button")
        assertTrue(player.played.isEmpty())
    }

    @Test
    fun previewDoesNotTouchPlayerForSilentEntry() {
        val player = FakePlayer()
        val model = newModel(player = player, resolver = FakeResolver(setOf("ink_tap")))
        model.preview("bubble_dismiss")
        assertTrue(player.played.isEmpty())
    }

    @Test
    fun previewDoesNotTouchPlayerWhenEntryDisabled() {
        val store = FakeStore()
        store.setEntryEnabled("tap_button", false)
        val player = FakePlayer()
        val model = newModel(store = store, player = player, resolver = FakeResolver(setOf("ink_tap")))
        model.preview("tap_button")
        assertTrue(player.played.isEmpty())
    }

    @Test
    fun togglePersistsToStore() {
        val store = FakeStore()
        val model = newModel(store = store)
        model.toggle("tap_button", false)
        assertEquals(false, store.isEntryEnabled("tap_button"))
    }

    @Test
    fun toggleSilentEntryDoesNotWriteStore() {
        val store = FakeStore()
        val model = newModel(store = store)
        model.toggle("bubble_dismiss", false)
        assertEquals(true, store.isEntryEnabled("bubble_dismiss"))
    }

    @Test
    fun persistenceRoundTripModeAndEntry() {
        val store = FakeStore()
        val model = newModel(store = store)
        model.setMode(SoundMode.MUTED)
        assertEquals(SoundMode.MUTED, model.mode())
        model.toggle("error", false)
        assertEquals(false, store.isEntryEnabled("error"))
    }

    @Test
    fun rowViewPreviewableOnlyWhenPresentAndAudible() {
        val model = newModel(resolver = FakeResolver(setOf("ink_tap")))
        val rows = model.rows().associateBy { it.key }
        assertTrue(rows.getValue("tap_button").previewable)
        assertFalse(rows.getValue("error").previewable)
        assertFalse(rows.getValue("bubble_dismiss").previewable)
    }

    @Test
    fun rowEnabledDefaultTrueForAudibleEntry() {
        val model = newModel()
        val rows = model.rows().associateBy { it.key }
        assertTrue(rows.getValue("tap_button").enabled)
    }

    @Test
    fun missingCountReportsMissingAudibleEntries() {
        val model = newModel(resolver = FakeResolver(emptySet()))
        assertEquals(12, model.missingCount())
    }

    @Test
    fun emptyRegistryYieldsEmptyState() {
        val model = newModel(entries = emptyList())
        assertTrue(model.isEmpty())
        assertTrue(model.rows().isEmpty())
        assertEquals(0, model.missingCount())
    }

    @Test
    fun previewUnknownKeyIsNoOp() {
        val player = FakePlayer()
        val model = newModel(player = player)
        model.preview("not_registered_event")
        assertTrue(player.played.isEmpty())
    }
}

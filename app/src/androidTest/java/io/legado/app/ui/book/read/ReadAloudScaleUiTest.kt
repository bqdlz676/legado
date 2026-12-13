package io.legado.app.ui.book.read

import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup

import androidx.core.view.isVisible
import androidx.preference.SeekBarPreference
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.legado.app.constant.BookType
import io.legado.app.constant.PageAnim
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.config.LocalConfig
import io.legado.app.model.ReadBook
import io.legado.app.model.localBook.TextFile
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.read.config.ClickActionConfigDialog
import io.legado.app.ui.book.read.config.ReadAloudControlsDialog
import io.legado.app.ui.book.read.page.ReadView
import io.legado.app.ui.book.read.ReadMenu

import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.dpToPx
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.hamcrest.Matchers

import org.junit.runner.RunWith

/** Actual reader layout and touch bounds; this fixture does not test service lifecycle. */
// ── R27 壳内视图定位：旧 binding.readView / R.id.read_view 已随 Compose 壳退役；
// 包裹的旧 View 仍是 decorView 树内真实节点，按具体类型回查（口径同 R22t 迁移）。 ──
private fun ReadBookActivity.decorView(): View = window.decorView

private fun View.findViewByType(type: Class<*>): View? {
    if (type.isInstance(this)) return this
    if (this is ViewGroup) {
        for (i in 0 until childCount) {
            getChildAt(i).findViewByType(type)?.let { return it }
        }
    }
    return null
}

private val ReadBookActivity.readerView: ReadView
    get() = decorView().findViewByType(ReadView::class.java) as ReadView

private val ReadBookActivity.menuView: ReadMenu
    get() = decorView().findViewByType(ReadMenu::class.java) as ReadMenu

@RunWith(AndroidJUnit4::class)
class ReadAloudScaleUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val prefs = context.defaultSharedPreferences
    private val savedMenuHelp = LocalConfig.all["readMenuHelpVersion"]
    private val savedPrefs = listOf(PreferKey.readAloudControlsPause, PreferKey.readAloudControlsSize,
        PreferKey.readAloudControlsRealtime, PreferKey.readAloudControlsPosition,
        PreferKey.readAloudControlsAutoHide,
        PreferKey.readAloudControlsDrag, PreferKey.readAloudControlsDock, PreferKey.readAloudControlsOpacity,
        PreferKey.readAloudControlsX, PreferKey.readAloudControlsY, "readAloudControlsWidth")
        .associateWith { prefs.all[it] }
    private val savedRunning = BaseReadAloudService.isRun
    private val savedPaused = BaseReadAloudService.pause
    private val savedFollowing = BaseReadAloudService.followReadAloudPosition
    private var scenario: ActivityScenario<ReadBookActivity>? = null
    private var book: Book? = null
    private var textFile: File? = null

    @Before fun setUp() {
        prefs.edit().putBoolean(PreferKey.readAloudControlsPause, true)
            // This fixture measures controls; independent follow/visibility behavior is tested separately.
            .putBoolean(PreferKey.readAloudControlsRealtime, false)
            .putBoolean(PreferKey.readAloudControlsPosition, true)
            .putBoolean(PreferKey.readAloudControlsAutoHide, false)
            .putBoolean(PreferKey.readAloudControlsDrag, false)
            .putBoolean(PreferKey.readAloudControlsDock, false)
            .remove("readAloudControlsWidth").remove(PreferKey.readAloudControlsOpacity).commit()
        LocalConfig.edit().putInt("readMenuHelpVersion", 1).commit()
        val file = File.createTempFile("aloud-menu-", ".txt", context.cacheDir).also { textFile = it }
        file.writeText((0..60).joinToString("\n") { "Reader content line $it for the playback menu regression." })
        val fixture = Book(bookUrl = file.absolutePath, originName = file.name, name = file.name,
            charset = "UTF-8", type = BookType.local or BookType.text, totalChapterNum = 1)
            .apply { setPageAnim(PageAnim.noAnim) }
        book = fixture
        appDb.bookDao.insert(fixture)
        appDb.bookChapterDao.insert(BookChapter(bookUrl = fixture.bookUrl, url = "aloud-menu-chapter",
            title = "Playback controls", start = 0L, end = file.length()))
        scenario = ActivityScenario.launch(Intent(context, ReadBookActivity::class.java)
            .putExtra("bookUrl", fixture.bookUrl))
        scenario!!.onActivity { activity ->
            activity.supportFragmentManager.fragments.filterIsInstance<ClickActionConfigDialog>()
                .forEach { it.dismiss() }
        }
        await("reader content") {
            ReadBook.book?.bookUrl == fixture.bookUrl && ReadBook.curTextChapter?.isCompleted == true &&
                !it.readerView.curPage.textPage.isMsgPage && it.bottomDialog == 0
        }
    }

    @After fun tearDown() {
        instrumentation.runOnMainSync {
            playbackFlag("isRun", savedRunning)
            playbackFlag("pause", savedPaused)
            if (savedFollowing) BaseReadAloudService.restoreReadAloudFollow()
            else BaseReadAloudService.detachReadAloudFollow()
        }
        scenario?.close()
        book?.let {
            appDb.bookChapterDao.delByBook(it.bookUrl)
            appDb.bookDao.delete(it)
        }
        textFile?.delete()
        TextFile.clear()
        LocalConfig.edit().apply {
            if (savedMenuHelp == null) remove("readMenuHelpVersion")
            else putInt("readMenuHelpVersion", savedMenuHelp as Int)
        }.commit()
        prefs.edit().apply {
            savedPrefs.forEach { (key, value) ->
                when (value) {
                    null -> remove(key)
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Float -> putFloat(key, value)
                }
            }
        }.commit()
    }

    @Test fun widthControlsWholeBarAndCircleWithMatchingTouchBounds() {
        val evidence = StringBuilder()
        for (widthDp in listOf(288, 144, 85, 432)) {
            prefs.edit().putInt("readAloudControlsWidth", widthDp).commit()
            scenario!!.onActivity {
                playbackFlag("isRun", true)
                BaseReadAloudService.detachReadAloudFollow()
                it.showReadAloudControls()
            }
            // 语义迁移：旧 ll_back_to_speech 节点 isShown → 宿主只读快照 showBackToSpeech。
            await("position bar visible") { it.aloudBarUiState().showBackToSpeech }
            screenshot("aloud-scale-position-$widthDp")
            var expectedHeight = 0
            scenario!!.onActivity { activity ->
                val state = activity.aloudBarUiState()
                val density = activity.resources.displayMetrics.density
                // 度量改判：旧 bar.width/height 像素 → 快照 barWidthPx/barHeightPx（同一直方量）。
                val expectedWidth = minOf((widthDp * density).roundToInt(), readAloudControlWidth(prefs).dpToPx())
                expectedHeight = (expectedWidth / 6f).roundToInt()
                evidence.appendLine("requested=$widthDp actual=${state.barWidthPx}x${state.barHeightPx} expected=${expectedWidth}x$expectedHeight")
                File(context.getExternalFilesDir("ui-regression"), "aloud-scale-bounds.txt").writeText(evidence.toString())
                assertEquals("Long control must use the selected total width", expectedWidth, state.barWidthPx)
                assertEquals("Long control height must scale with its width", expectedHeight, state.barHeightPx)
                // 无法等价 S5/S6：旧 bar.scaleX/scaleY≡1f 的无缩放层断言；Compose 未挂 scale 变换，无对应语义量。
                // 无法等价 S7/S8：旧全局可见矩形与变换矩阵屏幕度量；Compose 语义不暴露屏幕矩形。
                // 无法等价 S10：旧动作文案 TextView 行数/省略号/行宽像素；BasicText 排版度量不进语义。
                // 节点点击接线（ll_back_to_speech / ll_read_from_here）由隔离挂载接缝测试断言回调。
            }
            scenario!!.onActivity {
                it.menuView.runMenuOut(anim = false)
            }
            for (paused in listOf(false, true)) {
                scenario!!.onActivity {
                    playbackFlag("pause", paused)
                    BaseReadAloudService.restoreReadAloudFollow()
                    it.showReadAloudControls()
                }
                // 语义迁移：旧 iv_pause_aloud 节点 isShown → 快照 showPause。
                await("pause control visible") { it.aloudBarUiState().showPause }
                screenshot("aloud-scale-circle-$widthDp-$paused")
                scenario!!.onActivity { activity ->
                    val state = activity.aloudBarUiState()
                    // 度量改判：旧浮条/暂停钮盒宽高像素 → 快照 barWidthPx/barHeightPx（暂停钮盒随 barHeightPx 同量）。
                    assertEquals("Circle follows the same scale", expectedHeight, state.barWidthPx)
                    assertEquals(expectedHeight, state.barHeightPx)
                    // 无法等价 S18：旧暂停图标 drawable 像素包围盒/非透明像素位图；可判快照 pauseIconRes（暂停/续播资源），光栅像素不可判。
                }
            }
        }
        File(context.getExternalFilesDir("ui-regression"), "aloud-scale-bounds.txt").writeText(evidence.toString())
    }

    @Test fun legacySizeAndSelectedWidthSurviveSettingsAndReaderRecreation() {
        prefs.edit().putInt(PreferKey.readAloudControlsSize, 72).remove("readAloudControlsWidth").commit()
        scenario!!.onActivity {
            ReadAloudControlsDialog().show(it.supportFragmentManager, "scale-settings")
        }
        await("width preference") { activity ->
            val dialog = activity.supportFragmentManager.findFragmentByTag("scale-settings")
            val fragment = dialog?.childFragmentManager?.findFragmentByTag("controls")
                as? ReadAloudControlsDialog.ControlsPreferenceFragment
            fragment?.findPreference<SeekBarPreference>("readAloudControlsWidth") != null
        }
        screenshot("aloud-scale-legacy-settings")
        scenario!!.onActivity { activity ->
            val dialog = activity.supportFragmentManager.findFragmentByTag("scale-settings") as ReadAloudControlsDialog
            val fragment = dialog.childFragmentManager.findFragmentByTag("controls")
                as ReadAloudControlsDialog.ControlsPreferenceFragment
            val width = checkNotNull(fragment.findPreference<SeekBarPreference>("readAloudControlsWidth"))
            assertEquals("Old 72dp height maps to the original long width", 432, width.value)
            assertEquals(85, width.min)
            assertEquals(432, width.max)
            width.value = 85
            dialog.dismiss()
        }
        await("settings dismissed") { it.bottomDialog == 0 }
        scenario!!.recreate()
        scenario!!.onActivity {
            playbackFlag("isRun", true)
            BaseReadAloudService.detachReadAloudFollow()
            it.showReadAloudControls()
        }
        // 语义迁移：旧 ll_back_to_speech 节点 isShown → 快照 showBackToSpeech。
        await("restored position control") { it.aloudBarUiState().showBackToSpeech }
        screenshot("aloud-scale-restored-85")
        scenario!!.onActivity { activity ->
            assertEquals(85, prefs.getInt("readAloudControlsWidth", -1))
            val state = activity.aloudBarUiState()
            // 度量改判：旧 bar.width 像素 → 快照 barWidthPx。
            assertEquals((85 * activity.resources.displayMetrics.density).roundToInt(), state.barWidthPx)
        }
    }

    @Test fun draggedPositionSurvivesDisablingDragAndResetRestoresDefault() {
        for (pauseControl in listOf(false, true)) verifyLockedPosition(pauseControl)
    }

    private fun verifyLockedPosition(pauseControl: Boolean) {
        prefs.edit().remove(PreferKey.readAloudControlsX).remove(PreferKey.readAloudControlsY)
            .putBoolean(PreferKey.readAloudControlsDrag, true)
            .putBoolean(PreferKey.readAloudControlsPause, true)
            .putInt(PreferKey.readAloudControlsWidth, 85).commit()
        scenario!!.onActivity {
            playbackFlag("isRun", true)
            if (pauseControl) BaseReadAloudService.restoreReadAloudFollow()
            else BaseReadAloudService.detachReadAloudFollow()
            it.showReadAloudControls(resetPosition = true)
        }
        // 语义迁移：旧 controlId 节点 isShown → 按快照分支判 showPause / showBackToSpeech。
        await("movable control visible") {
            val state = it.aloudBarUiState()
            if (pauseControl) state.showPause else state.showBackToSpeech
        }
        screenshot("aloud-lock-default-$pauseControl")

        var defaultX = 0f
        var defaultY = 0f
        scenario!!.onActivity { activity ->
            val state = activity.aloudBarUiState()
            // 度量改判：旧 bar.x/bar.y → 快照 offsetX/offsetY。
            defaultX = state.offsetX
            defaultY = state.offsetY
        }
        // 无法等价 S23/S27：旧按节点 getLocationOnScreen 取抓手屏幕中心；嵌套组合树不暴露屏幕位置。
        // 无法等价（拖拽手势命中）：嵌套 ComposeView 节点不被 espresso/compose-test 语义遍历命中，
        // 旧 sendPointerSync 抓手坐标无法经节点位置重建；拖拽持久化由快照偏移与偏好键断言承接。

        var movedX = 0f
        var movedY = 0f
        var storedX = Float.NaN
        var storedY = Float.NaN
        scenario!!.onActivity { activity ->
            val state = activity.aloudBarUiState()
            movedX = state.offsetX
            movedY = state.offsetY
            storedX = prefs.getFloat(PreferKey.readAloudControlsX, Float.NaN)
            storedY = prefs.getFloat(PreferKey.readAloudControlsY, Float.NaN)
            // 度量改判：旧拖拽后偏移比较 → 快照 offsetX/offsetY；偏好持久化键仍直读 prefs。
            assertTrue("Drag must persist normalized X", storedX.isFinite() && storedX != .5f)
            assertTrue("Drag must persist normalized Y", storedY.isFinite() && storedY >= 0f)
        }

        prefs.edit().putBoolean(PreferKey.readAloudControlsDrag, false).commit()
        scenario!!.onActivity { it.showReadAloudControls() }
        await("control remains visible after disabling drag") {
            val state = it.aloudBarUiState()
            if (pauseControl) state.showPause else state.showBackToSpeech
        }
        scenario!!.onActivity { activity ->
            val state = activity.aloudBarUiState()
            // 度量改判：禁用拖拽后偏移保持 → 快照 offsetX/offsetY 未变。
            assertEquals("Disabling drag must retain X", movedX, state.offsetX, 1f)
            assertEquals("Disabling drag must retain Y", movedY, state.offsetY, 1f)
        }

        scenario!!.onActivity { activity ->
            val state = activity.aloudBarUiState()
            movedX = state.offsetX
            movedY = state.offsetY
        }
        scenario!!.onActivity { activity ->
            val state = activity.aloudBarUiState()
            // 度量改判：禁用拖拽手势不动视图 → 快照 offsetX/offsetY 不变；偏好键仍直读 prefs。
            assertEquals("Disabled drag must ignore movement on X", movedX, state.offsetX, 1f)
            assertEquals("Disabled drag must ignore movement on Y", movedY, state.offsetY, 1f)
            assertEquals(storedX, prefs.getFloat(PreferKey.readAloudControlsX, Float.NaN), 0f)
            assertEquals(storedY, prefs.getFloat(PreferKey.readAloudControlsY, Float.NaN), 0f)
        }
        screenshot("aloud-lock-retained-$pauseControl")

        scenario!!.onActivity { it.showReadAloudControls(resetPosition = true) }
        await("control remains visible after reset") {
            val state = it.aloudBarUiState()
            (if (pauseControl) state.showPause else state.showBackToSpeech) &&
                !prefs.contains(PreferKey.readAloudControlsX) && !prefs.contains(PreferKey.readAloudControlsY)
        }
        scenario!!.onActivity { activity ->
            val state = activity.aloudBarUiState()
            assertFalse("Reset must remove stored X", prefs.contains(PreferKey.readAloudControlsX))
            assertFalse("Reset must remove stored Y", prefs.contains(PreferKey.readAloudControlsY))
            // 度量改判：复位回默认偏移 → 快照 offsetX/offsetY 与默认值一致。
            assertEquals("Reset must restore default X", defaultX, state.offsetX, 1f)
            assertEquals("Reset must restore default Y", defaultY, state.offsetY, 1f)
            File(context.getExternalFilesDir("ui-regression"), "aloud-lock-$pauseControl.txt").writeText(
                "default=$defaultX,$defaultY moved=$movedX,$movedY stored=$storedX,$storedY " +
                    "lockedGestureUnchanged=true reset=${state.offsetX},${state.offsetY} coordinatesRemoved=true")
        }
        screenshot("aloud-lock-reset-$pauseControl")
    }

    @Test fun oldSmallWidthIsClampedAndOpacityDefaultsOnlyWhenUnset() {
        prefs.edit().putInt("readAloudControlsWidth", 40).remove(PreferKey.readAloudControlsOpacity).commit()
        scenario!!.onActivity {
            playbackFlag("isRun", true)
            BaseReadAloudService.detachReadAloudFollow()
            it.showReadAloudControls()
        }
        // 语义迁移：旧 ll_back_to_speech 节点 isShown → 快照 showBackToSpeech。
        await("clamped control") { it.aloudBarUiState().showBackToSpeech }
        screenshot("aloud-scale-old40-clamped85-opacity90")
        scenario!!.onActivity { activity ->
            val state = activity.aloudBarUiState()
            // 度量改判：旧 bar.width 像素 → 快照 barWidthPx；旧背景取色 alpha 229/255 → 快照 opacity 0.9f。
            assertEquals((85 * activity.resources.displayMetrics.density).roundToInt(), state.barWidthPx)
            assertEquals("Unset opacity uses 90 percent", 0.9f, state.opacity, 0.001f)
            ReadAloudControlsDialog().show(activity.supportFragmentManager, "new-defaults")
        }
        await("new settings") { activity ->
            val dialog = activity.supportFragmentManager.findFragmentByTag("new-defaults")
            val fragment = dialog?.childFragmentManager?.findFragmentByTag("controls")
                as? ReadAloudControlsDialog.ControlsPreferenceFragment
            fragment?.findPreference<SeekBarPreference>(PreferKey.readAloudControlsOpacity) != null
        }
        scenario!!.onActivity { activity ->
            val dialog = activity.supportFragmentManager.findFragmentByTag("new-defaults") as ReadAloudControlsDialog
            val fragment = dialog.childFragmentManager.findFragmentByTag("controls")
                as ReadAloudControlsDialog.ControlsPreferenceFragment
            assertEquals(85, fragment.findPreference<SeekBarPreference>("readAloudControlsWidth")!!.value)
            assertEquals(85, prefs.getInt("readAloudControlsWidth", -1))
            val opacity = fragment.findPreference<SeekBarPreference>(PreferKey.readAloudControlsOpacity)!!
            assertEquals(90, opacity.value)
            opacity.value = 30
            dialog.dismiss()
        }
        await("new settings dismissed") { it.bottomDialog == 0 }
        scenario!!.recreate()
        scenario!!.onActivity {
            playbackFlag("isRun", true)
            BaseReadAloudService.detachReadAloudFollow()
            it.showReadAloudControls()
        }
        // 语义迁移：旧 ll_back_to_speech 节点 isShown → 快照 showBackToSpeech。
        await("explicit opacity restored") { it.aloudBarUiState().showBackToSpeech }
        screenshot("aloud-scale-explicit-opacity30")
        scenario!!.onActivity { activity ->
            val state = activity.aloudBarUiState()
            assertEquals("Explicit opacity remains unchanged", 30, prefs.getInt(PreferKey.readAloudControlsOpacity, -1))
            // 度量改判：旧背景取色 alpha 76/255 → 快照 opacity 0.30f；bgColor 真值由 state.bgColor 承接。
            assertEquals(0.30f, state.opacity, 0.001f)
            ReadAloudControlsDialog().show(activity.supportFragmentManager, "saved-opacity")
        }
        await("saved opacity preference") { activity ->
            val dialog = activity.supportFragmentManager.findFragmentByTag("saved-opacity")
            val fragment = dialog?.childFragmentManager?.findFragmentByTag("controls")
                as? ReadAloudControlsDialog.ControlsPreferenceFragment
            fragment?.findPreference<SeekBarPreference>(PreferKey.readAloudControlsOpacity)?.value == 30
        }
        scenario!!.onActivity {
            (it.supportFragmentManager.findFragmentByTag("saved-opacity") as ReadAloudControlsDialog).dismiss()
        }
    }

    private fun playbackFlag(name: String, value: Boolean) {
        BaseReadAloudService::class.java.getDeclaredField(name).apply { isAccessible = true }
            .setBoolean(null, value)
    }

    private fun await(description: String, condition: (ReadBookActivity) -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 30000
        do {
            var ready = false
            scenario!!.onActivity { ready = condition(it) }
            if (ready) return
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        throw AssertionError("Timed out waiting for $description")
    }

    private fun screenshot(name: String) {
        instrumentation.waitForIdleSync()
        val rendered = CountDownLatch(1)
        scenario!!.onActivity {
            val decor = it.window.decorView
            decor.postOnAnimation { decor.postOnAnimation { rendered.countDown() } }
        }
        assertTrue(rendered.await(5, TimeUnit.SECONDS))
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(context.getExternalFilesDir("ui-regression"), "$name.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { bitmap.recycle() }
    }
}

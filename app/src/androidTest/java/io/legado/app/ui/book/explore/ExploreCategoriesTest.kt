package io.legado.app.ui.book.explore

import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fi.iki.elonen.NanoHTTPD
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.ReadRecord
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.entities.rule.ExploreRule
import io.legado.app.help.config.AppConfig
import io.legado.app.help.storage.Restore
import io.legado.app.help.storage.writePreferenceSnapshot
import io.legado.app.utils.defaultSharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class ExploreCategoriesTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext.applicationContext
    private val preferences = context.defaultSharedPreferences
    private val originalCategories = preferences.all[PreferKey.showExploreCategories]
    private val originalCronet = preferences.all[PreferKey.cronet]
    private val originalReadRecord = preferences.all[PreferKey.showSearchReadRecord]
    private val slowStarted = CountDownLatch(1)
    private val releaseSlow = CountDownLatch(1)
    private val slowFinished = CountDownLatch(1)
    private val initialRequestCount = AtomicInteger()
    private val releaseInitial = CountDownLatch(1)
    @Volatile
    private var blockInitial = false
    private val server = object : NanoHTTPD("127.0.0.1", 0) {
        override fun serve(session: IHTTPSession): Response {
            if (session.uri == "/category/0" && blockInitial) {
                initialRequestCount.incrementAndGet()
                releaseInitial.await(20, TimeUnit.SECONDS)
            }
            if (session.uri == "/category/1") {
                slowStarted.countDown()
                releaseSlow.await(20, TimeUnit.SECONDS)
            }
            val category = session.uri.substringAfterLast('/')
            val page = session.parameters["page"]?.firstOrNull() ?: "1"
            val ids = when {
                category == "2" && page == "3" -> (50..69).toList()
                category == "2" && page == "2" -> listOf(51) + (30..48)
                else -> (1..20).toList()
            }
            val html = ids.joinToString("") {
                val bookPath = if (category == "2") "/book/$category/$it" else "/book/$category/$page/$it"
                "<a href='$bookPath'>Category $category page $page book $it</a>"
            }
            if (category == "1") slowFinished.countDown()
            return newFixedLengthResponse(Response.Status.OK, "text/html", html)
        }
    }
    private lateinit var source: BookSource
    private var scenario: ActivityScenario<ExploreShowActivity>? = null

    private fun categoryUrl(index: Int) =
        "http://127.0.0.1:${server.listeningPort}/category/$index?page={{page}}"

    @Before
    fun setUp() {
        preferences.edit().remove(PreferKey.showExploreCategories)
            .putBoolean(PreferKey.cronet, false).commit()
        server.start()
        source = BookSource(
            bookSourceUrl = "http://127.0.0.1:${server.listeningPort}/${UUID.randomUUID()}",
            bookSourceName = "Explore categories fixture",
            exploreUrl = (0 until 22).joinToString("&&") { "Category $it::${categoryUrl(it)}" },
            ruleExplore = ExploreRule(bookList = "tag.a", name = "text", bookUrl = "href"),
        )
        appDb.bookSourceDao.insert(source)
        launch()
        awaitActivity { it.model.getLoadedBooks().size == 20 }
    }

    @After
    fun tearDown() {
        releaseSlow.countDown()
        releaseInitial.countDown()
        blockInitial = false
        scenario?.close()
        server.stop()
        if (::source.isInitialized) {
            appDb.bookSourceDao.delete(source.bookSourceUrl)
            appDb.openHelper.writableDatabase.execSQL(
                "DELETE FROM searchBooks WHERE origin = ?", arrayOf(source.bookSourceUrl),
            )
        }
        preferences.edit().apply {
            if (originalCategories == null) remove(PreferKey.showExploreCategories)
            else putBoolean(PreferKey.showExploreCategories, originalCategories as Boolean)
            if (originalCronet == null) remove(PreferKey.cronet)
            else putBoolean(PreferKey.cronet, originalCronet as Boolean)
            if (originalReadRecord == null) remove(PreferKey.showSearchReadRecord)
            else putBoolean(PreferKey.showSearchReadRecord, originalReadRecord as Boolean)
        }.commit()
    }

    @Test
    fun returningToDiscoverRefreshesSharedReadRecordIndicators() {
        lateinit var book: SearchBook
        scenario!!.onActivity { book = it.books.first() }
        val record = ReadRecord(deviceId = UUID.randomUUID().toString(), bookName = book.name)
        AppConfig.showSearchReadRecord = true
        appDb.readRecordDao.insert(record)
        try {
            awaitActivity { it.readRecordIndicatorVisible(book) }
            scenario!!.moveToState(Lifecycle.State.CREATED)
            AppConfig.showSearchReadRecord = false
            scenario!!.moveToState(Lifecycle.State.RESUMED)
            awaitActivity { !it.readRecordIndicatorVisible(book) }
            scenario!!.onActivity {
                assertFalse(it.readRecordMenuChecked)
            }
            scenario!!.moveToState(Lifecycle.State.CREATED)
            AppConfig.showSearchReadRecord = true
            scenario!!.moveToState(Lifecycle.State.RESUMED)
            awaitActivity { it.readRecordIndicatorVisible(book) }
            scenario!!.onActivity {
                assertTrue(it.readRecordMenuChecked)
            }
        } finally {
            appDb.readRecordDao.delete(record)
        }
    }

    @Test
    fun globalToggleRendersBalancedRowsAndSurvivesReopening() {
        scenario!!.onActivity {
            assertFalse(AppConfig.showExploreCategories)
            assertFalse(it.isCategoriesVisible)
            toggleCategories(it)
        }
        awaitActivity { it.categories.size == 22 }
        scenario!!.onActivity {
            assertTrue(AppConfig.showExploreCategories)
            assertEquals(listOf(8, 7, 7), rows(it).map { tabs -> tabs.size })
            assertEquals(3, rows(it).size)
        }
        screenshot("explore-categories")
        scenario!!.close()
        launch()
        awaitActivity { it.isCategoriesVisible }
        scenario!!.onActivity {
            assertTrue(it.categoriesMenuChecked)
            toggleCategories(it)
            assertFalse(it.isCategoriesVisible)
        }
    }

    @Test
    fun backupRestoresToggleAndLegacyBackupResetsIt() {
        scenario!!.close()
        scenario = null
        val directory = File(context.cacheDir, "explore-backup-${UUID.randomUUID()}")
        val oldTitlePreference = preferences.all[PreferKey.showReadTitleChapterNameOnly]
        try {
            writePreferenceSnapshot(context, directory.path, "config") {
                putBoolean(PreferKey.showExploreCategories, true)
            }
            AppConfig.showExploreCategories = false
            runBlocking(Dispatchers.IO) { Restore.restoreLocked(directory.path) }
            assertTrue(AppConfig.showExploreCategories)
            writePreferenceSnapshot(context, directory.path, "config") { }
            runBlocking(Dispatchers.IO) { Restore.restoreLocked(directory.path) }
            assertFalse(AppConfig.showExploreCategories)
        } finally {
            preferences.edit().apply {
                if (oldTitlePreference == null) remove(PreferKey.showReadTitleChapterNameOnly)
                else putBoolean(PreferKey.showReadTitleChapterNameOnly, oldTitlePreference as Boolean)
            }.commit()
            directory.deleteRecursively()
        }
    }

    @Test
    fun prependingOverlappingPageRetainsVisibleBook() {
        scenario!!.onActivity {
            it.model.switchCategory(ExploreCategory("Category 2", categoryUrl(2)))
            it.model.skipPage(3)
            it.model.explore()
        }
        awaitActivity { it.model.pageLiveData.value == 3 && it.model.getLoadedBooks().size == 20 }
        scenario!!.onActivity {
            it.scrollToItem(1, 0)
        }
        instrumentation.waitForIdleSync()
        var anchor: String? = null
        var top = 0
        scenario!!.onActivity {
            val (anchorUrl, offset) = it.firstVisibleBook()
            anchor = anchorUrl
            top = offset
            assertTrue(anchor!!.endsWith("/50"))
            it.model.explore(2)
        }
        awaitActivity { it.model.pageLiveData.value == 2 && it.model.getLoadedBooks().size == 39 }
        instrumentation.waitForIdleSync()
        scenario!!.onActivity {
            val (anchorUrl, offset) = it.firstVisibleBook()
            assertEquals(anchor, anchorUrl)
            assertEquals(top, offset)
        }
    }

    @Test
    fun categorySwitchRejectsLateResponseAndRetainsPageAfterRecreation() {
        scenario!!.onActivity {
            toggleCategories(it)
        }
        awaitActivity { it.categories.size == 22 }
        scenario!!.onActivity { it.selectCategoryAt(0, 1) }
        assertTrue("Slow category request started", slowStarted.await(15, TimeUnit.SECONDS))
        scenario!!.onActivity { it.selectCategoryAt(1, 0) }
        awaitActivity {
            selectedPositions(it) == listOf(-1, 0, -1) && selectedCount(it) == 1
        }
        awaitActivity { it.model.getLoadedBooks().firstOrNull()?.name?.startsWith("Category 8") == true }
        releaseSlow.countDown()
        assertTrue(slowFinished.await(15, TimeUnit.SECONDS))
        scenario!!.onActivity { it.model.explore() }
        awaitActivity { it.model.pageLiveData.value == 2 }
        scenario!!.onActivity {
            assertEquals(40, it.model.getLoadedBooks().size)
            assertTrue(it.model.getLoadedBooks().all { book -> book.name.startsWith("Category 8") })
        }
        scenario!!.moveToState(Lifecycle.State.CREATED).moveToState(Lifecycle.State.RESUMED)
        scenario!!.recreate()
        awaitActivity { it.isCategoriesVisible }
        scenario!!.onActivity {
            assertEquals("Category 8", it.screenTitle)
            assertEquals(2, it.model.pageLiveData.value)
            assertEquals(40, it.model.getLoadedBooks().size)
            assertEquals(40, it.books.size)
            assertEquals(listOf(-1, 0, -1), selectedPositions(it))
            assertEquals(1, selectedCount(it))
        }
        screenshot("explore-category-restored")
    }

    @Test
    fun categorySwitchKeepsOnlyTheLastRowSelected() {
        scenario!!.onActivity { toggleCategories(it) }
        awaitActivity { it.categories.size == 22 }
        fun awaitSelectedRow(row: Int) = awaitActivity {
            selectedPositions(it) == List(3) { index -> if (index == row) 0 else -1 } &&
                selectedCount(it) == 1
        }
        awaitSelectedRow(0)
        for (row in listOf(1, 2, 0)) {
            scenario!!.onActivity { it.selectCategoryAt(row, 0) }
            awaitSelectedRow(row)
        }
        scenario!!.onActivity {
            it.selectCategoryAt(1, 0)
            it.selectCategoryAt(2, 0)
        }
        awaitSelectedRow(2)
        screenshot("explore-category-single-indicator")
    }

    @Test
    fun categoriesRenderBeforeInitialExploreCompletes() {
        scenario!!.close()
        scenario = null
        AppConfig.showExploreCategories = true
        blockInitial = true
        launch()
        assertTrue("Initial explore request started", awaitCondition {
            initialRequestCount.get() > 0
        })
        awaitActivity { it.isCategoriesVisible && it.books.isEmpty() }
        releaseInitial.countDown()
        awaitActivity { it.model.getLoadedBooks().size == 20 }
    }

    @Test
    fun nonDiscoveryEntryHidesCategoryControls() {
        scenario!!.close()
        scenario = null
        AppConfig.showExploreCategories = true
        launch(discovery = false)
        awaitActivity { it.model.getLoadedBooks().size == 20 }
        scenario!!.onActivity {
            assertFalse(it.categories.isNotEmpty())
            assertFalse(it.hasCategoriesMenu)
        }
    }

    private fun launch(discovery: Boolean = true) {
        scenario = ActivityScenario.launch(Intent(context, ExploreShowActivity::class.java).apply {
            putExtra("sourceUrl", source.bookSourceUrl)
            putExtra("exploreName", "Category 0")
            putExtra("exploreUrl", categoryUrl(0))
            putExtra("showExploreCategories", discovery)
        })
    }

    private fun rows(activity: ExploreShowActivity) =
        splitExploreCategoryRows(activity.categories)

    private fun selectedPositions(activity: ExploreShowActivity): List<Int> =
        rows(activity).map { row -> row.indexOfFirst { it == activity.selectedCategory } }

    private fun selectedCount(activity: ExploreShowActivity): Int =
        rows(activity).flatten().count { it == activity.selectedCategory }

    private fun toggleCategories(activity: ExploreShowActivity) {
        activity.toggleCategoriesMenu()
    }

    private val ExploreShowActivity.model: ExploreShowViewModel
        get() = ViewModelProvider(this)[ExploreShowViewModel::class.java]

    private fun awaitActivity(condition: (ExploreShowActivity) -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 15000
        do {
            var satisfied = false
            scenario!!.onActivity { satisfied = condition(it) }
            if (satisfied) return
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        var state = ""
        scenario!!.onActivity {
            state = "error=${it.model.errorLiveData.value}, books=${it.model.getLoadedBooks().size}, " +
                "page=${it.model.pageLiveData.value}, categories=${it.model.categoriesData.value?.size}, " +
                "rows=${rows(it).size}, enabled=${AppConfig.showExploreCategories}"
        }
        throw AssertionError("Timed out: $state")
    }

    private fun awaitCondition(condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + 15000
        do {
            if (condition()) return true
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        return false
    }

    private fun screenshot(name: String) {
        instrumentation.waitForIdleSync()
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(context.getExternalFilesDir("ui-regression"), "$name.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            bitmap.recycle()
        }
    }
}

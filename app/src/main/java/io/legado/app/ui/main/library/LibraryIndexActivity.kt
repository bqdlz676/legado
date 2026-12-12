package io.legado.app.ui.main.library

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import io.legado.app.help.dict.ChineseDict
import io.legado.app.ui.main.PlaceMapActivity

/**
 * 馆藏分类浏览宿主（X71）。
 *
 * 三类馆藏（字典 / 地名 / 典故）共用本页：入口经 extra `libraryMode` 选定模式，
 * 页面件 [LibraryBrowseScreen] 按模式枚举内核、出分类树与检索。目录级进入不带具体实体，
 * 条目详情页内展开；地名条目「在地图查看」拉起既有 [PlaceMapActivity]，透传 `name`。
 *
 * 数据口径：全部条目来自 D1 / D3 / D4 内核种子与已注册条目，不编数据；
 * 内核预热失败不阻启动，列表按空态兜底。
 */
class LibraryIndexActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 字典种子预热：失败不阻启动，浏览时按需懒加载。
        runCatching { ChineseDict.preload() }

        val mode = LibraryMode.fromWire(intent.getStringExtra(EXTRA_LIBRARY_MODE))
        // 条目直达深链：非空则浏览页起页反查并直达该条目；查无由页面退回目录并给可读提示。
        val entryId = intent.getStringExtra(EXTRA_ENTRY_ID).orEmpty().trim()

        setContentView(ComposeView(this).apply {
            setContent {
                LibraryBrowseScreen(
                    mode = mode,
                    initialEntryId = entryId,
                    onBack = { finish() },
                    onOpenPlace = { name -> openPlaceMap(name) },
                )
            }
        })
    }

    /** 地名 → 既有古今地图页；目录级带地名，空名不拉起。 */
    private fun openPlaceMap(name: String) {
        if (name.isBlank()) return
        val intent = Intent(this, PlaceMapActivity::class.java).apply {
            putExtra("name", name)
        }
        startActivity(intent)
    }

    companion object {
        /** 入口 extra：馆藏模式 wire（dict / place / allusion）。 */
        const val EXTRA_LIBRARY_MODE = "libraryMode"

        /** 入口 extra：直达条目主键（字头 / 词形 / placeId / 典故 id）；空串为目录级进入。 */
        const val EXTRA_ENTRY_ID = "entryId"
    }
}

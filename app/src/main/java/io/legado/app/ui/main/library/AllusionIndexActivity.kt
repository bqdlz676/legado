package io.legado.app.ui.main.library

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView

/**
 * 典故名录页（`AndroidManifest.xml:106` 登记宿主）。
 *
 * 只读复用 X71 馆藏浏览页典故分册（[LibraryMode.ALLUSION]）：分类树 / 关键字检索 / 条目详情
 * 半屏全部走 [LibraryBrowseScreen]，本件不另造第二套页面，也不改 X71 既有四件。
 *
 * 深链口径：extra [EXTRA_ENTRY_ID]（`entryId`，与馆藏宿主同一契约）非空则浏览页起页按主键
 * 反查并直达该典故条目；查无由浏览页退回目录并显可读提示（`landingMissing`），不抛异常、不留白页。
 *
 * 兜底口径：典故种子为纯函数装配，无资产 IO；浏览页在条目缺件时自落空态文案，本宿主不抛异常、
 * 不留白页。地名跳转回调在典故分册不触发，占位空 lambda。
 */
class AllusionIndexActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 条目直达深链：空串为目录级进入；反查落空由浏览页兜底，本宿主不编占位条目。
        val entryId = intent.getStringExtra(EXTRA_ENTRY_ID).orEmpty().trim()

        setContentView(ComposeView(this).apply {
            setContent {
                LibraryBrowseScreen(
                    mode = LibraryMode.ALLUSION,
                    initialEntryId = entryId,
                    onBack = { finish() },
                    onOpenPlace = { },
                )
            }
        })
    }

    companion object {
        /** 入口 extra：直达典故条目主键（典故 id）；空串为目录级进入，与 [LibraryIndexActivity] 同一契约。 */
        const val EXTRA_ENTRY_ID = "entryId"
    }
}

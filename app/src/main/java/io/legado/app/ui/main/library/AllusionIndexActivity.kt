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
 * 兜底口径：典故种子为纯函数装配，无资产 IO；浏览页在条目缺件时自落空态文案，本宿主不抛异常、
 * 不留白页。地名跳转回调在典故分册不触发，占位空 lambda。
 */
class AllusionIndexActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(ComposeView(this).apply {
            setContent {
                LibraryBrowseScreen(
                    mode = LibraryMode.ALLUSION,
                    onBack = { finish() },
                    onOpenPlace = { },
                )
            }
        })
    }
}

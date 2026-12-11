package io.legado.app.ui.book.read.stats

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import io.legado.app.core.data.AssetSource
import io.legado.app.core.data.DataAssetRegistry

/**
 * 阅读统计页宿主（书架页眉入口拉起）。
 *
 * 职责：装配历法表供给（干支日 / 节气查表），把 [ReadStatsScreen] 挂上 Compose 内容层；
 * 统计聚合、事件流落库均在 stats 包内，本 Activity 不持有业务状态。返回键收口回书架。
 *
 * 历法表供给接缝与纪年时间轴 [io.legado.app.ui.book.read.ink.InkTimelineActivity] 同口径：
 * 五张 TSV（日干 / 年柱 / 节气 / 朔望 / 术数）注入 core 注册表；缺件 / 读失败回落 null，
 * 交 core 空表降级态，不抛穿透到页面。
 */
class ReadStatsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this) { finish() }
        attachCalendarAssets()
        setContent { ReadStatsScreen() }
    }

    /** 历法表供给：按资产名从 assets 读 UTF-8 文本；未知名 / 异常回落 null。 */
    private fun attachCalendarAssets() {
        val source = AssetSource { _, assetName ->
            runCatching {
                when (assetName) {
                    "calendar/ganzhi_days.tsv",
                    "calendar/ganzhi_years.tsv",
                    "calendar/solar_terms.tsv",
                    "calendar/new_moons.tsv",
                    "calendar/shushu_tables.tsv",
                        -> assets.open(assetName).bufferedReader().use { it.readText() }

                    else -> null
                }
            }.getOrNull()
        }
        DataAssetRegistry.attachSource(source)
    }
}

package io.legado.app.ui.main.chrono

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.legado.app.ui.map.astro.SkyDaySnapshot
import io.legado.app.ui.map.astro.putDaySnapshot
import io.legado.app.ui.map.astro.readDaySnapshot

/**
 * 落文 · 纪年 / 日课页宿主（ui/main/chrono 独占）。
 *
 * 承载 [ChronoScreenHost]：入口 extra 分两类——公元年 [EXTRA_YEAR]（缺省回退当日公历），
 * 星象日级快照（键与序列化收口在 [SkyDaySnapshot]，本类只读取、不另造键名）。
 * 反向跳转回星象由屏内「回星象」按钮完成，快照原样回传；本类不持地图门面、不挂监听器。
 *
 * 入口口径：任何页跳纪年页只走 [createIntent]，接线方不直接拼装 extra。
 */
class ChronoActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val year = intent.getIntExtra(EXTRA_YEAR, NO_YEAR).takeIf { it != NO_YEAR }
        val snapshot = intent.readDaySnapshot()
        setContent {
            ChronoScreenHost(initialYear = year, daySnapshot = snapshot)
        }
    }

    companion object {
        /** 缺年哨兵：与纪年页 presenter 兜底口径一致，页面回退当日公历。 */
        const val NO_YEAR = Int.MIN_VALUE

        /** 公元年 extra；公元前记负数。 */
        const val EXTRA_YEAR = "io.legado.app.extra.CHRONO_YEAR"

        /**
         * 纪年页入口意图。
         * @param year 公元年；null = 当日
         * @param snapshot 星象日级快照；非星象入口传 null
         */
        fun createIntent(
            context: Context,
            year: Int? = null,
            snapshot: SkyDaySnapshot? = null,
        ): Intent = Intent(context, ChronoActivity::class.java).apply {
            if (year != null) putExtra(EXTRA_YEAR, year)
            if (snapshot != null) putDaySnapshot(snapshot)
        }
    }
}

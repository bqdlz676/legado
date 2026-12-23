package io.legado.app.ui2.dailyquote

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import io.legado.app.help.config.AppConfig
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.model.SkinId
import io.legado.app.ui2.skin.spec.SkinRegistry

/**
 * 每日一句半屏 Sheet 宿主：只承担生命周期、返回与 Compose 接线，
 * 文案 / 收藏 / 历史日历归 [DailyQuoteScreen]。
 *
 * 导航口径与其它独立 Compose 页一致：Manifest 注册、`exported=false`、主题 `AppTheme.Light`；
 * 通知 PendingIntent 以显式 Intent 拉起并带 [EXTRA_DAY]（`MM-dd`），未带则回退今日句。
 */
class DailyQuoteActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val day = intent.getStringExtra(EXTRA_DAY)
        setContent {
            val skin = SkinRegistry.byId(SkinId(AppConfig.uiSkinId))
            SkinProvider(skin = skin) {
                DailyQuoteScreen(
                    initialDay = day,
                    onBack = { finish() },
                )
            }
        }
    }

    companion object {
        /** `MM-dd`；空 / 缺省时页面回退今日句。 */
        const val EXTRA_DAY = "daily_quote_day"
    }
}

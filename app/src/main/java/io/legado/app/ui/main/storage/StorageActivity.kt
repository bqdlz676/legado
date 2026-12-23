package io.legado.app.ui.main.storage

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import io.legado.app.help.config.AppConfig
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.model.SkinId
import io.legado.app.ui2.skin.spec.SkinRegistry

/**
 * 存储与缓存管理页宿主（X77）。
 *
 * 页面本体 [StorageScreen] 自带四态（加载 / 就绪 / 失败 / 空缓存）与逐项 / 清空全部动作；
 * 本宿主只做 Intent 接参与皮肤注入，不复制统计与清理逻辑。
 *
 * 未接通项：Manifest 注册与入口跳转由后续接线单挂接（本单文件域仅限 `ui/main/storage/`）。
 */
class StorageActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 皮肤宿主：与 MainActivity 同口径读用户所选皮肤；未选过由注册表回落绢帛墨金。
        val skin = SkinRegistry.byId(SkinId(AppConfig.uiSkinId))
        setContent {
            SkinProvider(skin = skin) {
                StorageScreen(onBack = { finish() })
            }
        }
    }

    companion object {
        /** 拉起存储与缓存管理页。 */
        fun start(context: Context) {
            context.startActivity(Intent(context, StorageActivity::class.java))
        }
    }
}

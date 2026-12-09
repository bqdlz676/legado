package io.legado.app.ui2.datapage

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity

/**
 * 数据馆宿主：只承担生命周期、页面回退与 Compose 接线，清单 / 安装 / 进度 / 导入编排归
 * [DataStoreScreen]，数据主控归 [PackRuntime]。
 *
 * 导航口径与其它独立 Compose 页一致：Manifest 注册、`exported=false`、主题 `AppTheme.Light`，
 * 由设置页条目以 Intent 直跳；返回键走 [finish] 回上一页。
 */
class DataStoreActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DataStoreScreen(onBack = { finish() })
        }
    }
}

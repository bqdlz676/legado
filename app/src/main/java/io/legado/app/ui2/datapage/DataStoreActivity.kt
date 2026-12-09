package io.legado.app.ui2.datapage

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.constant.EventBus
import io.legado.app.help.data.DataStoreRequest
import io.legado.app.utils.observeEventSticky

/**
 * 数据馆宿主：只承担生命周期、页面回退与 Compose 接线，清单 / 安装 / 进度 / 导入编排归
 * [DataStoreScreen]，数据主控归 [PackRuntime]。
 *
 * 导航口径与其它独立 Compose 页一致：Manifest 注册、`exported=false`、主题 `AppTheme.Light`，
 * 由设置页条目以 Intent 直跳；返回键走 [finish] 回上一页。
 *
 * 事件口径：阅读页发现「这本书的语料片没装」时只发 [EventBus.OPEN_DATA_STORE]，不在发布侧引用本页类名
 * （见 PackMissingHints）；本页用 sticky 订阅接住，即使事件先于本页创建发出也能定位到目标片。
 * 为什么 sticky：提示条点下到 Activity 真正 onCreate 之间有一个窗口，普通订阅会丢事件，用户点了没反应。
 */
class DataStoreActivity : AppCompatActivity() {

    /** 待定位的片；收到事件后写这里触发重组，交给 Screen 滚动到对应行。 */
    private var focusPackId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        observeEventSticky<DataStoreRequest>(EventBus.OPEN_DATA_STORE) { request ->
            // 载荷为空说明发布侧没判出具体片，仍然打开本页（用户至少能看到全部可装项），不静默吞。
            focusPackId = request?.packId
        }
        setContent {
            DataStoreScreen(
                onBack = { finish() },
                focusPackId = focusPackId,
            )
        }
    }
}

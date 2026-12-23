package io.legado.app.ui.tool.relativity

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.ui.components.InkEmptyState

/**
 * 相对论实验室宿主（R2 交接单第二节第 4 条：实验室滑杆交互）。
 *
 * 职责：装载冻结数据包快照（[RelativityLabSnapshot]），把 Compose 实验室屏挂进 ComposeView；
 * 页内曲线 / 双钟 / 分栏陈列全部由 [RelativityLabScreen] 承担，本宿主不持解析逻辑。
 * 数据未装载完成前渲染既有空态组件，不造占位条目、不留空白态。
 */
class RelativityLabActivity : AppCompatActivity() {

    /** 数据包快照；加载完成前为 null，空态由界面层兜底。 */
    private var snapshot by mutableStateOf<RelativityLabSnapshot?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ComposeView(this).apply {
            setContent {
                val data = snapshot
                if (data == null) {
                    InkEmptyState(message = "相对论实验室数据待核", compact = true)
                } else {
                    RelativityLabScreen(data = data, onBack = { finish() })
                }
            }
        })
        runCatching { RelativityLabSnapshot.load(this@RelativityLabActivity) }
            .onSuccess { snapshot = it }
    }
}

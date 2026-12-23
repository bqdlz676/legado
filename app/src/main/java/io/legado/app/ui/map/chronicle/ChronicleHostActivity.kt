package io.legado.app.ui.map.chronicle

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity

/**
 * 天象 / 谶兆编年查阅器共享宿主（编年事件 / 谶兆异象用途）。
 *
 * 宿主职责很薄：读入口 target extra → 经 [ChronicleRouter] 裁决面板目标 → 挂对应
 * [ChronicleScreen]；规则与快照全部收口在纯 JVM 模型 / core Host，本类不持有地图门面，
 * 不替换既有地球仪渲染与战役结算口径。
 */
class ChronicleHostActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = ChronicleRouter.resolve(intent.getStringExtra(EXTRA_TARGET))
        setContent {
            ChronicleScreen(target = target, onBack = { finish() })
        }
    }

    companion object {
        /** 面板目标键：取值见 [ChronicleTarget.key]。 */
        const val EXTRA_TARGET = "chronicle_target"

        /** 启动指定查阅面板的意图构造入口；供既有菜单 / 发现入口接线调用。 */
        fun launchIntent(
            context: Context,
            target: ChronicleTarget,
        ): Intent = Intent(context, ChronicleHostActivity::class.java)
            .putExtra(EXTRA_TARGET, target.key)
    }
}

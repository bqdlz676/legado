package io.legado.app.ui.map.projroute

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity

/**
 * 地图投影 / 巡游路径查看器共享宿主（投影换算 / 巡游路径用途）。
 *
 * 宿主职责很薄：读入口 target extra → 经 [ProjRouteRouter] 裁决面板目标 → 挂对应
 * [ProjRouteScreen]；规则与快照全部收口在纯 JVM 模型 / core Host，本类不持有地图门面，
 * 不替换既有地球仪渲染与战役结算口径。
 */
class ProjRouteHostActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = ProjRouteRouter.resolve(intent.getStringExtra(EXTRA_TARGET))
        setContent {
            ProjRouteScreen(target = target, onBack = { finish() })
        }
    }

    companion object {
        /** 面板目标键：取值见 [ProjRouteTarget.key]。 */
        const val EXTRA_TARGET = "projroute_target"

        /** 启动指定查看面板的意图构造入口；供既有菜单 / 发现入口接线调用。 */
        fun launchIntent(
            context: Context,
            target: ProjRouteTarget,
        ): Intent = Intent(context, ProjRouteHostActivity::class.java)
            .putExtra(EXTRA_TARGET, target.key)
    }
}

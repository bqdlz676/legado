package io.legado.app.ui.map.inspect

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity

/**
 * 星图天象与战役域对照面板共享宿主（查看 / 对比用途）。
 *
 * 宿主职责很薄：读入口 target extra → 经 [AstroInspectRouter] 裁决面板目标 → 挂对应
 * [AstroInspectScreen]；规则与快照全部收口在纯 JVM 模型 / core Host，本类不持有地图门面，
 * 不替换既有地球仪渲染与战役结算口径。
 */
class AstroInspectHostActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = AstroInspectRouter.resolve(intent.getStringExtra(EXTRA_TARGET))
        setContent {
            AstroInspectScreen(target = target, onBack = { finish() })
        }
    }

    companion object {
        /** 面板目标键：取值见 [AstroInspectTarget.key]。 */
        const val EXTRA_TARGET = "inspect_target"

        /** 启动指定对照面板的意图构造入口；供既有菜单 / 发现入口接线调用。 */
        fun launchIntent(
            context: Context,
            target: AstroInspectTarget,
        ): Intent = Intent(context, AstroInspectHostActivity::class.java)
            .putExtra(EXTRA_TARGET, target.key)
    }
}

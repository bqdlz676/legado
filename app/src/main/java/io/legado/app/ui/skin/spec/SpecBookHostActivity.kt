package io.legado.app.ui.skin.spec

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity

/**
 * 装帧规格展览宿主（只读查看用途）。
 *
 * 宿主职责很薄：挂 [SpecBookScreen]；规格快照与度量规则全部收口在纯 JVM 模型 / core Host，
 * 本类不持有皮肤门面，不替换既有皮肤渲染口径。启动 Intent 唯一构造口为 [launchIntent]，
 * 菜单 / 其他入口不自拼 extra、不引入第二种启动方式。
 */
class SpecBookHostActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SpecBookScreen(onBack = { finish() })
        }
    }

    companion object {
        /** 启动装帧规格展览的意图构造入口；供「我的」菜单行接线调用。 */
        fun launchIntent(context: Context): Intent =
            Intent(context, SpecBookHostActivity::class.java)
    }
}

package io.legado.app.ui.association

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import io.legado.app.constant.SourceType

/**
 * 落文 · 外链跳转确认宿主（透明路由壳，C5 重写）。
 * 本身不绘界面：取出 intent 参数拉起 [OpenUrlConfirmDialog]；旧宿主基类与视图绑定已移除。
 */
class OpenUrlConfirmActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.getStringExtra("uri")?.let { uri ->
            val dialog = OpenUrlConfirmDialog(
                uri = uri,
                mimeType = intent.getStringExtra("mimeType"),
                sourceOrigin = intent.getStringExtra("sourceOrigin"),
                sourceName = intent.getStringExtra("sourceName"),
                sourceType = intent.getIntExtra("sourceType", SourceType.book),
            )
            dialog.show(supportFragmentManager, dialog::class.simpleName)
        } ?: finish()
    }
}

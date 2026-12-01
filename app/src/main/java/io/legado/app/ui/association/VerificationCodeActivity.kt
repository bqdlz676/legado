package io.legado.app.ui.association

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import io.legado.app.constant.SourceType
import io.legado.app.help.source.SourceVerificationHelp
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS

/**
 * 验证码（透明路由壳，C5 重写）。
 * 验证结果通过 verificationResultKey 回传等待线程；旧宿主基类与视图绑定已移除。
 */
class VerificationCodeActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val verificationResultKey = intent.getStringExtra("verificationResultKey")
        if (!SourceVerificationHelp.attachVerificationUi(
                verificationResultKey,
                ::finishVerificationUi,
            )
        ) {
            finish()
            return
        }
        intent.getStringExtra("imageUrl")?.let { imageUrl ->
            val dialog = VerificationCodeDialog(
                imageUrl,
                intent.getStringExtra("sourceOrigin"),
                intent.getStringExtra("sourceName"),
                intent.getIntExtra("sourceType", SourceType.book),
                verificationResultKey,
            )
            dialog.show(supportFragmentManager, dialog::class.simpleName)
        } ?: finish()
    }

    private fun finishVerificationUi() {
        val finished = CountDownLatch(1)
        runOnUiThread {
            try {
                finish()
            } finally {
                finished.countDown()
            }
        }
        finished.await(5, SECONDS)
    }
}

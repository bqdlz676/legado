package io.legado.app.ui.qrcode

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.View
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.FragmentManager
import androidx.viewbinding.ViewBinding
import com.google.zxing.Result
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.QRCodeUtils
import io.legado.app.utils.readBytes

/**
 * 扫码页（落文 Compose 壳宿主）。
 *
 * 走 [BaseActivity] 双路分派：[isComposeContentView] = true，根视图由 [renderCompose] 的
 * `setContent` 装配，不再挂 ViewBinding / 旧 `ActivityQrcodeCaptureBinding` 委托。
 *
 * 相机预览面随 [QrCodeFragment]（zxing `BarcodeCameraScanFragment`）原生表面保留，壳内
 * [FragmentContainerView] 承载 Fragment；相册选图解析、扫码结果回传（`result` 文本 +
 * `RESULT_OK` + finish）契约原样保留。Fragment 生命周期由 FragmentManager 接管。
 */
class QrCodeActivity : BaseActivity<ViewBinding>(), ScanResultCallback {

    override val isComposeContentView = true

    private val selectQrImage = registerForActivityResult(HandleFileContract()) {
        it.uri?.readBytes(this)?.let { bytes ->
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            onScanResultCallback(QRCodeUtils.parseCodeResult(bitmap))
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        // Fragment 事务由 Compose 槽位 [QrCodeCaptureSlot] 的 LaunchedEffect 挂载。
    }

    override fun renderCompose() {
        setContent {
            ToolPageScaffold(
                title = stringResource(R.string.scan_qr_code),
                onBack = { onBackPressedDispatcher.onBackPressed() },
                actions = listOf(
                    ToolAction(
                        label = stringResource(R.string.gallery),
                        onClick = {
                            selectQrImage.launch { mode = HandleFileContract.IMAGE }
                        },
                    ),
                ),
            ) {
                QrCodeCaptureSlot(supportFragmentManager)
            }
        }
    }

    override fun onScanResultCallback(result: Result?) {
        val intent = Intent()
        intent.putExtra("result", result?.text)
        setResult(RESULT_OK, intent)
        finish()
    }

    @Composable
    private fun QrCodeCaptureSlot(fragmentManager: FragmentManager) {
        val containerId = remember { View.generateViewId() }
        LaunchedEffect(containerId) {
            if (fragmentManager.findFragmentByTag(FRAGMENT_TAG) == null) {
                fragmentManager.beginTransaction()
                    .add(containerId, QrCodeFragment(), FRAGMENT_TAG)
                    .commitAllowingStateLoss()
            }
        }
        Box(Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    FragmentContainerView(ctx).apply { id = containerId }
                },
            )
        }
    }

    private companion object {
        const val FRAGMENT_TAG = "qrCodeFragment"
    }
}

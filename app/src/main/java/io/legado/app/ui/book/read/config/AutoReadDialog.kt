package io.legado.app.ui.book.read.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.read.BaseReadBookActivity
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.ink.InkAutoRead
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.components.dialog.AutoReadState

/**
 * 自动翻页控制条（旧 `dialog_auto_read.xml` / `DialogAutoReadBinding` 链已替换为 Compose
 * [AutoReadDialog] 面板，外壳走 [InkBottomSheet] 磨砂毛玻璃 + 暖金描边 + spring 进出）。
 *
 * 对外口径逐字保留：[CallBack] 三个回调归宿不变；语速 1..120s，下限钳到 1s，松手落
 * [ReadBookConfig.autoReadSpeed] 并刷新 TTS 语速；目录 / 主菜单 / 停止 / 设置四入口原样接通。
 * 组合层不持 ViewModel / DAO / 位图。
 */
class AutoReadDialog : BaseDialogFragment(R.layout.dialog_auto_read) {

    private val callBack: CallBack? get() = activity as? CallBack

    /** 语速（秒），初值取偏好并钳到 1..120；面板回显与落库都经此状态。 */
    private var speed by mutableStateOf(InkAutoRead.intervalSeconds(ReadBookConfig.autoReadSpeed))

    override fun onStart() {
        super.onStart()
        dialog?.window?.run {
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setBackgroundDrawableResource(R.color.background)
            decorView.setPadding(0, 0, 0, 0)
            val attr = attributes
            attr.dimAmount = 0.0f
            attr.gravity = Gravity.BOTTOM
            attributes = attr
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        (activity as ReadBookActivity).bottomDialog--
    }

    override fun onCreateView(
        inflater: android.view.LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                InkBottomSheet(
                    visible = true,
                    onDismiss = { dismissAllowingStateLoss() },
                    state = ComponentVisualState.DEFAULT,
                    title = "",
                ) {
                    io.legado.app.ui.components.dialog.AutoReadDialog(
                        state = AutoReadState(
                            speed = speed,
                            title = getString(R.string.auto_page_speed),
                            catalogLabel = getString(R.string.chapter_list),
                            mainMenuLabel = getString(R.string.main_menu),
                            stopLabel = getString(R.string.stop),
                            settingLabel = getString(R.string.setting),
                        ),
                        onSpeedChange = { next ->
                            speed = InkAutoRead.intervalSeconds(next)
                            ReadBookConfig.autoReadSpeed = speed
                            upTtsSpeechRate()
                        },
                        onOpenCatalog = { callBack?.openChapterList() },
                        onOpenMainMenu = {
                            callBack?.showMenuBar()
                            dismissAllowingStateLoss()
                        },
                        onOpenSettings = {
                            (activity as BaseReadBookActivity).showPageAnimConfig {
                                (activity as ReadBookActivity).upPageAnim()
                                ReadBook.loadContent(false)
                            }
                        },
                        onStopAutoRead = {
                            callBack?.autoPageStop()
                            view?.post { dismissAllowingStateLoss() }
                        },
                        onDismiss = { dismissAllowingStateLoss() },
                    )
                }
            }
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        val bottomDialog = (activity as ReadBookActivity).bottomDialog++
        if (bottomDialog > 0) {
            dismiss()
        }
    }

    private fun upTtsSpeechRate() {
        ReadAloud.upTtsSpeechRate(requireContext())
        if (!BaseReadAloudService.pause) {
            ReadAloud.pause(requireContext())
            ReadAloud.resume(requireContext())
        }
    }

    interface CallBack {
        fun showMenuBar()
        fun openChapterList()
        fun autoPageStop()
    }
}

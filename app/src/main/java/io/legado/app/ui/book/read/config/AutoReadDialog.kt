package io.legado.app.ui.book.read.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.read.BaseReadBookActivity
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.ink.InkIconButton
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.utils.setLayout
import java.util.Locale

/**
 * 自动翻页 / 朗读速度底栏（C4 Compose 重写，保留类名与 [CallBack] 供旧阅读宿主调用）。
 *
 * 旧 XML / ViewBinding / SeekBar 承载移除，改由 [ComposeView] 自绘；速度区间 1–120s、
 * 偏好回写 [ReadBookConfig.autoReadSpeed]、TTS 语速刷新与四个动作入口（目录 / 主菜单 /
 * 停止自动翻页 / 翻页设置）逐字对齐旧版。
 */
class AutoReadDialog : DialogFragment() {

    private val callBack: CallBack? get() = activity as? CallBack

    override fun onStart() {
        super.onStart()
        dialog?.window?.run {
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setBackgroundDrawableResource(R.color.background)
            decorView.setPadding(0, 0, 0, 0)
            val attr = attributes
            attr.dimAmount = 0.0f
            attr.gravity = android.view.Gravity.BOTTOM
            attributes = attr
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        (activity as ReadBookActivity).bottomDialog--
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val bottomDialog = (activity as ReadBookActivity).bottomDialog++
        if (bottomDialog > 0) {
            dismiss()
            return ComposeView(requireContext())
        }
        return ComposeView(requireContext()).apply {
            setContent { AutoReadContent() }
        }
    }

    @Composable
    private fun AutoReadContent() {
        val initial = if (ReadBookConfig.autoReadSpeed < 1) 1 else ReadBookConfig.autoReadSpeed
        var speed by remember { mutableIntStateOf(initial) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = getString(R.string.auto_page_speed),
                    modifier = Modifier.weight(1f),
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                BasicText(
                    text = String.format(Locale.ROOT, "%ds", speed),
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepperButton("−") { if (speed > 1) { speed--; persistSpeed(speed) } }
                Spacer(Modifier.width(28.dp))
                BasicText(
                    text = String.format(Locale.ROOT, "%ds", speed),
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 22.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                Spacer(Modifier.width(28.dp))
                StepperButton("+") { if (speed < 120) { speed++; persistSpeed(speed) } }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ActionTile(R.drawable.ic_toc, R.string.chapter_list) { callBack?.openChapterList() }
                ActionTile(R.drawable.ic_menu, R.string.main_menu) {
                    callBack?.showMenuBar()
                    dismissAllowingStateLoss()
                }
                ActionTile(R.drawable.ic_auto_page_stop, R.string.stop) {
                    callBack?.autoPageStop()
                    view?.post { dismissAllowingStateLoss() }
                }
                ActionTile(R.drawable.ic_settings, R.string.setting) {
                    (activity as BaseReadBookActivity).showPageAnimConfig {
                        (activity as ReadBookActivity).upPageAnim()
                        ReadBook.loadContent(false)
                    }
                }
            }
        }
    }

    @Composable
    private fun StepperButton(label: String, onClick: () -> Unit) {
        InkIconButton(onClick = onClick) {
            BasicText(
                label,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }
    }

    @Composable
    private fun ActionTile(iconRes: Int, labelRes: Int, onClick: () -> Unit) {
        InkIconButton(onClick = onClick) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                androidx.compose.foundation.Image(
                    painter = painterResource(iconRes),
                    contentDescription = getString(labelRes),
                    colorFilter = ColorFilter.tint(ComponentTokens.textPrimary),
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.height(3.dp))
                BasicText(
                    text = getString(labelRes),
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif,
                    ),
                )
            }
        }
    }

    private fun persistSpeed(speed: Int) {
        ReadBookConfig.autoReadSpeed = speed
        upTtsSpeechRate()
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

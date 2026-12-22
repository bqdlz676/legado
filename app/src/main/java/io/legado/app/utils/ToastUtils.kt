@file:Suppress("unused")

package io.legado.app.utils

import android.annotation.SuppressLint
import android.content.Context
import android.widget.Toast
import androidx.fragment.app.Fragment
import io.legado.app.BuildConfig
import io.legado.app.databinding.ViewToastBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import splitties.systemservices.layoutInflater

private var toast: Toast? = null

private var toastLegacy: Toast? = null

@Deprecated("D-7 过渡保留：新代码请改用 InkToast 组件；旧调用待分批迁移", level = DeprecationLevel.WARNING)
fun Context.toastOnUi(message: Int, duration: Int = Toast.LENGTH_SHORT) {
    toastOnUi(getString(message), duration)
}

@SuppressLint("InflateParams")
@Suppress("DEPRECATION")
@Deprecated("D-7 过渡保留：新代码请改用 InkToast 组件；旧调用待分批迁移", level = DeprecationLevel.WARNING)
fun Context.toastOnUi(message: CharSequence?, duration: Int = Toast.LENGTH_SHORT) {
    runOnUI {
        kotlin.runCatching {
            toast?.cancel()
            toast = Toast(this)
            val isLight = ColorUtils.isColorLight(bottomBackground)
            ViewToastBinding.inflate(layoutInflater).run {
                toast?.view = root
                cvToast.setCardBackgroundColor(bottomBackground)
                tvText.setTextColor(getPrimaryTextColor(isLight))
                tvText.text = message
            }
            toast?.duration = duration
            toast?.show()
        }
    }
}

@Deprecated("D-7 过渡保留：新代码请改用 InkToast 组件；旧调用待分批迁移", level = DeprecationLevel.WARNING)
fun Context.longToastOnUi(message: Int) {
    toastOnUi(message, Toast.LENGTH_LONG)
}

@Deprecated("D-7 过渡保留：新代码请改用 InkToast 组件；旧调用待分批迁移", level = DeprecationLevel.WARNING)
fun Context.longToastOnUi(message: CharSequence?) {
    toastOnUi(message, Toast.LENGTH_LONG)
}

@Deprecated("D-7 过渡保留：新代码请改用 InkToast 组件；旧调用待分批迁移", level = DeprecationLevel.WARNING)
fun Context.longToastOnUiLegacy(message: CharSequence) {
    runOnUI {
        kotlin.runCatching {
            if (toastLegacy == null || BuildConfig.DEBUG || AppConfig.recordLog) {
                toastLegacy = Toast.makeText(this, message, Toast.LENGTH_LONG)
            } else {
                toastLegacy?.setText(message)
                toastLegacy?.duration = Toast.LENGTH_LONG
            }
            toastLegacy?.show()
        }
    }
}

@Deprecated("D-7 过渡保留：新代码请改用 InkToast 组件；旧调用待分批迁移", level = DeprecationLevel.WARNING)
fun Fragment.toastOnUi(message: Int) = requireActivity().toastOnUi(message)

@Deprecated("D-7 过渡保留：新代码请改用 InkToast 组件；旧调用待分批迁移", level = DeprecationLevel.WARNING)
fun Fragment.toastOnUi(message: CharSequence) = requireActivity().toastOnUi(message)

@Deprecated("D-7 过渡保留：新代码请改用 InkToast 组件；旧调用待分批迁移", level = DeprecationLevel.WARNING)
fun Fragment.longToast(message: Int) = requireContext().longToastOnUi(message)

@Deprecated("D-7 过渡保留：新代码请改用 InkToast 组件；旧调用待分批迁移", level = DeprecationLevel.WARNING)
fun Fragment.longToast(message: CharSequence) = requireContext().longToastOnUi(message)

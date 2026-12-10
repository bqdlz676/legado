package io.legado.app.ui2.reader

import android.app.Activity
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.ViewTreeLifecycleOwner
import androidx.lifecycle.ViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.ViewTreeSavedStateRegistryOwner
import io.legado.app.ui2.page.curl.Corner
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 新皮叠加层安装器：把 [ReaderSkinHost] 以叠加层方式挂到老阅读页容器上。
 *
 * 背景：宿主是老 View 体系的 Activity（非 Compose 场景），布局 res 不允许改动；
 * 这里代码创建 [ComposeView]，并显式接上 ViewTree 的生命周期 / ViewModelStore /
 * SavedStateRegistry 三个 Owner，使组合在没有 Compose 生命周期的老 Activity 里也能安全创建与回收。
 *
 * 开关：[ENABLED] 置 false 时不挂载叠加层，阅读页回到老渲染链路；本刀不改 res、不改 Manifest。
 */
object ReaderSkinInstaller {

    /** 一键回退开关：false = 不挂新皮叠加层，老渲染链路原样生效。 */
    const val ENABLED: Boolean = true

    @Volatile
    private var overlay: ComposeView? = null

    /**
     * 安装叠加层。重复调用时先摘掉旧层，避免叠两层。
     *
     * @param activity 宿主 Activity，须同时是 LifecycleOwner / ViewModelStoreOwner /
     *   SavedStateRegistryOwner（本仓 BaseActivity 继承 AppCompatActivity，满足）。
     * @param container 阅读页容器（ReadView，FrameLayout），叠加层 match 父级盖在其上。
     * @param skin 注入宿主壳的皮肤契约。
     * @param pageIndex 当前页序号（占位，待阅读模型接入）。
     * @param pageCount 章节总页数（占位，待阅读模型接入）。
     * @param onTurn 翻页裁决回调，页角交回外部老翻页入口落页。
     */
    fun install(
        activity: Activity,
        container: ViewGroup,
        skin: SkinSpec,
        pageIndex: Int,
        pageCount: Int,
        onTurn: (Corner) -> Unit,
    ) {
        overlay?.let { container.removeView(it) }

        val composeView = ComposeView(activity)
        ViewTreeLifecycleOwner.set(composeView, activity as LifecycleOwner)
        ViewTreeViewModelStoreOwner.set(composeView, activity as ViewModelStoreOwner)
        ViewTreeSavedStateRegistryOwner.set(composeView, activity as SavedStateRegistryOwner)

        composeView.setContent {
            ReaderSkinHost(
                skin = skin,
                pageIndex = pageIndex,
                pageCount = pageCount,
                onTurn = onTurn,
            )
        }

        container.addView(
            composeView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        overlay = composeView
    }

    /** 摘掉叠加层；容器上没有挂过时为空操作。 */
    fun detach(container: ViewGroup) {
        overlay?.let { container.removeView(it) }
        overlay = null
    }
}

package io.legado.app.ui.config.b3

import android.content.Context
import io.legado.app.constant.PreferKey
import io.legado.app.core.a11y.A11yPreferenceRegistry
import io.legado.app.core.a11y.preference.A11yPreferenceSnapshot
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean

/**
 * PRIV-ACCESS-01 无障碍偏好 · 内核到设置 / 阅读 UI 的落盘桥。
 *
 * 内核 [A11yPreferenceRegistry] 持有「偏好键名 → 控件播报标签」注册表；本桥把四布尔在
 * SharedPreferences 与不可变快照之间往返：读取缺键 / 坏值回落出厂默认，落盘逐项写既有偏好键，
 * 不新增同义分叉键，不改主题 / 字号 / 音效既有链路。
 *
 * 二阶影响：
 *  - 设置面板与阅读页同源读取同一批键，不逐页面各判；
 *  - 标签未登记时回落传入的可见文案，保证 TalkBack 不缺文本替代；
 *  - 桥件不持 Compose 状态，面板重组每次重读，避免本地镜像与偏好双写背离。
 */
object A11yPreferenceBridge {

    /** 从 SP 读四开关快照；缺键 / 类型不符回落 [A11yPreferenceSnapshot.DEFAULT]。 */
    fun loadSnapshot(context: Context): A11yPreferenceSnapshot {
        val map = mapOf(
            A11yPreferenceRegistry.KEY_READ_ALOUD to
                context.getPrefBoolean(PreferKey.a11yReadAloud, false),
            A11yPreferenceRegistry.KEY_LARGE_TEXT to
                context.getPrefBoolean(PreferKey.a11yLargeText, false),
            A11yPreferenceRegistry.KEY_HIGH_CONTRAST to
                context.getPrefBoolean(PreferKey.a11yHighContrast, false),
            A11yPreferenceRegistry.KEY_REDUCE_MOTION to
                context.getPrefBoolean(PreferKey.a11yReduceMotion, false),
        )
        return A11yPreferenceRegistry.fromPreferenceMap(map)
    }

    /** 快照四开关落盘；逐项写既有偏好键，空值不写。 */
    fun saveSnapshot(context: Context, snapshot: A11yPreferenceSnapshot) {
        context.putPrefBoolean(PreferKey.a11yReadAloud, snapshot.readAloud)
        context.putPrefBoolean(PreferKey.a11yLargeText, snapshot.largeText)
        context.putPrefBoolean(PreferKey.a11yHighContrast, snapshot.highContrast)
        context.putPrefBoolean(PreferKey.a11yReduceMotion, snapshot.reduceMotion)
    }

    /**
     * 控件读屏标签：注册表命中取登记文案；未登记或回落成控件键本身时取 [fallback]。
     *
     * @param controlKey 注册表控件键，如 `reader.tts`。
     * @param fallback 可见文案兜底（通常即控件上展示的文字）。
     */
    fun labelFor(controlKey: String, fallback: String): String {
        val registered = A11yPreferenceRegistry.labelFor(controlKey)
        return if (registered.isBlank() || registered == controlKey) fallback else registered
    }
}

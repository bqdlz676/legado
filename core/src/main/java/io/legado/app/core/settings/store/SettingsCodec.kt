package io.legado.app.core.settings.store

import io.legado.app.core.settings.model.AppSettings

/**
 * 偏好 ↔ 字符串键值对编解码（纯 JVM，不依赖 JSON 库）。
 *
 * 为什么坏值取默认而不是抛异常：解码侧面对的是旧版备份、手工改配置、对端同步包三类不可信输入，
 * 一旦某字段解析失败就抛异常，会让整份偏好无法恢复，用户连进设置改回正常的机会都没有；因此
 * 「缺键静默取默认、坏值取默认并留痕」，问题通过 [decodeIssues] 交给上层展示或上报，解码本身
 * 绝不抛异常。
 */
object SettingsCodec {

    /** 编码：把快照拍平成字符串 Map；键名与已知白名单对齐。 */
    fun encode(s: AppSettings): Map<String, String> = mapOf(
        "themeId" to s.themeId,
        "fontScale" to s.fontScale.toString(),
        "lineSpacing" to s.lineSpacing.toString(),
        "pageAnim" to s.pageAnim,
        "keepScreenOn" to s.keepScreenOn.toString(),
        "autoNight" to s.autoNight.toString(),
        "nightStartHour" to s.nightStartHour.toString(),
        "nightEndHour" to s.nightEndHour.toString(),
        "syncEnabled" to s.syncEnabled.toString(),
    )

    /** 解码：缺键取 [AppSettings.DEFAULT]，坏值取默认并记入 issues；返回快照再经 clamped 收口。 */
    fun decode(m: Map<String, String>): AppSettings {
        val (settings, _) = decodeWithIssues(m)
        return settings.clamped()
    }

    /** 列出解码过程中遇到的坏值问题；缺键与合法输入返回空表。 */
    fun decodeIssues(m: Map<String, String>): List<String> = decodeWithIssues(m).second

    private fun decodeWithIssues(m: Map<String, String>): Pair<AppSettings, List<String>> {
        val issues = mutableListOf<String>()
        val d = AppSettings.DEFAULT

        fun parseString(key: String, fallback: String): String {
            val raw = m[key] ?: return fallback // 缺键静默取默认，不留痕。
            return raw.ifBlank { fallback }
        }

        fun parseFloat(key: String, fallback: Float): Float {
            val raw = m[key] ?: return fallback
            val parsed = raw.toFloatOrNull()
            if (parsed == null || !parsed.isFinite()) {
                issues += "$key 坏值 '$raw'，取默认 $fallback"
                return fallback
            }
            return parsed
        }

        fun parseInt(key: String, fallback: Int): Int {
            val raw = m[key] ?: return fallback
            return raw.toIntOrNull() ?: run {
                issues += "$key 坏值 '$raw'，取默认 $fallback"
                fallback
            }
        }

        fun parseBool(key: String, fallback: Boolean): Boolean {
            val raw = m[key] ?: return fallback
            return raw.toBooleanStrictOrNull() ?: run {
                issues += "$key 坏值 '$raw'，取默认 $fallback"
                fallback
            }
        }

        val settings = AppSettings(
            themeId = parseString("themeId", d.themeId),
            fontScale = parseFloat("fontScale", d.fontScale),
            lineSpacing = parseFloat("lineSpacing", d.lineSpacing),
            pageAnim = parseString("pageAnim", d.pageAnim),
            keepScreenOn = parseBool("keepScreenOn", d.keepScreenOn),
            autoNight = parseBool("autoNight", d.autoNight),
            nightStartHour = parseInt("nightStartHour", d.nightStartHour),
            nightEndHour = parseInt("nightEndHour", d.nightEndHour),
            syncEnabled = parseBool("syncEnabled", d.syncEnabled),
        )
        return settings to issues
    }
}

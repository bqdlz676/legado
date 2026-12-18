package io.legado.app.core.theme.v3

/**
 * 主题素材版本提示 + 日夜成对资源诊断（规格 §6.0：素材版本提示「当前主题需要更新素材」；
 * 日夜成对资源；缺日/夜配对给诊断，不空白）。
 *
 * 纯 JVM：只给 key 与诊断结论，不读 Android 资源系统、不崩。
 */

/** 素材版本提示结果；needsUpdate=true 时 [message] 带规格原文口径提示文案。 */
data class VersionNotice(val needsUpdate: Boolean, val message: String?)

/**
 * 日夜成对诊断。
 *
 * @param paired 日/夜两套 key 都在可用集内。
 * @param missing 缺失的 key 清单（成对时为空表；缺套时列具体缺哪套，不空白）。
 * @param fallbackToDefault 缺套时整套回落默认主题，避免昼夜错配半套资源。
 */
data class PairDiagnosis(
    val lightKey: String,
    val darkKey: String,
    val paired: Boolean,
    val missing: List<String>,
    val fallbackToDefault: Boolean,
)

/** 主题素材版本与成对资源诊断器：无状态、纯函数。 */
object ThemeResourceVersion {

    /** 素材过期提示文案（规格 §6.0 原文口径，不可改写）。 */
    const val ASSET_OUTDATED_MESSAGE: String = "当前主题需要更新素材"

    /** 版本比较：null/负版本号钳到 0；current < required 给过期提示文案，不崩。 */
    fun checkVersion(current: Int?, required: Int?): VersionNotice {
        val cur = (current ?: 0).coerceAtLeast(0)
        val req = (required ?: 0).coerceAtLeast(0)
        return if (cur < req) {
            VersionNotice(needsUpdate = true, message = ASSET_OUTDATED_MESSAGE)
        } else {
            VersionNotice(needsUpdate = false, message = null)
        }
    }

    /** 诊断某类资源的日夜成对情况；available 为 null 视为未校验，返回常规成对 key。 */
    fun diagnosePair(kind: String, available: Set<String>?): PairDiagnosis {
        val safeKind = if (kind.isBlank()) "default" else kind.trim()
        val lightKey = "theme/light/$safeKind"
        val darkKey = "theme/dark/$safeKind"

        if (available == null) {
            return PairDiagnosis(
                lightKey = lightKey,
                darkKey = darkKey,
                paired = true,
                missing = emptyList(),
                fallbackToDefault = false,
            )
        }

        val missing = listOfNotNull(
            lightKey.takeIf { it !in available },
            darkKey.takeIf { it !in available },
        )
        if (missing.isEmpty()) {
            return PairDiagnosis(
                lightKey = lightKey,
                darkKey = darkKey,
                paired = true,
                missing = emptyList(),
                fallbackToDefault = false,
            )
        }

        val defaultKey = "theme/default/$safeKind"
        return PairDiagnosis(
            lightKey = defaultKey,
            darkKey = defaultKey,
            paired = false,
            missing = missing,
            fallbackToDefault = true,
        )
    }
}

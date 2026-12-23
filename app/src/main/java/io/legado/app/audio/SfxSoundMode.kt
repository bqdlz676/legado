package io.legado.app.audio

/**
 * 全局音效三态开关档位（码值落既有 SharedPreferences，与其它多态设置同一条存储路）。
 *
 * [ALL_ON] 全开：全部可播键走焦点裁决；[KEY_ONLY] 仅关键：只放行类别为「提示/反馈」
 * 的高优先键，其余静默；[SILENT] 全静：直接返回，不申请焦点、不发声。
 *
 * 坏值防御：SP 中类型不符 / 未知码时回落 [ALL_ON]，不崩、不落错档。
 */
enum class SfxSoundMode(val code: Int, val displayName: String) {

    /** 全开：全部音效走裁决。 */
    ALL_ON(0, "全开"),

    /** 仅关键：只放行提示 / 反馈类高优先键。 */
    KEY_ONLY(1, "仅关键"),

    /** 全静：一律不发声。 */
    SILENT(2, "全静");

    companion object {
        /** 按码值取档位；未知名 / 越界回落全开。 */
        fun fromCode(code: Int): SfxSoundMode =
            entries.firstOrNull { it.code == code } ?: ALL_ON
    }
}

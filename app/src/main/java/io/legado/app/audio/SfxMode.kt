package io.legado.app.audio

/**
 * D27 全 App 响应音效三态开关（路线-D27 §2.1；切片-23:36）。
 *
 * 三态语义（逐字口径，切片-23:36）：
 *  - 🔊 [ALL] 全响：音效播；放行 D26 BGM。
 *  - 🔈 [SFX_ONLY] 仅音效：音效播；BGM 关（BGM 启停归 `BgmController`，本层不代播 BGM）。
 *  - 🔇 [MUTED] 全静：音效不播；BGM 不启。
 *
 * 持久化只落 Int [code]，枚举映射在音效层收口（对齐 D26 `BgmSwitch` 同族口径）；
 * 三态循环序 `ALL → SFX_ONLY → MUTED → ALL`（切片-23:36「点一下切一个状态」）。
 */
enum class SfxMode(
    val code: Int,
    /** toast 文案，逐字取自切片-23:36（"全响" / "仅音效" / "已静音"）。 */
    val toastLabel: String,
    /** 图标符号；图标族落地归 D22/D27 批次，占位期用文本符号表意。 */
    val glyph: String,
) {
    /** 🔊 全响（音效 + BGM）；首次安装无偏好文件时取此默认态（切片-23:40/:81）。 */
    ALL(0, "全响", "🔊"),

    /** 🔈 仅音效（BGM 关）。 */
    SFX_ONLY(1, "仅音效", "🔈"),

    /** 🔇 全静：音效 / BGM 均不启。 */
    MUTED(2, "已静音", "🔇");

    companion object {
        /** 默认态：ALL（切片-23:40「默认：首次安装全响」）。 */
        val DEFAULT: SfxMode = ALL

        /**
         * Int 码反查枚举；未知 / 越界码回退默认 [ALL]。
         * 偏好缺失回退 ALL（路线-D27 §2.3；判据 :81 默认全响）。
         */
        fun fromCode(code: Int): SfxMode =
            entries.firstOrNull { it.code == code } ?: DEFAULT

        /** 点一下切一态：ALL → SFX_ONLY → MUTED → ALL 循环（切片-23:36）。 */
        fun nextOf(current: SfxMode): SfxMode = when (current) {
            ALL -> SFX_ONLY
            SFX_ONLY -> MUTED
            MUTED -> ALL
        }
    }
}

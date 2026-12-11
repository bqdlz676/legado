package io.legado.app.help.audio.sound

/**
 * 音效三态档位（全响 / 仅音效 / 全静）。
 *
 * 口径来源：切片-23:36「三态循环：全响 → 仅音效 → 全静 → 全响」；
 * 切片-23:40「默认全响，无记录 / 未知档位回落全响」。
 *
 * 为什么单独一个枚举文件：`SoundPanelHost` / `PrefSoundSettingStore` / `SoundPanelModel` /
 * `InkSoundPool` 都只**引用**这个类型，全仓没有任何文件声明它 —— 这是 `patch171-sound` 唯一的
 * 编译红（跑 `import_check.py` 只报这一条）。本文件就是补那个缺件，不改调用方任何一行。
 *
 * 值域只有 3 个：`DEFAULT` 不是第 4 档，而是 `ALL_ON` 的别名（见 companion），
 * 这样 `SoundMode.entries` 恰好是三档、`when (this)` 无需 `else` 即可穷尽。
 */
enum class SoundMode(val label: String) {

    /** 全响：音效与背景音都出声。 */
    ALL_ON("全响"),

    /** 仅音效：只放音效，静背景音。 */
    SOUND_ONLY("仅音效"),

    /** 全静：什么都不放。 */
    MUTED("全静");

    /** 三态循环（全响 → 仅音效 → 全静 → 全响）。UI 侧若自带同名私有扩展，可直接改用本方法。 */
    fun next(): SoundMode = when (this) {
        ALL_ON -> SOUND_ONLY
        SOUND_ONLY -> MUTED
        MUTED -> ALL_ON
    }

    companion object {

        /** 默认档位 = 全响（无记录 / 未知值回落）。**别名，不是第 4 个枚举常量。** */
        val DEFAULT: SoundMode = ALL_ON

        /** 按存储值解析；未知 / null / 大小写不符一律回落 [DEFAULT]，不抛异常。 */
        fun fromStored(stored: String?): SoundMode =
            entries.firstOrNull { it.name == stored } ?: DEFAULT
    }
}

package io.legado.app.help.audio.bgm

/**
 * D26 推演 BGM 三态开关。
 *
 * 三态口径：docs/落文-规格切片/切片-22-推演BGM.md:70——
 * 🔊 BGM 开（默认）/ 🔈 BGM 低音量 / 🔇 BGM 关。
 * 持久化只落 Int，枚举映射在 BGM 控制器层收口
 * （docs/路线-D26-推演BGM.md:125）。
 */
enum class BgmSwitch(val code: Int) {
    /** 🔊 BGM 开；首次安装无偏好文件时取此默认态（docs/落文-规格切片/切片-22-推演BGM.md:70）。 */
    ON(0),

    /** 🔈 BGM 低音量；具体百分比规格原文未给，禁自拟硬编码值（docs/路线-D26-推演BGM.md:122）。 */
    LOW(1),

    /** 🔇 BGM 关：不启新轨、已播轨停止（docs/路线-D26-推演BGM.md:123）。 */
    OFF(2);

    companion object {
        /** 默认态：ON（docs/落文-规格切片/切片-22-推演BGM.md:70「BGM 开（默认）」）。 */
        val DEFAULT: BgmSwitch = ON

        /**
         * Int 码反查枚举；未知 / 缺失码回退默认 ON。
         * 偏好缺失回退 ON：docs/路线-D26-推演BGM.md:126。
         */
        fun fromCode(code: Int): BgmSwitch =
            entries.firstOrNull { it.code == code } ?: DEFAULT
    }
}

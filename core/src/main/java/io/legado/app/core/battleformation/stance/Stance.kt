package io.legado.app.core.battleformation.stance

/**
 * 攻守姿态：攻 / 守 / 中性（纯 JVM 纯枚举）。
 *
 * 为什么姿态收枚举：与形制、动作同理，合法姿态列死在编译期；相克判定按枚举条目查表，
 * 不在调用点散落字符串比较。
 */
enum class Stance(val label: String) {
    /** 攻：主动求战，压迫对方。 */
    ATTACK("攻"),

    /** 守：凭险自固，以待敌疲。 */
    DEFEND("守"),

    /** 中性：不攻不守，相机观望。 */
    NEUTRAL("中性");

    companion object {
        /** 按中文名 / 英文代号解析姿态；空白 / 未知返回 null，不兜底。 */
        fun parse(label: String?): Stance? {
            val key = label?.trim().orEmpty()
            if (key.isEmpty()) return null
            return entries.firstOrNull { it.label == key || it.name.equals(key, ignoreCase = true) }
        }
    }
}

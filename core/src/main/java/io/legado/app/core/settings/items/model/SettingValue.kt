package io.legado.app.core.settings.items.model

/**
 * 设置值六型封闭枚举；与 [SettingValue] 各子类一一对应，校验 / 归一 / 落库三层按它分派。
 * 六型口径：布尔、整数、长整数、浮点、字符串、枚举；不设「任意类型」逃逸口。
 */
enum class SettingType {
    BOOLEAN,
    INT,
    LONG,
    FLOAT,
    STRING,
    ENUM,
}

/**
 * 设置值密封族：六型各持一个不可变原始值，[type] 为类型标记（纯 JVM，不碰反射与平台类型）。
 *
 * 为什么用密封族而不是裸 Object：类型分派交给 `when` 穷尽检查，脏类型在编译期就藏不住；
 * 每型一个 data class，取值语义明确，下游不用 `as?` 试探。枚举型不引用真实 `Enum<*>`，
 * 只存原始串与枚举标签，保持 core 可被纯 JVM 单测、不绑死上层枚举定义。
 */
sealed interface SettingValue {

    /** 类型标记；子类必须与自身形态一致，由各 data class 写死。 */
    val type: SettingType

    /** 布尔值。 */
    data class BoolValue(val value: Boolean) : SettingValue {
        override val type: SettingType = SettingType.BOOLEAN
    }

    /** 32 位整数。 */
    data class IntValue(val value: Int) : SettingValue {
        override val type: SettingType = SettingType.INT
    }

    /** 64 位长整数。 */
    data class LongValue(val value: Long) : SettingValue {
        override val type: SettingType = SettingType.LONG
    }

    /** 浮点；精度与区间由 rule 层 [SettingRange] 收口，本件不夹取。 */
    data class FloatValue(val value: Float) : SettingValue {
        override val type: SettingType = SettingType.FLOAT
    }

    /** 字符串；空白是否合法由校验层按键约定判定，本件原样保留。 */
    data class StringValue(val value: String) : SettingValue {
        override val type: SettingType = SettingType.STRING
    }

    /**
     * 枚举值。
     * @param raw 落库原始串；合法性（是否在允许集合内）由校验 / 归一层判定。
     * @param enumTag 枚举标签（纯字符串标识是哪一组枚举），不持有枚举类引用。
     */
    data class EnumValue(val raw: String, val enumTag: String) : SettingValue {
        override val type: SettingType = SettingType.ENUM
    }
}

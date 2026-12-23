package io.legado.app.core.settings.items.rule

import io.legado.app.core.settings.items.model.SettingKey
import io.legado.app.core.settings.items.model.SettingType
import io.legado.app.core.settings.items.model.SettingValue

/**
 * 按类型校验：类型匹配 + 可选区间 + 可选枚举集合，返回封闭结果而非抛异常（纯 JVM）。
 *
 * 为什么结果封闭：校验发生在写入入口与迁移收口处，脏值不应让入口崩；非法也带回键名与
 * 原因，接线层可落提示或回落默认，不需要 try/catch 试探。区间合法性委托 [SettingRange]，
 * 本件只做类型分派与结果归并。
 */
object SettingValidator {

    /** 校验结果封闭族：合法带回原值；非法带回键与原因。 */
    sealed interface ValidationResult {
        /** 校验通过；[value] 即待采用值（CLAMP 策略下区间已由 range 夹取）。 */
        data class Valid(val value: SettingValue) : ValidationResult

        /** 校验未过；[reason] 为可读原因，不附带堆栈。 */
        data class Invalid(val key: SettingKey, val reason: String) : ValidationResult
    }

    /**
     * 校验一个值是否匹配键的约定。
     *
     * @param key 项键；类型基准。
     * @param value 待校验值。
     * @param range 数值区间约束；仅对 INT / LONG / FLOAT 生效，其余类型忽略。
     * @param allowedEnum 枚举允许集合；仅对 ENUM 生效；为空表时不做集合判定。
     */
    fun validate(
        key: SettingKey,
        value: SettingValue,
        range: SettingRange? = null,
        allowedEnum: Set<String>? = null,
    ): ValidationResult {
        if (value.type != key.type) {
            return ValidationResult.Invalid(
                key,
                "类型不符: 键=${key.type}, 值=${value.type}",
            )
        }
        return when (key.type) {
            SettingType.BOOLEAN -> ValidationResult.Valid(value)
            SettingType.STRING -> ValidationResult.Valid(value)

            SettingType.INT, SettingType.LONG, SettingType.FLOAT ->
                validateNumeric(key, value, range)

            SettingType.ENUM -> validateEnum(key, value, allowedEnum)
        }
    }

    /** 数值型：有区间约束时走 [SettingRange.resolve]；REJECT 越界判非法，CLAMP 夹取后合法。 */
    private fun validateNumeric(
        key: SettingKey,
        value: SettingValue,
        range: SettingRange?,
    ): ValidationResult {
        if (range == null) return ValidationResult.Valid(value)
        val raw = when (value) {
            is SettingValue.IntValue -> value.value.toDouble()
            is SettingValue.LongValue -> value.value.toDouble()
            is SettingValue.FloatValue -> value.value.toDouble()
            else -> return ValidationResult.Invalid(key, "非数值形态: $value")
        }
        return when (val r = range.resolve(raw)) {
            is SettingRange.RangeResult.Accepted -> ValidationResult.Valid(value)
            // 夹取必须把对齐后的值带回去：否则用户越界输入被「接受」却仍存原值，与 CLAMP 语义相反。
            is SettingRange.RangeResult.Clamped -> ValidationResult.Valid(snapTo(value, r.value))
            is SettingRange.RangeResult.Rejected ->
                ValidationResult.Invalid(key, r.reason)
        }
    }

    /** 按原值形态把夹取后的数值重新装回同型 Value，装不回则保留原值（不造错型值）。 */
    private fun snapTo(original: SettingValue, snapped: Double): SettingValue = when (original) {
        is SettingValue.IntValue -> SettingValue.IntValue(snapped.toInt())
        is SettingValue.LongValue -> SettingValue.LongValue(snapped.toLong())
        is SettingValue.FloatValue -> SettingValue.FloatValue(snapped.toFloat())
        else -> original
    }

    /** 枚举型：允许集合非空时，原始串必须在集合内；空集合不判定（集合由接线层维护）。 */
    private fun validateEnum(
        key: SettingKey,
        value: SettingValue,
        allowedEnum: Set<String>?,
    ): ValidationResult {
        val enumValue = value as? SettingValue.EnumValue
            ?: return ValidationResult.Invalid(key, "非枚举形态: $value")
        if (allowedEnum.isNullOrEmpty()) return ValidationResult.Valid(value)
        if (enumValue.raw in allowedEnum) return ValidationResult.Valid(value)
        return ValidationResult.Invalid(
            key,
            "枚举值不在允许集合内: ${enumValue.raw}",
        )
    }
}

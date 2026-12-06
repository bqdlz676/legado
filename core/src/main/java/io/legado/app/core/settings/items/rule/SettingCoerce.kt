package io.legado.app.core.settings.items.rule

import io.legado.app.core.settings.items.model.SettingKey
import io.legado.app.core.settings.items.model.SettingType
import io.legado.app.core.settings.items.model.SettingValue

/**
 * 脏数据归一：读入字符串坏值时转成合法类型，失败回落默认并留痕（纯 JVM，不抛异常）。
 *
 * 为什么留痕：回落发生在旧备份、手工配置、对端同步包三条脏数据路径上；不留痕的话，
 * 用户「明明设过却被改回默认」无从排查。trace 不可变，逐条记录哪一键、为什么回落、原始串是什么。
 * 本件只做类型归一，区间夹取归 [SettingRange]，不越界代判。
 */
object SettingCoerce {

    /** 归一留痕封闭族。 */
    sealed interface CoerceTrace {
        /** 解析失败 / 空值，回落默认；[raw] 为入原始串（null 表示入参即空）。 */
        data class FallbackToDefault(
            val keyPath: String,
            val reason: String,
            val raw: String?,
        ) : CoerceTrace

        /** 原始串经规整（大小写 / 空白）后采用；[normalized] 为规整后形态。 */
        data class ParsedNormalized(
            val keyPath: String,
            val raw: String,
            val normalized: String,
        ) : CoerceTrace
    }

    /** 归一结果：合法值 + 不可变留痕表。 */
    data class Coerced(
        val value: SettingValue,
        val trace: List<CoerceTrace>,
    )

    /**
     * 把原始串归一键的类型。
     *
     * @param key 项键；决定目标类型。
     * @param raw 入原始串；null 视为空值。
     * @param default 回落默认值；类型必须与 [key] 一致（调用方保证）。
     * @param allowedEnum 枚举允许集合；仅 ENUM 生效，空表不判定。
     */
    fun coerce(
        key: SettingKey,
        raw: String?,
        default: SettingValue,
        allowedEnum: Set<String>? = null,
    ): Coerced {
        val path = key.path
        if (raw == null) {
            return Coerced(default, listOf(CoerceTrace.FallbackToDefault(path, "入参为空", null)))
        }
        return when (key.type) {
            SettingType.BOOLEAN -> coerceBool(path, raw, default)
            SettingType.INT -> coerceInt(path, raw, default)
            SettingType.LONG -> coerceLong(path, raw, default)
            SettingType.FLOAT -> coerceFloat(path, raw, default)
            SettingType.STRING -> coerceString(path, raw, default)
            SettingType.ENUM -> coerceEnum(path, raw, default, allowedEnum)
        }
    }

    private fun coerceBool(path: String, raw: String, default: SettingValue): Coerced {
        val trimmed = raw.trim()
        val norm = trimmed.lowercase()
        // 仅当大小写 / 空白被规整过时才记一条归一留痕；原样命中不留痕。
        val normalizeTrace = if (norm != trimmed) {
            listOf(CoerceTrace.ParsedNormalized(path, raw, norm))
        } else {
            emptyList()
        }
        return when (norm) {
            "true", "1", "on" -> Coerced(SettingValue.BoolValue(true), normalizeTrace)
            "false", "0", "off" -> Coerced(SettingValue.BoolValue(false), normalizeTrace)
            else -> Coerced(
                default,
                listOf(CoerceTrace.FallbackToDefault(path, "布尔值无法识别", raw)),
            )
        }
    }

    private fun coerceInt(path: String, raw: String, default: SettingValue): Coerced {
        val v = raw.trim().toIntOrNull()
            ?: return Coerced(
                default,
                listOf(CoerceTrace.FallbackToDefault(path, "整数解析失败", raw)),
            )
        return Coerced(SettingValue.IntValue(v), emptyList())
    }

    private fun coerceLong(path: String, raw: String, default: SettingValue): Coerced {
        val v = raw.trim().toLongOrNull()
            ?: return Coerced(
                default,
                listOf(CoerceTrace.FallbackToDefault(path, "长整数解析失败", raw)),
            )
        return Coerced(SettingValue.LongValue(v), emptyList())
    }

    private fun coerceFloat(path: String, raw: String, default: SettingValue): Coerced {
        val v = raw.trim().toFloatOrNull()
            ?: return Coerced(
                default,
                listOf(CoerceTrace.FallbackToDefault(path, "浮点解析失败", raw)),
            )
        return Coerced(SettingValue.FloatValue(v), emptyList())
    }

    private fun coerceString(path: String, raw: String, default: SettingValue): Coerced {
        // 字符串型原样保留；仅去首尾空白，不丢内容。空白是否合法交校验层按键约定判定。
        val trimmed = raw.trim()
        return if (trimmed.isEmpty()) {
            Coerced(default, listOf(CoerceTrace.FallbackToDefault(path, "字符串为空白", raw)))
        } else {
            Coerced(SettingValue.StringValue(trimmed), emptyList())
        }
    }

    private fun coerceEnum(
        path: String,
        raw: String,
        default: SettingValue,
        allowedEnum: Set<String>?,
    ): Coerced {
        val trimmed = raw.trim()
        val inRange = allowedEnum.isNullOrEmpty() || trimmed in allowedEnum
        if (trimmed.isEmpty() || !inRange) {
            val reason = if (trimmed.isEmpty()) "枚举串为空" else "枚举值不在允许集合内"
            return Coerced(
                default,
                listOf(CoerceTrace.FallbackToDefault(path, reason, raw)),
            )
        }
        val tag = (default as? SettingValue.EnumValue)?.enumTag ?: ""
        return Coerced(SettingValue.EnumValue(trimmed, tag), emptyList())
    }
}

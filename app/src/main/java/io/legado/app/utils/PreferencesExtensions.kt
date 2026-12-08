@file:Suppress("unused")

package io.legado.app.utils

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import splitties.init.appCtx
import java.io.File

/**
 * 获取自定义路径的SharedPreferences, 用反射生成 SharedPreferences
 * @param dir 目录路径
 * @param fileName 文件名,不需要 '.xml' 后缀
 * @return SharedPreferences
 */
@SuppressLint("DiscouragedPrivateApi")
fun Context.getSharedPreferences(
    dir: String,
    fileName: String
): SharedPreferences? {
    try {
        // 获取 ContextWrapper对象中的mBase变量。该变量保存了 ContextImpl 对象
        val fieldMBase = ContextWrapper::class.java.getDeclaredField("mBase")
        fieldMBase.isAccessible = true
        // 获取 mBase变量
        val objMBase = fieldMBase.get(this)
        // 获取 ContextImpl。mPreferencesDir变量，该变量保存了数据文件的保存路径
        val fieldMPreferencesDir = objMBase.javaClass.getDeclaredField("mPreferencesDir")
        fieldMPreferencesDir.isAccessible = true
        // 创建自定义路径
        val file = File(dir)
        // SharedPreferences resolves and caches the file while this field points at the
        // requested directory. Restore it immediately so unrelated preferences keep using
        // the application's normal shared_prefs directory.
        return synchronized(objMBase.javaClass) {
            val originalPreferencesDir = fieldMPreferencesDir.get(objMBase)
            fieldMPreferencesDir.set(objMBase, file)
            try {
                getSharedPreferences(fileName, Activity.MODE_PRIVATE)
            } finally {
                fieldMPreferencesDir.set(objMBase, originalPreferencesDir)
            }
        }
    } catch (e: NoSuchFieldException) {
        e.printOnDebug()
    } catch (e: IllegalArgumentException) {
        e.printOnDebug()
    } catch (e: IllegalAccessException) {
        e.printOnDebug()
    }
    return null
}

/** 单参取值重载：缺省回 null，调用方不必重复传默认值。 */
fun SharedPreferences.getString(key: String): String? {
    return getString(key, null)
}

/** 单参写值重载：直接提交编辑，省去逐键拼 Editor 的样板。 */
fun SharedPreferences.putString(key: String, value: String) {
    edit {
        putString(key, value)
    }
}

/** 单参布尔取值：缺省按 false 处理，与老档兼容入口同走兼容解析。 */
fun SharedPreferences.getBoolean(key: String): Boolean {
    return getBooleanCompat(key, false)
}

/**
 * 兼容读取布尔：直读抛类型转换时，回落解析字符串老档并回写修正档。
 * 为什么兜一层：历史版本可能把布尔存成字符串，直读 ClassCastException 会崩，解析后回填避免重复踩坑。
 */
fun SharedPreferences.getBooleanCompat(key: String, defValue: Boolean): Boolean {
    return try {
        getBoolean(key, defValue)
    } catch (_: ClassCastException) {
        val value = parseBooleanPreference(all[key], defValue)
        edit { putBoolean(key, value) }
        value
    }
}

/**
 * 严格解析字符串布尔；解析失败回默认值，不把 "1"/"yes" 这类宽松串误判成真。
 * 为什么只认 true/false：历史脏串种类杂，宽松解析会放大误判，默认值兜底最稳。
 */
internal fun parseBooleanPreference(value: Any?, defValue: Boolean): Boolean =
    (value as? String)?.trim()?.toBooleanStrictOrNull() ?: defValue

fun SharedPreferences.putBoolean(key: String, value: Boolean) {
    edit {
        putBoolean(key, value)
    }
}

fun SharedPreferences.getInt(key: String): Int {
    return getInt(key, 0)
}

fun SharedPreferences.putInt(key: String, value: Int) {
    edit {
        putInt(key, value)
    }
}

fun SharedPreferences.getLong(key: String): Long {
    return getLong(key, 0)
}

fun SharedPreferences.putLong(key: String, value: Long) {
    edit {
        putLong(key, value)
    }
}

fun SharedPreferences.getFloat(key: String): Float {
    return getFloat(key, 0f)
}

fun SharedPreferences.putFloat(key: String, value: Float) {
    edit {
        putFloat(key, value)
    }
}

fun SharedPreferences.remove(key: String) {
    edit {
        remove(key)
    }
}

/**
 * 监听跟随生命周期注册与反注册：暂停/销毁即解绑，避免配置变更后持有 Activity 引用泄漏。
 * 为什么绑生命周期而不是常驻：页面不可见时没有必要保留回调，解绑也能减少后台无效触发。
 */
fun LifecycleOwner.observeSharedPreferences(
    prefs: SharedPreferences = appCtx.defaultSharedPreferences,
    l: SharedPreferences.OnSharedPreferenceChangeListener
) {
    val observer = object : DefaultLifecycleObserver {
        override fun onCreate(owner: LifecycleOwner) {
            prefs.registerOnSharedPreferenceChangeListener(l)
        }

        override fun onDestroy(owner: LifecycleOwner) {
            prefs.unregisterOnSharedPreferenceChangeListener(l)
            lifecycle.removeObserver(this)
        }

        override fun onPause(owner: LifecycleOwner) {
            prefs.unregisterOnSharedPreferenceChangeListener(l)
        }

        override fun onResume(owner: LifecycleOwner) {
            prefs.registerOnSharedPreferenceChangeListener(l)
        }
    }
    lifecycle.addObserver(observer)
}

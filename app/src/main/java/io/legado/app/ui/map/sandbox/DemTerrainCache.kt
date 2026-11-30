package io.legado.app.ui.map.sandbox

import kotlinx.coroutines.CancellationException
import java.util.concurrent.CopyOnWriteArrayList

/**
 * DEM 高程栅格单例缓存（D13，装载层，纯 JVM）。
 *
 * 单一真值：同一资产路径在进程内只解码一次，结果（含失败回落的 [TerrainElevation.Flat]）
 * 只持一份；沙盘 / 回放两个壳共享同一实例，切换页面不二次解 PNG。
 *
 * 键设计预留扩展：当前键 = 资产路径字符串；将来加省域高精 DEM 时，键扩成
 * 「路径 + 包围盒」复合字符串即可，本类不写死「全局唯一栅格」语义。
 *
 * 并发口径：命中走 @Volatile 直读；未命中单飞——`synchronized` 持锁内做二次检查，
 * 同一 key 并发首调只跑一个解码块，其余等同一个结果（不许双重检查漏洞）。
 *
 * 失败也缓存：解码异常（协程取消除外）一律回落 Flat 并写回，避免每次进页面重试
 * 解码刷 logcat。本类不引 Android / Compose；订阅通知由拷贝写监听器表派发，
 * 壳层自行把回调接进 Compose 状态。清理时向存活订阅者回推 null：订阅侧丢掉旧
 * 真值实例后自行决定是否重解，不允许存活组合继续持旧实例不动。
 */
object DemTerrainCache {

    private val lock = Any()

    @Volatile
    private var values: Map<String, TerrainElevation> = emptyMap()

    private val listeners = CopyOnWriteArrayList<Listener>()

    private class Listener(val key: String, val onChange: (TerrainElevation?) -> Unit)

    /** 读当前缓存；null = 尚未解码。调用方必须兜底 Flat，不许出空白地形。 */
    fun peek(key: String): TerrainElevation? = values[key]

    /**
     * 单飞解码：命中直接返回既有实例；未命中持锁跑 [decode] 一次，结果（含 Flat 兜底）
     * 写回缓存并通知订阅者。
     *
     * 协程取消（[CancellationException]）原样上抛，不把取消误记成失败缓存；
     * 其余异常回落 [TerrainElevation.Flat] 一并缓存，后续调用不再解码。
     */
    fun decodeOnce(key: String, decode: () -> TerrainElevation): TerrainElevation {
        values[key]?.let { return it }
        synchronized(lock) {
            values[key]?.let { return it }
            val result = try {
                decode()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Throwable) {
                TerrainElevation.Flat
            }
            values = values + (key to result)
            notify(key, result)
            return result
        }
    }

    /**
     * 订阅某键的缓存变更：注册时若已有值立即回推一次（订阅式——先拿当前真值，
     * 后台解码写回后再收到真值）；缓存被 [clear] 清空时回推 null。返回退订函数，
     * 壳层离场时调用。
     */
    fun observe(key: String, onChange: (TerrainElevation?) -> Unit): () -> Unit {
        val listener = Listener(key, onChange)
        listeners.add(listener)
        values[key]?.let(onChange)
        return { listeners.remove(listener) }
    }

    /**
     * 内存紧张清理：清空全部栅格，并向存活订阅者回推 null（订阅侧自行决定重解）；
     * 下次进入重新解码（可接受的第二次解码）。
     */
    fun clear() {
        synchronized(lock) {
            values = emptyMap()
        }
        // 锁外派发：回调内若再触碰缓存，不会重入同一把锁（同 notify 口径）。
        notifyCleared()
    }

    private fun notify(key: String, value: TerrainElevation) {
        for (listener in listeners) {
            if (listener.key == key) listener.onChange(value)
        }
    }

    private fun notifyCleared() {
        for (listener in listeners) listener.onChange(null)
    }
}

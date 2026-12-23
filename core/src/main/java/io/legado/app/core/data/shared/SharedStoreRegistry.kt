package io.legado.app.core.data.shared

import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass

/**
 * D24 架构层 · Data 层共享容器（切片-21-架构层 §1.1「PlaceStore 共享」/ §1.2「ChronologyStore 共享」）。
 *
 * 为什么需要它：阅读引擎与地图引擎此前各自缓存一套城邑 / 地名、纪年 / 年代数据，启动会话内
 * 地名表被加载两次、年代映射表存在第二份定义。本容器是双引擎之间唯一的「同一份 Store 实例」
 * 接缝：两个引擎经同一按键取到同一个实例（引用同一对象，`===` 恒等），从容器层杜绝第二份
 * 缓存实例。
 *
 * 职责边界：纯 JVM、零平台包 / ui 包引用；只做「键 → 单例实例」的登记、懒加载与取用，
 * 不实现任何地名 / 年代业务数据，不做生命周期回收。Store 的真实接口与实现归对应业务模块，
 * 本容器不引用 app 层类型，装配层在启动期把实现登记进来。
 *
 * 单例语义：同一按键在本容器内只持有一份实例；[getOrCreate] 的供应器对同一按键最多调用一次，
 * 并发首次访问由方法级锁收口；后台切回前台不重建实例（重建归装配层决策，本件不提供销毁）。
 */

/**
 * 类型化共享键：[T] 约束实例类型，[name] 是跨引擎稳定的键名。
 *
 * @param type Store 接口类型；容器按它做取用期类型收口，不做反射实例化
 * @param name 稳定键名；同名键即同一单例，取用时必须与登记时一致
 */
class SharedStoreKey<T : Any>(val type: KClass<T>, val name: String)

/**
 * 已知共享 Store 键名登记处。
 *
 * 为什么键名单独登记：真实 `PlaceStore` / `ChronologyStore` 接口归 D3 地名模块与 C1 时空模块，
 * core 层不反向引用 app 层类型；这里只钉死跨引擎一致的字符串键名，避免两侧各起一名导致
 * 登记与取用错位成两份实例。
 */
object SharedStoreKeys {

    /** 城邑 / 地名 Store（对应 D3 地名库 PlaceStore）。 */
    const val PLACE_STORE: String = "place_store"

    /** 纪年 / 朝代 / 年代 Store（对应 C1 时空 ChronologyStore）。 */
    const val CHRONOLOGY_STORE: String = "chronology_store"
}

/**
 * 登记结果封闭分型：成功 / 冲突 / 非法。
 *
 * 为什么用返回值分型而不是抛异常：core 契约口径是「失败走返回值，不穿透异常」；装配期冲突
 * 属于可预期的配置错误，上层可读分型文本排障，不崩在启动路径上。
 */
sealed interface SharedRegistryResult {

    /** 登记成功。 */
    object Ok : SharedRegistryResult

    /** 同一按键已有实例且未允许覆盖；[existing] 为旧实例本体，供排障对照。 */
    data class Conflict(val name: String, val existing: Any?) : SharedRegistryResult

    /** 登记内容非法（空实例等）；[reason] 给明确错误文本。 */
    data class Invalid(val reason: String) : SharedRegistryResult
}

/**
 * 线程安全的共享 Store 单例注册表。
 *
 * 并发口径：登记 / 懒加载路径持方法级锁；读取路径走 [ConcurrentHashMap] 无锁读。实例一旦
 * 落表，后续读取直接返回同一引用，不经过供应器。
 */
class SharedStoreRegistry {

    /** 一条已落表记录：实例本体 + 登记序号（序号仅排障可读，不参与判定）。 */
    private data class Entry(val instance: Any, val order: Int)

    /** 按键名收口的实例表；读取无锁，写入经锁方法。 */
    private val stores = ConcurrentHashMap<String, Entry>()

    /** 登记序号计数器；只在持锁自增。 */
    private var sequence: Int = 0

    /**
     * 显式登记一个共享实例。
     *
     * @param key 类型化共享键
     * @param instance 实例本体；不许为 `null`
     * @param overwrite 同键已存在时是否覆盖；`false`（默认）命中旧实例返回 [SharedRegistryResult.Conflict]
     */
    @Synchronized
    fun <T : Any> register(
        key: SharedStoreKey<T>,
        instance: T,
        overwrite: Boolean = false,
    ): SharedRegistryResult {
        val existing = stores[key.name]
        if (existing != null && !overwrite) {
            return SharedRegistryResult.Conflict(key.name, existing.instance)
        }
        stores[key.name] = Entry(instance = instance, order = sequence++)
        return SharedRegistryResult.Ok
    }

    /**
     * 按键取已登记实例；未登记返回 `null`（明确失败，不抛异常穿透）。
     * 类型不匹配（落表对象不是键类型的实例）同样返回 `null`，由装配层排查，不在取用路径抛
     * `ClassCastException`。
     */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(key: SharedStoreKey<T>): T? {
        val entry = stores[key.name] ?: return null
        return entry.instance as? T
    }

    /**
     * 懒加载取实例：已落表直接返回同一引用；否则调用 [supplier] 创建并落表，供应器对同一键
     * 最多执行一次。
     *
     * 为什么供应器结果不做空值放行：共享 Store 不允许「空单例」占位；若供应器返回 `null`
     * 由 Kotlin 空类型在签名层拦截，落表必为非空实例。
     */
    @Synchronized
    fun <T : Any> getOrCreate(key: SharedStoreKey<T>, supplier: () -> T): T {
        val existing = stores[key.name]
        if (existing != null) {
            @Suppress("UNCHECKED_CAST")
            return existing.instance as T
        }
        val created = supplier()
        stores[key.name] = Entry(instance = created, order = sequence++)
        return created
    }

    /** 该按键是否已落表。 */
    fun contains(key: SharedStoreKey<*>): Boolean = stores.containsKey(key.name)

    /** 已落表实例数量；供排障与测试断言「无双份缓存实例」。 */
    fun size(): Int = stores.size

    /** 清空全部已落表实例；仅供测试隔离使用，生产装配路径不调用。 */
    @Synchronized
    fun clear() {
        stores.clear()
        sequence = 0
    }
}

/** 构造已知键名的类型化键（免去手写 `type` 实参的日常重载）。 */
inline fun <reified T : Any> sharedStoreKey(name: String): SharedStoreKey<T> =
    SharedStoreKey(T::class, name)

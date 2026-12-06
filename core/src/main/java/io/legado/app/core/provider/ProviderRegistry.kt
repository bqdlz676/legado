package io.legado.app.core.provider

import io.legado.app.core.provider.entity.EntityIndex
import io.legado.app.core.provider.measure.CurrencyProvider
import io.legado.app.core.provider.measure.MeasureProvider
import io.legado.app.core.provider.relation.PersonRelationProvider
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass

/**
 * 能力注册表：按接口类型登记实现、按类型取用、缺省兜底，未知能力返回明确失败。
 *
 * 为什么需要它：core 各器官之间不直接 new 彼此的实现，而是经注册表按能力接口取实现；
 * 这样生产装配（平台实现）与测试装配（Fake 实现）可以在不改动编排逻辑的前提下互换。
 * 注册表是 core 内唯一的「装配接缝」，器官内部不持有全局单例查找逻辑。
 *
 * 谁消费它：接线层在启动时把平台实现 / Fake 实现登记进表；core 器官经 [resolve] 取自己
 * 依赖的能力；测试用例直接构造本表注入假实现。
 *
 * 边界：纯 JVM，零平台包 / ui 包引用；注册表只做「类型 → 实现」
 * 映射与登记校验，不负责实例构造、不做生命周期回收；取用未知类型返回 `null`，不抛异常
 * 穿透。
 */
class ProviderRegistry {

    /** 一条已登记记录：实现本体 + 声明依赖 + 登记序号（序号仅用于排障可读，不参与判定）。 */
    private data class Entry(
        val impl: Any?,
        val dependsOn: List<KClass<*>>,
        val order: Int,
    )

    /** 显式登记层：优先级高于缺省层。 */
    private val explicit = ConcurrentHashMap<Class<*>, Entry>()

    /** 缺省兜底层：显式层取不到时才回落。 */
    private val defaults = ConcurrentHashMap<Class<*>, Any>()

    /** 登记序号计数器；只在持锁自增。 */
    private var sequence: Int = 0

    /**
     * 登记结果封闭分型：成功 / 冲突 / 非法 / 成环。
     *
     * 为什么用返回值分型而不是抛异常：core 契约口径是「失败走返回值，不穿透异常」；
     * 装配期冲突属于可预期的配置错误，上层可以读分型文本报给排障，而不是崩在启动路径上。
     */
    sealed interface RegistryResult {

        /** 登记成功。 */
        object Ok : RegistryResult

        /** 同一类型已有实现且未允许覆盖；[existing] 是在旧实现本体（供排障对照）。 */
        data class Conflict(val typeName: String, val existing: Any?) : RegistryResult

        /** 登记内容非法（空实现等）；[reason] 给明确错误文本。 */
        data class Invalid(val reason: String) : RegistryResult

        /** 依赖构成闭环；[chain] 是回环经过的类型名链路（含起点与回到的起点）。 */
        data class Cycle(val chain: List<String>) : RegistryResult
    }

    /**
     * 登记一个能力实现（显式层）。
     *
     * @param type 能力接口类型；注册表按它做键，消费方必须以同一类型 [resolve]。
     * @param impl 实现本体；不许为 `null`。
     * @param dependsOn 声明依赖的其他能力类型；登记时沿该清单做环检测。
     * @param overwrite 同类型已登记时是否覆盖；`false`（默认）命中旧登记返回 [RegistryResult.Conflict]。
     */
    @Synchronized
    fun <T : Any> register(
        type: Class<T>,
        impl: T?,
        dependsOn: List<KClass<*>> = emptyList(),
        overwrite: Boolean = false,
    ): RegistryResult {
        if (impl == null) {
            return RegistryResult.Invalid("实现为空：${type.name}")
        }
        val existing = explicit[type]
        if (existing != null && !overwrite) {
            return RegistryResult.Conflict(type.name, existing.impl)
        }
        if (dependsOn.any { it.java == type }) {
            return RegistryResult.Cycle(listOf(type.name, type.name))
        }

        // 先落临时条目再跑环检测：检测口径包含刚登记的这条边；成环则回滚本次写入。
        explicit[type] = Entry(impl = impl, dependsOn = dependsOn, order = sequence++)
        val cycleChain = findCycleBackTo(type)
        if (cycleChain != null) {
            explicit.remove(type)
            return RegistryResult.Cycle(cycleChain)
        }
        return RegistryResult.Ok
    }

    /**
     * 登记缺省兜底实现：显式层没有该类型时，[resolve] 才回落到此实现。
     *
     * 为什么缺省层不参与环检测：缺省实现是兜底占位，不声明业务依赖；业务依赖关系只挂在
     * 显式登记上。缺省实现为空同样返回 [RegistryResult.Invalid]，不静默放行。
     */
    @Synchronized
    fun <T : Any> registerDefault(type: Class<T>, impl: T?): RegistryResult {
        if (impl == null) {
            return RegistryResult.Invalid("缺省实现为空：${type.name}")
        }
        defaults[type] = impl
        return RegistryResult.Ok
    }

    /**
     * 按类型取实现：先查显式层，再回落缺省层；两层都没有返回 `null`（明确失败，不抛）。
     *
     * 类型不匹配（登记对象不是 [type] 的实例）同样返回 `null`，由装配层排查，不在取用
     * 路径上抛 `ClassCastException`。
     */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> resolve(type: Class<T>): T? {
        val explicitEntry = explicit[type]
        if (explicitEntry != null) {
            return explicitEntry.impl as? T
        }
        return defaults[type] as? T
    }

    /** 该类型是否已登记（显式层或缺省层任一命中）。 */
    fun isRegistered(type: Class<*>): Boolean =
        explicit.containsKey(type) || defaults.containsKey(type)

    /** 已登记条目总数（显式层 + 缺省层）；供排障与测试断言。 */
    fun size(): Int = explicit.size + defaults.size

    /**
     * 从 [target] 的声明依赖出发做 DFS，若闭包沿依赖边回到 [target]，返回类型名链路；
     * 不成环返回 `null`。
     *
     * 为什么用显式栈而不是递归：依赖链深度不受限，递归在深链上有栈溢出风险；显式栈
     * 把链路节点一并带在栈帧里，命中回环时直接拼出可读链路。
     */
    private fun findCycleBackTo(target: Class<*>): List<String>? {
        val start = explicit[target] ?: return null
        val stack = ArrayDeque<Pair<Class<*>, List<String>>>()
        val visited = mutableSetOf<Class<*>>()
        start.dependsOn.forEach { dep ->
            stack.addLast(dep.java to listOf(target.name, dep.java.name))
        }
        while (stack.isNotEmpty()) {
            val (current, path) = stack.removeLast()
            if (current == target) {
                return path
            }
            if (!visited.add(current)) {
                continue
            }
            val entry = explicit[current] ?: continue
            entry.dependsOn.forEach { dep ->
                stack.addLast(dep.java to path + dep.java.name)
            }
        }
        return null
    }
}

/**
 *  reified 便捷登记：按类型实参取 `Class`，免去手写 `T::class.java`。
 *  为什么单独放扩展函数：主签名保留 `Class<T>` 便于反射 / 动态装配场景；调用方日常用
 *  本扩展即可。
 */
inline fun <reified T : Any> ProviderRegistry.register(
    impl: T,
    dependsOn: List<KClass<*>> = emptyList(),
    overwrite: Boolean = false,
): ProviderRegistry.RegistryResult =
    register(T::class.java, impl, dependsOn, overwrite)

/** reified 便捷缺省登记。 */
inline fun <reified T : Any> ProviderRegistry.registerDefault(impl: T): ProviderRegistry.RegistryResult =
    registerDefault(T::class.java, impl)

/** reified 便捷取用。 */
inline fun <reified T : Any> ProviderRegistry.resolve(): T? = resolve(T::class.java)

/**
 * 名物域四件套批量登记（P-20 边界复用）：实体索引 / 人物关系 / 度量衡 / 货币。
 *
 * 为什么走批量扩展而不是改主签名：主 [register] / [resolve] 契约冻结不动（A5）；
 * 装配层在启动期一次把四条缝落显式层。任一实现为 null 即跳过该缝——留空态由消费方
 * `resolve` 返 null 兜底，不在登记路径崩（C3）。
 *
 * @return 每条实际登记的结果分型；被跳过的 null 缝不出现在清单里。
 */
fun ProviderRegistry.registerEntityDomain(
    index: EntityIndex?,
    relations: PersonRelationProvider?,
    measures: MeasureProvider?,
    coins: CurrencyProvider?,
): List<ProviderRegistry.RegistryResult> {
    val results = ArrayList<ProviderRegistry.RegistryResult>()
    index?.let { results.add(register(EntityIndex::class.java, it)) }
    relations?.let { results.add(register(PersonRelationProvider::class.java, it)) }
    measures?.let { results.add(register(MeasureProvider::class.java, it)) }
    coins?.let { results.add(register(CurrencyProvider::class.java, it)) }
    return results
}

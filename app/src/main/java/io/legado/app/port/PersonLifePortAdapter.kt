package io.legado.app.port

import io.legado.app.core.port.LifeSpan
import io.legado.app.core.port.PersonLifePort

/**
 * [PersonLifePort] 的唯一生产实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做「人物 id → 生卒区间」的出口收敛，不在本类内重写档案归并 / 消歧规则（R3）。
 * 被调既有件锚点（开写前 grep 命中的真实件，禁止编造方法名）：
 *  - `app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:67`
 *    `fun lifeSpan(raw: String): Pair<Int?, Int?>?` —— 档案目录生卒对查询。
 *  - `app/src/main/java/io/legado/app/help/person/PersonProfile.kt:45-46`
 *    `birthYear` / `deathYear` —— 生年 / 卒年字段（负为公元前，null 无载）。
 *  - `app/src/main/java/io/legado/app/help/person/PersonProfile.kt:87`
 *    `fun lifeSpan(name: String): Pair<Int?, Int?>? = PersonDirectory.lifeSpan(name)` —— 对外门面。
 *
 * 为什么构造注入一个查询 lambda 而不在本类直连档案目录：保持适配器可在纯 JVM 环境装配测试；
 * 档案目录类的绑定推迟到启动接线层，lambda 内才允许调用既有档案件。查无此人由 lambda 返回
 * `null`，本类不补约数、不猜生卒。
 */
class PersonLifePortAdapter(
    private val lookup: (String) -> LifeSpan?,
) : PersonLifePort {

    override fun life(id: String): LifeSpan? {
        if (id.isBlank()) return null
        return lookup(id)
    }
}

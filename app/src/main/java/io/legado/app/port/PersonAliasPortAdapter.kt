package io.legado.app.port

import io.legado.app.core.port.PersonAliasPort
import io.legado.app.core.port.PersonRef

/**
 * [PersonAliasPort] 的生产默认实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做「称呼 → 归一人物引用」的入口收敛，不在本类内重写消歧 / 归并规则
 * （R3）。被调既有件锚点（开写前 grep 命中的真实件）：
 *  - `app/src/main/java/io/legado/app/help/NameResolver.kt`
 *    `object NameResolver` —— 旧扁平层人名 / 地名一级匹配。
 *  - `app/src/main/java/io/legado/app/help/bubble/PersonProvider.kt`
 *    `bindAnchorProvider()` / `anchorCandidates(name)` —— 气泡链共享消歧入口。
 *  - `app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:72`
 *    `fun candidatesOf(raw: String): List<PersonProfile>` —— 同名档案候选目录。
 *  - `core/src/main/java/io/legado/app/core/person/disambiguate/Disambiguator.kt`
 *    `Result.Ambiguous` —— 平手 / 不占优留档交上层，不硬挑一人。
 *
 * 为什么构造注入一个解析 lambda 而不是在本类直连上述件：保持适配器可在纯 JVM 环境
 * 装配测试，平台 / 目录类的绑定全部推迟到启动接线层；lambda 内才允许调用既有解析件。
 */
class PersonAliasPortAdapter(
    private val lookup: (String) -> List<PersonRef>,
) : PersonAliasPort {

    override fun resolve(name: String): List<PersonRef> {
        if (name.isBlank()) return emptyList()
        // 六 API 零调用问题（Q-710）收口：生产解析只经本 lambda 这一条入口，
        // 调用方不再各自直连 NameResolver / PersonProvider / PersonDirectory。
        return lookup(name)
    }
}

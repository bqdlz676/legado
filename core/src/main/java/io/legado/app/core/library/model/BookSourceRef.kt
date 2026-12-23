package io.legado.app.core.library.model

/**
 * 书源引用快照（纯 JVM 值对象，零平台依赖）。
 *
 * 为什么只是 Ref：本件只保存「书源身份 + 可用性 + 排序权重」的引用信息，
 * 不携带采集规则、JS 脚本、并发配置；规则装载与请求接线由后续层完成，core 不碰网络。
 *
 * @param id 书源稳定主键；同优先级兜底排序键，保证并列时结果确定
 * @param name 书源展示名；空名合法性归校验层
 * @param baseUrl 书源根地址；协议合法性归校验层
 * @param enabled 是否启用；停用源不参与常规检索，但仍可在管理清单中列出
 * @param priority 权重档，数值越小越靠前；合法区间 0..99 由校验层判
 */
data class BookSourceRef(
    val id: String,
    val name: String,
    val baseUrl: String,
    val enabled: Boolean,
    val priority: Int,
)

/**
 * 书源排序：启用优先 → 权重升序 → 同权重按 id 升序兜底。
 *
 * 确定性口径：三级比较键全部显式给出，不依赖哈希表迭代序；停用源统一排在启用源之后，
 * 内部再按权重、id 排序，方便管理页「先看可用源」。入参列表不被就地修改。
 */
fun rank(list: List<BookSourceRef>): List<BookSourceRef> =
    list.sortedWith(
        compareBy(
            { !it.enabled },
            { it.priority },
            { it.id },
        ),
    )

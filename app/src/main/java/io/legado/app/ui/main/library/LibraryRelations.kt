package io.legado.app.ui.main.library

/**
 * 馆藏跨页关联折形（X86）：典故 ↔ 字典、名物 → 典故的反向 / 跨域关联。
 *
 * 口径与 [LibraryCatalog.related] 一致：只按条目真实字符串（正名 / 别称 / 释义 / 本事 / 详述）
 * 做归一化包含匹配，不凭字面猜本事、不编关联；查无候选返回空列表，由页面「关联为空不出行」
 * 兜底。本层纯 JVM：不持有 Context、不碰 Compose 状态；异常由调用方兜底。
 */
object LibraryRelations {

    /**
     * 典故 → 字典字词：复词出现在典故词形 / 释义 / 本事 / 详述内即挂链。
     *
     * 单字不挂反向链：单字与典故词形包含关系过宽，易堆噪声；反向只取复词，与字典分册
     * 复词类目（word）对齐。
     */
    fun dictsOfAllusion(allusion: LibraryEntryRef): List<LibraryEntryRef> {
        val haystack = buildList {
            add(allusion.title)
            add(allusion.subtitle)
            add(allusion.detail)
            addAll(allusion.senses)
        }.filter { it.isNotBlank() }
        return LibraryCatalog.entries(LibraryMode.DICT)
            .filter { word ->
                word.kind == LibraryEntryKind.DICT_WORD &&
                    word.title.length >= 2 &&
                    haystack.any { it.contains(word.title) }
            }
            .distinctBy { it.id }
    }

    /**
     * 名物 → 典故：名物正名 / 别称 / 标题 / 本事与典故词形互相包含即挂链；
     * 关联为空返回空清单，名物详情页不出典故行。
     */
    fun allusionsOfArtifact(item: ArtifactItemRef): List<LibraryEntryRef> {
        val haystack = buildList {
            add(item.name)
            add(item.headline)
            add(item.body)
            addAll(item.aliases)
        }.filter { it.isNotBlank() }
        return LibraryCatalog.entries(LibraryMode.ALLUSION)
            .filter { allusion ->
                haystack.any { it.contains(allusion.title) } || allusion.title in haystack
            }
            .distinctBy { it.id }
    }
}

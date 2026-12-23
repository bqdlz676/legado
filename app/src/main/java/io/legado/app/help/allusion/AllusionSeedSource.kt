package io.legado.app.help.allusion

/** 典籍出处拼接：公版书目篇卷 + 版本口径 + 本地改写标注。 */
internal fun seedClassic(bookChapter: String, authorNote: String): String =
    AllusionSource.join(
        AllusionSource.classic(bookChapter, authorNote),
        AllusionSource.LOCAL_GLOSS,
    )

/** 诗文出处拼接。 */
internal fun seedPoem(poet: String, title: String): String =
    AllusionSource.join(
        AllusionSource.poem(poet, title),
        AllusionSource.LOCAL_GLOSS,
    )

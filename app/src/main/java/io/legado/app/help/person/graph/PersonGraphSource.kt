package io.legado.app.help.person.graph

import android.content.Context
import io.legado.app.help.person.graph.modern.ModernGraphExtractor

/**
 * 人物关系图谱共享源抽象（路线 §5.4 / 裁决 `docs/立项-冲突裁决.md:107`）。
 *
 * 古籍正则链与现代文 NER 链实现同一 [Graph] 产出接口；UI 层经 [PersonGraphSource] 取
 * 节点数据，两视图数据不一致时以共享层为准，不双源。古籍档案富化仍由接线层既有
 * `enrichGraph` 负责，本接口只收「章节正文 → 图谱」这一段抽取。
 *
 * 边界：本接口不暴露平台类型到现代文实现；古籍适配器持有 [Context] 仅为读取古人词表
 * 资产，现代文实现离线纯函数，不接 Context。
 */
interface PersonGraphSource {

    /**
     * 章节正文 → 人物关系图谱。
     *
     * @param chapters 章节标题 to 正文。
     * @param bookName 来源书名，回填 [Graph.source]。
     */
    fun extract(chapters: List<Pair<String, String>>, bookName: String): Graph
}

/** 古籍抽取适配：把既有 [PersonGraphExtractor] 包成共享源接口，不改其任何分支。 */
class AncientPersonGraphSource(
    private val context: Context,
) : PersonGraphSource {

    override fun extract(chapters: List<Pair<String, String>>, bookName: String): Graph =
        PersonGraphExtractor.extract(context, chapters, bookName)
}

/** 现代文 NER 抽取实现：离线规则 NER + 章节覆盖分层，产出同型 [Graph]。 */
object ModernPersonGraphSource : PersonGraphSource {

    override fun extract(chapters: List<Pair<String, String>>, bookName: String): Graph =
        ModernGraphExtractor.extract(chapters, bookName)
}

/** 共享源工厂：按书型（古 / 今）取抽取器；选择口径归接线层，本工厂不猜书型。 */
object PersonGraphSources {

    /** 古籍源：需 [Context] 读取古人词表资产。 */
    fun ancient(context: Context): PersonGraphSource = AncientPersonGraphSource(context)

    /** 现代文源：离线纯函数，无 Context 依赖。 */
    fun modern(): PersonGraphSource = ModernPersonGraphSource
}

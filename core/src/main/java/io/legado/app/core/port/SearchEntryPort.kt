package io.legado.app.core.port

/**
 * FU-224 检索入口端口（core 纯 JVM 接缝；接口只给方法签名与 KDoc 契约，零实现）。
 *
 * 为什么需要它：检索入口此前分挂两路——书架浮层走 ShelfSearchRouter / Handoff，
 * 阅读页走 ReadMenu / SearchMenu 回调 openSearchActivity；两路各持一套拉起通道，
 * 换 Host、打桩断网都做不到，也无法在纯 JVM 单测里断言「同一 Host 承接两路入口」。
 * 本端口把「按来源槽唤起检索、拿回入口状态快照」抽象出去：生产装配接既有路由链，
 * 测试装配接内存假实现，调用方只认 [SearchEntryPort] 接口，不持有具体 Activity / Router 类型。
 *
 * 编排锚点（开写前 grep 命中的既有真实件；本端口只做入口接缝，禁重写被调实现，R3）：
 *  - `app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearchHandoff.kt:64`
 *    `object ShelfSearchRouter {` —— 书架槽路由；`:73` `fun openShelfSearch(...)`。
 *  - `app/src/main/java/io/legado/app/ui/main/MainActivity.kt:144`
 *    `ShelfSearchHandoff.enqueue(key, scope)` —— 跨页检索 extras 排队入口。
 *  - `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:2282`
 *    `override fun openSearchActivity(searchWord: String?)` —— 阅读页检索拉起。
 *  - `app/src/main/java/io/legado/app/ui/book/read/ReadMenu.kt:557`
 *    `callBack.openSearchActivity(null)` —— 阅读菜单检索回调。
 *  - `app/src/main/java/io/legado/app/ui/book/read/SearchMenu.kt:148`
 *    `callBack.openSearchActivity(selectedSearchResult?.query)` —— 检索菜单回调。
 *
 * 边界：
 *  - 只做入口状态快照；检索词解析、历史 / 热门 / 联网查询归既有检索栈，本层不补第二套。
 *  - 书架槽与阅读槽共用同一 Host（见 [SearchEntryState.host]），端口不按来源分叉出两套宿主。
 *  - 失败以 opened=false + notice 留痕表达，不抛异常穿透。
 *  - 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`；不读系统时钟 /
 *    随机，词与范围全部由参数传入。
 */
interface SearchEntryPort {

    /**
     * 按入口来源槽唤起检索，返回入口状态快照。
     *
     * @param request 入口请求（来源槽 / 预填词 / 范围）；预填词为空表示不带初始词。
     * @return 入口状态快照；opened=false 表示入口未拉起，notice 给出失败 / 提示口径。
     */
    fun open(request: SearchEntryRequest): SearchEntryState
}

/** 入口来源槽（Host 口径；来源只做路由线索，不据此分叉宿主）。 */
enum class SearchEntrySource {
    /** 书架槽浮层检索。 */
    SHELF,

    /** 阅读页检索。 */
    READ_PAGE,
}

/**
 * 检索入口请求（纯 DTO，不携平台句柄）。
 *
 * @param source 来源槽；见 [SearchEntrySource]。
 * @param query 预填检索词；null / 空串表示不带初始词。
 * @param scope 检索范围串；null 表示全部启用源。
 */
data class SearchEntryRequest(
    val source: SearchEntrySource,
    val query: String? = null,
    val scope: String? = null,
)

/**
 * 检索入口状态快照（纯数据；同一 host 承接两路来源槽）。
 *
 * @param opened 是否成功拉起；入口未就绪 / 坏请求时为 false。
 * @param host 承接本次入口的共享宿主标识；书架槽与阅读槽必须落到同一 Host，不得两套。
 * @param query 实际带入检索框的词；未拉起时回显请求词或 null。
 * @param notice 提示口径；null = 无提示。
 */
data class SearchEntryState(
    val opened: Boolean,
    val host: String,
    val query: String?,
    val notice: String?,
)

/**
 * 内存假件：按请求回显同一共享 Host 快照；供纯 JVM 单测注入，不是生产实现。
 *
 * @param host 共享宿主标识；两路来源槽共用同一取值。
 */
class FakeSearchEntryPort(private val host: String = "shared-search-host") : SearchEntryPort {

    override fun open(request: SearchEntryRequest): SearchEntryState {
        val query = request.query?.takeIf { it.isNotBlank() }
        return SearchEntryState(
            opened = true,
            host = host,
            query = query,
            notice = null,
        )
    }
}

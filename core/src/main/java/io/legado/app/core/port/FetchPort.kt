package io.legado.app.core.port

/**
 * 网络抓取端口（副作用端口，实现可换）。
 *
 * 为什么需要它：书源规则、在线字典、按需下载资源都要发 HTTP 请求；功能编排一旦直调
 * 平台 `HttpURLConnection` / OkHttp 客户端，纯 JVM 单测无法模拟断网 / 超时 / 非 2xx。
 * 本端口把「发起一次请求并拿回结果」抽象出去：生产实现走平台网络栈，测试实现走内存
 *  canned 响应表。
 *
 * 谁消费它：core 内需要联网取文本 / 字节的解析与编排器官；消费方按 [FetchOutcome]
 * 分型走成功 / 失败回退，不依赖任何平台客户端类型。
 *
 * 边界：只做单次请求-响应，不做 Cookie 持久化、不做重定向跟随策略、不做流式上传；
 * 失败以返回值分型表达，不抛异常穿透。零平台包依赖（不引用任何平台 / ui 包）。
 */
interface FetchPort {

    /** 发起一次抓取；返回 [FetchOutcome]，失败原因落在分型里，不抛异常。 */
    fun fetch(request: FetchRequest): FetchOutcome
}

/**
 * 一次抓取请求的纯数据描述（领域类型，不携带平台请求句柄）。
 *
 * @param url 目标地址；非法地址由实现层在失败分型里收口。
 * @param method HTTP 方法名，默认 `GET`；大写小写由实现层归一。
 * @param headers 请求头快照；不允许值为 `null` 的条目。
 * @param body 请求体字节；`GET` 等无 body 方法传 `null`。
 */
data class FetchRequest(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
)

/** 抓取结果封闭分型：成功带状态码与字节体，失败带可区分的原因枚举。 */
sealed interface FetchOutcome {

    /** 成功拿到响应（含 2xx / 3xx 等实现层认定为可取的状态码）。 */
    data class Success(
        val statusCode: Int,
        val bodyBytes: ByteArray,
        val contentType: String?,
    ) : FetchOutcome

    /** 失败：原因见 [reason]，[detail] 给一句可读说明（不携带平台异常对象）。 */
    data class Failure(val reason: FetchFailure, val detail: String?) : FetchOutcome
}

/** 可区分的失败原因枚举；新增原因时只扩枚举，不改接口签名。 */
enum class FetchFailure {
    /** 网络不可达 / DNS 失败 / 连接被拒。 */
    NETWORK_UNREACHABLE,

    /** 请求在约定时限内未返回。 */
    TIMEOUT,

    /** 响应状态码落在实现层认定的失败区间（如 4xx / 5xx）。 */
    NON_SUCCESS_STATUS,

    /** 地址格式非法，无法构造请求。 */
    MALFORMED_URL,

    /** 其余未归类失败。 */
    UNKNOWN,
}

/**
 * 内存假实现：按 URL 登记 canned 响应，未登记的地址返回 [FetchFailure.NETWORK_UNREACHABLE]。
 *
 * 为什么按 URL 查表而不是挂一个 lambda 处理器：测试用例只需要「某地址返回什么」，
 * 查表语义最直白，断言时能一眼看出装配了哪条响应；动态处理器留待接线层生产实现。
 */
class FakeFetchPort(
    private val canned: Map<String, FetchOutcome> = emptyMap(),
) : FetchPort {

    override fun fetch(request: FetchRequest): FetchOutcome =
        canned[request.url] ?: FetchOutcome.Failure(
            reason = FetchFailure.NETWORK_UNREACHABLE,
            detail = "fake: no canned response for ${request.url}",
        )
}

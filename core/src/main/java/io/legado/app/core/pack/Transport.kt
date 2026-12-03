package io.legado.app.core.pack

import java.io.InputStream

/**
 * 网络下载接缝：Range 续传只认这一组方法，core 不直引 OkHttp / 平台下载器。
 *
 * 为什么单独成缝：下载内核要在纯 JVM 单测里用固定字节流钉住续传 / 重试口径，
 * 网络栈换成 HttpURLConnection / OkHttp / 系统下载器都只改注入实现，内核不动。
 *
 * 边界：
 * - [open] 按 [rangeStart] 起请求分段；服务端不支持 Range 时可从头返回整段，
 *   此时续传拼接可能重复字节，最终由 [PackVerifier] 摘要 / 字节数拒收兜底；
 * - 打开失败返 null，读流中途异常由调用方捕获走重试，本缝不抛穿透到编排层。
 */
interface Transport {

    /**
     * 打开从 [rangeStart] 字节起的字节流；[rangeStart]=0 表示从头下。
     *
     * @param url 片地址；由装配层按 packId 解析，内核不拼分发域名。
     * @param rangeStart 已落盘 .part 的字节数，作为续传起点。
     * @return 字节流；失败返 null。调用方负责关闭。
     */
    fun open(url: String, rangeStart: Long): InputStream?

    /** 全片字节数（不分段口径）；未知返 -1，下载侧按清单 bytes 兜底。 */
    fun contentLength(url: String): Long
}

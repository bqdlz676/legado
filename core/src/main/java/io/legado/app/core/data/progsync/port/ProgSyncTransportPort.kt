package io.legado.app.core.data.progsync.port

import io.legado.app.core.data.progsync.ProgSyncDocument

/**
 * 同步传输端口（副作用端口，实现可换）。
 *
 * 〔为什么抽端口〕core 内核不直连 WebDAV / 网络栈：功能逻辑一旦直调平台 HTTP 客户端，纯 JVM
 * 单测就无法断网 / 恢复重放。本端口只约定「上传一份文档」的最小面，生产装配由 app 接线层
 * 适配到 Legado 既有 WebDAV 服务（`AppWebDav` / `lib/webdav` 的 WebDav 封装），**复用既有
 * 服务本体，不在本层重写 WebDAV 客户端**。
 *
 * 〔边界〕只做上传；下载 / 冲突回写归后置接线层。结果走封闭分型，不抛网络异常穿透到队列；
 * 失败由队列按 [ProgSyncBackoff] 退避重放。
 */
interface ProgSyncTransportPort {

    /** 上传结果封闭分型。 */
    sealed interface UploadOutcome {
        /** 上传成功，条目可出队。 */
        object Success : UploadOutcome

        /** 上传失败；[message] 为可读原因，留痕到队列条目，供排障。 */
        data class Failure(val message: String) : UploadOutcome
    }

    /** 上传一份同步文档；返回 [UploadOutcome]，网络 / 鉴权失败包成 [UploadOutcome.Failure]。 */
    fun upload(document: ProgSyncDocument): UploadOutcome
}

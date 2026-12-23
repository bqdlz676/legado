package io.legado.app.core.pack

import java.security.MessageDigest

/**
 * 校验结论：通过 / 失败（带原因）。失败件绝不进正式目录。
 */
sealed interface VerifyResult {

    /** 字节数、摘要、成员齐全，允许进入落盘下一步。 */
    object Ok : VerifyResult

    /**
     * 校验失败。
     *
     * @param reason 失败原因文案，进降级日志与编排失败表。
     */
    data class Failure(val reason: String) : VerifyResult
}

/**
 * 数据包校验器：字节数 → sha256 → 成员存在性，三道全过才放行。
 *
 * 为什么先比字节再比摘要：长度不对的流算摘要没有意义（截断 / 拼接错误在字节数上先现形），
 * 且字节数比对是 O(1) 元数据，先排掉短件再吃整份摘要成本更低。任一失败删除 .part 临时件，
 * 不让半片残骸留到下次启动被误当续传起点。
 *
 * 反例口径：摘要正确但字节数不符——信字节数，判 [SIZE_MISMATCH] 拒收；摘要对只证明
 * 这串字节的指纹自洽，不证明它是清单登记的那一整片（追加重复 / 截断都可能凑出别的指纹）。
 */
class PackVerifier(
    private val disk: PackDiskPort,
) {

    /**
     * 校验下载临时件：在场 → 字节数相符 → sha256 相符。
     * 失败时删除 [partPath] 临时件并返回 [VerifyResult.Failure]。
     */
    fun checkArchive(spec: PackSpec, partPath: String): VerifyResult {
        if (!disk.exists(partPath)) {
            return VerifyResult.Failure("临时件缺失：$partPath")
        }
        val actual = disk.length(partPath)
        if (actual != spec.bytes) {
            disk.delete(partPath)
            return VerifyResult.Failure("字节数不符：清单 ${spec.bytes} 字节，实测 $actual 字节")
        }

        val digest = runCatching { sha256Of(partPath) }.getOrNull()
        if (digest == null) {
            disk.delete(partPath)
            return VerifyResult.Failure("摘要计算失败：$partPath 不可读")
        }
        if (!digest.equals(spec.sha256, ignoreCase = true)) {
            disk.delete(partPath)
            return VerifyResult.Failure("sha256 不符：清单 ${spec.sha256}，实测 $digest")
        }
        return VerifyResult.Ok
    }

    /**
     * 校验解包暂存目录：清单登记的每个成员路径都须在场。
     * 失败时删除临时件 [partPath]（staging 由安装器统一清），返回失败。
     */
    fun checkMembers(spec: PackSpec, stagingDir: String, partPath: String): VerifyResult {
        for (member in spec.memberPaths) {
            val safe = member.trim().replace('\\', '/').removePrefix("/")
            if (safe.isEmpty() || safe.split("/").any { it == ".." }) {
                disk.delete(partPath)
                return VerifyResult.Failure("成员路径非法：$member")
            }
            // 成员类型拦截：脚本 / 可执行 / 归档类型不允许进数据包（两侧拦截，安装器解包时再兜一层）。
            PackMemberPolicy.rejectReason(safe)?.let { reason ->
                disk.delete(partPath)
                return VerifyResult.Failure(reason)
            }
            if (!disk.exists("$stagingDir/$safe")) {
                disk.delete(partPath)
                return VerifyResult.Failure("成员缺失：$member")
            }
        }
        return VerifyResult.Ok
    }

    /** 流式算 sha256 十六进制小写；读失败返 null。 */
    private fun sha256Of(path: String): String? {
        val stream = disk.openRead(path) ?: return null
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            stream.use { input ->
                val buf = ByteArray(CHUNK)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    private companion object {
        /** 摘要读块 8 KiB：大表不整份进内存，与资产源流式读口径一致。 */
        const val CHUNK: Int = 8 * 1024
    }
}

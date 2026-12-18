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
 * 数据包校验器：字节数 → sha256 → 成员存在性，三道全过才放行；
 * 另挂一道可选的成员摘要复核 [checkMemberDigests]，只对登记了指纹的成员生效。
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
            if (!disk.exists("$stagingDir/$safe")) {
                disk.delete(partPath)
                return VerifyResult.Failure("成员缺失：$member")
            }
        }
        return VerifyResult.Ok
    }

    /**
     * 成员摘要复核：清单在 [PackSpec.memberDigests] 登记了指纹的成员，逐件算 sha256 比对；
     * 未登记指纹的成员只走存在性核对（与 [checkMembers] 同口径）。
     *
     * 为什么存在性与摘要分闸：旧 160 片清单没有成员摘要表，强上指纹复核会把整片误判为坏包；
     * 摘要闸只对「清单主动登记了指纹」的成员生效，未登记成员维持既有存在性口径，向后兼容。
     * 失败口径与整包校验一致：删临时件 [partPath] 并返回 [VerifyResult.Failure]，不留半片残骸。
     */
    fun checkMemberDigests(spec: PackSpec, stagingDir: String, partPath: String): VerifyResult {
        for (member in spec.memberPaths) {
            val safe = member.trim().replace('\\', '/').removePrefix("/")
            if (safe.isEmpty() || safe.split("/").any { it == ".." }) {
                disk.delete(partPath)
                return VerifyResult.Failure("成员路径非法：$member")
            }
            val rel = "$stagingDir/$safe"
            // 摘要键同时兼容登记路径原样与归一化路径；两侧任一命中即视为已登记。
            val expected = spec.memberDigests[member] ?: spec.memberDigests[safe]
            if (expected == null) {
                // 未登记摘要：维持存在性闸，缺件拒收；摘要不参与比对。
                if (!disk.exists(rel)) {
                    disk.delete(partPath)
                    return VerifyResult.Failure("成员缺失：$member")
                }
                continue
            }
            if (!disk.exists(rel)) {
                disk.delete(partPath)
                return VerifyResult.Failure("成员缺失（摘要复核）：$member")
            }
            val actual = sha256Of(rel)
            if (actual == null) {
                disk.delete(partPath)
                return VerifyResult.Failure("成员摘要计算失败：$member")
            }
            if (!actual.equals(expected, ignoreCase = true)) {
                disk.delete(partPath)
                return VerifyResult.Failure("成员摘要不符：$member（清单 $expected，实测 $actual）")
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

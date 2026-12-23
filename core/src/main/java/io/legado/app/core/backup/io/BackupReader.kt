package io.legado.app.core.backup.io

/**
 * 备份读端口：编排层唯一的外部读入口。
 *
 * 与 [BackupWriter] 成对存在：恢复时按顺序经本端口读回字节，再交编排层校验；
 * 端口背后是本地文件、远端网盘还是缓存库，编排层不感知，测试中可替换为假读端口。
 */
interface BackupReader {

    /**
     * 读取一条条目字节。
     *
     * @param path 条目路径。
     * @return 读到的字节；条目不存在或读取失败返回 null，由编排层记为失败计数。
     */
    fun read(path: String): ByteArray?
}

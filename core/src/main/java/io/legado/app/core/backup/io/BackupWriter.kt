package io.legado.app.core.backup.io

/**
 * 备份写端口：编排层唯一的外部写出口。
 *
 * 为什么读写走接口注入：编排规则（取舍、排序、校验、计数）必须纯 JVM、可脱离设备单测；
 * 真正落盘、传 WebDAV、写数据库的动作由接线层实现本接口后注入。编排层因此不 import
 * 文件系统、压缩库或平台 API，换存储介质不动编排代码，端口实现可在测试里替换成假对象。
 */
interface BackupWriter {

    /**
     * 写入一条条目。
     *
     * @param path 条目路径，与清单 / 计划中的路径对齐。
     * @param bytes 条目原始字节。
     * @return 写入成功返回 true；失败返回 false，失败原因由实现侧留痕，不抛异常给编排层。
     */
    fun write(path: String, bytes: ByteArray): Boolean
}

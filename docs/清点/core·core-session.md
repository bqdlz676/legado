# core / core/session 类清单（机检）

类 1 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `ReadingSessionSnapshot` object，`core/session/ReadingSessionSnapshot.kt:28`，文件 462 行 —— 阅读会话快照：把「正在读哪本  哪章  字符偏移  翻页方向  排版参数  朗读进度」压成 一段可版本化迁移的纯文本快照，再从快照恢复成会话

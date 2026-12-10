# 写码 W694 批单：书末附页 bookendsheet

## 范围
- 仅新增 core 层 bookendsheet 三包（endnote / colophon / appendix）生产件与对应测试；不改任何既有文件。
- 纯 JVM Kotlin；禁 android/androidx/java.io/java.time/协程/日志/随机/系统时钟；时间走 nowMs:Long 入参。
- 测试仅用 org.junit.Test 与 org.junit.Assert.*；禁本地编译与 git 命令，提交由调度统一处理。

## 文件清单
- 生产 12 件：
  - endnote/EndNoteSection.kt、EndNoteAssembler.kt、EndNoteTocLink.kt、EndNoteBlankGuard.kt
  - colophon/ColophonModel.kt、ColophonFormatter.kt、ColophonSourceTag.kt、ColophonFallback.kt
  - appendix/AppendixEntry.kt、AppendixPlanner.kt、AppendixCapacity.kt、AppendixMerge.kt
- 测试 3 件：EndNoteAssemblerTest.kt、ColophonFormatterTest.kt、AppendixPlannerTest.kt

## 规则与断言
- endnote：index 升序；空白章跳过并计 blank；单章 ≤40 行；重复行留首现计 dup；连续空行折叠；title 空回退「第N章」；失配锚点计 orphan 不丢弃；空条目按 minLines 剔除留原因。
- colophon：缺字段渲染「未知」不抛异常；FULL 追加 fields 按 key 升序；来源标签归一别名表，未知回 custom；fallback 空串视同缺失，只补不覆盖。
- appendix：weight 降序贪心；超预算进 pushed 不丢弃；pageCapacity≤0 兜底 1；空正文至少 1 页；merge 后者覆盖同 key，保首现顺序。
- 断言：三个测试各 ≥11 条，覆盖空章跳过、40 行截断、去重、标题回退、样式差异、缺字段兜底、预算溢出、容量兜底、merge 覆盖。

## 风险与边界
- 时间戳只以 Long 透传，不做日期格式化；断数据、空列表、负预算、非法容量均有兜底分支。
- 锚点匹配依赖偏移单调；anchorOffset 与目录偏移口径需与排版层对齐，接入时回源校验。
- 本单不含 UI 与 IO；后续渲染层另单承接。

DUP: 无重复改动；全部为新建文件。
RECEIPT: 待调度统一提交，HEAD commit 由调度回填。
CI: 云端 CI 绿红待回填；本单禁本地编译。
OUT: 产物为上述 12 生产件 + 3 测试 + 本批单。

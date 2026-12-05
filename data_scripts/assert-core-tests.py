#!/usr/bin/env python3
# core 模块单测结果的硬断言。
#
# 为什么需要独立脚本而不是内联在 workflow 里：
#   1) YAML 的 `run: |` 块标量要求内容比 key 缩进更深，多行 python -c 顶格写法会把 workflow 写坏
#      （2026-11-30 首次插入 core-unit-tests job 时就踩了这一脚，YAML 解析在 run: | 处直接失败）；
#   2) 断言逻辑要能本地复跑 —— CI 里 core 假绿过一次，判据本身必须可离线验证。
#
# 判据（任何一条不满足即非零退出）：
#   a) 必须有 XML —— 没有报告说明测试根本没执行；
#   b) total >= 基线 —— 基线取自同目录 core-test-baseline.json（唯一权威来源）。
#      为什么是下限而不是 ==：新增测试属正常演进，超过基线只打 notice 提示登记、不强红
#      （与 Aggregate 3185 的口径一致）；低于基线说明 core 测试被删减/漏跑，必须 FAIL 并打印差值，
#      堵住「测试从 157 掉到 100，只要 total>0 照样 PASS」的缺口；
#   c) failures + errors + skipped 全为 0 —— skipped 同样不允许，跳过等于没测。
#
# 基线单一来源：基线数只写在 core-test-baseline.json 里；脚本不硬编码数字，台账/文档只引用该路径，
# 不在第二处抄一份。新增/删除测试后在同一提交内更新 JSON 标量即可，无需改脚本。
#
# 适用范围：只读 core/build/test-results/testDebugUnitTest/*.xml，不碰 app 结果。
import glob
import json
import os
import sys
import xml.etree.ElementTree as ET

RESULT_GLOB = 'core/build/test-results/testDebugUnitTest/*.xml'
# 为什么用脚本自身目录定位而不是 cwd：CI 各 job 的工作目录恒为仓库根，但本地复跑/其他脚本
# 调起时 cwd 可能不同；按 __file__ 定位基线文件，避免「在别的目录跑就找不到基线」的环境依赖。
BASELINE_FILE = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'core-test-baseline.json')


def load_baseline():
    """从基线 JSON 读 core 单测条数下限。

    为什么失败即 FAIL（闭闸）：基线文件缺失/损坏/非正整数属于配置断裂，不能退回旧的
    「只判 total>0」口径——退回旧口径等于静默拆掉下限闸。返回 (baseline, 错误信息)，
    错误信息非空即判红。
    """
    if not os.path.isfile(BASELINE_FILE):
        return None, f'基线文件缺失：{BASELINE_FILE}'
    try:
        with open(BASELINE_FILE, encoding='utf-8') as fh:
            data = json.load(fh)
        baseline = int(data['test_total_baseline'])
    except (OSError, json.JSONDecodeError, KeyError, TypeError, ValueError) as exc:
        return None, f'基线文件解析失败：{BASELINE_FILE}（{exc}）'
    if baseline <= 0:
        # 为什么显式拦非正数：任务硬约束禁止把基线设成 1 之类低阈值绕过下限闸；
        # 非法基线宁可判红，也不放出一个不设防的闸。
        return None, f'基线值非法：{baseline}（必须为正整数；禁止低阈值绕过下限闸）'
    return baseline, None


def main() -> int:
    baseline, err = load_baseline()
    if err:
        print(f'::error::{err}')
        return 1

    xmls = sorted(glob.glob(RESULT_GLOB))
    if not xmls:
        print(f'::error::未找到 core JUnit XML 报告（{RESULT_GLOB}），core 测试可能未执行')
        return 1

    total = failures = errors = skipped = 0
    skipped_cases = []
    for x in xmls:
        root = ET.parse(x).getroot()
        suites = [root] if root.tag == 'testsuite' else root.findall('testsuite')
        for s in suites:
            total += int(s.get('tests', 0))
            failures += int(s.get('failures', 0))
            errors += int(s.get('errors', 0))
            skipped += int(s.get('skipped', 0))
            for tc in s.findall('testcase'):
                if tc.find('skipped') is not None:
                    skipped_cases.append(f"{tc.get('classname')}#{tc.get('name')}")

    print(f'core 测试总条数={total} 基线={baseline} failures={failures} errors={errors} skipped={skipped} XML={len(xmls)}')

    if failures + errors > 0:
        print(f'::error::core 单测失败 failures={failures} errors={errors}')
        return 1
    if skipped > 0:
        names = '；'.join(sorted(skipped_cases)) if skipped_cases else '（未解析出名称）'
        print(f'::error::core 测试 skipped={skipped}（不允许跳过任何测试）：{names}')
        return 1
    if total < baseline:
        # 下限闸：差值必须打出来，便于回看是被删了一部分还是整片漏跑。
        print(f'::error::core 测试总条数 {total} < 基线 {baseline}，差值 {baseline - total}'
              f'（疑似 core 测试被删减或漏跑；若为有意调整，请评审后更新 '
              f'{os.path.basename(BASELINE_FILE)}）')
        return 1
    if total > baseline:
        # 超基线不强红：与 Aggregate 3185 同口径；提示新增测试须在同一提交内登记基线文件。
        print(f'::notice::core 测试总条数 {total} 较基线新增 {total - baseline} 条'
              f'（允许：新增测试须在同一提交内更新基线文件）')
    return 0


if __name__ == '__main__':
    sys.exit(main())

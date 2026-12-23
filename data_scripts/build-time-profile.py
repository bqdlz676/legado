#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""build-time-profile.py — 从 JUnit XML 累计每类耗时，生成分片装箱画像。

用途（2026-12-09 CI 提速第二批，方案 4 配套）：
  从最近一轮绿跑上传的 test-results XML（app/build/test-results/**/*.xml）里，
  按测试类聚合 `testcase@time`（秒），写出 {fqcn: 秒} 画像 JSON，供
  weighted-shard-pack.py 做 LPT 装箱。只统计墙钟权重，不读取/修改任何断言、
  不改变测试集合；失败用例的耗时同样计入（装箱要平衡的是墙钟，不是通过率）。

聚合口径：
  - 优先取 `<testcase classname="…" time="…">` 的 classname；
  - testcase 无 classname 时归到所属 `<testsuite name="…">`；
  - testsuite 自身的 `time` 只在文件里没有可识别 testcase 时兜底采用；
  - 同一类在多个 XML 出现时耗时累加（重试/多 fork 场景）。

用法：
  本地（已下载最近 run 的 artifacts 到 ./results）：
    python3 data_scripts/build-time-profile.py --xml-dir ./results \
        --out data_scripts/test-time-profile.json
  CI 汇总步可复用同一逻辑：aggregate 下载全部分片 XML 后跑本脚本，
  把画像作为 artifact 上传，供下一轮 discover 装箱读取。

退出码：0 成功（含"未读到任何用例"，此时写空字典由装箱侧兜底）；2 参数/IO 异常。
"""
import argparse
import json
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def parse_xml(path: Path, profile: dict, stats: dict):
    try:
        tree = ET.parse(path)
    except (ET.ParseError, OSError) as exc:
        print(f'::warning::跳过无法解析的 XML {path.name}: {exc}', file=sys.stderr)
        return
    root = tree.getroot()
    cases = 0
    for suite in root.iter('testsuite'):
        suite_name = suite.attrib.get('name', '').strip()
        suite_time = _to_float(suite.attrib.get('time'))
        suite_cases = list(suite.iter('testcase'))
        if not suite_cases and suite_name and suite_time is not None:
            profile[suite_name] = profile.get(suite_name, 0.0) + suite_time
            cases += 1
            continue
        for case in suite_cases:
            cls = case.attrib.get('classname', '').strip() or suite_name
            t = _to_float(case.attrib.get('time'))
            if not cls or t is None:
                continue
            profile[cls] = profile.get(cls, 0.0) + t
            cases += 1
    stats['xml'] += 1
    stats['cases'] += cases


def _to_float(value):
    if value is None or value == '':
        return None
    try:
        v = float(value)
        return v if v >= 0 else None
    except ValueError:
        return None


def main(argv=None):
    ap = argparse.ArgumentParser(description='从 JUnit XML 累计每类耗时画像')
    ap.add_argument('--xml-dir', required=True, help='递归扫描该目录下的 *.xml')
    ap.add_argument('--out', required=True, help='画像 JSON 输出路径')
    ap.add_argument('--min-seconds', type=float, default=0.0,
                    help='低于该秒数的类不写入画像（默认 0，全部保留）')
    args = ap.parse_args(argv)

    xml_dir = Path(args.xml_dir)
    if not xml_dir.is_dir():
        print(f'::error::XML 目录不存在: {xml_dir}', file=sys.stderr)
        return 2

    profile: dict = {}
    stats = {'xml': 0, 'cases': 0}
    for path in sorted(xml_dir.rglob('*.xml')):
        parse_xml(path, profile, stats)

    if args.min_seconds > 0:
        profile = {c: t for c, t in profile.items() if t >= args.min_seconds}

    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    ordered = {c: round(t, 6) for c, t in sorted(profile.items())}
    out.write_text(json.dumps(ordered, ensure_ascii=False, indent=1) + '\n',
                   encoding='utf-8')
    print(f'画像完成：{stats["xml"]} 个 XML，{stats["cases"]} 条用例，'
          f'{len(ordered)} 个类 → {out}')
    if ordered:
        top = sorted(ordered.items(), key=lambda kv: -kv[1])[:5]
        print('耗时 TOP5: ' + ', '.join(f'{c}={t:.2f}s' for c, t in top))
    return 0


if __name__ == '__main__':
    sys.exit(main())

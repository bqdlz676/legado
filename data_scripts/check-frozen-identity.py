#!/usr/bin/env python3
"""冻结身份守护闸（A5 冻结契约五个无机器守护的面；只读静态比对）。

为什么需要它：A5「冻结契约不许改签名」原有两面由 CI 单测反射断言守护
（三 API：`VerticalFrozenApiContractTest.kt`；五子类：`ActionPrimaryParamFreezeTest.kt`），
图标面由 g09 ⑧ 本地哈希闸守护。但以下五个面此前没有任何机器守护，改了不会响：
  1. applicationId（包名）；
  2. namespace（模块命名空间）；
  3. app 显示名（strings.xml `app_name`）；
  4. keystore 配置里的证书文件名与别名（**只登记文件名与别名，绝不登记密码/证书内容**）；
  5. 横排四包（`page/provider|entities|api|delegate`）目录与类文件清单；
  6. ContextAnchor 符号名、声明种类、所在包与文件。
（第五条任务口径统称「横排四包」，连同 ContextAnchor 共五个无人看管面。）

判据：只判「变了没有」，不判「变好没变好」。任一冻结面与基线不一致即 FAIL；
冻结面确需变更时，必须由人显式 `--emit` 刷新基线并在留痕里说明理由。

退出码四态（对齐 `docs/规范-门禁退出码四态.md`）：
  - rc=0 PASS：基线与待检对象都在，逐条比对跑完，零漂移。
  - rc=1 FAIL：验过且不合规；逐条列出「哪个面、基线是什么、实际是什么」。
  - rc=2 EMPTY：基线文件缺失，或固定待检目标文件缺失（没有可比对对象）；
    提示先跑 `--emit` 生成基线。合法空集，不挡修，但不许判 PASS。
  - rc=3 ENV：输入通道本身断了——基线 JSON 解析炸掉、目录不可读、权限/IO 异常等；
    验不了，必须记失败、先修环境再重跑。

用法：
  python3 data_scripts/check-frozen-identity.py            # 比对现状与基线
  python3 data_scripts/check-frozen-identity.py --emit     # 生成/刷新基线（只写可公开指纹）
  python3 data_scripts/check-frozen-identity.py --selftest # 四态自测（临时夹具，跑完自删）

敏感口径：本脚本解析 build.gradle 时只取 storeFile 文件名与 keyAlias；
storePassword / keyPassword 的值一律不读取、不入基线、不进输出。jks 二进制证书
内容不做哈希、不抄录。
"""

import argparse
import json
import os
import re
import shutil
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

BASELINE_REL = os.path.join("docs", "基线", "冻结身份基线.json")
GRADLE_REL = os.path.join("app", "build.gradle")
STRINGS_REL = os.path.join("app", "src", "main", "res", "values", "strings.xml")
ANCHOR_REL = os.path.join(
    "app", "src", "main", "java", "io", "legado", "app",
    "help", "chrono", "ContextAnchor.kt",
)
PAGE_ROOT_REL = os.path.join(
    "app", "src", "main", "java", "io", "legado", "app",
    "ui", "book", "read", "page",
)
SUBPACKAGES = ["provider", "entities", "api", "delegate"]
SCHEMA_VERSION = 1
# 基线内仅作说明、不参与比对的元数据键。
META_KEYS = {"schema_version", "note", "frozen_date"}

GRADLE_APP_ID = re.compile(r'applicationId\s+(?:"([^"]*)"|\'([^\']*)\')')
GRADLE_NAMESPACE = re.compile(r"namespace\s*=\s*(?:\"([^\"]*)\"|'([^']*)')")
GRADLE_STORE_FILE = re.compile(
    r'storeFile\s+file\(\s*(?:"([^"]*)"|\'([^\']*)\')'
)
GRADLE_KEY_ALIAS = re.compile(r'keyAlias\s+(?:"([^"]*)"|\'([^\']*)\')')
STRINGS_APP_NAME = re.compile(r'<string\s+name="app_name">([^<]*)</string>')
ANCHOR_PACKAGE = re.compile(r"^\s*package\s+([\w.]+)")
ANCHOR_DECL = re.compile(
    r"^\s*(object|class|data class|sealed class|interface)\s+(ContextAnchor)\b"
)


class EmptyError(Exception):
    """没有可比对对象（基线或缺固定待检目标缺席）→ rc=2。"""


class EnvError(Exception):
    """输入通道断了（解析失败/不可读/IO 异常）→ rc=3。"""


def _pick(match):
    """取正则双分支（双引号/单引号）里第一个非空捕获组。"""
    if not match:
        return None
    return next((g for g in match.groups() if g is not None), None)


def read_text(path):
    """读文本；目标缺席归 EmptyError，其余 IO 异常归 EnvError。"""
    if not os.path.exists(path):
        raise EmptyError(f"待检目标文件缺失：{os.path.relpath(path, ROOT)}")
    try:
        with open(path, "r", encoding="utf-8") as f:
            return f.read()
    except OSError as exc:
        raise EnvError(f"待检目标不可读：{path}（{exc}）") from exc


def _list_kt_files(pkg_dir):
    """递归收集包目录下 .kt 文件，返回相对包目录的 posix 路径，排序。"""
    if not os.path.isdir(pkg_dir):
        raise EmptyError(f"冻结包目录缺失：{os.path.relpath(pkg_dir, ROOT)}")
    files = []
    try:
        for dirpath, _dirnames, filenames in os.walk(pkg_dir):
            for name in filenames:
                if name.endswith(".kt"):
                    full = os.path.join(dirpath, name)
                    rel = os.path.relpath(full, pkg_dir)
                    files.append(rel.replace(os.sep, "/"))
    except OSError as exc:
        raise EnvError(f"包目录不可读：{pkg_dir}（{exc}）") from exc
    return sorted(files)


def collect_live(root):
    """从仓库现状收集五个冻结面的可公开指纹（不取任何密码）。"""
    gradle = read_text(os.path.join(root, GRADLE_REL))
    strings = read_text(os.path.join(root, STRINGS_REL))
    anchor_text = read_text(os.path.join(root, ANCHOR_REL))

    app_id = _pick(GRADLE_APP_ID.search(gradle))
    namespace = _pick(GRADLE_NAMESPACE.search(gradle))
    store_file = _pick(GRADLE_STORE_FILE.search(gradle))
    key_alias = _pick(GRADLE_KEY_ALIAS.search(gradle))
    if store_file is not None:
        store_file = os.path.basename(store_file)
    app_name = _pick(STRINGS_APP_NAME.search(strings))

    pkg_entries = []
    for pkg in SUBPACKAGES:
        pkg_dir = os.path.join(root, PAGE_ROOT_REL, pkg)
        pkg_entries.append({
            "package": pkg,
            "dir": os.path.join(PAGE_ROOT_REL, pkg).replace(os.sep, "/"),
            "kt_files": _list_kt_files(pkg_dir),
        })

    anchor_pkg = None
    anchor_kind = None
    anchor_symbol = None
    for line in anchor_text.splitlines():
        m_pkg = ANCHOR_PACKAGE.match(line)
        if m_pkg:
            anchor_pkg = m_pkg.group(1)
        m_decl = ANCHOR_DECL.match(line)
        if m_decl:
            anchor_kind, anchor_symbol = m_decl.group(1), m_decl.group(2)

    return {
        "schema_version": SCHEMA_VERSION,
        "application_id": app_id,
        "namespace": namespace,
        "app_display_name": {"string_key": "app_name", "value": app_name},
        "keystore": {"store_file": store_file, "key_alias": key_alias},
        "horizontal_packages": pkg_entries,
        "context_anchor": {
            "symbol": anchor_symbol,
            "kind": anchor_kind,
            "package": anchor_pkg,
            "file": ANCHOR_REL.replace(os.sep, "/"),
        },
    }


def load_baseline(root):
    base_path = os.path.join(root, BASELINE_REL)
    if not os.path.exists(base_path):
        raise EmptyError(
            f"基线缺失：{BASELINE_REL}；先生成基线："
            "python3 data_scripts/check-frozen-identity.py --emit"
        )
    try:
        with open(base_path, "r", encoding="utf-8") as f:
            return json.load(f)
    except json.JSONDecodeError as exc:
        raise EnvError(f"基线 JSON 解析失败：{BASELINE_REL}（{exc}）") from exc
    except OSError as exc:
        raise EnvError(f"基线不可读：{BASELINE_REL}（{exc}）") from exc


def _diff_scalar(diffs, face, field, base, actual):
    if base != actual:
        diffs.append({
            "face": face,
            "field": field,
            "baseline": base,
            "actual": actual,
        })


def compare(live, baseline):
    """逐面比对，返回漂移清单；每条带面名、字段、基线值、实际值。"""
    diffs = []

    _diff_scalar(diffs, "包名 applicationId", "application_id",
                 baseline.get("application_id"), live.get("application_id"))
    _diff_scalar(diffs, "命名空间 namespace", "namespace",
                 baseline.get("namespace"), live.get("namespace"))

    base_name = (baseline.get("app_display_name") or {}).get("value")
    live_name = (live.get("app_display_name") or {}).get("value")
    _diff_scalar(diffs, "应用名 app_name", "app_display_name.value",
                 base_name, live_name)

    base_ks = baseline.get("keystore") or {}
    live_ks = live.get("keystore") or {}
    _diff_scalar(diffs, "keystore 证书文件名", "keystore.store_file",
                 base_ks.get("store_file"), live_ks.get("store_file"))
    _diff_scalar(diffs, "keystore 别名", "keystore.key_alias",
                 base_ks.get("key_alias"), live_ks.get("key_alias"))

    base_pkgs = {p["package"]: p for p in baseline.get("horizontal_packages", [])}
    live_pkgs = {p["package"]: p for p in live.get("horizontal_packages", [])}
    for pkg in SUBPACKAGES:
        base_p = base_pkgs.get(pkg)
        live_p = live_pkgs.get(pkg)
        if base_p is None or live_p is None:
            diffs.append({
                "face": f"横排四包 {pkg}",
                "field": "package_entry",
                "baseline": "在册" if base_p else "缺失",
                "actual": "在册" if live_p else "缺失",
            })
            continue
        base_files = set(base_p.get("kt_files", []))
        live_files = set(live_p.get("kt_files", []))
        removed = sorted(base_files - live_files)
        added = sorted(live_files - base_files)
        if removed:
            diffs.append({
                "face": f"横排四包 {pkg}",
                "field": "kt_files.removed",
                "baseline": "; ".join(removed),
                "actual": "已删除",
            })
        if added:
            diffs.append({
                "face": f"横排四包 {pkg}",
                "field": "kt_files.added",
                "baseline": "无",
                "actual": "; ".join(added),
            })

    base_a = baseline.get("context_anchor") or {}
    live_a = live.get("context_anchor") or {}
    for field in ("symbol", "kind", "package", "file"):
        _diff_scalar(diffs, "ContextAnchor", f"context_anchor.{field}",
                     base_a.get(field), live_a.get(field))

    return diffs


def _format_diff(d):
    return (f"  - {d['face']}｜{d['field']}："
            f"基线={d['baseline']!r} 实际={d['actual']!r}")


def cmd_check(root):
    try:
        baseline = load_baseline(root)
        live = collect_live(root)
    except EmptyError as exc:
        print(f"FROZEN-IDENTITY: EMPTY {exc}")
        return 2
    except EnvError as exc:
        print(f"FROZEN-IDENTITY: ENV {exc}")
        return 3

    try:
        diffs = compare(live, baseline)
    except EmptyError as exc:
        print(f"FROZEN-IDENTITY: EMPTY {exc}")
        return 2
    except EnvError as exc:
        print(f"FROZEN-IDENTITY: ENV {exc}")
        return 3

    if diffs:
        print(f"FROZEN-IDENTITY: FAIL 检出 {len(diffs)} 项冻结面漂移：")
        for d in diffs:
            print(_format_diff(d))
        print("  处置：确需变更冻结面时，由人显式 --emit 刷新基线并留痕；"
              "否则回退改动。")
        return 1

    print("FROZEN-IDENTITY: PASS 五个冻结面全部一致"
          f"（applicationId / namespace / 应用名 / keystore 文件名+别名 / "
          "横排四包清单 / ContextAnchor）")
    return 0


def cmd_emit(root):
    baseline_path = os.path.join(root, BASELINE_REL)
    try:
        live = collect_live(root)
    except EmptyError as exc:
        print(f"FROZEN-IDENTITY: EMPTY {exc}")
        return 2
    except EnvError as exc:
        print(f"FROZEN-IDENTITY: ENV {exc}")
        return 3

    live["note"] = (
        "本基线只存可公开指纹（包名/命名空间/应用名/keystore 文件名与别名/"
        "横排四包类清单/ContextAnchor 符号）；不含任何密钥、密码、证书二进制内容。"
        "冻结面变更须显式刷新本基线并在提交留痕里说明理由。"
    )
    live["frozen_date"] = "2026-11-30"

    os.makedirs(os.path.dirname(baseline_path), exist_ok=True)
    with open(baseline_path, "w", encoding="utf-8") as f:
        json.dump(live, f, ensure_ascii=False, indent=2, sort_keys=False)
        f.write("\n")

    # 自净回证：落盘文本里不许出现密码字样/口令值。
    with open(baseline_path, "r", encoding="utf-8") as f:
        written = f.read()
    for leak in ("storePassword", "keyPassword", "store_password", "key_password"):
        if leak in written:
            print(f"FROZEN-IDENTITY: ENV 基线混入敏感字段名：{leak}")
            return 3

    print(f"FROZEN-IDENTITY: 基线已生成/刷新：{BASELINE_REL}")
    print("  口径：仅可公开指纹；密码与证书内容未入基线。")
    return 0


# ---------------- 自测 ----------------

FIXTURE_GRADLE = """
android {
    namespace = 'io.legado.app'
    signingConfigs {
        myConfig {
            storeFile file("fixture.jks")
            storePassword "secret-do-not-record"
            keyAlias "fixture"
            keyPassword "secret-do-not-record"
        }
    }
    defaultConfig {
        applicationId "com.legado.app"
    }
}
"""

FIXTURE_STRINGS = """<resources>
    <string name="app_name">落文</string>
</resources>
"""

FIXTURE_ANCHOR = """package io.legado.app.help.chrono

object ContextAnchor {
}
"""


def _fixture_layout(tmp):
    """在临时根铺一套与脚本口径一致的夹具，返回根路径。"""
    def w(rel, content):
        p = os.path.join(tmp, rel)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, "w", encoding="utf-8") as f:
            f.write(content)

    w(GRADLE_REL, FIXTURE_GRADLE)
    w(STRINGS_REL, FIXTURE_STRINGS)
    w(ANCHOR_REL, FIXTURE_ANCHOR)
    for pkg, kt in (("provider", "ChapterProvider.kt"),
                     ("entities", "TextPage.kt"),
                     ("api", "PageFactory.kt"),
                     ("delegate", "PageDelegate.kt")):
        w(os.path.join(PAGE_ROOT_REL, pkg, kt), "package stub\n")
    return tmp


def _write_fixture_baseline(tmp, mutate=None):
    live = collect_live(tmp)
    if mutate:
        mutate(live)
    live["note"] = "selftest 夹具基线"
    base_path = os.path.join(tmp, BASELINE_REL)
    os.makedirs(os.path.dirname(base_path), exist_ok=True)
    with open(base_path, "w", encoding="utf-8") as f:
        json.dump(live, f, ensure_ascii=False, indent=2)


def selftest():
    tmp = tempfile.mkdtemp(prefix="frozen-identity-selftest-")
    failures = []
    try:
        # 通路 1：一致 → PASS rc=0。
        _fixture_layout(tmp)
        _write_fixture_baseline(tmp)
        rc = cmd_check(tmp)
        if rc != 0:
            failures.append(f"PASS 通路期望 0，实得 {rc}")
        else:
            print("[selftest] PASS 通路 OK：夹具与基线一致，rc=0")

        # 通路 2：漂移 → FAIL rc=1，且报出具体面与前后值。
        _write_fixture_baseline(
            tmp, mutate=lambda b: b.update(application_id="com.evil.app"))
        rc = cmd_check(tmp)
        if rc != 1:
            failures.append(f"FAIL 通路期望 1，实得 {rc}")
        else:
            print("[selftest] FAIL 通路 OK：applicationId 漂移被点名，rc=1")

        # 通路 3：基线缺失 → EMPTY rc=2。
        os.remove(os.path.join(tmp, BASELINE_REL))
        rc = cmd_check(tmp)
        if rc != 2:
            failures.append(f"EMPTY 通路期望 2，实得 {rc}")
        else:
            print("[selftest] EMPTY 通路 OK：基线缺失，rc=2")

        # 通路 4：基线 JSON 损坏 → ENV rc=3。
        base_path = os.path.join(tmp, BASELINE_REL)
        os.makedirs(os.path.dirname(base_path), exist_ok=True)
        with open(base_path, "w", encoding="utf-8") as f:
            f.write("{ broken json 不是合法 JSON")
        rc = cmd_check(tmp)
        if rc != 3:
            failures.append(f"ENV 通路期望 3，实得 {rc}")
        else:
            print("[selftest] ENV 通路 OK：基线解析炸掉，rc=3")

        # 敏感回证：--emit 落盘基线不得含夹具口令值或密码字段名。
        rc = cmd_emit(tmp)
        if rc != 0:
            failures.append(f"emit 通路期望 0，实得 {rc}")
        with open(base_path, "r", encoding="utf-8") as f:
            emitted = f.read()
        if "secret-do-not-record" in emitted:
            failures.append("emit 基线泄露了夹具口令值")
        for leak in ("storePassword", "keyPassword"):
            if leak in emitted:
                failures.append(f"emit 基线混入字段名 {leak}")
        if not failures:
            print("[selftest] 敏感口径 OK：基线无口令值、无密码字段名")
    finally:
        shutil.rmtree(tmp, ignore_errors=True)

    if failures:
        print("[selftest] 自测未通过：")
        for item in failures:
            print(f"  - {item}")
        return 1
    print("[selftest] 四态自测全部通过（PASS / FAIL / EMPTY / ENV），夹具已自删。")
    return 0


def main(argv):
    parser = argparse.ArgumentParser(description="冻结身份守护闸（A5 五面静态比对）")
    parser.add_argument("--emit", action="store_true", help="生成/刷新冻结身份基线")
    parser.add_argument("--selftest", action="store_true", help="四态自测（临时夹具）")
    parser.add_argument("--root", default=ROOT, help=argparse.SUPPRESS)
    args = parser.parse_args(argv)

    if args.selftest:
        return selftest()
    if args.emit:
        return cmd_emit(args.root)
    return cmd_check(args.root)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))

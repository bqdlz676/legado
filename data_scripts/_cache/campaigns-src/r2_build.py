#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""W319 R2 战役定义表生成器（离线、纯标准库）。

为什么:
  事实集中在本文件的显式战役字典里，运行一次导出冻结定义表 ``r2.json``；
  ``data_scripts/build-campaigns.py`` 只读 ``r2.json`` 落盘战役 JSON，不内联战役事实。
  口径沿用 R1：文献明载整数才填 strength；未载置 null 并在 srcNote/_notes 写明
  哪一卷未载；号称/约数只进 srcNote，不入 strength；坐标未命中地名表置 null +
  centerName，不拿邻县坐标冒充。

输出:
  r2.json —— ``_meta`` + ``campaigns[]``，每条含 dir(cn/world)、sides/armies/
  events/phases/sources/_notes；phases 带 start/end/states/action（回放结构合法）。
"""

from __future__ import annotations

import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "r2.json")

# 战役侧配色（沿用 R1 既有色板：墨青/朱砂/金褐/紫灰/石青/松绿）。
COLORS = {
    "qin": "#C23B2E", "shu": "#C23B2E", "han": "#4C6E9A", "tang": "#4C6E9A",
    "song": "#3C7A5C", "wu": "#3C7A5C", "jin": "#8A6A3E", "zhao": "#8A6A3E",
    "chu": "#7A4B8A", "zheng": "#7A4B8A", "qi": "#3C5C6E", "wei": "#3C5C6E",
    "xiwei": "#3C5C6E", "hanwei": "#3C5C6E", "xiongnu": "#8A6A5C",
    "xia": "#8A6A5C", "dongwei": "#8B6914", "yan": "#8B6914", "persia": "#8B6914",
    "athens": "#3C6E9E", "greece": "#3C6E9E", "macedon": "#C23B2E",
    "rome": "#3C6E9E", "carthage": "#8B6914", "france": "#4C6E9A",
    "allied": "#3C7A5C", "sunliu": "#C23B2E",
}


def side(sid: str, name: str) -> dict:
    return {"id": sid, "name": name, "color": COLORS.get(sid, "#3C5C6E")}


def army(aid: str, name: str, sid: str, atype: str, morale: str,
         intent: str, strength, src_note: str = "",
         fatigue: int = 1, target=None) -> dict:
    a = {
        "id": aid, "name": name, "side": sid,
        "initialPos": None,  # center 未命中地名表时一律 null（R1 口径）
        "strength": strength, "type": atype, "fatigue": fatigue,
        "morale": morale, "intent": intent,
    }
    if target is not None:
        a["target"] = target
    if src_note:
        a["srcNote"] = src_note
    return a


def phase(name: str, start: int, end: int, states: list[dict], action: str,
          note: str, source: str) -> dict:
    return {
        "phase": name, "start": start, "end": end, "states": states,
        "action": action, "note": note, "source": source,
    }


def st(sid: str, morale: str, fatigue: int) -> dict:
    return {"side": sid, "morale": morale, "fatigue": fatigue}


def cam(cid: str, title: str, era: str, context: str, center, center_name: str,
        radius: int, duration: int, victory: dict, sides: list[dict],
        armies: list[dict], events: list[dict], phases: list[dict],
        sources: list[dict], confidence: str, notes: list[str],
        dir_: str = "cn", diplomacy: list[dict] | None = None) -> dict:
    focus: dict = {"radius": radius}
    if center is None:
        focus["center"] = None
        focus["centerName"] = center_name
    else:
        focus["center"] = center
        focus["centerName"] = center_name
    return {
        "id": cid, "title": title, "era": era, "context": context,
        "terrainFocus": focus, "duration": duration, "victory": victory,
        "sides": sides,
        "diplomacy": diplomacy or [
            {"a": sides[0]["id"], "b": sides[1]["id"], "relation": "hostile"},
        ],
        "armies": armies, "events": events, "phases": phases,
        "sources": sources, "confidence": confidence, "_notes": notes,
        "dir": dir_,
    }


CAMPAIGNS: list[dict] = []

# ---------------------------------------------------------------------------
# 一、回收 cn/ 种子 12 场（补 sources/srcNote；strength 不照搬种子相对值）
# ---------------------------------------------------------------------------

CAMPAIGNS.append(cam(
    "chengpu", "城濮之战", "前632",
    "晋文公联齐秦、宋，退避三舍避楚军锋芒；城濮一战击溃楚左师，遂成中原霸业。",
    None, "城濮（今山东鄄城西南临濮集一带，地望存说）", 55, 18,
    {"type": "rout", "target": "ziyu", "side": "jin"},
    [side("jin", "晋"), side("chu", "楚")],
    [
        army("jinwen", "晋文公", "jin", "elite", "high", "advance", None,
             "《左传·僖公二十八年》载晋车七百乘；兵力整数未载，strength 置 null。", 1),
        army("xianzhen", "先轸", "jin", "elite", "high", "flank", None,
             "《左传·僖公二十八年》：原轸（先轸）将中军；所部兵力未载。", 0),
        army("ziyu", "令尹子玉", "chu", "elite", "steady", "advance", None,
             "《左传·僖公二十八年》楚师兵力未载整数，strength 置 null。", 1),
        army("chulian", "楚陈蔡联军", "chu", "militia", "wavering", "hold", None,
             "陈、蔡、郑、许从楚；联军各部兵力《左传》未载。", 2),
    ],
    [
        {"trigger": {"turn": 2}, "action": "setIntent", "target": "jinwen",
         "value": "retreat", "reason": "晋侯许诺楚成王退避三舍，以报楚施",
         "srcNote": "《左传·僖公二十八年》：子玉怒，从晋师，晋师退三舍。"},
        {"trigger": {"turn": 8}, "action": "moraleChange", "target": "chulian",
         "value": "wavering", "reason": "晋下军佐胥臣蒙马以虎皮，先犯陈蔡，陈蔡奔",
         "srcNote": "《左传·僖公二十八年》。"},
        {"trigger": {"turn": 13}, "action": "rout", "target": "ziyu",
         "reason": "楚左师溃，子玉收余兵而退，晋师胜楚于城濮",
         "srcNote": "《史记·晋世家》。"},
    ],
    [
        phase("退避三舍", 0, 5, [st("jin", "high", 1), st("chu", "high", 1)],
              "retreat", "晋师退避三舍以报楚施，楚军轻进", "《左传·僖公二十八年》"),
        phase("陈师城濮", 5, 11, [st("jin", "high", 1), st("chu", "steady", 2)],
              "hold", "晋合齐秦宋师，陈师于城濮，上下军列阵", "《左传·僖公二十八年》"),
        phase("楚师败绩", 11, 18, [st("jin", "high", 0), st("chu", "broken", 2)],
              "rout", "晋下军击溃楚左师，子玉收兵而退，文公平定霸业", "《史记·晋世家》"),
    ],
    [{"book": "左传", "chapter": "僖公二十八年"},
     {"book": "史记", "chapter": "晋世家"}],
    "medium",
    ["晋军车七百乘为车数，非兵力整数；双方兵力《左传》《史记》均未载，strength 置 null。",
     "城濮地望有山东鄄城、河南范县诸说，confidence 标 medium。"]))

CAMPAIGNS.append(cam(
    "bi", "邲之战", "前597",
    "楚庄王围郑，晋军渡河救郑；将帅战守不一，楚军突阵，晋军溃败争舟渡河，楚庄王遂争霸中原。",
    None, "邲（今河南荥阳东北）", 50, 15,
    {"type": "rout", "target": "xunlin", "side": "chu"},
    [side("chu", "楚"), side("jin", "晋")],
    [
        army("zhuangwang", "楚庄王", "chu", "elite", "high", "advance", None,
             "《左传·宣公十二年》楚师兵力未载整数，strength 置 null。", 0),
        army("xunlin", "荀林父", "jin", "regular", "wavering", "hold", None,
             "《左传·宣公十二年》晋军兵力未载整数；将帅战守不一。", 2),
        army("shenshu", "楚左军", "chu", "regular", "steady", "flank", None,
             "楚左军兵力《左传》未载。", 1),
    ],
    [
        {"trigger": {"turn": 4}, "action": "moraleChange", "target": "xunlin",
         "value": "wavering", "reason": "晋中军、下军主战主守不一，号令不行",
         "srcNote": "《左传·宣公十二年》：随季、赵朔等诸将争欲战或欲退。"},
        {"trigger": {"turn": 9}, "action": "rout", "target": "xunlin",
         "reason": "楚军疾进，晋军争舟渡河，舟中指爪可掬",
         "srcNote": "《左传·宣公十二年》：中军、下军争舟，舟中之指可掬也。"},
    ],
    [
        phase("楚围郑", 0, 5, [st("chu", "high", 1), st("jin", "steady", 1)],
              "advance", "楚庄王围郑三月，郑告急于晋", "《左传·宣公十二年》"),
        phase("晋师渡河", 5, 10, [st("chu", "high", 1), st("jin", "wavering", 2)],
              "hold", "荀林父率晋军渡河，将帅战守分歧，军心不稳", "《左传·宣公十二年》"),
        phase("邲地溃败", 10, 15, [st("chu", "high", 0), st("jin", "broken", 2)],
              "rout", "楚军突阵，晋军争舟败退，楚师获胜", "《史记·晋世家》"),
    ],
    [{"book": "左传", "chapter": "宣公十二年"},
     {"book": "史记", "chapter": "晋世家"}],
    "medium",
    ["晋楚双方兵力《左传·宣公十二年》《史记·晋世家》均未载整数，strength 全部置 null。"]))

CAMPAIGNS.append(cam(
    "xiao", "崤之战", "前627",
    "秦师东出袭郑而还，晋襄公联姜戎设伏崤山，全歼秦师，俘三帅；秦晋之好决裂。",
    [111.60, 34.60], "崤山（今河南三门峡陕州区东南）", 45, 14,
    {"type": "annihilate", "target": "mengming", "side": "jin"},
    [side("jin", "晋"), side("qin", "秦")],
    [
        army("xianggong", "晋襄公", "jin", "elite", "high", "ambush", None,
             "《左传·僖公三十三年》晋军兵力未载整数，strength 置 null。", 1),
        army("xianzhen2", "先轸", "jin", "elite", "high", "ambush", None,
             "《左传·僖公三十三年》：先轸曰「秦违蹇叔而以贪勤民」，请击之。", 0),
        army("mengming", "孟明视", "qin", "elite", "steady", "retreat", None,
             "《史记·秦本纪》秦军兵力未载整数，strength 置 null。", 2),
        army("xiqiuming", "西乞术", "qin", "regular", "steady", "hold", None,
             "西乞术、白乙丙所部兵力《史记·秦本纪》未载。", 2),
    ],
    [
        {"trigger": {"turn": 3}, "action": "supplyCut", "target": "mengming",
         "reason": "晋与姜戎邀击于崤函之隘，秦师归路被断",
         "srcNote": "《左传·僖公三十三年》：遂发命，遽兴姜戎，败秦师于崤。"},
        {"trigger": {"turn": 10}, "action": "surrender", "target": "mengming",
         "reason": "秦师覆没，三帅被俘",
         "srcNote": "《史记·秦本纪》：虏孟明视、西乞术、白乙丙以归。"},
    ],
    [
        phase("秦师东出", 0, 4, [st("qin", "steady", 2), st("jin", "high", 1)],
              "advance", "秦穆公遣孟明视等袭郑，及滑而还", "《左传·僖公三十三年》"),
        phase("崤隘设伏", 4, 9, [st("jin", "high", 1), st("qin", "steady", 2)],
              "ambush", "晋襄公墨衰绖，联合姜戎伏兵崤山隘道", "《左传·僖公三十三年》"),
        phase("全歼秦师", 9, 14, [st("jin", "high", 0), st("qin", "broken", 3)],
              "annihilate", "秦师不得脱，三帅被俘，全军覆没", "《史记·晋世家》"),
    ],
    [{"book": "左传", "chapter": "僖公三十三年"},
     {"book": "史记", "chapter": "秦本纪"},
     {"book": "史记", "chapter": "晋世家"}],
    "high",
    ["秦晋双方兵力《左传》《史记》均未载整数，strength 全部置 null。",
     "坐标命中地名表 P053 崤山（ctext 地理注释，tier 3）。"]))

CAMPAIGNS.append(cam(
    "guiling", "桂陵之战", "前354",
    "魏庞涓攻赵都邯郸，齐田忌、孙膑率军救赵；孙膑围魏救赵，桂陵邀击魏军。",
    None, "桂陵（今河南长垣西北，地望存说）", 50, 16,
    {"type": "rout", "target": "pangjuan", "side": "qi"},
    [side("qi", "齐"), side("wei", "魏")],
    [
        army("tianji", "田忌", "qi", "elite", "high", "advance", None,
             "《史记·孙子吴起列传》齐军兵力未载整数，strength 置 null。", 1),
        army("sunbin", "孙膑", "qi", "regular", "high", "flank", None,
             "孙膑为军师，居辎车中坐计谋；所部兵力未载。", 0),
        army("pangjuan", "庞涓", "wei", "elite", "steady", "advance", None,
             "《史记·孙子吴起列传》魏军兵力未载整数，strength 置 null。", 1),
    ],
    [
        {"trigger": {"turn": 3}, "action": "setIntent", "target": "tianji",
         "value": "advance", "reason": "孙膑批亢捣虚，直走大梁，解邯郸之围",
         "srcNote": "《史记·孙子吴起列传》：批亢捣虚，形格势禁，则自为解耳。"},
        {"trigger": {"turn": 11}, "action": "rout", "target": "pangjuan",
         "reason": "齐军邀击桂陵，魏军败还",
         "srcNote": "《史记·孙子吴起列传》；《战国策·齐策》。"},
    ],
    [
        phase("魏围邯郸", 0, 5, [st("wei", "steady", 1), st("qi", "high", 1)],
              "advance", "庞涓率魏军攻赵，邯郸告急，赵求救于齐", "《史记·孙子吴起列传》"),
        phase("围魏救赵", 5, 11, [st("qi", "high", 1), st("wei", "wavering", 2)],
              "flank", "齐军直趋大梁，魏军回救，齐师于桂陵设伏", "《战国策·齐策》"),
        phase("桂陵邀击", 11, 16, [st("qi", "high", 0), st("wei", "broken", 2)],
              "rout", "齐军夹击，魏军败退，邯郸之围遂解", "《史记·孙子吴起列传》"),
    ],
    [{"book": "史记", "chapter": "孙子吴起列传"},
     {"book": "战国策", "chapter": "齐策"}],
    "medium",
    ["双方兵力《史记·孙子吴起列传》《战国策·齐策》均未载整数，strength 全部置 null。",
     "桂陵地望有河南长垣、山东菏泽东北诸说，confidence 标 medium。"]))

CAMPAIGNS.append(cam(
    "mling", "马陵之战", "前341",
    "魏庞涓伐韩，齐孙膑减灶示弱，诱魏军深入马陵道；伏弩齐发，庞涓自刎，魏师溃败。",
    None, "马陵（今山东莘县一带，地望存说）", 50, 16,
    {"type": "annihilate", "target": "pangjuan2", "side": "qi"},
    [side("qi", "齐"), side("wei", "魏")],
    [
        army("tianji2", "田忌", "qi", "elite", "high", "advance", None,
             "《史记·孙子吴起列传》齐军兵力未载整数，strength 置 null。", 1),
        army("sunbin2", "孙膑", "qi", "regular", "high", "ambush", None,
             "孙膑减灶诱敌，设伏马陵道；所部兵力未载。", 0),
        army("pangjuan2", "庞涓", "wei", "elite", "wavering", "advance", None,
             "《史记·孙子吴起列传》魏军兵力未载整数，strength 置 null。", 2),
    ],
    [
        {"trigger": {"turn": 4}, "action": "moraleChange", "target": "pangjuan2",
         "value": "wavering", "reason": "齐军灶日减，庞涓以为齐卒亡过半，轻骑追之",
         "srcNote": "《史记·孙子吴起列传》：十日行而灶日削，我固知齐军怯。"},
        {"trigger": {"turn": 12}, "action": "annihilate", "target": "pangjuan2",
         "reason": "马陵道狭，齐军万弩俱发，庞涓自刎，魏师大败",
         "srcNote": "《史记·孙子吴起列传》：庞涓自知智穷兵败，乃自刭。"},
    ],
    [
        phase("魏伐韩", 0, 5, [st("wei", "steady", 1), st("qi", "high", 1)],
              "advance", "庞涓攻韩，齐威王使田忌、孙膑将兵救韩", "《史记·孙子吴起列传》"),
        phase("减灶诱敌", 5, 11, [st("qi", "high", 1), st("wei", "wavering", 2)],
              "ambush", "孙膑逐日减灶，庞涓弃步军轻骑兼程追击", "《史记·孙子吴起列传》"),
        phase("马陵伏弩", 11, 16, [st("qi", "high", 0), st("wei", "broken", 3)],
              "annihilate", "马陵道伏弩齐发，庞涓自刎，太子申被俘，魏师溃", "《史记·孙子吴起列传》"),
    ],
    [{"book": "史记", "chapter": "孙子吴起列传"}],
    "medium",
    ["双方兵力《史记·孙子吴起列传》未载整数，strength 全部置 null。",
     "马陵地望有山东莘县、河南范县诸说，confidence 标 medium。"]))

CAMPAIGNS.append(cam(
    "baideng", "白登之围", "前200",
    "汉高祖击韩王信，乘胜逐北至平城；冒顿纵精骑围高帝于白登七日，陈平厚遗阏氏，围开一角，汉初遂行和亲。",
    None, "白登山（今山西大同东北）", 50, 12,
    {"type": "escape", "target": "modu", "side": "han"},
    [side("han", "汉"), side("xiongnu", "匈奴")],
    [
        army("gaozu", "汉高祖", "han", "regular", "wavering", "hold", None,
             "《史记·高祖本纪》汉军先头步兵未尽到；兵力整数未载，strength 置 null。", 2),
        army("chenping", "陈平", "han", "elite", "steady", "hold", None,
             "《史记·陈丞相世家》：陈平为护军中尉；所部兵力未载。", 1),
        army("modu", "冒顿单于", "xiongnu", "cavalry", "high", "advance", 400000,
             "《史记·匈奴列传》：冒顿纵精兵四十万骑围高帝于白登七日；四十万骑为史书照录口径，古今有异说，不另注实数。", 0),
    ],
    [
        {"trigger": {"turn": 4}, "action": "supplyCut", "target": "gaozu",
         "reason": "七日不得食，汉军中乏粮",
         "srcNote": "《史记·匈奴列传》：高帝七日不得食，士卒不能相救。"},
        {"trigger": {"turn": 10}, "action": "escape", "target": "gaozu",
         "reason": "陈平厚遗阏氏，围开一角，高帝得出白登",
         "srcNote": "《史记·陈丞相世家》：匈奴围以故不开，陈平用其计，围得解。"},
    ],
    [
        phase("北上逐胜", 0, 4, [st("han", "steady", 1), st("xiongnu", "high", 1)],
              "advance", "汉高祖击韩王信，破铜鞮，乘胜逐北至平城", "《史记·高祖本纪》"),
        phase("白登被围", 4, 9, [st("han", "wavering", 3), st("xiongnu", "high", 0)],
              "siegeEngine", "冒顿四十万骑围高帝白登，七日乏食，汉军被困", "《史记·匈奴列传》"),
        phase("奇计解围", 9, 12, [st("han", "wavering", 3), st("xiongnu", "steady", 1)],
              "retreat", "陈平赂阏氏说冒顿，围开一角，汉军得出，汉初行和亲", "《汉书·匈奴传》"),
    ],
    [{"book": "史记", "chapter": "高祖本纪"},
     {"book": "史记", "chapter": "匈奴列传"},
     {"book": "汉书", "chapter": "高帝纪·匈奴传"}],
    "medium",
    ["汉军兵力《史记》未载整数，strength 置 null；匈奴四十万骑照录《史记·匈奴列传》，数字古今有异说。",
     "白登地望在今大同东北，地名表无对应点，center 置 null 待 D3 地名层校位。"]))

CAMPAIGNS.append(cam(
    "yiling", "夷陵之战", "222",
    "刘备倾国东伐孙权，陆逊坚守夷陵、俟其疲敝，火攻连营七百里；蜀军大溃，退入白帝，三国鼎立之势定。",
    None, "夷陵猇亭（今湖北宜昌东南）", 55, 20,
    {"type": "rout", "target": "liubei", "side": "wu"},
    [side("wu", "吴"), side("shu", "蜀")],
    [
        army("luxun", "陆逊", "wu", "elite", "steady", "hold", None,
             "《三国志·吴书·陆逊传》吴军兵力未载整数，strength 置 null。", 1),
        army("liubei", "刘备", "shu", "elite", "steady", "advance", None,
             "《魏书》注引：刘备支党四万人、马二三千匹，为约数；实数整数未载，strength 置 null。", 2),
        army("shuqian", "蜀前锋", "shu", "regular", "wavering", "advance", None,
             "蜀前锋诸营兵力《三国志·蜀书·先主传》未载。", 2),
    ],
    [
        {"trigger": {"turn": 5}, "action": "setIntent", "target": "luxun",
         "value": "hold", "reason": "陆逊令诸军坚守，弃隘口不与战，待蜀师疲敝",
         "srcNote": "《三国志·吴书·陆逊传》：仆虽书生，受命主上，不宜复示怯弱。"},
        {"trigger": {"turn": 13}, "action": "moraleChange", "target": "liubei",
         "value": "wavering", "reason": "蜀兵皆屯山险，水陆俱疲，士气低落",
         "srcNote": "《资治通鉴·魏纪一》：蜀军边际山险，兵疲意沮。"},
        {"trigger": {"turn": 16}, "action": "rout", "target": "liubei",
         "reason": "陆逊火攻，烧蜀营四十余，蜀军大溃，死者万数",
         "srcNote": "《三国志·吴书·陆逊传》：敕各持一把茅，以火攻拔之。"},
    ],
    [
        phase("刘备东伐", 0, 6, [st("shu", "steady", 2), st("wu", "steady", 1)],
              "advance", "刘备率诸军东下，败吴兵于巫峡，进至夷陵猇亭", "《三国志·蜀书·先主传》"),
        phase("陆逊坚壁", 6, 13, [st("wu", "steady", 1), st("shu", "wavering", 2)],
              "hold", "陆逊扼守山地不战，蜀师入险驻军，兵疲意沮", "《三国志·吴书·陆逊传》"),
        phase("火攻连营", 13, 20, [st("wu", "high", 1), st("shu", "broken", 3)],
              "rout", "风放火攻，蜀营俱焚，刘备夜遁白帝，蜀军大溃", "《资治通鉴·魏纪一》"),
    ],
    [{"book": "三国志", "chapter": "蜀书·先主传"},
     {"book": "三国志", "chapter": "吴书·陆逊传"},
     {"book": "资治通鉴", "chapter": "魏纪一"}],
    "medium",
    ["刘备支党四万余、马二三千匹为约数，不入 strength；吴军兵力《三国志》未载整数，双方 strength 置 null。",
     "夷陵猇亭地望在今宜昌东南，地名表无对应点，center 置 null 待校。"]))

CAMPAIGNS.append(cam(
    "suyang", "睢阳保卫战", "757",
    "安史之乱，尹子奇围睢阳；张巡、许远以孤弊之众拒叛军经年，外援不至，城陷殉国，屏蔽江淮财赋之地。",
    [115.65, 34.41], "睢阳（今河南商丘南）", 45, 24,
    {"type": "rout", "target": "yinziqi", "side": "tang"},
    [side("tang", "唐"), side("yan", "燕（安庆绪军）")],
    [
        army("zhangxun", "张巡", "tang", "elite", "high", "hold", None,
             "《旧唐书·张巡传》守军兵力未载整数（初合千余，收散卒千余），strength 置 null。", 2),
        army("xuyuan", "许远", "tang", "regular", "steady", "hold", None,
             "许远城主，所部兵力《新唐书·张巡传》未载。", 2),
        army("yinziqi", "尹子奇", "yan", "regular", "steady", "advance", None,
             "《旧唐书·张巡传》叛军兵力未载整数，strength 置 null。", 1),
    ],
    [
        {"trigger": {"turn": 3}, "action": "supplyCut", "target": "zhangxun",
         "reason": "城中粮尽，士多饿死，犹死守不降",
         "srcNote": "《旧唐书·张巡传》：巡誓众，皆感奋，尽焚逆营。"},
        {"trigger": {"turn": 18}, "action": "moraleChange", "target": "zhangxun",
         "value": "broken", "reason": "外援绝，糗粮竭，军民疲敝不能守",
         "srcNote": "《资治通鉴·唐纪三十五》：睢阳食尽，议弃城东走。"},
        {"trigger": {"turn": 22}, "action": "rout", "target": "yinziqi",
         "reason": "城陷，张巡、许远殉国；叛军亦疲，江淮赖以屏蔽",
         "srcNote": "《新唐书·张巡传》。"},
    ],
    [
        phase("叛军压境", 0, 7, [st("yan", "steady", 1), st("tang", "high", 2)],
              "advance", "尹子奇引大军围睢阳，张巡、许远合兵固守", "《旧唐书·张巡传》"),
        phase("孤城坚守", 7, 18, [st("tang", "wavering", 3), st("yan", "steady", 2)],
              "siegeEngine", "屡挫贼锋，城中粮尽，捕雀掘鼠，援军终不至", "《资治通鉴·唐纪三十五》"),
        phase("城陷殉国", 18, 24, [st("tang", "broken", 3), st("yan", "wavering", 2)],
              "rout", "城陷被执，巡、远殉国；睢阳屏障江淮，贼不得南寇", "《新唐书·张巡传》"),
    ],
    [{"book": "旧唐书", "chapter": "张巡传"},
     {"book": "新唐书", "chapter": "张巡传"},
     {"book": "资治通鉴", "chapter": "唐纪三十五"}],
    "medium",
    ["守军与叛军兵力两《唐书·张巡传》《通鉴》均未载整数，strength 全部置 null。",
     "坐标命中地名表 P006 商丘（别名睢阳，CHGIS/谭其骧口径，medium）。"]))

CAMPAIGNS.append(cam(
    "hulao", "虎牢之战", "621",
    "李世民围王世充于洛阳，窦建德悉众来援；李世民据虎牢（武牢）阻援军，夏师溃败，建德被擒，郑亦降。",
    [113.10, 34.80], "虎牢（武牢，今河南荥阳汜水镇）", 50, 20,
    {"type": "rout", "target": "doujiande", "side": "tang"},
    [side("tang", "唐"), side("xia", "夏（窦建德）"), side("zheng", "郑（王世充）")],
    [
        army("lishimin", "李世民", "tang", "elite", "high", "hold", None,
             "《旧唐书·太宗本纪》唐军兵力未载整数，strength 置 null。", 1),
        army("doujiande", "窦建德", "xia", "regular", "steady", "advance", None,
             "《旧唐书·窦建德传》：建德将兵十余万（约数）；实数整数未载，strength 置 null。", 1),
        army("wangshichong", "王世充", "zheng", "regular", "wavering", "hold", None,
             "郑军困守洛阳，兵力《旧唐书·太宗本纪》未载。", 2),
    ],
    [
        {"trigger": {"turn": 4}, "action": "setIntent", "target": "lishimin",
         "value": "hold", "reason": "李世民先据武牢，据险阻夏军，使其不得西上",
         "srcNote": "《资治通鉴·唐纪五》：世民先据武牢以待建德。"},
        {"trigger": {"turn": 14}, "action": "rout", "target": "doujiande",
         "reason": "唐军渡水冲阵，夏师溃，建德中槊被擒",
         "srcNote": "《旧唐书·太宗本纪》。"},
        {"trigger": {"turn": 18}, "action": "surrender", "target": "wangshichong",
         "reason": "建德被擒，王世充孤城无援，出降",
         "srcNote": "《资治通鉴·唐纪五》。"},
    ],
    [
        phase("围困洛阳", 0, 6, [st("tang", "high", 1), st("zheng", "wavering", 2)],
              "siegeEngine", "李世民东征王世充，合围洛阳宫城", "《旧唐书·太宗本纪》"),
        phase("虎牢阻援", 6, 14, [st("tang", "high", 1), st("xia", "steady", 2)],
              "hold", "窦建德十余万西进，李世民据武牢天险对峙", "《资治通鉴·唐纪五》"),
        phase("夏师溃败", 14, 20, [st("tang", "high", 0), st("xia", "broken", 2)],
              "rout", "唐军乘势冲阵，建德被擒，王世充出降，河北河南悉定", "《旧唐书·窦建德传》"),
    ],
    [{"book": "旧唐书", "chapter": "太宗本纪"},
     {"book": "资治通鉴", "chapter": "唐纪五"}],
    "medium",
    ["窦建德众十余万为约数，不入 strength；唐、郑兵力未载整数，strength 全部置 null。",
     "坐标命中地名表 P055 虎牢（ctext 地理注释，tier 3）。"],
    diplomacy=[
        {"a": "tang", "b": "xia", "relation": "hostile"},
        {"a": "tang", "b": "zheng", "relation": "hostile"},
    ]))

CAMPAIGNS.append(cam(
    "xiangyang", "襄阳保卫战", "1267",
    "元军阿术、刘整围襄阳，吕文焕坚守数年；汉水粮道被断，外援不至，咸淳九年城陷降元。",
    [112.12, 32.01], "襄阳（今湖北襄阳）", 50, 28,
    {"type": "rout", "target": "lvwenhuan", "side": "yuan"},
    [side("song", "宋"), side("yuan", "元")],
    [
        army("lvwenhuan", "吕文焕", "song", "elite", "steady", "hold", None,
             "《宋史·吕文焕传》守军兵力未载整数，strength 置 null。", 2),
        army("ashu", "阿术", "yuan", "regular", "steady", "siege", None,
             "《元史·阿术传》元军兵力未载整数，strength 置 null。", 1),
        army("liuzheng", "刘整", "yuan", "regular", "steady", "hold", None,
             "刘整建言筑城困襄；所部兵力《元史》未载。", 1),
    ],
    [
        {"trigger": {"turn": 6}, "action": "supplyCut", "target": "lvwenhuan",
         "reason": "元军筑堡断汉水粮道，城中援绝",
         "srcNote": "《元史·阿术传》：筑长围以困襄阳。"},
        {"trigger": {"turn": 20}, "action": "moraleChange", "target": "lvwenhuan",
         "value": "wavering", "reason": "久守无援，军民艰困，士气渐沮",
         "srcNote": "《宋史·吕文焕传》。"},
        {"trigger": {"turn": 26}, "action": "surrender", "target": "lvwenhuan",
         "reason": "樊城陷，襄阳孤绝，吕文焕以城降",
         "srcNote": "《续资治通鉴·宋纪》。"},
    ],
    [
        phase("元军筑围", 0, 9, [st("yuan", "steady", 1), st("song", "steady", 2)],
              "siegeEngine", "阿术、刘整围襄阳，筑城垒、断江道，长期围困", "《元史·阿术传》"),
        phase("久守援绝", 9, 20, [st("song", "wavering", 3), st("yuan", "steady", 2)],
              "hold", "吕文焕率军民坚守，汉水粮道被断，援兵数战不达", "《宋史·吕文焕传》"),
        phase("城陷出降", 20, 28, [st("song", "broken", 3), st("yuan", "steady", 1)],
              "rout", "樊城先陷，襄阳孤立，文焕降元，襄樊防线瓦解", "《续资治通鉴·宋纪》"),
    ],
    [{"book": "宋史", "chapter": "吕文焕传"},
     {"book": "元史", "chapter": "阿术传"}],
    "medium",
    ["宋元双方兵力《宋史》《元史》均未载整数，strength 全部置 null。",
     "坐标命中地名表 P065 襄阳（CHGIS/谭其骧口径，medium）。"]))

CAMPAIGNS.append(cam(
    "yancheng", "郾城大捷", "1140",
    "完颜兀术（宗弼）率精骑突郾城，岳飞遣将挽麻扎刀、大斧入阵，破铁浮屠、拐子马，金军败退。",
    None, "郾城（今河南漯河郾城区）", 40, 12,
    {"type": "rout", "target": "wuzhu", "side": "song"},
    [side("song", "宋"), side("jin", "金")],
    [
        army("yuefei", "岳飞", "song", "elite", "high", "advance", None,
             "《宋史·岳飞传》岳家军兵力未载整数，strength 置 null。", 1),
        army("wuzhu", "完颜兀术", "jin", "cavalry", "steady", "advance", None,
             "《金史·完颜宗弼传》金军兵力未载整数，strength 置 null。", 1),
    ],
    [
        {"trigger": {"turn": 3}, "action": "moraleChange", "target": "wuzhu",
         "value": "wavering", "reason": "岳家军步骑入阵，斫马足，破铁浮屠",
         "srcNote": "《宋史·岳飞传》：将士各持麻扎刀、大斧，入阵斫马足。"},
        {"trigger": {"turn": 9}, "action": "rout", "target": "wuzhu",
         "reason": "拐子马溃，兀术引金军退屯临颍",
         "srcNote": "《宋史·岳飞传》：兀术遁去。"},
    ],
    [
        phase("金骑突郾", 0, 4, [st("jin", "steady", 1), st("song", "high", 1)],
              "advance", "完颜兀术合精兵万余，直趋郾城", "《宋史·岳飞传》"),
        phase("步骑破阵", 4, 9, [st("song", "high", 1), st("jin", "wavering", 2)],
              "flank", "岳家军持长刀大斧斫击马足，铁浮屠、拐子马俱溃", "《宋史·岳飞传》"),
        phase("金军败退", 9, 12, [st("song", "high", 0), st("jin", "broken", 2)],
              "rout", "兀术败走，郾城捷奏闻于朝", "《金史·完颜宗弼传》"),
    ],
    [{"book": "宋史", "chapter": "岳飞传"},
     {"book": "金史", "chapter": "完颜宗弼传"}],
    "medium",
    ["宋金双方兵力《宋史·岳飞传》《金史·宗弼传》均未载整数，strength 全部置 null。",
     "郾城地名表无对应点，center 置 null 待 D3 地名层校位。"]))

CAMPAIGNS.append(cam(
    "caishi", "采石之战", "1161",
    "完颜亮大举南征，虞允文至采石犒师，督海鳅舟师冲敌阵，火箭焚金舟；金军败退，完颜亮旋为部下所杀。",
    [118.48, 30.70], "采石矶（今安徽马鞍山西南）", 35, 10,
    {"type": "rout", "target": "wanyanliang", "side": "song"},
    [side("song", "宋"), side("jin", "金")],
    [
        army("yuyunwen", "虞允文", "song", "regular", "high", "hold", None,
             "《宋史·虞允文传》宋军舟师兵力未载整数，strength 置 null。", 1),
        army("wanyanliang", "完颜亮", "jin", "regular", "steady", "advance", None,
             "《金史·海陵纪》金军兵力未载整数，strength 置 null。", 1),
    ],
    [
        {"trigger": {"turn": 4}, "action": "setIntent", "target": "yuyunwen",
         "value": "advance", "reason": "海鳅船冲击金舟，两岸火箭焚敌船",
         "srcNote": "《宋史·虞允文传》：舟中将士皆殊死战，敌舟多焚。"},
        {"trigger": {"turn": 8}, "action": "moraleChange", "target": "wanyanliang",
         "value": "broken", "reason": "金军内讧，完颜亮被弑于瓜洲",
         "srcNote": "《金史·海陵纪》。"},
    ],
    [
        phase("金主临江", 0, 4, [st("jin", "steady", 1), st("song", "high", 1)],
              "advance", "完颜亮抵长江北岸，遣舟渡江，谋取江南", "《金史·海陵纪》"),
        phase("犒师整军", 4, 7, [st("song", "high", 1), st("jin", "steady", 1)],
              "hold", "虞允文赴采石犒师，整编溃卒，主持江防", "《宋史·虞允文传》"),
        phase("海鳅冲阵", 7, 10, [st("song", "high", 0), st("jin", "broken", 2)],
              "rout", "宋军舟师冲阵焚船，金军败退，亮旋被部下所杀", "《宋史·虞允文传》"),
    ],
    [{"book": "宋史", "chapter": "虞允文传"},
     {"book": "金史", "chapter": "海陵纪"}],
    "medium",
    ["宋金双方兵力《宋史·虞允文传》《金史·海陵纪》均未载整数，strength 全部置 null。",
     "坐标命中地名表 P106 采石矶（ctext 地理注释，tier 3）。"]))

# ---------------------------------------------------------------------------
# 二、新补中国战役 6 场（伊阙、井陉、潍水、漠北、街亭、玉壁）
# ---------------------------------------------------------------------------

CAMPAIGNS.append(cam(
    "yique", "伊阙之战", "前293",
    "秦白起击韩魏联军于伊阙，各个击破，斩首二十四万，虏联军将公孙喜，拔五城，东向以临三晋。",
    None, "伊阙（今河南洛阳南龙门）", 50, 16,
    {"type": "annihilate", "target": "gongsunxi", "side": "qin"},
    [side("qin", "秦"), side("hanwei", "韩魏")],
    [
        army("baiqi", "白起", "qin", "elite", "high", "advance", None,
             "《史记·白起王翦列传》秦军兵力未载整数，strength 置 null。", 0),
        army("gongsunxi", "公孙喜", "hanwei", "elite", "steady", "hold", None,
             "《史记·白起王翦列传》韩魏联军兵力未载整数，strength 置 null。", 1),
        army("hanlian", "韩魏联军", "hanwei", "regular", "wavering", "flank", None,
             "联军各部《史记》未载兵数；伊阙山险，阵势分散。", 2),
    ],
    [
        {"trigger": {"turn": 5}, "action": "setIntent", "target": "baiqi",
         "value": "flank", "reason": "白起以偏师缀韩，主力绕击魏军",
         "srcNote": "《史记·白起王翦列传》：大破魏师，走犀武，虏公孙喜。"},
        {"trigger": {"turn": 12}, "action": "annihilate", "target": "gongsunxi",
         "reason": "联军溃，斩首二十四万（战果计数，非兵力实数）",
         "srcNote": "《史记·白起王翦列传》：斩首二十四万，虏其将公孙喜，拔五城。"},
    ],
    [
        phase("联军据险", 0, 5, [st("hanwei", "steady", 1), st("qin", "high", 1)],
              "hold", "韩魏联军守伊阙山隘，阵势相连以拒秦师", "《史记·白起王翦列传》"),
        phase("各个击破", 5, 12, [st("qin", "high", 1), st("hanwei", "wavering", 2)],
              "flank", "白起分兵牵制，先击魏师，次溃韩阵", "《史记·白起王翦列传》"),
        phase("斩首克城", 12, 16, [st("qin", "high", 0), st("hanwei", "broken", 3)],
              "annihilate", "联军覆灭，公孙喜被虏，秦拔五城，伊阙战后东境大开", "《史记·白起王翦列传》"),
    ],
    [{"book": "史记", "chapter": "白起王翦列传"}],
    "medium",
    ["斩首二十四万为战果计数，不入 strength；秦与联军兵力《史记》未载整数，strength 全部置 null。",
     "伊阙即今洛阳龙门，地名表无对应点，center 置 null 待校。"]))

CAMPAIGNS.append(cam(
    "jingxing", "井陉之战", "前204",
    "韩信、张耳将兵数万东下井陉击赵；背水陈兵，遣轻骑拔赵壁旗鼓，赵军无所归，遂破赵斩陈馀。",
    None, "井陉口（今河北井陉县北）", 50, 16,
    {"type": "rout", "target": "chenyu", "side": "han"},
    [side("han", "汉"), side("zhao", "赵")],
    [
        army("hanxin", "韩信", "han", "elite", "high", "advance", None,
             "《史记·淮阴侯列传》：信与张耳以兵数万（约数）；实数整数未载，strength 置 null。", 1),
        army("zhanger2", "张耳", "han", "regular", "steady", "hold", None,
             "张耳所部兵力《史记·淮阴侯列传》未载。", 1),
        army("chenyu", "陈馀", "zhao", "elite", "steady", "hold", None,
             "《史记·淮阴侯列传》赵军号二十万（号称）；实数未载，strength 置 null。", 1),
    ],
    [
        {"trigger": {"turn": 3}, "action": "setIntent", "target": "hanxin",
         "value": "advance", "reason": "背水列阵，置军死地，引赵军空壁逐利",
         "srcNote": "《史记·淮阴侯列传》：信乃使万人先行，出，背水陈。"},
        {"trigger": {"turn": 10}, "action": "flank", "target": "chenyu",
         "reason": "轻骑驰入赵壁，拔赵帜立汉赤帜",
         "srcNote": "《史记·淮阴侯列传》：伏兵起，夺其壁，拔赵帜，立汉赤帜。"},
        {"trigger": {"turn": 13}, "action": "rout", "target": "chenyu",
         "reason": "赵军反顾失壁，大乱奔溃，陈馀被杀泜水",
         "srcNote": "《史记·淮阴侯列传》：斩陈馀泜水上。"},
    ],
    [
        phase("东下井陉", 0, 5, [st("han", "steady", 1), st("zhao", "steady", 1)],
              "advance", "韩信、张耳数万众出井陉口伐赵，陈馀聚兵阻隘", "《史记·淮阴侯列传》"),
        phase("背水陈兵", 5, 10, [st("han", "high", 1), st("zhao", "wavering", 2)],
              "hold", "汉军背水列阵，赵军空壁来攻，汉军殊死战", "《史记·淮阴侯列传》"),
        phase("拔壁破赵", 10, 16, [st("han", "high", 0), st("zhao", "broken", 2)],
              "rout", "伏骑夺壁易帜，赵军无路可归，溃败，陈馀被斩，赵地平", "《史记·淮阴侯列传》"),
    ],
    [{"book": "史记", "chapter": "淮阴侯列传"}],
    "medium",
    ["汉军数万、赵号二十万皆约数/号称，不入 strength；双方实数整数未载，strength 置 null。"]))

CAMPAIGNS.append(cam(
    "weishui", "潍水之战", "前203",
    "韩信击齐，楚将龙且率军号二十万救齐；韩信夜壅潍水沙囊，半渡佯退，决水冲阵，斩龙且，平齐地。",
    None, "潍水（今山东潍河，诸城—高密间，地望存说）", 50, 16,
    {"type": "annihilate", "target": "longju", "side": "han"},
    [side("han", "汉"), side("qichu", "齐楚")],
    [
        army("hanxin2", "韩信", "han", "elite", "high", "advance", None,
             "《史记·淮阴侯列传》汉军兵力未载整数，strength 置 null。", 1),
        army("longju", "龙且", "qichu", "elite", "steady", "advance", None,
             "《史记·淮阴侯列传》：龙且军号二十万（号称）；实数未载，strength 置 null。", 1),
        army("tianguang", "齐王田广", "qichu", "regular", "wavering", "hold", None,
             "齐军所部兵力《史记·淮阴侯列传》未载。", 2),
    ],
    [
        {"trigger": {"turn": 4}, "action": "setIntent", "target": "hanxin2",
         "value": "retreat", "reason": "韩信上游壅沙囊，半渡佯败诱楚",
         "srcNote": "《史记·淮阴侯列传》：夜令人为万余囊，满盛沙，壅水上流。"},
        {"trigger": {"turn": 11}, "action": "supplyCut", "target": "longju",
         "reason": "决囊放水，潍水冲断楚齐军阵",
         "srcNote": "《史记·淮阴侯列传》：决壅囊，水大至，龙且军半不得渡。"},
        {"trigger": {"turn": 13}, "action": "annihilate", "target": "longju",
         "reason": "汉军击斩龙且，齐楚联军溃，齐王广被虏",
         "srcNote": "《史记·淮阴侯列传》：杀龙且于潍水上，虏齐王广。"},
    ],
    [
        phase("楚齐救齐", 0, 5, [st("qichu", "steady", 1), st("han", "high", 1)],
              "advance", "韩信平齐，龙且号二十万军救齐，夹潍水而阵", "《史记·淮阴侯列传》"),
        phase("壅水诱敌", 5, 11, [st("han", "high", 1), st("qichu", "wavering", 2)],
              "ambush", "沙囊壅河，汉军半渡佯退，龙且轻进追击", "《史记·淮阴侯列传》"),
        phase("决水斩将", 11, 16, [st("han", "high", 0), st("qichu", "broken", 3)],
              "annihilate", "决水冲阵，楚师半溃，韩信斩龙且、虏田广，齐地悉平", "《史记·淮阴侯列传》"),
    ],
    [{"book": "史记", "chapter": "淮阴侯列传"}],
    "medium",
    ["龙且号二十万为号称，不入 strength；汉与齐楚联军实数未载，strength 全部置 null。"],
    ))

CAMPAIGNS.append(cam(
    "mobei", "漠北之战", "前119",
    "卫青、霍去病各将五万骑出塞，纵深北击匈奴；单于遁走，封狼居胥，漠南无王庭。",
    None, "漠北（今蒙古高原杭爱山—肯特山一带，概位）", 60, 24,
    {"type": "rout", "target": "chanyu", "side": "han"},
    [side("han", "汉"), side("xiongnu", "匈奴")],
    [
        army("weiqing", "卫青", "han", "elite", "high", "advance", 50000,
             "《史记·卫将军骠骑列传》：大将军青将五万骑；步兵转者踵军数十万（步兵数十万为约数）。", 1),
        army("huoqubing", "霍去病", "han", "elite", "high", "flank", 50000,
             "《史记·卫将军骠骑列传》：骠骑将军去病亦将五万骑；敢力战深入之士皆属焉。", 0),
        army("chanyu", "伊稚斜单于", "xiongnu", "cavalry", "steady", "hold", None,
             "《史记·卫将军骠骑列传》匈奴兵力未载整数，strength 置 null。", 1),
    ],
    [
        {"trigger": {"turn": 6}, "action": "flank", "target": "chanyu",
         "reason": "霍去病出代郡，深入二千余里，横绝大漠击匈奴左部",
         "srcNote": "《史记·卫将军骠骑列传》：封狼居胥，禅于姑衍。"},
        {"trigger": {"turn": 16}, "action": "rout", "target": "chanyu",
         "reason": "卫青以武刚车自环为营，纵骑击走单于",
         "srcNote": "《史记·卫将军骠骑列传》：单于遂乘六骡，冒汉围西北遁走。"},
    ],
    [
        phase("双道出塞", 0, 8, [st("han", "high", 1), st("xiongnu", "steady", 1)],
              "advance", "卫青、霍去病各将五万骑分道出塞，步兵转者踵军数十万", "《史记·卫将军骠骑列传》"),
        phase("深入漠北", 8, 16, [st("han", "high", 1), st("xiongnu", "wavering", 2)],
              "flank", "汉军横绝大漠，直击单于庭与左贤王部", "《汉书·武帝纪》"),
        phase("封狼居胥", 16, 24, [st("han", "high", 0), st("xiongnu", "broken", 2)],
              "rout", "单于遁走，霍去病封狼居胥，漠南无王庭", "《史记·卫将军骠骑列传》"),
    ],
    [{"book": "史记", "chapter": "卫将军骠骑列传"},
     {"book": "汉书", "chapter": "武帝纪"}],
    "medium",
    ["汉军五万骑为《史记》明载；步兵数十万为约数，不入 strength；匈奴兵力未载，strength 置 null。",
     "漠北战场跨今蒙古高原，center 为概位，地名表无对应点，待世界地名层校位。"]))

CAMPAIGNS.append(cam(
    "jieting", "街亭之战", "228",
    "诸葛亮首次北伐，马谡督诸军守街亭；谡违节度舍水上山，张郃绝其汲道，蜀军大败，北伐受挫。",
    None, "街亭（今甘肃秦安东北/庄浪东南，地望存说）", 40, 12,
    {"type": "rout", "target": "masu", "side": "wei"},
    [side("shu", "蜀"), side("wei", "魏")],
    [
        army("masu", "马谡", "shu", "regular", "wavering", "hold", None,
             "《三国志·蜀书·马谡传》蜀军兵力未载整数，strength 置 null。", 2),
        army("wangping", "王平", "shu", "regular", "steady", "hold", None,
             "《三国志·蜀书·王平传》载平率所部千人鸣鼓自持；本部番号与总兵力未载，strength 置 null。", 1),
        army("zhanghe", "张郃", "wei", "elite", "high", "advance", None,
             "《三国志·魏书·张郃传》魏军兵力未载整数，strength 置 null。", 1),
    ],
    [
        {"trigger": {"turn": 3}, "action": "moraleChange", "target": "masu",
         "value": "wavering", "reason": "舍水上山，不下据城，汲道被绝",
         "srcNote": "《三国志·蜀书·马谡传》：谡舍水上山，举措烦扰。"},
        {"trigger": {"turn": 8}, "action": "rout", "target": "masu",
         "reason": "张郃绝其水道，蜀军渴溃，众星散归",
         "srcNote": "《三国志·魏书·张郃传》：绝其汲道，击，大破之。"},
    ],
    [
        phase("北伐出祁", 0, 4, [st("shu", "steady", 1), st("wei", "high", 1)],
              "advance", "诸葛亮扬声出斜谷，军祁山，关中响震", "《三国志·蜀书·马谡传》"),
        phase("山上舍水", 4, 8, [st("shu", "wavering", 2), st("wei", "high", 1)],
              "hold", "马谡违亮节度，上山据守，王平屡谏不从", "《三国志·蜀书·王平传》"),
        phase("汲道被绝", 8, 12, [st("shu", "broken", 3), st("wei", "high", 1)],
              "rout", "张郃断水击蜀，蜀军渴溃，谡败归，诸葛亮拔西县还汉中", "《三国志·魏书·张郃传》"),
    ],
    [{"book": "三国志", "chapter": "蜀书·马谡传"},
     {"book": "三国志", "chapter": "蜀书·王平传"},
     {"book": "三国志", "chapter": "魏书·张郃传"}],
    "medium",
    ["蜀魏双方兵力《三国志》未载整数，strength 全部置 null。",
     "街亭地望有秦安东北、庄浪东南诸说，地名表无对应点，center 置 null 待校。"]))

CAMPAIGNS.append(cam(
    "yubi", "玉壁之战", "546",
    "东魏高欢大举攻玉壁，韦孝宽守御有方；东魏苦战五十日，死伤惨重，解围班师，玉壁遂为西魏东屏。",
    None, "玉壁（今山西稷山西南玉壁村）", 45, 22,
    {"type": "rout", "target": "gaohuan", "side": "xiwei"},
    [side("xiwei", "西魏"), side("dongwei", "东魏")],
    [
        army("weixiaokuan", "韦孝宽", "xiwei", "elite", "high", "hold", None,
             "《北史·韦孝宽传》守军兵力未载整数，strength 置 null。", 1),
        army("gaohuan", "高欢", "dongwei", "regular", "steady", "siege", None,
             "《资治通鉴·梁纪十三》：高欢连营四十里；兵力整数未载，strength 置 null。", 2),
    ],
    [
        {"trigger": {"turn": 5}, "action": "setIntent", "target": "weixiaokuan",
         "value": "hold", "reason": "城上守御随方拒解，攻具屡穷",
         "srcNote": "《北史·韦孝宽传》：孝宽随机拒之，欢计无所施。"},
        {"trigger": {"turn": 16}, "action": "moraleChange", "target": "gaohuan",
         "value": "wavering", "reason": "东魏士卒死伤十四五，久攻不下",
         "srcNote": "《资治通鉴·梁纪十三》：魏士卒死者什四五。"},
        {"trigger": {"turn": 20}, "action": "retreat", "target": "gaohuan",
         "reason": "高欢智力俱困，发病解围，班师东归",
         "srcNote": "《北史·韦孝宽传》。"},
    ],
    [
        phase("东魏连营", 0, 6, [st("dongwei", "steady", 2), st("xiwei", "high", 1)],
              "siegeEngine", "高欢倾山东之众攻玉壁，连营数十里合围", "《资治通鉴·梁纪十三》"),
        phase("守御拒攻", 6, 16, [st("xiwei", "high", 1), st("dongwei", "wavering", 2)],
              "hold", "韦孝宽守险拒战，城攻具尽而守御有余", "《北史·韦孝宽传》"),
        phase("解围班师", 16, 22, [st("xiwei", "high", 0), st("dongwei", "broken", 3)],
              "retreat", "东魏死伤惨重，高欢发病退军，玉壁屏障西魏", "《资治通鉴·梁纪十三》"),
    ],
    [{"book": "北史", "chapter": "韦孝宽传"},
     {"book": "资治通鉴", "chapter": "梁纪十三"}],
    "medium",
    ["双方兵力《北史》《通鉴》未载整数；连营四十里为营垒规模，不入 strength，strength 置 null。",
     "玉壁地名表无对应点，center 置 null 待 D3 地名层校位。"]))

# ---------------------------------------------------------------------------
# 三、世界战役 6 场（公版古典史著；兵力未载可靠整数者 strength 置 null）
# ---------------------------------------------------------------------------

CAMPAIGNS.append(cam(
    "marathon", "马拉松战役", "前490",
    "波斯大流士渡海西侵，雅典重装步兵直扑波斯营，以少胜多；斐力庇第斯奔归报捷，马拉松道由此得名。",
    [23.97, 38.15], "马拉松平原（希腊雅典东北）", 40, 12,
    {"type": "rout", "target": "datis", "side": "athens"},
    [side("athens", "雅典"), side("persia", "波斯")],
    [
        army("miltiades", "米太亚德", "athens", "elite", "high", "advance", None,
             "希罗多德《历史》卷六未载雅典军精确整数（普拉提亚援军来会），strength 置 null。", 1),
        army("datis", "达提斯", "persia", "regular", "steady", "hold", None,
             "希罗多德《历史》卷六波斯军兵力未载可靠整数，strength 置 null。", 1),
    ],
    [
        {"trigger": {"turn": 3}, "action": "setIntent", "target": "miltiades",
         "value": "advance", "reason": "雅典军快步直迫波斯营，两翼展开",
         "srcNote": "希罗多德《历史》卷六：雅典人奔趋敌营。"},
        {"trigger": {"turn": 9}, "action": "rout", "target": "datis",
         "reason": "波斯阵乱，上船遁走，雅典胜",
         "srcNote": "希罗多德《历史》卷六。"},
    ],
    [
        phase("波斯登陆", 0, 4, [st("persia", "steady", 1), st("athens", "high", 1)],
              "advance", "达提斯、阿尔塔费尼斯率波斯舰师抵马拉松湾", "希罗多德《历史》卷六"),
        phase("重步突击", 4, 9, [st("athens", "high", 1), st("persia", "wavering", 2)],
              "advance", "雅典重装步兵跑步冲阵，两翼包抄波斯中军", "希罗多德《历史》卷六"),
        phase("波斯遁走", 9, 12, [st("athens", "high", 0), st("persia", "broken", 2)],
              "rout", "波斯军溃走登船，雅典胜绩传报城邦", "希罗多德《历史》卷六"),
    ],
    [{"book": "希罗多德《历史》", "chapter": "卷六"}],
    "medium",
    ["双方兵力希罗多德未载可靠整数，strength 置 null；坐标为公开地理事实概位，待世界地名层复核。"],
    dir_="world"))

CAMPAIGNS.append(cam(
    "thermopylae", "温泉关战役", "前480",
    "列奥尼达率希腊联军扼守温泉关小道；薛西斯大军连日强攻，叛徒引道迂回，三百斯巴达人力战战死。",
    [22.53, 38.79], "温泉关（希腊马利亚湾沿岸）", 40, 12,
    {"type": "rout", "target": "xerxes", "side": "greece"},
    [side("greece", "希腊"), side("persia", "波斯")],
    [
        army("leonidas", "列奥尼达", "greece", "elite", "high", "hold", None,
             "希罗多德《历史》卷七：斯巴达人三百（希腊联军总数约七千为叙述口径）；strength 置 null。", 1),
        army("xerxes", "薛西斯", "persia", "regular", "high", "advance", None,
             "希罗多德《历史》卷七波斯大军数字诸说不一，未录可靠整数，strength 置 null。", 1),
    ],
    [
        {"trigger": {"turn": 3}, "action": "setIntent", "target": "leonidas",
         "value": "hold", "reason": "扼守山道窄口，阻波斯大军连日进攻",
         "srcNote": "希罗多德《历史》卷七：退守窄道，奋勇拒敌。"},
        {"trigger": {"turn": 9}, "action": "moraleChange", "target": "leonidas",
         "value": "broken", "reason": "叛徒厄菲阿尔特引波斯军迂回后山，腹背受敌",
         "srcNote": "希罗多德《历史》卷七。"},
    ],
    [
        phase("扼守隘道", 0, 4, [st("greece", "high", 1), st("persia", "high", 1)],
              "hold", "希腊联军据温泉关窄道，拒薛西斯大军", "希罗多德《历史》卷七"),
        phase("连日强攻", 4, 9, [st("greece", "steady", 2), st("persia", "wavering", 2)],
              "hold", "波斯精锐迭攻不克，联军坚守山口", "希罗多德《历史》卷七"),
        phase("腹背战死", 9, 12, [st("greece", "broken", 3), st("persia", "high", 1)],
              "rout", "迂回后山得手，列奥尼达与三百斯巴达人力战阵亡", "希罗多德《历史》卷七"),
    ],
    [{"book": "希罗多德《历史》", "chapter": "卷七"}],
    "medium",
    ["三百斯巴达人为《历史》明载；联军总数与波斯兵力数字诸说不一，strength 置 null。"],
    dir_="world"))

CAMPAIGNS.append(cam(
    "salamis", "萨拉米斯海战", "前480",
    "地米斯托克利诱波斯舰队入萨拉米斯狭湾，希腊三列桨战舰冲撞包抄；波斯舟师展不开，大败而退。",
    [23.50, 37.95], "萨拉米斯岛（希腊雅典西南海湾）", 40, 12,
    {"type": "rout", "target": "artemisia", "side": "greece"},
    [side("greece", "希腊"), side("persia", "波斯")],
    [
        army("themistocles", "地米斯托克利", "greece", "elite", "high", "advance", None,
             "希罗多德《历史》卷八：希腊舰三百七十八艘（舰船数，非兵力）；兵力未载整数，strength 置 null。", 1),
        army("artemisia", "阿尔特米西亚", "persia", "regular", "steady", "hold", None,
             "希罗多德《历史》卷八波斯舰队规模诸说不一，strength 置 null。", 1),
    ],
    [
        {"trigger": {"turn": 3}, "action": "setIntent", "target": "themistocles",
         "value": "advance", "reason": "诱波斯舰入狭湾，希腊舰队两翼包抄冲撞",
         "srcNote": "希罗多德《历史》卷八：波斯舟师壅塞海湾，不得回转。"},
        {"trigger": {"turn": 9}, "action": "rout", "target": "artemisia",
         "reason": "波斯舰队溃散，退往海勒斯滂",
         "srcNote": "希罗多德《历史》卷八。"},
    ],
    [
        phase("舰队集结", 0, 4, [st("persia", "high", 1), st("greece", "high", 1)],
              "hold", "希腊舰队集于萨拉米斯湾，波斯舰师封锁海峡", "希罗多德《历史》卷八"),
        phase("狭湾诱敌", 4, 9, [st("greece", "high", 1), st("persia", "wavering", 2)],
              "advance", "地米斯托克利设计诱敌，波斯巨舰挤入窄湾无法展开", "希罗多德《历史》卷八"),
        phase("冲撞破阵", 9, 12, [st("greece", "high", 0), st("persia", "broken", 2)],
              "rout", "希腊战舰冲撞包抄，波斯舟师败走，海上战局逆转", "希罗多德《历史》卷八"),
    ],
    [{"book": "希罗多德《历史》", "chapter": "卷八"}],
    "medium",
    ["舰船数非兵力；双方兵员《历史》未载整数，strength 置 null。"],
    dir_="world"))

CAMPAIGNS.append(cam(
    "gaugamela", "高加米拉会战", "前331",
    "亚历山大率马其顿联军东进，与大流士三世波斯军决战于高加米拉；马其顿骑兵楔入中军，大流士溃走，波斯帝国东境瓦解。",
    [43.43, 35.50], "高加米拉（今伊拉克摩苏尔以东）", 45, 14,
    {"type": "rout", "target": "darius", "side": "macedon"},
    [side("macedon", "马其顿"), side("persia", "波斯")],
    [
        army("alexander", "亚历山大", "macedon", "elite", "high", "advance", None,
             "阿里安《亚历山大远征记》卷三马其顿军约四万七千（步骑合计，现代整理口径）；strength 置 null。", 1),
        army("darius", "大流士三世", "persia", "regular", "steady", "hold", None,
             "阿里安记波斯军数字夸张诸说，未录可靠整数，strength 置 null。", 1),
    ],
    [
        {"trigger": {"turn": 4}, "action": "flank", "target": "darius",
         "reason": " Companion 骑兵楔入波斯中军，直取大流士王车",
         "srcNote": "阿里安《亚历山大远征记》卷三。"},
        {"trigger": {"turn": 10}, "action": "rout", "target": "darius",
         "reason": "波斯中军溃，大流士遁走，马其顿军胜",
         "srcNote": "阿里安《亚历山大远征记》卷三。"},
    ],
    [
        phase("两军对阵", 0, 5, [st("persia", "steady", 1), st("macedon", "high", 1)],
              "hold", "波斯军列阵高加米拉平原，马其顿联军横队迎敌", "阿里安《亚历山大远征记》卷三"),
        phase("骑兵楔入", 5, 10, [st("macedon", "high", 1), st("persia", "wavering", 2)],
              "flank", "亚历山大率 Companion 骑兵突击波斯中军接合部", "阿里安《亚历山大远征记》卷三"),
        phase("大流士溃走", 10, 14, [st("macedon", "high", 0), st("persia", "broken", 2)],
              "rout", "波斯大阵崩溃，大流士遁逃，两河流域入马其顿版图", "阿里安《亚历山大远征记》卷三"),
    ],
    [{"book": "阿里安《亚历山大远征记》", "chapter": "卷三"}],
    "medium",
    ["马其顿四万七千为现代整理口径，波斯兵力诸说夸张；未录单一整数，strength 置 null。"],
    dir_="world"))

CAMPAIGNS.append(cam(
    "zama", "扎马会战", "前202",
    "大西庇阿率罗马军与汉尼拔迦太基军战于扎马；罗马联军两翼包抄，迦太基军溃败，第二次布匿战争告终。",
    [9.30, 36.15], "扎马（今突尼斯北部迦太基附近）", 40, 12,
    {"type": "rout", "target": "hannibal", "side": "rome"},
    [side("rome", "罗马"), side("carthage", "迦太基")],
    [
        army("scipio", "大西庇阿", "rome", "elite", "high", "advance", None,
             "波利比乌斯《通史》卷十五、李维《罗马史》卷三十未载双方可靠兵员整数，strength 置 null。", 1),
        army("hannibal", "汉尼拔", "carthage", "elite", "steady", "hold", None,
             "汉尼拔所部含战象与外籍募兵；兵力整数《通史》《罗马史》未载，strength 置 null。", 2),
    ],
    [
        {"trigger": {"turn": 3}, "action": "setIntent", "target": "scipio",
         "value": "advance", "reason": "罗马军避让战象冲击，开合队形反击",
         "srcNote": "波利比乌斯《通史》卷十五。"},
        {"trigger": {"turn": 9}, "action": "rout", "target": "hannibal",
         "reason": "迦太基步兵阵线溃，汉尼拔退走",
         "srcNote": "李维《罗马史》卷三十。"},
    ],
    [
        phase("两军接阵", 0, 4, [st("carthage", "steady", 2), st("rome", "high", 1)],
              "hold", "汉尼拔列战象于阵前，罗马军开道避让", "波利比乌斯《通史》卷十五"),
        phase("线列反击", 4, 9, [st("rome", "high", 1), st("carthage", "wavering", 2)],
              "advance", "罗马三线步兵与骑兵协同，击溃迦太基两翼", "李维《罗马史》卷三十"),
        phase("迦太基溃败", 9, 12, [st("rome", "high", 0), st("carthage", "broken", 3)],
              "rout", "汉尼拔军大溃，迦太基乞和，第二次布匿战争结束", "波利比乌斯《通史》卷十五"),
    ],
    [{"book": "波利比乌斯《通史》", "chapter": "卷十五"},
     {"book": "李维《罗马史》", "chapter": "卷三十"}],
    "medium",
    ["双方兵员古典史著未载可靠整数，strength 全部置 null。"],
    dir_="world"))

CAMPAIGNS.append(cam(
    "waterloo", "滑铁卢战役", "1815",
    "拿破仑率法军与威灵顿英荷联军、布吕歇尔普鲁士军战于滑铁卢；联军两翼夹击，法军溃败，百日王朝终结。",
    [4.40, 50.68], "滑铁卢（今比利时滑铁卢）", 40, 16,
    {"type": "rout", "target": "napoleon", "side": "allied"},
    [side("france", "法"), side("allied", "反法同盟")],
    [
        army("napoleon", "拿破仑", "france", "elite", "steady", "advance", None,
             "近代史料兵力诸说不一，未录单一整数；本表 strength 置 null，原始战报待核。", 1),
        army("wellington", "威灵顿", "allied", "regular", "high", "hold", None,
             "英荷联军兵力史料诸说，未载可靠整数，strength 置 null。", 1),
        army("blucher", "布吕歇尔", "allied", "regular", "high", "flank", None,
             "普军迂回侧翼；兵力整数史料未统一，strength 置 null。", 1),
    ],
    [
        {"trigger": {"turn": 5}, "action": "setIntent", "target": "wellington",
         "value": "hold", "reason": "联军据圣约翰山高地节节抵御法军猛攻",
         "srcNote": "战役记述据公开军事史汇编，原始战报待核。"},
        {"trigger": {"turn": 12}, "action": "flank", "target": "napoleon",
         "reason": "布吕歇尔普军自侧后迂回，威灵顿联军中路反击",
         "srcNote": "战役记述据公开军事史汇编，原始战报待核。"},
        {"trigger": {"turn": 15}, "action": "rout", "target": "napoleon",
         "reason": "法军全线溃退，拿破仑败走，百日王朝终结",
         "srcNote": "战役记述据公开军事史汇编，原始战报待核。"},
    ],
    [
        phase("联军列阵", 0, 5, [st("allied", "high", 1), st("france", "steady", 1)],
              "hold", "威灵顿据滑铁卢高地列阵，待普军来会", "公开军事史汇编（待核）"),
        phase("法军猛攻", 5, 12, [st("france", "wavering", 2), st("allied", "steady", 2)],
              "advance", "拿破仑迭次冲击联军阵线，联军坚守不退", "公开军事史汇编（待核）"),
        phase("夹击溃败", 12, 16, [st("allied", "high", 1), st("france", "broken", 3)],
              "rout", "普军侧翼迂回，联军反击，法军崩溃，拿破仑退位", "公开军事史汇编（待核）"),
    ],
    [{"book": "军事史公开数据汇编", "chapter": "滑铁卢战役记述（原始战报待核）"}],
    "low",
    ["兵员数字近代史料诸说不一，strength 置 null；本条 sources 为汇编层，confidence 标 low，待古典/战时档案复核。",
     "坐标为公开地理事实概位，待世界地名层复核。"],
    dir_="world"))


def main() -> None:
    doc = {
        "_meta": {
            "round": "R2-W319",
            "note": "回收 cn 12 + 新补中国 6 + 世界 6；文献明载整数填 strength，未载置 null 并写 srcNote；"
                    "phases 带 start/end/states/action；不内联相对推演兵力。",
            "army_types": ["elite", "regular", "militia", "cavalry"],
            "phase_actions": ["advance", "hold", "flank", "ambush", "siegeEngine",
                              "rout", "retreat", "annihilate"],
        },
        "campaigns": CAMPAIGNS,
    }
    with open(OUT, "w", encoding="utf-8") as fh:
        json.dump(doc, fh, ensure_ascii=False, indent=1)
        fh.write("\n")
    print(f"WROTE: {OUT} ({len(CAMPAIGNS)} campaigns)")


if __name__ == "__main__":
    main()

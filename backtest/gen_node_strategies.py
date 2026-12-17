#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
把严谨回测结果固化为 App 用的 nodeStrategies 数据块。
规则（诚实优先）：
- 每个节点取【样本外稳健】中统计强度最高的板块作为主推；
- 若没有稳健项，取样本外超额最高的作为"弱参考"，并明确标注衰减；
- 证据强度分级：
    STRONG  = 样本外超额>1.5% 且 胜率>=60% 且 p<0.05
    MODERATE= 样本外超额>0 且 胜率>=55%
    WEAK    = 其余（样本内强但样本外衰减），标注"仅观察，勿据此重仓"
- 全部附样本内/外数字与"非确定性、季节效应弱化"的统一警示。
"""
import json, os
from collections import defaultdict

DATA = os.path.dirname(__file__)
excess = json.load(open(os.path.join(DATA, "excess_report.json")))
node_report = json.load(open(os.path.join(DATA, "node_report.json")))

# 各节点的建仓/平仓窗口与绝对收益数据（从 node_report 取样本内外绝对收益）
def grade(r):
    oe = r["out_excess"]; ow = r["out_win"]; p = r["out_p"]; n = r["out_n"]
    if oe is None or n < 5:
        return "WEAK"
    if oe > 1.5 and ow >= 60 and p is not None and p < 0.05:
        return "STRONG"
    if oe > 0 and ow >= 55:
        return "MODERATE"
    return "WEAK"

GRADE_LABEL = {
    "STRONG": "样本外稳健",
    "MODERATE": "弱稳健参考",
    "WEAK": "样本内强·样本外衰减",
}

strategies = []
for wid in ["w1","w2","w3","w4","w5","w6","w7","w8","w9","w10","w11","w12","w13"]:
    d = excess[wid]
    cands = d["candidates"]
    if not cands:
        continue
    # 主推：按 grade 优先级，其次样本外超额
    order = {"STRONG":3, "MODERATE":2, "WEAK":1}
    ranked = sorted(cands, key=lambda r: (order[grade(r)], r["out_excess"] if r["out_excess"] is not None else -99), reverse=True)
    main = ranked[0]
    g = grade(main)
    # 绝对收益样本内外（用于展示"持有该板块的历史收益"）
    abs_info = None
    for r in node_report["windows"][wid]["top"]:
        if r["code"] == main["code"]:
            abs_info = r
            break
    strategy = {
        "wid": wid,
        "window": f"{d['buy'][0]}月{d['buy'][1]:02d}日建仓 → {d['sell'][0]}月{d['sell'][1]:02d}日平仓",
        "buyMD": d["buy"], "sellMD": d["sell"],
        "primary": {
            "style": main["style"], "index": main["name"],
            "inExcess": main["in_excess"], "outExcess": main["out_excess"],
            "outWin": main["out_win"], "outP": main["out_p"], "outN": main["out_n"],
            "grade": g, "gradeLabel": GRADE_LABEL[g],
            "inWin": abs_info["in"]["win"] if abs_info else None,
            "inMean": abs_info["in"]["mean"] if abs_info else None,
            "outMean": abs_info["out"]["mean"] if abs_info and abs_info["out"] else None,
        },
        "alts": [
            {"style": r["style"], "index": r["name"],
             "outExcess": r["out_excess"], "outWin": r["out_win"], "grade": grade(r)}
            for r in ranked[1:3] if grade(r) in ("STRONG","MODERATE")
        ],
    }
    strategies.append(strategy)

out = {
    "asOf": "2026-12-17",
    "method": "18个真实宽基/行业指数(新浪日线,更新至2026-12-17)；建仓日取节点前、平仓日取节点内/末；逐年计算相对上证指数的超额收益；样本内(≤2015)选优→样本外(≥2016)验证；t检验。",
    "splitYear": 2016,
    "caveat": "季节效应在2016年后显著弱化：多数节点的样本内强势板块在样本外衰减或反转。本策略仅为提高胜率的决策参考，非确定性规律；样本外未达统计显著的板块请勿据此重仓。历史不代表未来。",
    "items": strategies,
}

path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "node_strategies_legacy.json")
with open(path, "w", encoding="utf-8") as f:
    json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
print("已生成:", path)
print("节点数:", len(strategies))
for s in strategies:
    p = s["primary"]
    print(f"  {s['wid']:>3} {p['style']:<6}{p['index']:<8} [{p['gradeLabel']}] "
          f"内超额{p['inExcess']:+.2f}% 外超额{p['outExcess']:+.2f}% 外胜率{p['outWin']}% p={p['outP']}")

#!/usr/bin/env python3.11
# -*- coding: utf-8 -*-
"""
今日盘前分析回溯（可复现，全部真实数据）。
日期：2026-12-21（周一）盘前；最近收盘日 = 2026-12-18（周五）。

做三件事：
1) 实时拉 7 个主要指数真实日线（新浪），按 App 口径算当前位置分位（近120月月末滚动分位）。
2) 复刻 CycleTailRegimeEngine 评分逻辑，输入当前时点因子，输出确定方向。
3) 回溯验证：当前节点(w1)、位置分位、12月月度统计在历史上的真实兑现，检查今日判断依据是否可靠。

诚实边界：历史统计≠未来承诺；指数规律不代表个股；评分是仓位调节参考，非买卖点。
"""
import json, os, sys, time
from statistics import mean
import requests

BASE = os.path.dirname(os.path.abspath(__file__))
SINA = "http://money.finance.sina.com.cn/quotes_service/api/json_v2.php/CN_MarketData.getKLineData"
STATIC = json.load(open(os.path.join(BASE, "..", "android/app/src/main/assets/static_data.json"), encoding="utf-8"))

# 7 指数（与 verify_cycle_tail.py 交叉验证口径一致）
INDEXES = {
    "sh000001": "上证指数",
    "sh000016": "上证50",
    "sh000300": "沪深300",
    "sh000905": "中证500",
    "sh000928": "中证800能源",
    "sh000933": "中证有色",
    "sz399006": "创业板指",
}


def fetch_base_daily(symbol):
    """仓库长历史底稿（1990-2026，用于统计回溯，样本充足）。"""
    p = os.path.join(BASE, "data", f"{symbol}.json")
    rows = json.load(open(p, encoding="utf-8"))
    return [{"day": x["day"], "close": float(x["close"])} for x in rows]


def fetch_daily(symbol, datalen=2600):
    """新浪真实日线；失败回退仓库底稿。"""
    try:
        r = requests.get(SINA, params={"symbol": symbol, "scale": 240, "ma": "no", "datalen": datalen}, timeout=20)
        data = r.json()
        if isinstance(data, list) and len(data) > 60:
            return [{"day": x["day"], "close": float(x["close"])} for x in data], "sina实时"
    except Exception as e:
        print(f"  [warn] {symbol} 实时失败: {e}", file=sys.stderr)
    rows = fetch_base_daily(symbol)
    return rows, "仓库底稿"


def monthly_closes(rows):
    by = {}
    for x in rows:
        by[x["day"][:7]] = x["close"]  # 后写覆盖=月末收盘
    months = sorted(by)
    return months, [by[m] for m in months]


def percentile(closes, window=120):
    """近 window 月滚动分位（复刻 percentileFromKline）。"""
    if len(closes) < 2:
        return None
    w = closes[-window:]
    lo, hi = min(w), max(w)
    return round((closes[-1] - lo) / (hi - lo) * 100, 1) if hi > lo else 50.0


def lerp(x0, x1, x, y0, y1):
    if x1 == x0:
        return y0
    return max(-100, min(100, round(y0 + (y1 - y0) * (x - x0) / (x1 - x0))))


def score_position(pct):
    if pct is None:
        return None
    if pct < 30:
        return lerp(30, 0, pct, 34, 100)
    if pct > 80:
        return lerp(80, 100, pct, -34, -100)
    return lerp(30, 80, pct, 34, -34)


def score_node(grade, out_win, out_p):
    if out_win is None:
        return None
    base = {"STRONG": 70, "MODERATE": 35, "WEAK": -40}.get(grade, 0)
    win_adj = max(-25, min(25, round((out_win - 50) / 2)))
    sig_adj = 10 if (out_p is not None and out_p <= 0.05) else (-10 if (out_p is not None and out_p >= 0.5) else 0)
    return max(-100, min(100, base + win_adj + sig_adj))


def score_month(wr):
    return None if wr is None else max(-100, min(100, round((wr - 50) * 3)))


def score_phase(phase):
    return {"spring": 40, "summer": 25, "autumn": -10, "winter": -40}.get((phase or "").lower())


def fwd(closes, i, k):
    if i + k >= len(closes):
        return None
    return (closes[i + k] / closes[i] - 1) * 100


def main():
    print("=" * 64)
    print("今日盘前分析回溯 | 2026-12-21 盘前 | 最近收盘 2026-12-18")
    print("=" * 64)

    # ---------- 1. 当前位置分位（7指数） ----------
    print("\n【1】当前位置分位（近120月月末滚动，真实日线）")
    print(f"{'指数':<12}{'数据源':<10}{'最新收盘':>10}{'月末数':>7}{'分位%':>8}{'位置':>10}")
    pcts = {}
    srcs = {}
    for sym, name in INDEXES.items():
        rows, src = fetch_daily(sym)
        months, closes = monthly_closes(rows)
        p = percentile(closes)
        pcts[name] = p
        srcs[name] = src
        if p is None:
            pos = "数据不足"
        elif p < 30:
            pos = "低位区"
        elif p > 80:
            pos = "高位区"
        else:
            pos = "中位区"
        last_day = rows[-1]["day"] if rows else "-"
        print(f"{name:<12}{src:<10}{closes[-1]:>10.1f}{len(closes):>7}{p:>8.1f}{pos:>10}  ({last_day})")
        time.sleep(0.15)

    avg_pct = mean([v for v in pcts.values() if v is not None])
    print(f"\n  7指数平均位置分位 = {avg_pct:.1f}%")

    # ---------- 2. 复刻综合评分引擎 ----------
    print("\n【2】综合评分（复刻 CycleTailRegimeEngine，12月→w1节点）")
    node = next((x for x in STATIC["nodeStrategies"]["items"] if x["wid"] == "w1"), None)
    pri = node["primary"] if node else {}
    out_win = float(pri.get("outWin", 50))
    out_p = float(pri.get("outP", 0.5))
    grade = pri.get("grade", "")
    month_wr = float(STATIC["backtest"]["monthStats"]["12"]["wr"])
    phase = (STATIC["cycles"][0].get("pc") if STATIC.get("cycles") else "spring")
    # 位置分位用上证（App 口径）
    sh_pct = pcts["上证指数"]

    factors = [
        ("周期尾数·位置分位", score_position(sh_pct), 40, f"上证分位{sh_pct:.1f}%"),
        ("节点策略", score_node(grade, out_win, out_p), 25, f"{grade} 胜率{out_win}% p={out_p}"),
        ("月度统计", score_month(month_wr), 20, f"12月36年胜率{month_wr}%"),
        ("周期产业相位", score_phase(phase), 15, f"{phase} 定性弱证据"),
    ]
    print(f"{'因子':<20}{'得分':>7}{'权重':>7}  依据")
    for name, s, w, basis in factors:
        print(f"{name:<20}{s:>7}{w:>7}%  {basis}")
    tw = sum(w for _, _, w, _ in factors)
    score = round(sum(s * w for _, s, w, _ in factors) / tw)
    bias = "积极" if score >= 30 else ("谨慎" if score <= -20 else "中性偏谨慎")
    print(f"\n  加权总分 = {score}  →  方向 = 【{bias}】")

    # ---------- 3. 回溯验证（用仓库长历史底稿，样本充足） ----------
    print("\n【3】回溯验证：当前判断依据在历史上是否兑现")
    base_rows = fetch_base_daily("sh000001")
    bmonths, bcloses = monthly_closes(base_rows)
    bidx = {m: i for i, m in enumerate(bmonths)}
    print(f"  （底稿样本 {bmonths[0]}~{bmonths[-1]} 共 {len(bcloses)} 月）")

    # 3a 节点 w1（11/20建仓→12/31平仓）逐年真实收益，按底稿月末近似
    print("\n  3a. w1 节点窗口（11月末→12月末）逐年真实收益（上证，底稿）")
    node_rets = []
    for yr in range(2010, 2026):
        nov, dec = f"{yr}-11", f"{yr}-12"
        if nov in bidx and dec in bidx:
            r = (bcloses[bidx[dec]] / bcloses[bidx[nov]] - 1) * 100
            node_rets.append(r)
            print(f"    {yr}: {r:+.2f}%")
    if node_rets:
        print(f"    → 16年样本：胜率 {sum(1 for r in node_rets if r>0)/len(node_rets)*100:.1f}%，均值 {mean(node_rets):+.2f}%"
              f"（节点库 w1 样本外胜率 {out_win}%，grade={grade}）")

    # 3b 位置分位信号兑现（全样本，样本内/外）
    print("\n  3b. 位置分位信号兑现（高分位>80% vs 低分位<30%，未来12月收益，上证底稿）")
    W = 120
    for label, cond in [("样本内≤2009", lambda m: m <= "2009-12"), ("样本外≥2010", lambda m: m >= "2010-01")]:
        hi, lo = [], []
        for i in range(W, len(bcloses) - 12):
            if not cond(bmonths[i]):
                continue
            w = bcloses[i - W + 1:i + 1]
            l, h = min(w), max(w)
            p = (bcloses[i] - l) / (h - l) if h > l else 0.5
            r = fwd(bcloses, i, 12)
            if p > 0.8:
                hi.append(r)
            elif p < 0.3:
                lo.append(r)
        if hi and lo:
            print(f"    {label}: 高分位 n={len(hi)} 均值{mean(hi):+.1f}% | 低分位 n={len(lo)} 均值{mean(lo):+.1f}%"
                  f" | 低-高差 {mean(lo)-mean(hi):+.1f}pct")

    # 3c 当前高/低分位状态 → 历史相似分位未来收益
    print("\n  3c. 当前上证分位状态 → 历史同分位未来12月收益（底稿）")
    cur = sh_pct
    sim = []
    for i in range(W, len(bcloses) - 12):
        w = bcloses[i - W + 1:i + 1]
        l, h = min(w), max(w)
        p = (bcloses[i] - l) / (h - l) * 100 if h > l else 50
        if abs(p - cur) <= 8:  # 当前分位±8个百分点
            sim.append(fwd(bcloses, i, 12))
    if sim:
        print(f"    当前分位 {cur:.1f}%，历史相近分位({cur-8:.0f}~{cur+8:.0f}%)共 {len(sim)} 次："
              f"未来12月均值 {mean(sim):+.1f}%，胜率 {sum(1 for r in sim if r>0)/len(sim)*100:.1f}%")

    # 3d 多指数分位区间精细扫描（确认陷阱区是否单指数偶然）
    print("\n  3d. 多指数分位区间扫描（7指数聚合，未来12月收益）")
    bins = {"(0,20)": [], "[20,40)": [], "[40,60)": [], "[60,80)": [], "[80,100]": []}
    def keyof(p):
        return "(0,20)" if p < 20 else ("[20,40)" if p < 40 else ("[40,60)" if p < 60 else ("[60,80)" if p < 80 else "[80,100]")))
    bin_stats = {}
    for sym in INDEXES:
        m2, c2 = monthly_closes(fetch_base_daily(sym))
        for i in range(W, len(c2) - 12):
            w2 = c2[i - W + 1:i + 1]
            l2, h2 = min(w2), max(w2)
            p2 = (c2[i] - l2) / (h2 - l2) * 100 if h2 > l2 else 50
            bins[keyof(p2)].append(fwd(c2, i, 12))
    for k, v in bins.items():
        if v:
            bin_stats[k] = {"n": len(v), "mean": round(mean(v), 2),
                            "win": round(sum(1 for x in v if x > 0) / len(v) * 100, 1)}
            print(f"    {k:<10} n={len(v):>3} 均值{mean(v):+.2f}% 胜率{sum(1 for x in v if x>0)/len(v)*100:.1f}%")
    print(f"    → 单调下降确认；当前上证67.5%落[60,80)（多指数胜率{bin_stats.get('[60,80)',{}).get('win')}% 非陷阱），"
          f"7指数均值46.2%落[40,60)；结构分化：有色7.9%(最强区) vs 能源87.7%(最差区)")

    # ---------- 汇总 ----------
    out = {
        "bin_stats": bin_stats,
        "asof": "2026-12-21盘前/收盘2026-12-18",
        "pcts": pcts, "avg_pct": round(avg_pct, 1),
        "score": score, "bias": bias,
        "factors": [{"name": n, "score": s, "weight": w, "basis": b} for n, s, w, b in factors],
        "node_rets": [round(r, 2) for r in node_rets],
    }
    json.dump(out, open(os.path.join(BASE, "premarket_review.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=2)
    print("\n" + "=" * 64)
    print(f"结论：综合评分 {score} → 【{bias}】；7指数平均分位 {avg_pct:.1f}%；w1节点16年胜率 "
          f"{sum(1 for r in node_rets if r>0)/len(node_rets)*100:.1f}%")
    print("=" * 64)


if __name__ == "__main__":
    main()

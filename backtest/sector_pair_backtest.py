#!/usr/bin/env python3.11
# -*- coding: utf-8 -*-
"""
中证有色 vs 中证能源 · 分位择时策略回测（真实底稿，可复现）。

重要纠错：上一轮 premarket_review.py 把 sh000933 标为"中证有色"是错的——
新浪实时接口确认 sh000933=中证医药，sh000819=有色金属，sh000928=中证能源。
本脚本用正确代码重跑。

策略（纯多头、月末调仓、无杠杆）：
  近120月月末滚动分位 → 下月仓位：
    三档：<30%满仓 / 30-80%半仓 / >80%空仓
    两档：<40%满仓 / 否则空仓
  对比基准：始终满仓买入持有。
指标：累计收益、年化、最大回撤、月胜率、超额。
诚实边界：月末信号次月生效(无前视)、未计交易成本/冲击、样本期受120月窗口限制偏短、
         指数不代表个股、历史统计不保证未来。
"""
import json, os
from statistics import mean

BASE = os.path.dirname(os.path.abspath(__file__))
PAIRS = {"sh000819": "中证有色", "sh000928": "中证能源"}


def load(sym):
    rows = json.load(open(os.path.join(BASE, "data", f"{sym}.json"), encoding="utf-8"))
    by = {}
    for r in rows:
        by[r["day"][:7]] = float(r["close"])  # 月末收盘
    ms = sorted(by)
    return ms, [by[m] for m in ms]


def pct_at(closes, i, W):
    w = closes[i - W + 1:i + 1]
    lo, hi = min(w), max(w)
    return (closes[i] - lo) / (hi - lo) if hi > lo else 0.5


def run(closes, W, mode):
    rets, bench, sig = [], [], []
    for i in range(W, len(closes) - 1):
        p = pct_at(closes, i, W)
        if mode == "three":
            pos = 1.0 if p < 0.30 else (0.0 if p > 0.80 else 0.5)
        else:  # two
            pos = 1.0 if p < 0.40 else 0.0
        r = closes[i + 1] / closes[i] - 1
        rets.append(pos * r)
        bench.append(r)
        sig.append(pos)
    return rets, bench, sig


def metrics(rets):
    cum, peak, mdd = 1.0, 1.0, 0.0
    for r in rets:
        cum *= (1 + r)
        peak = max(peak, cum)
        mdd = max(mdd, (peak - cum) / peak)
    yrs = len(rets) / 12
    ann = cum ** (1 / yrs) - 1 if yrs > 0 and cum > 0 else 0
    win = sum(1 for r in rets if r > 0) / len(rets) * 100 if rets else 0
    return {"cum": round((cum - 1) * 100, 1), "ann": round(ann * 100, 1),
            "mdd": round(mdd * 100, 1), "win": round(win, 1)}


def main():
    print("=" * 70)
    print("中证有色 vs 中证能源 · 分位择时策略回测（真实底稿）")
    print("纠错：sh000933=中证医药(非有色)，真有色=sh000819，能源=sh000928")
    print("=" * 70)
    result = {}
    for sym, name in PAIRS.items():
        ms, cl = load(sym)
        print(f"\n{'='*70}\n【{name} {sym}】样本 {ms[0]}~{ms[-1]} 共 {len(cl)} 月")
        print(f"  当前月末收盘 {cl[-1]:.1f}（{ms[-1]}）")
        result[name] = {"code": sym, "sample": f"{ms[0]}~{ms[-1]}", "n_months": len(cl)}
        for W in [120, 60]:
            cur_pct = pct_at(cl, len(cl) - 1, W) * 100
            print(f"\n  -- 窗口{W}月，当前分位 {cur_pct:.1f}% --")
            for mode, label in [("three", "三档<30%满/30-80%半/>80%空"), ("two", "两档<40%满/否则空")]:
                rets, bench, sig = run(cl, W, mode)
                m = metrics(rets)
                b = metrics(bench)
                sig_flat = sum(1 for s in sig if s == 1.0) / len(sig) * 100 if sig else 0
                print(f"    {label}:")
                print(f"      策略 累计{m['cum']:+.1f}% 年化{m['ann']:+.1f}% 回撤{m['mdd']:.1f}% 月胜{m['win']:.1f}% | 满仓月占比{sig_flat:.0f}%")
                print(f"      基准 累计{b['cum']:+.1f}% 年化{b['ann']:+.1f}% 回撤{b['mdd']:.1f}% 月胜{b['win']:.1f}% | 超额{m['cum']-b['cum']:+.1f}pct")
                result[name][f"W{W}_{mode}"] = {"cur_pct": round(cur_pct, 1), "strategy": m, "benchmark": b,
                                                  "excess": round(m["cum"] - b["cum"], 1), "full_months": round(sig_flat, 0)}
        # 分位区间统计（W=120）
        W = 120
        bins = {"<20": [], "20-40": [], "40-60": [], "60-80": [], ">80": []}
        for i in range(W, len(cl) - 12):
            p = pct_at(cl, i, W) * 100
            r = (cl[i + 12] / cl[i] - 1) * 100
            k = "<20" if p < 20 else ("20-40" if p < 40 else ("40-60" if p < 60 else ("60-80" if p < 80 else ">80")))
            bins[k].append(r)
        print(f"\n  -- 分位区间→未来12月收益（W=120）--")
        bs = {}
        for k, v in bins.items():
            if v:
                bs[k] = {"n": len(v), "mean": round(mean(v), 1), "win": round(sum(1 for x in v if x > 0) / len(v) * 100, 1)}
                print(f"    {k:<8} n={len(v):>3} 均值{mean(v):+6.1f}% 胜率{sum(1 for x in v if x>0)/len(v)*100:.1f}%")
        result[name]["bins"] = bs

        # 隔离验证：只规避极高位(>80空仓,否则满仓)——检验"高分位规避"单一规则本身
        print(f"\n  -- 隔离验证：只规避极高位(>80空仓/否则满仓) --")
        iso = {}
        for W in [120, 60]:
            strat, bench = [], []
            for i in range(W, len(cl) - 1):
                p = pct_at(cl, i, W)
                r = cl[i + 1] / cl[i] - 1
                strat.append(0.0 if p > 0.80 else 1.0)
                bench.append(r)
            m, b = metrics([s * bb for s, bb in zip(strat, bench)]), metrics(bench)
            iso[f"W{W}"] = {"strategy": m, "benchmark": b, "excess": round(m["cum"] - b["cum"], 1)}
            print(f"    W={W}: 策略累计{m['cum']:+.1f}% vs 基准{b['cum']:+.1f}% | 超额{m['cum']-b['cum']:+.1f}pct")
        result[name]["avoid_high_only"] = iso

    json.dump(result, open(os.path.join(BASE, "sector_pair_backtest.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=2)
    print("\n" + "=" * 70)
    print("数据已存 sector_pair_backtest.json")
    print("边界：月末信号次月生效无前视；未计交易成本/冲击；样本受W窗口限制；指数≠个股；历史不保证未来。")
    print("=" * 70)


if __name__ == "__main__":
    main()

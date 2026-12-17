import json, os
from datetime import date
from scipy import stats
import numpy as np
DATA=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','data')
NAMES={'sh000001':'上证指数','sh000016':'上证50','sh000300':'沪深300','sh000905':'中证500','sh000852':'中证1000','sz399006':'创业板指','sh000688':'科创50','sh000685':'科创芯片','sh000819':'有色金属','sh000928':'中证能源','sh000933':'中证医药','sh000934':'中证金融','sh000036':'上证消费','sh000038':'上证金融','sz399808':'中证新能','sz399975':'证券公司','sz399986':'中证银行','sz399997':'中证白酒'}
WIN={'w5':((2,1),(3,10)),'w9':((6,1),(6,30)),'w4':((1,20),(2,28))}
SPLIT=2016
series={c:{r['day']:float(r['close']) for r in json.load(open(f'{DATA}/{c}.json'))} for c in NAMES}
def pob(s,ds):
    c=[d for d in s if d<=ds]; return (max(c),s[max(c)]) if c else (None,None)
def wret(s,y,buy,sell):
    bd=f'{y}-{buy[0]:02d}-{buy[1]:02d}'; sy=y+1 if sell<buy else y; sd=f'{sy}-{sell[0]:02d}-{sell[1]:02d}'
    db,pb=pob(s,bd); ds,ps=pob(s,sd)
    if not pb or not ps or db==ds: return None
    td=date(y,buy[0],buy[1]); br=date(*map(int,db.split('-')))
    if (td-br).days>20: return None
    return (ps/pb-1)*100
bench=series['sh000001']
for wid,(buy,sell) in WIN.items():
    by={y:wret(bench,y,buy,sell) for y in sorted({int(d[:4]) for d in bench}) if wret(bench,y,buy,sell) is not None}
    code={'w5':'sh000905','w9':'sz399006','w4':'sh000905'}[wid]
    s=series[code]
    print(f'\n===== {wid} {NAMES[code]} 逐年超额(vs上证) 样本外(>=2016) =====')
    exs=[]
    for y in sorted({int(d[:4]) for d in s}):
        if y<SPLIT or y not in by: continue
        r=wret(s,y,buy,sell)
        if r is None: continue
        e=r-by[y]; exs.append((y,e))
        print(f'  {y}: 超额 {e:+.2f}%  {"✅正" if e>0 else "❌负"}')
    a=np.array([e for _,e in exs])
    t,p=stats.ttest_1samp(a,0)
    # 去掉最好一年
    a2=np.sort(a)[:-1]; t2,p2=stats.ttest_1samp(a2,0)
    # 剔除最好和最差
    a3=np.sort(a)[1:-1]; t3,p3=stats.ttest_1samp(a3,0)
    print(f'  --- 均值{a.mean():+.2f}% p={p:.4f} | 去最好一年后均值{a2.mean():+.2f}% p={p2:.4f} | 去两端后均值{a3.mean():+.2f}% p={p3:.4f}')

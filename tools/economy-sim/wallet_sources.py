"""Reconcile per-session ledger rows and report paired comparisons without pooling P."""
import csv
import sys
from pathlib import Path
from statistics import median

fields = 'profile day deck reach moves won directP walletP support held released recovery late frontier carry releaseAt session offlineP'.split()
root = Path(__file__).resolve().parents[2] / 'docs/balance/relay-forecast-data'


def key(r):
    return r['profile'], r['day'], r['deck'], r['reach']


def report(rows):
    with (root/'windows.csv').open() as src:
        previous = {key(r):r for r in csv.DictReader(src) if r['reach'] in ('0','5')}
    assert len(previous)==160 and len(rows)==320
    for session in ('1','2'):
        group = [r for r in rows if r['session']==session]
        assert len(group)==160 and {key(r) for r in group}==previous.keys()
        for r in group:
            if session=='1':
                assert all(previous[key(r)][k]==r[k] for k in ('moves','won','directP','walletP'))
                assert int(r['offlineP'])==0
            r['net']=int(r['directP'])-int(r['held'])
            r['earnedNow']=int(r['walletP'])-int(r['released'])
            assert 0 <= r['net'] <= r['earnedNow']
            assert r['net'] + sum(int(r[k]) for k in ('support','recovery','late','frontier','carry'))==r['earnedNow']
            assert (int(r['releaseAt'])==1 if int(r['released']) else int(r['releaseAt'])==0)
        print('session',session,'moves',sum(int(r['moves']) for r in group))
        for k,base in [('released','walletP'),('support','walletP'),('net','walletP'),('net','earnedNow')]:
            ratios = [100*int(r[k])/int(r[base]) for r in group]
            print(k,base,'positive / below 1% / at least 99% / median %',sum(x>0 for x in ratios),
                  sum(x<1 for x in ratios),sum(x>=99 for x in ratios),round(median(ratios),5))
        assert all(int(r[k])==0 for r in group for k in ('recovery','late','frontier','carry'))
        for deck in ('original','small'):
            pairs = {(r['profile'],r['day'],r['reach']):r for r in group if r['deck']==deck}
            for field in ('walletP','earnedNow','net'):
                delta = []
                for (profile,day,reach),r in pairs.items():
                    if reach!='0': continue
                    a=int(r[field])
                    b=int(pairs[profile,day,'5'][field])
                    delta.append((b-a)*100/a)
                print(deck,field,'up >=1%, flat, down >=1%, median %',sum(d>=1 for d in delta),
                      sum(abs(d)<1 for d in delta),sum(d<=-1 for d in delta),round(median(delta),4))


if __name__=='__main__':
    with open(sys.argv[1]) as src:
        rows = list(csv.DictReader(src,fieldnames=fields))
    report(rows)
    if len(sys.argv)>2:
        with open(sys.argv[2],'w') as dst:
            output=csv.DictWriter(dst,fields,extrasaction='ignore',lineterminator='\n')
            output.writeheader()
            output.writerows(sorted(rows,key=lambda r:(key(r),r['session'])))

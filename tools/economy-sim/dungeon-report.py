"""Generate proposed targets and the unconstrained deck-power ceiling. No runtime rules."""
import csv
from decimal import Decimal, ROUND_CEILING, getcontext
from pathlib import Path
import sys

getcontext().prec = 60
src = Path(sys.argv[1])
dest = Path(sys.argv[2])
with (dest/'dungeon-floors.csv').open('w',newline='') as output:
    out = csv.writer(output,lineterminator='\n')
    out.writerow(['floor','power','goalP','secondsOfWallet','data','filesPercent','pieces','gate'])
    for f in range(1,21):
        power = 4500 + (f-1)*1350
        target = (Decimal(10)**(Decimal(power)/1000)).to_integral_value(rounding=ROUND_CEILING)
        out.writerow([f,power,target,f*3,(3*f+1)//2,f/4,(f+4)//5,int(f%5==0)])
with (src/'d-control/dungeon.csv').open() as data, (dest/'dungeon-power.csv').open('w',newline='') as output:
    out = csv.writer(output,lineterminator='\n')
    out.writerow(['profile','seed','day','firstPair','firstSingle','minSingle','minPair','validPools',
                  'minPower','maxPower','minFloor','maxFloor','maxDataPerWeek'])
    for row in csv.DictReader(data):
        if int(row['day']) not in (1,3,7,8,9,10,14,21,26,28,35,42,49,56,63,70,77,84):
            continue
        low,high = [max(0,min(20,1+(int(row[k])-4500)//1350)) for k in ('minPower','maxPower')]
        out.writerow([row[k] for k in ('profile','seed','day','firstPair','firstSingle','minSingle',
                      'minPair','validPools','minPower','maxPower')] + [low,high,3*((3*high+1)//2)])

with (dest/'dungeon-injections.csv').open('w', newline='') as output:
    out = csv.writer(output,lineterminator='\n')
    out.writerow(['case','profile','seed','firstGrantDay','total','reset_day','sync_day','league_21500','lv124_day','peak'])
    for mode in ['control','wallet','files','wallet-half','files-half']:
        def load(name):
            with (src/('d-'+mode)/(name+'.csv')).open() as handle:
                return list(csv.DictReader(handle))
        for r in load('seeds'):
            def same(row):
                return (r['profile'],r['seed']) == (row['profile'],row['seed'])
            days = [x for x in load('dungeon') if same(x)]
            assert len(days)==84
            league, = [x for x in load('leagues') if same(x)]
            first = next((x['day'] for x in days if int(x['injected'])>0),'')
            out.writerow([mode,r['profile'],r['seed'],first,days[-1]['injected'],r['reset_day'],
                          r['sync_day'],league['league_21500'],r['lv124_day'],r['peak']])

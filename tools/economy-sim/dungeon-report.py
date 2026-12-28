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

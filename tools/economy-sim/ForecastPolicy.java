import com.graviton94.notificationcleaner.core.*;
import java.math.BigInteger;

/** Play to the end of each seed. Never peek at the payout before choosing. */
class ForecastPolicy {
    public static void main(String[] args) {
        var e = new Engine(RuleSet.Companion.play(), new LiveTuning());
        System.out.println("policy,seed,offers,attempts,completed,earned");
        for (String policy:new String[]{"hint","always","selective","unmatched","matched"}) for (int seed=1;seed<=30;seed++) {
            long now=20000L*86400000;
            var s=e.newGame(now,seed,new Backup());
            int offers=0,attempts=0,completed=0;
            var total=BigInteger.ZERO;
            for(int i=0;i<120;i++) {
                now+=3000;
                s=e.tick(s,now);
                if (!e.canSwipe(s,now)) {
                    now=Math.max(now,s.getNextChargeAt());
                    s=e.tick(s,now);
                }
                var action=e.bestTarget(s,now);
                var choices=ForecastPlanKt.plans(e,s,now);
                var pending=s.getRhythm().getPlan();
                if (pending!=null && pending.valid(e,s)) action=pending.getGap();
                else if (i<119 && !choices.isEmpty()) {
                    offers++;
                    boolean immediate=false;
                    var forecast=BoardPaceKt.forecast(e,s,0);
                    for (var row:e.mergeTargets(s)) {
                        int index=s.getRows().indexOf(row);
                        if (forecast.equals(s.getRows().get(index-1).getApp())) immediate=true;
                    }
                    if ((policy.equals("unmatched") && !immediate) || (policy.equals("matched") && immediate) || policy.equals("always") || (policy.equals("selective") && !immediate && s.getRhythm().getCombo()<=1)) {
                        action=choices.get(0).getFirst();
                        attempts++;
                    }
                }
                var move=e.swipe(s,action,now,false);
                if (move.getPlanBonusPermille()>0) completed++;
                total=total.add(move.getEarned());
                s=move.getState();
            }
            System.out.printf("%s,%d,%d,%d,%d,%s%n",policy,seed,offers,attempts,completed,total);
        }
    }
}

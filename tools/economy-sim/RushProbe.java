import com.graviton94.notificationcleaner.core.*;

/** Separate an impossible board from a missed opportunity, on the original hint trajectory. */
class RushProbe {
    public static void main(String[] args) {
        var e = new Engine(RuleSet.Companion.play(), new LiveTuning());
        System.out.println("seed,rushMoves,offeredMoves,rewardedMoves,missedMoves");
        for (int seed=1;seed<=30;seed++) {
            long now=20000L*86400000;
            var s=e.newGame(now,seed,new Backup());
            int moves=0, opportunities=0, hits=0;
            for(int step=0;step<120;step++) {
                now+=3000;
                s=e.tick(s,now);
                if (!e.canSwipe(s,now)) {
                    now=Math.max(now,s.getNextChargeAt());
                    s=e.tick(s,now);
                }
                var action=e.bestTarget(s,now);
                var chosen=e.swipe(s,action,now,false);
                if (s.getRhythm().active(now) && s.getRhythm().kind(now).equals("spam_rush")) {
                    moves++;
                    if (chosen.getStageBonusPermille()>0) hits++;
                    for (Row row:s.getRows()) {
                        if (row.getKind()==RowKind.Spam && e.swipe(s,row.getId(),now,false).getStageBonusPermille()>0) {
                            opportunities++;
                            break;
                        }
                    }
                }
                s=chosen.getState();
            }
            System.out.printf("%d,%d,%d,%d,%d%n",seed,moves,opportunities,hits,opportunities-hits);
        }
    }
}

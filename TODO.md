# VectorStrat26 TODO

## Stats Tab

### Fix Endgame/Climb EPA column
Statbotics `endgame_points` EPA bundles all endgame-period scoring (not just climbing),
making it misleading for distinguishing climbers from non-climbers. The column currently
shows as "EG EPA/M" using Statbotics data. Needs to be replaced with a scouting-derived
metric — likely average climb level achieved or a true climb EPA calculation.
Revisit after the weekend with a clearer definition.

### ~~Add No-Show indicator to Stats table~~ ✓ DONE
Added "NS" column after team name. Shows count if > 0, "—" otherwise. Sortable.

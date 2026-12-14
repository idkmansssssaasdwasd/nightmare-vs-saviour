# Manual test plan (`./gradlew runServer`, op yourself, join with the resource pack)

- [ ] Boots; `config/nightmare_night.json` created.
- [ ] `/nightmare start` -> message with green [Accept] / grey [Ignore]; clicking works; `Accept 1/N` shows.
- [ ] `/nightmareIgnore` cancels; vote timeout (set `voteTimeoutSeconds` 10) cancels with 0 votes.
- [ ] Accept: moon is full, daylight frozen, weather clear.
- [ ] Wheels: title (saviour) + subtitle (nightmare) flip, slow down, land; roster appears in chat.
- [ ] Teleport: you land in taiga on solid ground; boss bar "NIGHTMARES LEFT n".
- [ ] Creatures are visible as models (not paper, not zombies). **Calibrate**: facing (`modelYawOffset`), arm direction (`limbSign`), head turn, brightness.
- [ ] Walking animates legs/arms; chasing raises arms; ability throws arms up.
- [ ] Saviours follow you and attack nightmares; they never hit you, and you can't hurt them.
- [ ] Nightmares hunt you and your saviours.
- [ ] Each of the 10 abilities fires (run several events or temporarily reorder `Role`).
- [ ] Kitsune / Doppelgänger / Hollow Warden vanish (model hides) during their ability.
- [ ] Mothman's Omen outlines nightmares.
- [ ] Beds show "Nightmare Night is unskippable."
- [ ] Banish all nightmares -> win; die as a player -> spectator; all players dead -> loss; timer (`eventDurationSeconds: 60`) -> dawn win.
- [ ] After: original coords/dimension/rotation/gamemode restored; buffs cleared; no leftover creatures or parts
      (`/kill @e[tag=nn_mob]` and `/kill @e[tag=nn_part]` report nothing).
- [ ] `/nightmare start special`: 1 powered saviour vs 10 nightmares; players have temporary buffs.
- [ ] Disconnect/rejoin mid-event -> sent home. `kill -9` mid-event, restart, join -> sent home, daylight back on.
- [ ] `/nightmare stop` returns everyone. Unsafe return spot (lava) -> nearest safe spot.
- [ ] Performance: with 10 nightmares + 2 saviours, check TPS (`/tick query`).

# Mobile fork of opensro-bot-lean (NIX bot)

Upstream: https://github.com/nixxane/opensro-bot-lean (GPL-2.0-or-later, see LICENSE).
Upstream base commit: see `UPSTREAM_REV` (currently d057190, version 1.2.304).
The app ships the built bundle as `app/src/main/assets/userscripts/nix.user.js`.

## Customized vs upstream

| File | Change |
|------|--------|
| `lean-goldfarm.js` | Ours only: the `GoldFarm` module. |
| `build-lean.py` | Adds `lean-goldfarm.js` to the bundle (before `lean-boot.js`). |
| `lean-mobile.css` | Ours only: touch-sized sheet styles (docked right, finger-sized controls, swipeable tabs pinned while the sheet scrolls, full-screen dialogs). Inlined by `build-lean.py` as `MOBILE_CSS`. |
| `lean-ui.js` | Mobile mode when `W.__OPENSRO_MOBILE_BOT_LOADED__` (set by the app): host class `mobile` + `MOBILE_CSS`, no header dragging, compact layout forced, −/+ steppers on number fields, selected tab kept in view, new pages open at their top. Desktop rendering is unchanged (verified pixel-identical). `UI.toast` records `UI.lastToast` (`{seq, message, level}`) so the app can surface NIX messages natively while the NIX window is hidden. |
| `lean-controller.js` | Start during a buff-gear review restores the combat gear and starts hunting once it is back on (`BuffGear.startAfterRestore`), instead of refusing. |
| `lean-boot.js` | Skips `Updates.start()` when `W.__OPENSRO_MOBILE_BOT_LOADED__` is set (the app handles updates); exposes `SROLean.goldFarm` and `SROLean.mobile` (`toggle()`, `stop()`, `running()`, `lastToast()`, `gearReview()`, `gearMessage()`, `restoreGear()`, `acceptGear()`, `enterWorld(name)` (the same session command NIX's reconnect sends), `moveItem(source, destination)` (one inventory/equipment move, refused while one is pending, a buff swap or alchemy runs), `windowVisible()`, `setWindow(on)`), used by the app's native panel, notification and Quick Settings tile. |
| `lean-navdata-index.js` | `NAVDATA_BASE = '/__opensro_mobile__/navdata-lean/'`. The app serves `nav*.bin` from its assets at this path. |
| `core-hunt.js` | Refuses to start hunting in town when no hunting spot is set. |
| `lean-buff-gear.js` (buff weapons) | Required items that are only weapons (`reqi` pairs `[6, kind]`) count as the weapon a skill needs, so cleric Body/Soul Deity are cast with the cleric staff instead of being refused with the combat weapon (0x300D). No swaps for 10 s after entering the world, and an automatically chosen weapon the game refused is tried again after 2 minutes instead of never (a swap right after a reconnect banned the only staff). No swaps in the first 30 s of hunting after a world load. Secondary-weapon buffs go first: while a weapon change for a due buff is about to start, combat-weapon buffs wait for it (at most 8 s). |
| `lean-navigation.js`, `lean-pursuit-navigation.js` | A character pressed against a tree or rock corner (open terrain, outside every outline, only inside the 2-unit wall margin) is not trapped: a move leaving that spot may touch the wall at its start, but must not cross it, pass near it again or lead into the outline (`Navigation.inside`). Walk-back planning, pursuit queries (`Navigation.touching`) and trap escapes use this. Before, NIX stopped hunting with "no legal escape endpoint is reachable". |

Everything else matches upstream at `UPSTREAM_REV`. `bot.lean.user.js` and `bot.lean.meta.js` are build outputs.
`.github/` (upstream CI) is not included here.

## Rebuild

    tools/build-nix.sh

This runs `build-lean.py`, copies `bot.lean.user.js` to the app asset, and prints the `@version` and md5.
The build is byte-reproducible: at 1.2.304 the md5 is 3f8ec4234ecc8ab1c3f93beaf441d890.

## Update from upstream

    tools/update-nix-upstream.sh

This shallow-clones upstream `main` into a new `/tmp` directory and runs nothing from the clone. It
copies changed non-customized files over ours. It lists the customized files that differ from upstream
(they always differ) and files that exist only in our fork. It does not build or touch the asset.
Then:

1. Port upstream changes into the customized files by hand (`diff -u` ours against the clone). In
   `build-lean.py`, take upstream's new modules and `@version`/`VERSION` bump, and keep the
   `lean-goldfarm.js` line. A version bump needs `notes/<version>.md`, which comes from upstream.
2. Write the new upstream commit to `UPSTREAM_REV`.
3. Run `tools/build-nix.sh`, review `git diff`, and test in the app.

# No Cap looks3: E1 "Cap" and E2 "Loud"

Two brand takes on the owner's pick (E, light). Layout and hierarchy are E's: hero number, stamp verdict, bragging-check bars, collapsed rule. 1 px in the mockups = 1 dp.

Open `e1-motion.html` and `e2-motion.html` in a browser (they run from `file://`, fonts embedded). Static PNGs are 1080 x 2400; `*-1-groups-full.png` is the whole Groups scroll; `*-sheet.png` is the comparison sheet; `*-icon-512.png` is the app icon. Regenerate with `python3 _src/build.py` (fonts are bundled in `_src/fonts`).

The Wallet screen numbers are an example, not from a real wallet: picks $230 to $171, random coins of the same age $152, MID (lost, but beat random coins).

## The brand (both takes)

- **The cap is the brand.** "Cap" is slang for a lie, and people post the cap emoji to call one. The mark is our own vector: a side-view baseball cap, visor to the left, six seams and a button (`_src/brand.py`, paths `CROWN`, `VISOR`, `RIM`, `SEAMS`, viewBox `-8 0 72 44`). It is never the emoji.
- **Cap struck through = "no cap".** The wordmark and app icon use the cap with a diagonal strike, tilted -8 degrees in the app bar.
- **Verdict on the avatar.** Each group has a disc avatar (initials) and the cap lands on it:
  - CAP: cap sits on the disc, rotate -6, verdict red.
  - NO CAP: cap is knocked off to the upper right (translate 25,-14, rotate 40) with three whoosh lines, green.
  - MID: cap sits crooked (translate 3,0, rotate 17), amber.
  - TOO FEW: a dotted cap outline only (dotted round-cap stroke, slate).
  The disc is 46 dp (64 large, 26 small). The cap box is 52 x 32 dp placed at left -3, top -13; origin at 60% / 85%.
- **Receipts are the graphic language** ("receipts" = proof): a torn zigzag bottom edge on every result card (hero card, call chart card, wallet hero), dashed perforation dividers, mono numerals and eyebrow labels, and a sticker (die-cut) stamp. Zigzag tooth: 18 dp wide, 11 dp tall, repeated along the bottom; in Compose draw it as a `Path` triangle wave in `drawBehind` (cards with a zigzag have a square bottom).
- **Not used:** no Telegram, CoinGecko, Solana or Seeker marks. Text attribution only. Only the three sample groups.

## E1 "Cap" (refined, friendly)

**Fonts (Google Fonts, OFL, variable):** Bricolage Grotesque 500-800 for headings and text (width 100%). Martian Mono 400-800 at `font-stretch` 80% for all numbers and eyebrow labels (tabular).

**Palette**
| Token | Hex |
|---|---|
| bg (warm off-white) | `#F3EFE7` |
| surface / cards | `#FFFFFF` |
| surface2 (inner boxes) | `#F4F1EA` |
| ink / text | `#15131A` |
| text2 | `#4A4651` |
| text3 | `#6A6572` |
| brand (Cap Blue: switch, button, bars, active nav, links) | `#2B45FF`, soft `#E5E9FF`, text on it `#FFFFFF` |
| highlight (banner tint, LIVE chip, icon strike) | `#FFE14D`, banner fill `#FFEE9C` |
| loss | `#C8301F` on `#FDECEA` |
| gain | `#0A7F50` on `#E1F3EA` |
| verdict fills (sticker + cap) | CAP `#D32B1C` (white text), MID `#FFB020` (ink text), NO CAP `#0A7F50` (white), TOO FEW `#5B6577` (white) |
| dashes | `#CCC6B6` 1.5 dp dashed; pick dividers `#E1DCCF` |
| ticker | bg `#15131A`, text `#F3EFE7` |

Text contrast is 4.7:1 or better (text3 on bg 5.0). Brand blue is not Telegram's light blue and nothing here is purple or green gradient.

**Shape:** cards radius 22 (rows and tiles 18, inner boxes 14, chips 9), buttons pill radius 24, stamp radius 11. No borders. Shadows: cards `0 12 26 -10 rgba(21,19,26,.2)` plus `0 1 0 rgba(21,19,26,.05)`; zigzag cards use a drop-shadow `0 10 12 rgba(21,19,26,.13)`; primary button `0 8 16 -6 rgba(43,69,255,.55)`.

**Sticker stamp:** Bricolage 800, 15 sp, caps, +0.06em, padding 9 / 12 / 9 / 13, rotate -6, solid fill, inner ring 1.5 dp (text colour at 50%) inset 5, white 3 dp die-cut halo plus `0 5 12 3 rgba(21,19,26,.25)`. Large (Wallet): 1.3x.

**Type:** wordmark 25/1 800 -0.045em; card name 18 800; hero result 30 sp Martian Mono 800 -0.05em, start figure 19 sp 600; eyebrow Martian Mono 10.5 caps +0.07em; body 12.5 to 13.

## E2 "Loud" (disciplined neubrutalism)

**Fonts (Google Fonts, OFL, variable):** Archivo 500-900 with the width axis: headings and stamps at `wdth` 62 (extra condensed), 800-900, caps; body at `wdth` 100. Chivo Mono 500-800 for numbers and eyebrows.

**Palette**
| Token | Hex |
|---|---|
| ground (Cap Blue) | `#2B45FF` |
| surface / cards | `#FFFFFF` |
| surface2 | `#F2F0E8` |
| ink (all borders, shadows, text on white) | `#0D0D12` |
| text2 / text3 (on white) | `#33333F` / `#55555F` |
| text on ground | `#FFFFFF` (6.2:1) |
| highlight (banner, buttons, active nav, ticker, avatar disc, links on ground) | `#FFE14D` |
| loss / gain chips | `#C8301F` on `#FFE3DF` / `#066B43` on `#C9F5DD` |
| verdict fills (ink text) | CAP `#FF5A47`, MID `#FFB020`, NO CAP `#2BD67B`, TOO FEW `#D9DBE3` |
| chart area | `#2B45FF` at 12%, grid `#C9C9D4` |

**Shape:** every card has a 3 dp ink border and a hard offset shadow of 5 dp right and 5 dp down in solid ink (rows and tiles 4 / 4; buttons 4 / 4). Radii: cards 16, rows and tiles 14, inner boxes 10, chips 7, buttons 12, stamp 8. Inner boxes and chips 2 dp ink border; bar tracks 11 dp tall, white, 2 dp ink border. Dividers 2 dp dashed ink. Zigzag edge: ink-outlined teeth (3 dp stroke), with the same 5 / 5 shadow following the zigzag.

**Sticker stamp:** Archivo `wdth` 62, 900, 21 sp (large 27), caps, 3 dp ink border, flat fill, `3 3 0 ink` shadow, rotate -6.

**Type:** app title 38/1 900 caps; card name 27 900 caps; call symbol 44; nav labels 15 caps `wdth` 75; hero numbers 30 sp Chivo Mono 800.

**Layout notes:** bottom bar white with a 3 dp ink top border; active tab is a yellow pill with a 2 dp ink border. The ticker is a yellow strip with 3 dp ink borders above and below.

## Motion spec (both takes; Compose-buildable, no shaders)

All timings below are what the prototype runs. Start of the Groups screen is t = 0. Card index `i` = 0, 1, 2 (card delay = i x 110 ms). Every individual effect is 700 ms or less. Springs are approximated with the cubic-bezier overshoot curves shown; in Compose use `spring(dampingRatio = 0.6, stiffness = 380)` for pop and settle effects, and `tween` for the rest.

| Effect | Start | Duration | Curve / detail |
|---|---|---|---|
| Card entrance | i x 110 | 460 ms | translateY 26 dp to 0, scale .97 to 1, alpha 0 to 1; `cubic-bezier(.2,.9,.25,1.12)` |
| Banner, switch row | 0, 70 | 460 ms | same as cards; grade card at 470 |
| Cap drop on avatar | i x 110 + 140 | 580 ms | from translateY -58, rotate -55, alpha 0; lands at 38% (y +3, rotate -2), rebounds at 54% (y -9, rotate -10), settles at 72% (y +1, rotate -5), then rotates to its verdict pose (MID crooked) |
| NO CAP knock | i x 110 + 140 | 700 ms | lands by 30%, holds to 48%, then `cubic-bezier(.3,1.4,.5,1)` out to the knocked-off pose; whoosh lines fade in at +700 ms (300 ms) |
| TOO FEW dotted cap | i x 110 + 140 | 500 ms | scale .7 to 1, alpha 0 to 1 |
| Count up (hero result, bar counts, tile and list values, cost) | i x 110 + 190 (bars: + 420) | 600 ms | 0 to value, ease-out cubic; tiles start 120 ms after their pop |
| Bragging bars fill | i x 110 + 400, second bar + 130 | 500 ms | width 0 to value, `cubic-bezier(.3,.9,.3,1)` |
| Stamp slam | i x 110 + 540 | 400 ms | scale 2.3, rotate -18, alpha 0; 50% scale .9 rotate -4; 72% scale 1.07 rotate -7.5; 100% scale 1 rotate -6 |
| Ink ring | stamp + 160 | 500 ms | border ring (3 dp, verdict colour) inset -3, alpha .75 to 0, scale 1 to 1.7 x 2.2 |
| Verdict word shuffle (split-flap) | with the slam | 380 ms | each letter swaps to a random A-Z0-9 every 45 ms and locks left to right at k x (380 / letters) |
| Token symbol shuffle | ticker symbol 240 + k x 160; call symbol 160 | 420 / 360 ms | same shuffle (loading state) |
| Live ticker | 0 | 30 s loop | linear marquee, two copies of the line, translateX 0 to -50% |
| Rule chip expand | on tap | 350 ms | height 0 to auto, `cubic-bezier(.3,1,.4,1)`; chevron rotates 180 in 300 ms with overshoot |
| Switch | on tap | 300 ms | thumb slides with overshoot `cubic-bezier(.3,1.6,.5,1)` |

**Call page** (t = 0 on arrival): title block 0; chart card 120; chart line draws (stroke dash offset, path length 1 to 0) 250 to 930 ms, `cubic-bezier(.4,.1,.2,1)`; area fades in 600 to 1100; markers pop (scale 0 to 1, 380 ms, overshoot) at 560 (entry), 640 (1h), 760 (1d), 880 (7d); tiles pop at 1000, 1090, 1180 (420 ms each, translateY 14, scale .92); peak line at 1300; sample-post row at 1380; receipt sheet slides up at 1900 (520 ms, `cubic-bezier(.2,1.1,.3,1)`) over a 58% ink scrim (300 ms fade).

**Holographic receipt (phone only):** a 280 dp card with zigzag top and bottom edges, the brand lockup, the group avatar with its cap, the call, the result, three rows, a sparkline, the stamp, a barcode and the attribution line. Tilt input is normalised to x, y in [0, 1] (pointer position in the prototype; in Compose use the rotation-vector or gravity sensor: x = 0.5 + roll / 60 degrees, y = 0.5 + (pitch - 45) / 60 degrees, low-pass filtered).
- Card rotation: `rotationY = (x - .5) x 20`, `rotationX = (.5 - y) x 16`, camera distance about 820. 120 ms linear smoothing.
- Holo band: a 115-degree linear gradient `#FF8FD0 > #FFD06E > #F6FF8A > #8AFFC4 > #7FD0FF > #A994FF > #FF8FD0`, drawn with `BlendMode.Multiply` at 75%, masked to a band whose centre moves as `x x 150% - 10%` of the card width (band is 62% wide, soft edges). In Compose: `drawWithContent` with a `Brush.linearGradient` and a gradient alpha mask (`BlendMode.DstIn`).
- Foil lines: repeating 115-degree stripes (5 dp on, 6 dp off) in brand blue at 7%, offset by `x x 90 dp`.
- Glow: radial gradient in brand blue at 13%, centred on (x, y).
- Idle (no sensor input): x = .5 + .42 sin(t / 1100), y = .5 + .3 cos(t / 1700).

**Reduced motion:** all effects collapse to their end state.

**Prototype controls:** Groups / Call + receipt tabs, Replay, tap the rule chip and the switch. Add `#t=1200` to the URL to freeze at a point in the timeline (`#call&t=2600` for the call page): used for the screenshots.

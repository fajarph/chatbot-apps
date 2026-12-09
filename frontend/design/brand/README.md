# Brand assets

Master artwork for the SiRPS / Netbot app mark. Everything in `res/` is generated
from `logo.png` here — regenerate from this file instead of editing rasters by hand.

## Source

| File | Spec | Used for |
| --- | --- | --- |
| `logo.png` | PNG, 285×441, transparent (alpha), artwork bleeds to all edges | master for every icon and the in-app mark |

Aspect ratio: `W / H = 285 / 441 = 0.646`. The mark is **portrait**, not square —
when placed in a square slot it renders ~65 % of the slot width and letterboxes on
the sides. That is intentional; keep the aspect ratio when re-exporting.

Higher-resolution export is welcome: the app draws the mark up to 150 dp (splash,
onboarding), which needs ~600 px on `xxxhdpi`. The current 441 px master is
upscaled ~1.4× there and looks slightly soft on dense panels.

## Regenerate

| Output | Source | Rule |
| --- | --- | --- |
| `drawable-*dpi/logo.png` | `logo.png` | heights 108 / 162 / 216 / 324 / 432 px, tight aspect, transparent |
| `mipmap-*dpi/ic_launcher.png` | `logo.png` | squares 48 / 72 / 96 / 144 / 192 px, opaque `#FFFFFF` background, mark = 0.80 × canvas |
| `mipmap-*dpi/ic_launcher_round.png` | `logo.png` | same squares, white filled circle, mark = 0.66 × canvas |
| `drawable-*dpi/ic_launcher_foreground.png` | `logo.png` | 108 dp grid (108 / 162 / 216 / 324 / 432 px), transparent, mark = 0.555 × canvas so it stays inside the 66 dp safe zone |

Companion XML:

- `res/mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml` — adaptive icon
  `<background>` → `@color/ic_launcher_background`, `<foreground>` → `@drawable/ic_launcher_foreground`
- `res/values/ic_launcher_background.xml` — adaptive icon background colour, currently `#FFFFFF`

To change the launcher background colour, edit only
`res/values/ic_launcher_background.xml` **and** regenerate the legacy/round PNGs
(they bake the background in).

## Notes

- `NetbotOrb` (`ui/components/NetbotOrb.kt`) renders `@drawable/logo` with
  `ContentScale.Fit`, sized by height (`size` param) with the width derived from
  `LogoAspectRatio = 285f / 441f`. Replace `logo.png` here and regenerate — every screen
  (splash, onboarding, login, chat welcome, assistant identity) follows automatically.
- The UI accent palette is derived from this mark: `Azure #2A9BD1` (primary),
  `AzureDeep #0A5C8E` (secondary), `SkyAccent #5DBDE3` (dark-mode accent) in
  `ui/theme/Color.kt`. If the mark's hues change, update those tokens too.
- `.gitignore` keeps `*.jpg` / `*.jpeg` in this folder out of the repo; only the
  `logo.png` master is committed. `icon-reference.jpg` is a local-only reference.

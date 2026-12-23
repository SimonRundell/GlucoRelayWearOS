# GlucoRelayWearOS — progress

Status as of 2026-12-23. Verified end-to-end on real hardware (Fossil Gen 6) -
this is past prototype stage now. No README or docs/DESIGN.md yet (see Next steps).

## Where this came from

Part of the GlucoRelay family (see `E:\GlucoRelay`, `E:\GlucoRelayEndpoint`,
`E:\GlucoRelayWatch`). GlucoRelayWatch targets a Huawei Band 10 via Gadgetbridge's
weather-push channel — a workaround, not a clean API. Scoping a future Fossil watch
(originally Gen 5, now actually a Gen 6) led to a much better option: a native Wear
OS **complication**, Google's official "any app can show live data on any watch
face" API. Checked Gadgetbridge's source directly - its only Fossil support is the
unrelated `qhybrid` Hybrid HR line, confirming Wear OS watches aren't managed
through it at all. No weather-protocol hijacking, no Kelvin-offset or signed-byte
tricks, no explicit-broadcast quirks.

## What's built

Full project at `E:\GlucoRelayWearOS`, package `uk.org.rundell.glucorelaywearos`,
same toolchain as the sibling projects (AGP 9.5.3, Kotlin 2.5.0, compileSdk 37.2,
minSdk 30 for Wear OS 3+).

- `settings/AppSettings.kt`, `network/McpClient.kt`, `model/Reading.kt` — ported near
  verbatim from GlucoRelayWatch (same MCP JSON-RPC contract, same hand-parsed-JSON
  reasoning: MySQL DECIMAL columns come back from PDO as strings, not numbers).
  `setApiKey()`/`setMcpEndpointUrl()` now `.trim()` on save (see "Real-hardware bug"
  below) - a real, concrete fix, not precautionary.
- `complication/GlucoseComplicationDataSourceService.kt` — a
  `SuspendingComplicationDataSourceService` serving `SHORT_TEXT` complication data:
  value + trend arrow (e.g. "12.9→") as the main text, unit ("mmol/L") as the title.
  Has debug logging (`Log.d(TAG, ...)` at each step) — useful, keep it for now.
- `worker/ComplicationRefreshWorker.kt` — WorkManager periodic job (15 min floor, same
  Android platform limit as GlucoRelayWatch) that calls
  `ComplicationDataSourceUpdateRequester.requestUpdateAll()`. Deliberately does **not**
  do its own MCP fetch — that would double the network call, since the complication
  service does its own fetch when the system actually invokes it.
- `MainActivity.kt` — the only screen: status (last synced) + settings (MCP endpoint
  URL, API key, poll interval via a cycling Chip, Save, Sync now) using
  `androidx.wear.compose.material`. Poll interval uses a tap-to-cycle Chip (15/30/45/60)
  rather than a `Stepper` — avoided `Stepper` because I wasn't fully confident of its
  exact API signature from memory and didn't want to burn a build cycle on it.

## What's verified

**Emulator** (`Wear_OS_Large_Round` AVD, stock "Offhand" watch face):
- Builds clean (`gradlew.bat :app:assembleDebug`), only deprecation warnings.
- MainActivity renders and scrolls correctly (`ScalingLazyColumn` + `BasicTextField` + `Chip`).
- Settings persist (DataStore + EncryptedSharedPreferences, same pattern as GlucoRelayWatch).
- Complication added to a watch face via the emulator's own editor (long-press →
  pencil → swipe to "Complications" page → tap the slot → pick "GlucoRelay
  Glucose"). Driving this editor via adb taps was unreliable (swipes kept exiting
  into the Tiles carousel instead of moving one page) — ended up doing this step by
  hand. Expect to do watch-face-editor navigation manually again on any new device,
  not scripted.
- Confirmed a genuine live fetch via logcat (not preview/fake data): "12.9" / "mmol/L"
  rendered from a real GlucoRelayEndpoint MCP reading.

**Real hardware** (Fossil Gen 6, Wear OS 3 on Android 11, connected via wireless
ADB debugging + screen mirroring), on Fossil's own "Machine" watch face:
- App installs and runs correctly on a real device (not just emulator-only quirks).
- Confirmed via logcat that pressing the Fossil watch face editor's **physical
  crown button** is what actually commits a complication selection -
  `shouldCommitChanges: true` and `"Successfully submitted editing session result
  to WCS"` only appeared after a crown press, not a touch-only back gesture.
- **Confirmed a genuine live fetch on real hardware**: logcat showed
  `onComplicationRequest: reading=Reading(capturedAt=2026-12-23 15:11:50,
  value=13.3, unit=mmol/L, trend=stable)`, 22 seconds before the request, and the
  watch face rendered "13.3→" / "mmol/L" in the complication slot. This is the real
  milestone - first confirmed working end-to-end on actual hardware, not just the
  emulator.

## Real-hardware bug found and fixed

Pasting the API key into the on-watch text field (via a mirrored-screen paste from
whatever source it was copied from) silently included a trailing newline. OkHttp
correctly rejects any `Authorization` header value containing a control character -
`java.lang.IllegalArgumentException: Unexpected char 0x0a at 7 in Authorization
value` ("Bearer " is exactly 7 characters, pinpointing the key itself as the
culprit). Every fetch failed with no visible symptom beyond the complication
quietly rendering nothing - which looked identical to "the watch face editor isn't
saving my selection", and briefly misled the investigation down that path before
the crash turned up in logcat.

Fixed by trimming unconditionally in `AppSettings.setApiKey()` and
`setMcpEndpointUrl()`, so even an already-corrupted stored value self-heals the
next time Settings is saved - confirmed this worked without needing to retype the
key, just reopening Settings and tapping "Save settings" again.

**Lesson for next time**: when a Wear OS complication appears to not be
saving/showing, check logcat for the complication service's own fetch attempt
*before* assuming it's an editor/UI problem - the data pipeline can fail silently
in a way that's visually indistinguishable from "nothing was ever selected".

## Known rough edges / not yet done

- **Not committed to git.** No `git init` yet. Sibling projects (GlucoRelayWatch)
  have a `.gitignore`, README, and `docs/DESIGN.md` - copy the `.gitignore`, `git
  init`, stage, commit this round; README + DESIGN.md are still a follow-up (see
  Next steps).
- **Trend arrow never exercised live** — only ever saw `trend=stable` (no arrow) in
  the real data, both emulator and hardware. The `trendArrow()` mapping (⇈↑→↓⇊) is
  unverified on an actual rendered complication; worth checking once a reading with
  a non-stable trend comes through.
- **No icon/SmallImage on the complication** — currently text-only. Wear OS
  complications support a small monochromatic icon alongside the text; could add the
  app's green droplet or a glucose-specific glyph. Not started.
- **No battery-optimisation-exemption prompt** — GlucoRelayWatch has one
  (OEM battery management can delay the periodic sync job); this project doesn't
  yet, and now that real hardware is in play (not just an always-on emulator) it
  actually matters. Worth adding.

## Next steps, in rough priority order

1. Git init + commit (see "Known rough edges" above).
2. Write README.md + docs/DESIGN.md, mirroring GlucoRelayWatch's structure, the
   Fossil-vs-Gadgetbridge research reasoning, and the real-hardware bug/lesson above.
3. Add a battery-optimisation-exemption button to MainActivity, matching
   GlucoRelayWatch's pattern - now that real hardware is involved, this is a real
   reliability concern, not a hypothetical one.
4. Trigger a non-stable-trend reading (or temporarily hardcode one in
   `getPreviewData`) to confirm the arrow renders correctly on a real complication.
5. Decide whether to keep testing against the Gen 6 via wireless debugging +
   mirroring, or set up a more permanent dev workflow (USB, or leaving wireless
   debugging enabled long-term) for faster iteration.

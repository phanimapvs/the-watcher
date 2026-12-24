# Round 1: Tracking Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An Android app that finds films and series, records what was watched and scored, and shows To watch, Watched and Settings in the merged design.

**Architecture:** One Gradle module. Pure Kotlin holds every rule that can be wrong (totals, next episode, typo matching, theme colours, time buckets). Room stores the library, OkHttp talks to TMDB, Compose draws. Every total is counted from the `viewing` table; no counter is ever stored.

**Tech Stack:** Kotlin 2.2.21, AGP 8.13.2, Gradle 9.5.1 on Android Studio's JBR, Compose BOM 2026.03.01 (foundation, animation and ui only, no Material library), Navigation Compose 2.9.2, Room 2.7.1, OkHttp 5.1.0 with dnsoverhttps, Coil 3.3.0, kotlinx-serialization 1.9.0.

**Spec:** https://claude.ai/artifact/FHiAdSyNx9bFNuPyHoAEmX (approved 2026-12-24). Design source: `design/close-to-original/gen9.py`, picture `merged-design.png`.

## Global Constraints

- Application id `dev.akshobhya.screenlog` (neutral, so the display name can change); minSdk 26, targetSdk 36. Display name lives only in `strings.xml`.
- Under 200 MB memory, under 5% late frames, opens in under a second, near-zero processor use when still. No infinite animations anywhere.
- Animations run once, on touch or on opening, and are skipped when Android's animator scale is 0.
- The TMDB key is typed by the person in Settings, encrypted with Android Keystore, never logged, never in code, excluded from backup.
- Credits: "This product uses the TMDB API but is not endorsed or certified by TMDB." and JustWatch for streaming data.
- No FlickTrove code, art, wording or layout. No accounts, ads or trackers.
- Touch targets at least 44 dp; every icon button has a label; text contrast at least 4.5:1 in all eight themes.
- No git commits until the person says yes. One phone install, at the end of the round.

## Review Focus

1. The person taps "watched" twice quickly: one viewing is stored, not two (Task 2).
2. A series has unaired or undated episodes: they are never "next" and never count as left (Task 2).
3. No key, a wrong key, or no network: a plain message with the way to fix it, and saved titles still open (Task 3).
4. A title with no poster, no length or no release date: it shows its name, and is left out of the length groups' total (Task 5).
5. A viewing just after midnight or in another time zone lands on the local calendar day (Task 2).

## Files

```
settings.gradle.kts, build.gradle.kts, gradle.properties, app/build.gradle.kts
app/src/main/AndroidManifest.xml, res/values/strings.xml, res/xml/{backup_rules,extraction_rules}.xml
app/src/main/java/dev/akshobhya/screenlog/
  App.kt            application object: database, client, image loader, settings
  MainActivity.kt   window and navigation
  data/Library.kt   Room entities, DAO, database
  data/Rules.kt     Totals, nextEpisode, time buckets, calendar days (pure)
  data/Tmdb.kt      client, JSON models, key check, secure DNS fallback
  data/Typos.kt     closest-title matching (pure) + assets/titles.txt
  data/Settings.kt  theme choice, encrypted key
  data/Repo.kt      the one place screens read from and write to
  ui/Theme.kt       palettes and text styles
  ui/Parts.kt       icons, buttons, pills, dock, rings, posters, undo bar
  ui/{Home,ToWatch,Search,Watched,Series,Film,Score,You,Settings}Screen.kt
app/src/test/...    one test file per pure file, plus TmdbTest with MockWebServer
app/src/androidTest/LibraryTest.kt
tools/fake_tmdb.py  local stand-in server for emulator tests, never shipped
```

### Task 1: Project and themes

**Produces:** `enum class ThemeName(accent: Long)`; `data class Palette(accent, ink, bg, dim, line, surf, glowA, glowB, soft, edge, mid, strong)`; `fun paletteFor(t: ThemeName): Palette`; `fun contrast(a: Color, b: Color): Double`; `LocalPalette`.

- [ ] Test `ThemeTest`: for each of the 8 themes, `contrast(accent, soft)`, `contrast(ink, accent)`, `contrast(dim, surf)` and `contrast(accent, surf)` are all `>= 4.5`; Teal returns the exact hex values of the mockup.
- [ ] Implement by moving each teal tint to the accent's hue, as `tint()` in `gen6.py` does.
- [ ] `./gradlew testDebugUnitTest assembleDebug` succeeds.

### Task 2: Library and rules

**Produces:** entities `Title(key, kind, name, year, poster, backdrop, minutes, genres, overview, released, listedAt, ...)`, `Episode(show, season, number, name, minutes, aired)`, `Viewing(id, title, season, episode, at, minutes)`, `Rating(title, season, episode, score, mood, note)`, `Recent(title, at)`; `Totals.of(viewings, ratings)`; `nextEpisode(episodes, viewings, today): Episode?`; `leftToWatch(...)`; `lengthGroup(minutes): Quick|Evening|Long|Unknown`; `viewingsByDay(viewings, zone)`.

- [ ] Test `RulesTest`: 2 films, one watched twice, and 3 episodes give `films == 2`, `rewatches == 1`, `episodes == 3`, and minutes equal to the sum of all six viewings.
- [ ] Test: an unaired and an undated episode are never returned by `nextEpisode` or counted in `leftToWatch`; specials (season 0) are ignored.
- [ ] Test: 00:30 in Asia/Kolkata falls on that local day. Length groups split at under 90, under 135, and longer minutes.
- [ ] Instrumented `LibraryTest`: marking the same episode watched twice within a second stores one viewing; undo removes exactly that viewing; a rewatch adds a second one.

### Task 3: TMDB

**Produces:** `class Tmdb(http, base, key: () -> String?)` with `suspend fun search(q)`, `film(id)`, `series(id)`, `season(id, n)`, `check(key)`, returning data or throwing `TmdbProblem.NoKey | BadKey | Offline | Server`.

- [ ] Test with MockWebServer: 32-character key goes as `api_key`, a long token goes as a Bearer header; 401 gives `BadKey`; no key gives `NoKey` without any request; a missing runtime, date and poster parse as null.
- [x] Secure DNS: DNS over HTTPS first, the phone's lookup when that fails (Jio answers for TMDB with a public address of its own, 49.44.79.236).

### Task 4: Typo-proof search

**Produces:** `fun closestTitle(typed: String, titles: List<String>): String?`

- [ ] Test: "interstelar" to "Interstellar", "holow pnes" to "Hollow Pines", "brekin bad" to "Breaking Bad", "godfathr" to "The Godfather"; "zzqx" gives null; an exact title gives itself.
- [ ] Repo search asks TMDB first, and only when nothing comes back tries the closest title and says "Showing results for".

### Task 5: Screens

- [ ] Search, Film, Series, Scoring, To watch, Watched and Settings to match `merged-design.png`. Home shows the next episode and "Also on the go"; You shows the totals and opens Settings. Their full versions are rounds 2 and 3.
- [ ] Every mark, unmark and removal shows an undo bar for 5 seconds.
- [ ] Animations: poster grows into its page, rings and score bars fill once, dial follows the finger with a tick, watched button bounces, tab changes fade.

### Task 6: Prove it

- [ ] Run all unit tests and the instrumented test.
- [ ] Walk every screen on the emulator against `tools/fake_tmdb.py`; compare with the picture; repeat with no key, a wrong key, no network, large text, and animations off.
- [ ] Release build: record memory, late frames, idle processor use and start time.
- [ ] One install on the phone, then the connection test with the person's own key.

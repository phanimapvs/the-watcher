# Cinema DNA 0.10.0: audit of version 0.9.0

Written before any code was changed.

## What exists

| Feature | Where | Notes |
|---|---|---|
| Taste map | You, "Taste map" (`TasteScreen.kt`) | Averages, genres by score or time, new and rare genres, directors, actors, decades, highest-rated films |
| Taste evolution | You, "Taste evolution" (`TimelineScreen.kt`) | Two years, halves of a year, own dates; numbers, genre share by time, changes in words |
| Genre rings | You (`TopGenres`) | The four highest-scored genres |
| Yearbook, Rewatches, Ask Your Cinema, Smart Collections | own pages | All use the same genre and people figures, so better rankings reach them too |

## What the database has (version 9)

| Needed for | Stored? | Where |
|---|---|---|
| Viewings with date, minutes and score | Yes | `Viewing`, one row each time |
| Score of a whole series, older scores | Yes, without a date | `Rating` |
| Genres, release date, length, language, country, streaming | Yes | `Title` |
| Directors, actors, composers with TMDB numbers | Yes | `Artist`, `Credit` |
| Date the details were loaded | Yes | `Title.fetchedAt` |
| **Story keywords** | **No** | needs one new column |
| Subtitle and translation information | No | TMDB has no subtitle data |

## How it calculates today

| Calculation | Finding |
|---|---|
| Score of a title | Good: the latest score; for a series its own score, or else the average of the latest episode scores |
| Unique titles | Good: rewatches never add a title |
| Ranking of genres and people | **Plain average.** Three tens beat twenty nines |
| Overall average | **Counts every episode score**, so one long series can outweigh all films |
| "Watched most" | By time only, not by number of titles |
| Directors | From one name per film: a second director is missed, and two people with one name are mixed |
| Actors | From the first six names, not linked to their pages |
| Composers | Stored and correctly classified, but never analysed |
| Score of a series inside a time period | A rewatched episode counts twice |
| Refreshing details | One title that TMDB has removed stops all titles after it from being refreshed |

## Parts to reuse

`Card`, `Meter` (bar row), `Columns` (upright bars), `Fact`, `Switch`, `Chip`, `Sheet`, `Poster`, `Small`, `TopGenres`, the title page and the person page.

## Changes

1. Group calculations move to one file, `data/Dna.kt`: raw and adjusted average (k = 5), confidence, median, most common score, spread, trend, films or series, dates.
2. People come from credits with TMDB numbers; names are only the fallback for older pages.
3. One new column, `Title.keywords`, holding TMDB's number and name for each keyword. The date is the title's own `fetchedAt`, so it refreshes with the rest, is in backups, and can't hold doubles. Database version 10, by automatic migration.
4. `TasteScreen` becomes Cinema DNA with five tabs. Taste evolution becomes the fifth tab; its line under You stays and opens there.
5. One new page lists the titles behind any number, and one shows suggestions for a discovery zone.
6. Suggestions ask TMDB only when a zone is opened, and send only a genre, language or decade.
7. The three accuracy problems above (overall average, doubled episodes, blocked refresh) are fixed at their source.

No change to viewings, scores, navigation, themes, app identity or signing key.

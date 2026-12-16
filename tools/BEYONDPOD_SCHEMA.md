# BeyondPod backup schema

Findings from `C:\Projects\apps\beyondpod-export\work.db`, a copy of `beyondpod.db.autobak` from a BeyondPod 4.3.321 backup made on 14 Dec 2026. The database was opened read-only. SQLite `user_version` is 10, and `integrity_check` reports ok.

**Privacy:** this file is committed to a public repository, so feed URLs are reduced to their host, and personal details in feed names are removed. Ten feeds are Patreon feeds whose URLs carry a personal access token in the query string, and one Substack feed is a private feed. The importer's output, `smartplay-import.json` and `beyondpod-feeds.opml`, contains the full URLs and must stay out of the repository.

## Tables

| Table | Rows | Used by the importer |
| --- | --- | --- |
| `feeds` | 28 | Yes: feed URL, name, category, per-feed speed and cleanup |
| `smartplaylist` | 12 | Yes: SmartPlay rules |
| `categories` | 1 | Yes: category names, in BeyondPod's order |
| `tracks` | 37 | By `beyondpod_played.py`: downloaded episodes from 18 feeds, with `played` and `playedTime` |
| `episode_history` | 71 | No: played and downloaded episode URLs |
| `scheduled_tasks` | 4 | Yes: the fastest active update schedule sets the refresh interval |
| `change_history` | 0 | No |
| `android_metadata` | 1 | No |

The global defaults that per-feed values fall back to are in `Settings.xml.autobak`, not in the database:

| Setting | Value | Falls back for |
| --- | --- | --- |
| `DefaultPlaybackSpeed` | 2.3 | Per-feed speed |
| `PlaybackSpeed1`, `PlaybackSpeed2` | 1.8, 2.3 | The player's two speed presets |
| `DefaultKeepAtMostPodcasts` | 5 | `feeds.maxTracks` |
| `DefaultMaximumPodcastAge` | 7 (days) | `feeds.maxTrackAge` |
| `DefaultNumberPodcastsToDownload` | 3 | `feeds.maxDownload` |
| `PrimarySmartplayId` | 1 | `smartplaylist.playlistId` of the main list |

These keys in the same file become Earmark app settings (P6d):

| Setting | Value | Earmark setting in `appSettings` |
| --- | --- | --- |
| `DefaultPlaybackSpeed` | 2.3 | `playbackSpeed` |
| `PlaybackSpeed1`, `PlaybackSpeed2` | 1.8, 2.3 | `playbackSpeedPresets`, added to Earmark's presets |
| `PauseOnHeadsetDisconnect` | false | `pauseOnHeadsetDisconnect` |
| `AllowCellularConnections` | true | `mobileFeedRefresh` |
| `DownloadEnclosuresOnWiFiOnly` | false | `mobileEpisodeDownload` and `mobileAutoDownload` (with cellular allowed) |
| `DefaultNumberPodcastsToDownload` | 3 | `autoDownload` when above 0, with `episodeLimit` Unlimited because Keep only latest trims each podcast |
| `DownloadEnclosuresWhenChargingOnly` | false | `autoDownloadOnBattery` (the opposite) |
| `ForwardSkipInterval`, `BackwardSkipInterval` | 30, 10 | `fastForwardSeconds`, `rewindSeconds` |

`scheduled_tasks` has three active update schedules (every 2, 3 and 3 hours, `recPeriod` × `recInterval` in milliseconds) and one inactive one; the fastest becomes `refreshIntervalMinutes` 120. `AllowEpisodeStreaming` is 0, which isn't decoded, so streaming over mobile data is left alone.

That file also holds sign-in values (`GReaderCookie`, `GReaderAuthValue`, `CDSUserName` and others). The importer must read only the keys in these two tables.

## `categories`

```sql
CREATE TABLE categories (_id INTEGER PRIMARY KEY, categories TEXT);
```

One row holding every category as `Name^color|`, in BeyondPod's order:

```text
Politics^-8664021|Top^0|Science and Technology^0|Misc^0|Stories^-10760020|Development^0|^0|Uncategorized^0|Archived^0|
```

Feeds per primary category: Science and Technology 18, Politics 4, Top 2, Misc 2, Archived 2. Stories and Development have no feeds. `Uncategorized` is BeyondPod's placeholder, and the empty name is a leftover entry.

## `feeds`

```sql
CREATE TABLE feeds (_id INTEGER PRIMARY KEY, feedId TEXT, path TEXT, name TEXT, autodelete INTEGER, view INTEGER,
  type INTEGER, url TEXT, imageUrl TEXT, hasUnread INTEGER, pubDate INTEGER, srvPubDate INTEGER, category TEXT,
  custDownload INTEGER, forceUniqueNames INTEGER, leftTruncateLongTrackNames INTEGER, forceItemSort INTEGER,
  lastItemId TEXT, trackSort INTEGER, feedPlayer INTEGER, username TEXT, maxDownload INTEGER, maxGReaderItems INTEGER,
  maxTracks INTEGER, maxTrackAge INTEGER, savePlayedPosition INTEGER, fingerprintType INTEGER, audioSettings TEXT);
```

| Column | Meaning | Values seen |
| --- | --- | --- |
| `feedId` | GUID; `smartplaylist.feedId` points here | |
| `name` | Feed title as BeyondPod shows it | One is a Google redirect URL, not a title (Political Orphanage) |
| `url` | Feed URL; the importer's match key | |
| `category` | `Primary\|Secondary` | Secondary is always `Uncategorized` |
| `type` | Feed type | 3 for all (podcast) |
| `autodelete` | Cleanup mode | 2 for most, 0 for 5 feeds |
| `maxDownload` | Episodes to download per update | 3 for most, 2 for three feeds, 5 for Cordkillers |
| `maxTracks` | Keep at most N episodes (cleanup) | NULL (global default, 5) for all except Cordkillers, 7 |
| `maxTrackAge` | Maximum episode age in days | 7 for most; 3 for two feeds; 13, 20 and 360 for one feed each; 99999 (no limit) for two |
| `feedPlayer` | Per-feed playback speed × 100 when above 0; -1 means `DefaultPlaybackSpeed`; 0 is not decoded | -1 for 23 feeds; 0 for 3; 150 and 180 for one each |
| `audioSettings` | | `0\|` for all |
| `trackSort`, `forceItemSort` | Episode sort order overrides | Set for 2 feeds only |

Sample rows (URL reduced to its host):

| feedId (start) | name | category | autodelete | maxDownload | maxTracks | maxTrackAge | feedPlayer | url host |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 4436a9f4 | Security Now | Science and Technology\|Uncategorized | 2 | 3 | NULL | 99999 | -1 | feeds.twit.tv |
| 4f6c9bc2 | Cordkillers Audio Podcast | Science and Technology\|Uncategorized | 2 | 5 | 7 | 13 | -1 | www.patreon.com (token) |
| 16c83e7e | Politics Politics Politics (private feed) | Politics\|Uncategorized | 0 | 3 | NULL | 7 | 0 | api.substack.com (private) |
| a0f53ec4 | Daily Tech Headlines | Top\|Uncategorized | 0 | 3 | NULL | 7 | 150 | www.patreon.com (token) |
| e236b67e | Home Assistant Podcast | Science and Technology\|Uncategorized | 0 | 3 | NULL | 7 | 180 | feeds.redcircle.com |
| f4e929a6 | Weird Things | Science and Technology\|Uncategorized | 0 | 3 | NULL | 7 | 0 | feeds2.feedburner.com |

**Per-feed speed:** `feedPlayer` above 0 is the speed × 100: Daily Tech Headlines 1.5x and Home Assistant Podcast 1.8x. -1 means `DefaultPlaybackSpeed` (2.3x). The 3 feeds at 0 (Daily Tech News Show, Politics Politics Politics, Weird Things) may mean normal speed; it isn't decoded, and they use the global speed in Earmark either way. `audioSettings` is the same for every feed, so it holds no speed. No other backup file stores a per-feed speed.

**Set by hand after the import:** The Attention Mechanism with Andrew Mayne at 1.8x, which BeyondPod doesn't have.

## `smartplaylist`

```sql
CREATE TABLE smartplaylist (_id INTEGER PRIMARY KEY, playlistId INTEGER, playlistName TEXT, feedId TEXT,
  sortOrder INTEGER, categoryId TEXT, numEpisodes INTEGER, episodeFilter INTEGER, playbackType INTEGER, config STRING);
```

One row per rule. Decoded by matching against the SmartPlay list in PLAN.md Phase 5, which was copied from BeyondPod's screen:

| Column | Meaning |
| --- | --- |
| `playlistId` | The list; 1 is the primary SmartPlay (`PrimarySmartplayId`) |
| `playlistName` | The list's name, stored only on its `sortOrder` 0 row; NULL on the others |
| `sortOrder` | Rule position, from 0 |
| `feedId` | Single-podcast rule: `feeds.feedId`. NULL for a category rule |
| `categoryId` | Category rule: the category name (not an id). NULL for a podcast rule |
| `numEpisodes` | Count |
| `playbackType` | Order: 3 = Latest, 2 = Oldest |
| `episodeFilter` | -2 on every row; no other value to decode |
| `config` | NULL on every row |

All 12 rows:

| playlistId | playlistName | sortOrder | Source | numEpisodes | playbackType |
| --- | --- | --- | --- | --- | --- |
| 1 | SmartPlay | 0 | Category: Top | 2 | 3 (Latest) |
| 1 | | 1 | Politics Politics Politics | 2 | 3 (Latest) |
| 1 | | 2 | Security Now | 1 | 3 (Latest) |
| 1 | | 3 | Were Not Wrong Patreon Feed | 2 | 2 (Oldest) |
| 1 | | 4 | Category: Politics | 1 | 3 (Latest) |
| 1 | | 5 | Cordkillers Audio Podcast | 5 | 2 (Oldest) |
| 1 | | 6 | Home Assistant Podcast | 2 | 3 (Latest) |
| 1 | | 7 | Weird Things | 3 | 3 (Latest) |
| 1 | | 8 | this WEEK in TECH | 2 | 3 (Latest) |
| 1 | | 9 | Category: Science and Technology | 4 | 3 (Latest) |
| 1 | | 10 | Category: Misc | 1 | 3 (Latest) |
| 2 | Manager Tools | 0 | Category: Development | 10 | 3 (Latest) |

The 10 rules in PLAN.md match rows 0 to 9 exactly. Row 10 (Category: Misc, Latest 1) is an 11th rule. The second list, Manager Tools, points at Development, which has no feeds.

## Notes for the importer (P6b)

- Match feeds by `url`, never by `name`. The importer also writes `beyondpod-feeds.opml` from the same (current) URLs, so every feed it subscribes to matches the JSON exactly.
- Current addresses (P6e): BeyondPod keeps the address a feed had when you subscribed. Earmark moves a feed on refresh when the server answers with a permanent redirect (301 or 308, or `http` to its `https` twin) or the feed names an `itunes:new-feed-url`, and Import lists matches rules, speeds and Keep only latest values by the address Earmark has now. So the importer follows the same moves for every feed before it writes the JSON and the OPML; `--offline` keeps BeyondPod's addresses. It fetches with a browser user agent, because some publishers block Earmark's before they redirect, then checks that Earmark's user agent can load the result. A feed that is gone, isn't a feed or redirects in a loop keeps its address and is listed under "Feeds that need a correction".
- Corrections (P6e): `feed-corrections.json`, next to the database or passed with `--corrections`, maps a podcast name, as the OPML shows it, to its new address, or to `null` to leave the podcast out of all three files. Keep it with the backup, outside the repository; a corrected address is then followed like any other.
- Category rules use the category name directly; tags-to-apply.txt takes each feed's primary category, skipping `Uncategorized`.
- Keep-latest: `maxTracks` NULL means the global default of 5, which would turn on Keep only latest 5 for 27 feeds. Earmark's options are Off, 1, 2, 3, 5, 7 and 10, so 5 and 7 both map directly.
- Speed: write `feedPlayer / 100` for feeds above 0. Feeds at -1 or 0 get no speed, so they follow Earmark's global speed (set it to 2.3x), and changing the global speed later changes them too.
- `maxTrackAge`, `maxDownload` and `autodelete` have no Earmark equivalent and are not imported.
- Played episodes (P6f): `BeyondPodItemHistory.bin.autobak` lists, per feed, the Java `hashCode` of each read episode's guid, but BeyondPod marks most episodes read as soon as they arrive, so it doesn't say what was played. `tools/beyondpod_played.py` uses `tracks` instead: it copies an Earmark database export, keeps the episodes BeyondPod still has downloaded and unplayed (matched by guid hash, then enclosure URL, then title) unplayed at BeyondPod's position, leaves episodes newer than `feeds.pubDate` (the newest episode BeyondPod knew) as they are, and marks every other episode played and removes it from the queue. Import the copy with Database import.
- App settings (P6d): Earmark's Import lists compares each `appSettings` value with the current setting and lists only the differences; nothing changes until they are confirmed. Unknown keys are ignored. A value Earmark doesn't offer (a refresh interval, skip time or episode limit outside its lists, or a speed outside 0.5x to 4.0x) rejects the whole import before anything is changed. The importer snaps the refresh interval to the nearest value Earmark offers and skips other values it can't map, with a warning.

# Fork changes

Every upstream AntennaPod file this fork modifies. Use it as the checklist when merging an upstream release: if one of these files conflicts, re-apply the change listed here.

| Upstream file | Change | Reason |
| --- | --- | --- |
| `app/build.gradle` | Last line: `apply from: "../fork.gradle"`. Dependencies on `:smartplay:service` and `:smartplay:service-interface` | Applies the fork's app ID, app name, provider authority and version. Includes SmartPlay in the app |
| `gradle.properties` | Last line: `systemProp.org.gradle.internal.repository.max.tentatives=8` | Maven Central sometimes refuses CI downloads with 429. Gradle then retries for about 2 minutes instead of 3 seconds. The setting is internal to Gradle, so check that it still exists after a Gradle upgrade |
| `settings.gradle` | Includes `:smartplay:service-interface` and `:smartplay:service` | SmartPlay lives in its own modules |
| `settings.gradle` | Google's copy of Maven Central before `mavenCentral()` in both `repositories` blocks, only when the `CI` environment variable is set | Maven Central often refuses CI downloads with 429. Anything missing from the copy still comes from Maven Central. Local builds are unchanged |
| `settings.gradle` | Last line: `apply from: "fork-ci.gradle"` | On CI, Robolectric downloads its Android system image from Google's copy of Maven Central. It downloads that image itself while the tests run, so the `repositories` blocks don't cover it |
| `storage/database/.../DBWriter.java` | New method `setQueue(List<FeedItem>)`, above `resetPagedFeedPage` | Lets SmartPlay replace the whole queue in one write. It updates queue tags and the "new" state like `addQueueItem` |
| `app/.../ui/screen/queue/QueueFragment.java` and `res/menu/queue.xml` | Play SmartPlay, Generate SmartPlay, Edit SmartPlay and History menu items; the end of `onMenuItemClick` calls `SmartPlayMenuHandler` | Opens SmartPlay from the queue |
| `app/.../activity/MainActivity.java` | `SmartPlayListFragment` case in `createFragmentInstance`; `SmartPlayMenuHandler.handleIntent` call near the end of `handleNavIntent`; `PlayerLayout.replace(this, transaction, audioPlayerFragment)` in place of the `transaction.replace` line for the player | Registers the SmartPlay screen and handles the launcher shortcut |
| `app/src/main/res/xml/shortcuts.xml` | Play SmartPlay shortcut, first in the list | Launchers usually show only the first four shortcuts |
| `app/.../ui/screen/feed/preferences/FeedSettingsPreferenceFragment.java` and `res/xml/feed_settings.xml` | Keep only latest setting; `KeepLatestPreference.setup` call in `onCreatePreferences` | Lets each podcast keep only its newest downloads |
| `app/.../ui/screen/preferences/PlaybackPreferencesFragment.java` | `SilentGuardPreferences.addTo(getPreferenceScreen())` and `DeviceSpeedPreferences.addTo(this)` in `onCreatePreferences` | Adds the Silent playback guard and Speed by output device settings to Settings → Playback |
| `app/.../ui/screen/preferences/UserInterfacePreferencesFragment.java` | `PlayerPreferences.addTo(getPreferenceScreen())` in `onCreatePreferences` | Adds the Player settings (Classic or Compact layout) to Settings → User interface |
| `parser/feed/build.gradle` and `parser/feed/.../namespace/Itunes.java` | Dependency on `:smartplay:service-interface`; `EpisodeMetaCollector.onItunesElement` call in `handleElementEnd` | Stores `<itunes:episode>` and `<itunes:season>` for the Compact player's episode number line |
| `parser/feed/.../namespace/PodcastIndex.java` | `EpisodeMetaCollector.onItunesElement` call in `handleElementEnd` | Stores `<podcast:episode>` and `<podcast:season>` the same way, so feeds without the iTunes tags still give a number. The number is used in the player and in the Keep note |
| `app/.../PreferenceUpgrader.java` | In `checkUpgrades`, the stored version goes through `ForkUpgrade.upstreamVersion` and the new version is `BuildConfig.UPSTREAM_VERSION_CODE` (set in `fork.gradle` from upstream's `versionCode`) | Earmark's version codes (100000 + build) are lower than upstream's (3130095 for 3.13.0), so without this every Earmark update re-ran every upstream upgrade step: the refresh interval was multiplied by 60, the cleanup value by 24, and theme, queue lock and swipe actions were reset. Now the upgrader compares upstream versions, so Earmark updates run nothing and a merged upstream release runs only its own steps. In `upgrade`, the new-installation branch calls `ForkUpgrade.newInstall`, which sets Earmark's defaults on a fresh install only: Queue as the default page, dynamic colors, remaining time, time adjusted for speed, and the navigation order (Queue, Subscriptions, Statistics, Downloads, Playback history, Home; Inbox, Add podcast, Episodes and Favorites hidden). Updates never run it, so nobody's settings change |
| `app/.../ClientConfigurator.java` | `SmartPlayTrigger.setInstance(new SmartPlayTriggerImpl())` and `EpisodeActivityLog.setInstance(new EpisodeActivityLogImpl(context))` and `PlaybackGuard.setInstance(new SilentPlaybackGuardImpl(context))` and `EpisodeMetaCollector.setInstance(new EpisodeNumbers(context))` and `DeviceSpeed.setInstance(new DeviceSpeedImpl(context))` and `FeedUrlListener.setInstance(new FeedMoves(context))` | Connects the hooks below to SmartPlay. Without it they do nothing |
| `storage/database/build.gradle` and `playback/service/build.gradle` | Dependency on `:smartplay:service-interface` | Lets the episode history hooks below call SmartPlay |
| `storage/database/.../DBWriter.java` | `EpisodeActivityLog` calls at the start of `markItemsPlayed` and `deleteFeedMediaOfItem`; `FeedUrlListener.onFeedUrlChanged` at the end of `updateFeedDownloadURL` | Episode history: marked played or unplayed, and deleted. The reason comes from which code called them. When a feed's address changes (a permanent redirect, a new-feed-url tag, or an edit), SmartPlay rules, Keep only latest, episode numbers and history follow it |
| `playback/service/.../Media3PlaybackService.java` | `PlaybackGuard.onPlaybackStarted` (silent playback guard) and `EpisodeActivityLog.onPlaybackStarted` in `onIsPlayingChanged`; `onPlaybackEnded` before the `addItemToPlaybackHistory` check in `updateDatabaseAfterPlayback`; `DeviceSpeed.onSpeedSet` around the speed in the player's `setPlaybackSpeed` override | Episode history: started and completed, with the audio output and volume. Per-device speed: every speed change (new episode, speed dialog, media buttons) plays at base speed × the device's percentage, while the stored speed stays the base |
| `app/.../ui/screen/episode/ItemPagerFragment.java` and `res/menu/feeditem_options.xml` | History menu item; `onMenuItemClick` asks `EpisodeHistoryDialog` first | Shows one episode's history |
| `net/download/service/build.gradle` | Dependency on `:smartplay:service-interface` | Lets the two hooks below call SmartPlay |
| `net/download/service/.../feed/FeedUpdateWorker.java` | `SmartPlayTrigger.onFeedsRefreshed` call after the auto-download in `doWork` | Prunes the episode history and saves episode numbers after a refresh. It no longer regenerates the queue: only finished downloads do, so a refresh that finds nothing new keeps your manual order |
| `net/download/service/.../episode/EpisodeDownloadWorker.java` | `SmartPlayTrigger.onEpisodeDownloaded` call after a successful download in `performDownload` | Cleans up old downloads and regenerates the queue after a download |
| `README.md` | Tagline and fork notice at the top | Says who Earmark is for, and identifies this repo as a fork of AntennaPod (GPLv3) |
| `CLAUDE.md` | "Fork rules" section below `@AGENTS.md` | Fork-specific instructions for Claude Code |
| `app/.../ui/screen/preferences/MainPreferencesFragment.java` | App ID check uses Earmark's hashes and wording; Contribute opens `fork_source_url`; User forum has no click listener | Earmark passes the check, and anyone who forks Earmark gets the same reminder |
| `ui/preferences/src/main/res/xml/preferences.xml` | User forum entry hidden | Earmark users should not ask the AntennaPod forum for support |
| `ui/preferences/src/main/res/xml/preferences_about.xml` and `.../screen/about/AboutFragment.java` | `about_fork` and `about_upstream` entries | GPLv3 notice that this is a modified version, with links to both sources |
| `ui/preferences/.../screen/bugreport/BugReportFragment.java` and `res/layout/bug_report_fragment.xml` | GitHub button opens this repo's issues; forum button hidden | Bug reports reach this repo, not AntennaPod |
| `ui/preferences/.../screen/bugreport/BugReportViewModel.java` | Copied reports say "Earmark version" | Reports identify the fork |
| `ui/i18n/src/main/res/values/strings.xml` | `fork_source_url`, `about_fork_*` and `about_upstream_*` added; `report_bug_message` and `antennapod_version` reworded; `smartplay_*`, `keep_latest_*`, `episode_history_*`, `episode_event_*`, `episode_reason_*`, `episode_route_*`, `episode_event_paused_silent`, `silent_guard_*`, `compact_player_*`, `player_*`, `device_category_*`, `device_speed_*`, `device_unnamed_bluetooth`, `device_wired`, `device_other` and `episode_speed` added | Text for the screens above and for SmartPlay |
| `app/src/androidTest/.../ui/AboutFragmentTest.java` | Tests for the fork notice and Report bug; checks scroll to the entry first | Covers the screens above |
| `.github/ISSUE_TEMPLATE/*.yml` | Links and app name refer to Earmark | Bug reports reach this repo, not AntennaPod |

## Resources that replace upstream ones

These are new files in `app/src/main/res`. They have the same names as upstream resources in `ui/common` and `ui/notifications`, so the app module's copies win and no upstream file changes. After an upstream merge, check that upstream has not renamed the resources or added new densities of them.

| Earmark file | Replaces | What it shows |
| --- | --- | --- |
| `mipmap-anydpi-v26/ic_launcher.xml` | The adaptive launcher icon | Earmark icon from `drawable/earmark_icon_foreground.xml` on `earmark_icon_background`. The themed (monochrome) icon is `drawable/earmark_icon_monochrome.xml`: the same shapes with real cut-outs, since themed icons ignore color |
| `mipmap-anydpi/ic_launcher.xml` | The PNG launcher icons on Android 6 and 7 | The same icon as a rounded square |
| `drawable/launcher_animate.xml` | The animated splash screen icon | The Earmark icon, without animation |
| `drawable-anydpi/ic_notification.xml` | The playback notification and media session icon | Headphones and banner silhouette |
| `drawable-anydpi/ic_notification_new.xml` | The new episodes notification icon | The banner with the RSS symbol |
| `drawable-anydpi/logo_monochrome.xml` | The white logo in the rating dialog and Echo | The Earmark icon in white |

`values/earmark_icon_colors.xml` sets the icon's colors; `app/src/debug/res/values/earmark_icon_colors.xml` swaps black and white so Earmark Debug is easy to tell apart. The source artwork and PNG exports (512 px store icon, line-art versions) are in `branding/`.

## If you fork Earmark

Settings hides the About and Report bug screens and shows a GPL violation notice when the application ID is not Earmark's. `ForkIdentityTest` and `AboutFragmentTest` fail for the same reason. Keep the check and the tests, and make them yours:

1. Set your own application ID and app name in `fork.gradle`.
2. Set `fork_source_url` in `ui/i18n/src/main/res/values/strings.xml` to your public repository. About, Contribute and Report bug all use it.
3. Replace "Earmark" in the other strings listed above, in `BugReportViewModel.java` and in `.github/ISSUE_TEMPLATE/`. In the About entries, credit both AntennaPod and Earmark, and state the date of your changes.
4. Update the wording of the notices in `MainPreferencesFragment.java` so that they name your app.
5. Set `PACKAGE_HASH_RELEASE` and `PACKAGE_HASH_DEBUG` in `MainPreferencesFragment.java` to the `String.hashCode()` of your release and debug application IDs. When `ForkIdentityTest` fails, its message includes the value for that variant.

Your app must stay open source under the GPLv3, keep the existing copyright, license and contributor screens, and say prominently that it is a modified version.

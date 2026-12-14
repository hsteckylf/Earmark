@AGENTS.md

# Fork rules (override AGENTS.md where they conflict)
- This is Earmark, a personal fork of AntennaPod. Application ID: io.github.hsteckylf.earmark (debug: .debug suffix).
- Install/run: ./gradlew --console=plain :app:installPlayDebug && adb shell monkey -p io.github.hsteckylf.earmark.debug 1
- Crash logs: adb logcat -d --pid=$(adb shell pidof -s io.github.hsteckylf.earmark.debug)
- Put new code in smartplay/ modules or app/src/main/java/de/danoeh/antennapod/ui/screen/smartplay/.
- Edits to upstream files must be one-line hooks (exceptions: the new DBWriter.setQueue method, the Keep-latest preference in FeedSettingsFragment, and the fork details on the Settings, About and Report bug screens). List every upstream file you touched in FORK_CHANGES.md.
- Never bump PodDBAdapter.VERSION or edit DBUpgrader; SmartPlay data lives in SmartPlay.db.
- Never edit .github/workflows/ files other than fork-build.yml and upstream-sync.yml.
- Keep the application ID check in MainPreferencesFragment and ForkIdentityTest. If the application ID changes, follow "If you fork Earmark" in FORK_CHANGES.md.
- Branch per phase (feature/sp-<phase>); never commit directly to main.

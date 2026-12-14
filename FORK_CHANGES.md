# Fork changes

Every upstream AntennaPod file this fork modifies. Use it as the checklist when merging an upstream release: if one of these files conflicts, re-apply the change listed here.

| Upstream file | Change | Reason |
| --- | --- | --- |
| `app/build.gradle` | Last line: `apply from: "../fork.gradle"` | Applies the fork's app ID, app name, provider authority and version |
| `README.md` | Fork notice at the top | Identifies this repo as a fork of AntennaPod (GPLv3) |
| `CLAUDE.md` | "Fork rules" section below `@AGENTS.md` | Fork-specific instructions for Claude Code |

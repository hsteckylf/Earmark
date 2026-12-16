#!/usr/bin/env python3
"""Convert a BeyondPod backup into Earmark's SmartPlay import file and a list of tags to apply."""

import argparse
import json
import sqlite3
import sys
import xml.etree.ElementTree as ElementTree
from collections import defaultdict
from pathlib import Path
from urllib.parse import urlsplit

LATEST = 3
OLDEST = 2
PICK_ORDERS = {LATEST: "LATEST", OLDEST: "OLDEST"}
PLACEHOLDER_CATEGORIES = {"", "Uncategorized"}
SETTINGS_KEYS = ("PrimarySmartplayId", "DefaultKeepAtMostPodcasts")
APP_SETTINGS_KEYS = ("DefaultPlaybackSpeed", "PlaybackSpeed1", "PlaybackSpeed2", "PauseOnHeadsetDisconnect",
                     "AllowCellularConnections", "DownloadEnclosuresOnWiFiOnly", "DownloadEnclosuresWhenChargingOnly",
                     "DefaultNumberPodcastsToDownload", "ForwardSkipInterval", "BackwardSkipInterval")
REFRESH_MINUTES = (60, 120, 240, 480, 720, 1440, 4320)
SKIP_SECONDS = (5, 10, 15, 20, 30, 45, 60)
MIN_SPEED = 0.5
MAX_SPEED = 4.0
EPISODE_LIMIT_UNLIMITED = -1


def read_settings(path):
    values = {}
    for element in ElementTree.parse(path).getroot():
        name = element.get("name")
        if name in SETTINGS_KEYS or name in APP_SETTINGS_KEYS:
            values[name] = element.get("value", element.text)
    missing = [key for key in SETTINGS_KEYS if values.get(key) is None]
    if missing:
        sys.exit("Settings file has no " + ", ".join(missing))
    return int(values["PrimarySmartplayId"]), int(values["DefaultKeepAtMostPodcasts"]), values


def primary_category(category):
    name = (category or "").split("|")[0].strip()
    return None if name in PLACEHOLDER_CATEGORIES else name


def display_name(name, url):
    if name and not name.lower().startswith(("http://", "https://")):
        return name
    return "Untitled (feed at %s)" % urlsplit(url).hostname


def as_bool(value):
    return None if value is None else value.strip().lower() == "true"


def as_number(value):
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def refresh_minutes(connection, warnings):
    periods = [period * interval // 60000 for period, interval in connection.execute(
        "SELECT recPeriod, recInterval FROM scheduled_tasks WHERE active = 1")
        if period and interval and period > 0 and interval > 0]
    if not periods:
        return None
    fastest = min(periods)
    minutes = min(REFRESH_MINUTES, key=lambda allowed: (abs(allowed - fastest), allowed))
    if minutes != fastest:
        warnings.append("Refresh every %d minutes is not offered; using %d" % (fastest, minutes))
    return minutes


def app_settings(values, connection, warnings):
    result = {}
    minutes = refresh_minutes(connection, warnings)
    if minutes:
        result["refreshIntervalMinutes"] = minutes
    speeds = []
    for key in ("DefaultPlaybackSpeed", "PlaybackSpeed1", "PlaybackSpeed2"):
        speed = as_number(values.get(key))
        if speed is None:
            continue
        if not MIN_SPEED <= speed <= MAX_SPEED:
            warnings.append("%s %s is outside %s to %s; skipped" % (key, speed, MIN_SPEED, MAX_SPEED))
            continue
        speeds.append(round(speed, 2))
        if key == "DefaultPlaybackSpeed":
            result["playbackSpeed"] = round(speed, 2)
    presets = sorted(set(speeds))
    if presets:
        result["playbackSpeedPresets"] = presets
    pause = as_bool(values.get("PauseOnHeadsetDisconnect"))
    if pause is not None:
        result["pauseOnHeadsetDisconnect"] = pause
    cellular = as_bool(values.get("AllowCellularConnections"))
    wifi_only = as_bool(values.get("DownloadEnclosuresOnWiFiOnly"))
    if cellular is not None:
        result["mobileFeedRefresh"] = cellular
        if wifi_only is not None:
            result["mobileEpisodeDownload"] = cellular and not wifi_only
            result["mobileAutoDownload"] = cellular and not wifi_only
    downloads = as_number(values.get("DefaultNumberPodcastsToDownload"))
    if downloads is not None:
        result["autoDownload"] = downloads > 0
        if downloads > 0:
            result["episodeLimit"] = EPISODE_LIMIT_UNLIMITED
    charging_only = as_bool(values.get("DownloadEnclosuresWhenChargingOnly"))
    if charging_only is not None:
        result["autoDownloadOnBattery"] = not charging_only
    for key, name in (("ForwardSkipInterval", "fastForwardSeconds"), ("BackwardSkipInterval", "rewindSeconds")):
        seconds = as_number(values.get(key))
        if seconds is None:
            continue
        if seconds in SKIP_SECONDS:
            result[name] = int(seconds)
        else:
            warnings.append("%s %s seconds is not offered; skipped" % (key, seconds))
    return result


def convert(db_path, primary_list, default_keep, settings_values):
    connection = sqlite3.connect("file:" + Path(db_path).resolve().as_posix() + "?mode=ro", uri=True)
    warnings = []

    feeds = connection.execute(
        "SELECT feedId, name, url, category, feedPlayer, maxTracks FROM feeds ORDER BY _id").fetchall()
    url_by_id = {}
    subscriptions = []
    speeds = []
    keep_latest = []
    tags = defaultdict(list)
    for feed_id, name, url, category, feed_player, max_tracks in feeds:
        if not url:
            warnings.append("Feed without a URL skipped: " + str(name))
            continue
        url_by_id[feed_id] = url
        subscriptions.append((display_name(name, url), url))
        if feed_player is not None and feed_player > 0:
            speeds.append({"feedUrl": url, "speed": round(feed_player / 100.0, 2)})
        keep = max_tracks if max_tracks is not None else default_keep
        if keep is not None and keep > 0:
            keep_latest.append({"feedUrl": url, "keepLatest": keep})
        tag = primary_category(category)
        if tag:
            tags[tag].append(display_name(name, url))

    lists = {}
    rows = connection.execute(
        "SELECT playlistId, playlistName, feedId, categoryId, numEpisodes, playbackType "
        "FROM smartplaylist ORDER BY playlistId, sortOrder, _id").fetchall()
    for playlist_id, playlist_name, feed_id, category_id, count, playback_type in rows:
        entry = lists.setdefault(playlist_id, {
            "name": None,
            "isDefault": playlist_id == primary_list,
            "includeInProgress": True,
            "keepManualItems": True,
            "autoRegenerate": True,
            "rules": [],
        })
        if playlist_name and not entry["name"]:
            entry["name"] = playlist_name
        if playback_type not in PICK_ORDERS:
            warnings.append("Rule with unknown order %s in list %s skipped" % (playback_type, playlist_id))
            continue
        if feed_id:
            if feed_id not in url_by_id:
                warnings.append("Rule for unknown feed %s in list %s skipped" % (feed_id, playlist_id))
                continue
            source_type, source_value = "FEED", url_by_id[feed_id]
        elif category_id:
            source_type, source_value = "TAG", category_id
        else:
            warnings.append("Rule without a feed or category in list %s skipped" % playlist_id)
            continue
        entry["rules"].append({
            "sourceType": source_type,
            "sourceValue": source_value,
            "count": max(count or 0, 0),
            "pickOrder": PICK_ORDERS[playback_type],
        })
    for playlist_id, entry in lists.items():
        if not entry["name"]:
            entry["name"] = "BeyondPod list %s" % playlist_id

    rule_tags = {rule["sourceValue"] for entry in lists.values() for rule in entry["rules"]
                 if rule["sourceType"] == "TAG"}
    for tag in sorted(rule_tags - set(tags)):
        warnings.append("Category rule for '%s', which has no feeds" % tag)

    result = {
        "version": 1,
        "lists": list(lists.values()),
        "feedSpeeds": speeds,
        "feedKeepLatest": keep_latest,
        "appSettings": app_settings(settings_values, connection, warnings),
    }
    return result, tags, rule_tags, subscriptions, warnings


def write_opml(path, subscriptions):
    opml = ElementTree.Element("opml", version="2.0")
    head = ElementTree.SubElement(opml, "head")
    ElementTree.SubElement(head, "title").text = "BeyondPod subscriptions"
    body = ElementTree.SubElement(opml, "body")
    for name, url in subscriptions:
        ElementTree.SubElement(body, "outline", type="rss", text=name, title=name, xmlUrl=url)
    ElementTree.indent(opml)
    ElementTree.ElementTree(opml).write(path, encoding="utf-8", xml_declaration=True)


def write_tags(path, tags, rule_tags):
    lines = ["Add each tag to its podcasts: open the podcast, then Settings, then Tags.",
             "Tags marked * are used by a SmartPlay rule.", ""]
    for tag in sorted(tags):
        lines.append(tag + (" *" if tag in rule_tags else ""))
        lines.extend("    " + name for name in sorted(tags[tag], key=str.lower))
        lines.append("")
    Path(path).write_text("\n".join(lines), encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("database", help="copy of beyondpod.db.autobak, opened read-only")
    parser.add_argument("--settings", help="Settings.xml.autobak (default: next to the database)")
    parser.add_argument("--out", help="output folder (default: next to the database)")
    args = parser.parse_args()

    database = Path(args.database)
    if not database.is_file():
        sys.exit("No such file: %s" % database)
    settings = Path(args.settings) if args.settings else database.with_name("Settings.xml.autobak")
    if not settings.is_file():
        sys.exit("No such file: %s (pass --settings)" % settings)
    out = Path(args.out) if args.out else database.parent
    out.mkdir(parents=True, exist_ok=True)

    primary_list, default_keep, settings_values = read_settings(settings)
    result, tags, rule_tags, subscriptions, warnings = convert(database, primary_list, default_keep, settings_values)

    json_path = out / "smartplay-import.json"
    json_path.write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    tags_path = out / "tags-to-apply.txt"
    write_tags(tags_path, tags, rule_tags)
    opml_path = out / "beyondpod-feeds.opml"
    write_opml(opml_path, subscriptions)

    print("Feeds: %d" % len(subscriptions))
    print("Speeds: %d" % len(result["feedSpeeds"]))
    print("Keep latest: %d" % len(result["feedKeepLatest"]))
    print("Lists: %d" % len(result["lists"]))
    for entry in result["lists"]:
        print("  %s%s: %d rules" % (entry["name"], " (default)" if entry["isDefault"] else "", len(entry["rules"])))
    print("Tags: %d" % len(tags))
    print("App settings: %d" % len(result["appSettings"]))
    for key, value in result["appSettings"].items():
        print("  %s: %s" % (key, json.dumps(value)))
    for warning in warnings:
        print("Warning: " + warning)
    print("Wrote %s, %s and %s" % (json_path, opml_path, tags_path))
    print("The JSON and OPML hold full feed URLs, including private tokens. Keep them out of the repository.")


if __name__ == "__main__":
    main()

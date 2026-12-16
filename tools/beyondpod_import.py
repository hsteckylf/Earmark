#!/usr/bin/env python3
"""Convert a BeyondPod backup into Earmark's SmartPlay import file and a list of tags to apply."""

import argparse
import html
import json
import re
import sqlite3
import sys
import urllib.error
import urllib.request
import xml.etree.ElementTree as ElementTree
from collections import defaultdict
from pathlib import Path
from urllib.parse import urljoin, urlsplit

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
FETCH_USER_AGENT = ("Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) "
                    "Chrome/131.0 Mobile Safari/537.36")
APP_USER_AGENT = "AntennaPod/3.13.0"
PERMANENT_REDIRECTS = (301, 308)
TEMPORARY_REDIRECTS = (302, 303, 307)
MAX_MOVES = 10
MAX_FEED_BYTES = 2000000
FETCH_TIMEOUT_SECONDS = 30
NEW_FEED_URL = re.compile(rb"<itunes:new-feed-url>\s*([^<\s]+)\s*</itunes:new-feed-url>")


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


NO_REDIRECT = urllib.request.build_opener(NoRedirect)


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


def is_private(url):
    parts = urlsplit(url)
    return bool(parts.query or parts.username or "token" in url.lower() or "private" in parts.path.lower())


def shown(url):
    return "a private address at " + urlsplit(url).hostname if is_private(url) else url


def fetch(url, user_agent, follow):
    request = urllib.request.Request(url, headers={"User-Agent": user_agent})
    opener = urllib.request.build_opener() if follow else NO_REDIRECT
    try:
        with opener.open(request, timeout=FETCH_TIMEOUT_SECONDS) as response:
            return response.status, None, response.read(MAX_FEED_BYTES)
    except urllib.error.HTTPError as error:
        return error.code, error.headers.get("Location"), None


def is_feed(body):
    start = (body or b"")[:4000]
    return b"<rss" in start or b"<feed" in start


def next_address(url):
    code, location, body = fetch(url, FETCH_USER_AGENT, False)
    if location and code in PERMANENT_REDIRECTS + TEMPORARY_REDIRECTS:
        target = urljoin(url, location)
        if code in PERMANENT_REDIRECTS or target == url.replace("http://", "https://", 1):
            return target, None
        code, _, body = fetch(target, FETCH_USER_AGENT, True)
    if code != 200:
        return None, "HTTP %d" % code
    if not is_feed(body):
        return None, "not a feed"
    match = NEW_FEED_URL.search(body)
    if match:
        moved = html.unescape(match.group(1).decode("utf-8", "replace"))
        if moved != url and moved.startswith(("http://", "https://")):
            return moved, None
    return None, None


def current_address(start):
    url = start
    seen = {url}
    for _ in range(MAX_MOVES):
        try:
            moved, problem = next_address(url)
        except (urllib.error.URLError, OSError, ValueError) as error:
            return start, "could not connect (%s)" % getattr(error, "reason", error)
        if problem:
            return start, problem
        if moved is None:
            return url, None
        if moved in seen:
            return start, "its addresses redirect in a loop"
        seen.add(moved)
        url = moved
    return start, "moved more than %d times" % MAX_MOVES


def app_problem(url):
    try:
        code, _, body = fetch(url, APP_USER_AGENT, True)
    except (urllib.error.URLError, OSError, ValueError) as error:
        return "could not connect (%s)" % getattr(error, "reason", error)
    if code != 200:
        return "HTTP %d" % code
    return None if is_feed(body) else "not a feed"


def read_corrections(path):
    if path is None or not path.is_file():
        return {}
    corrections = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(corrections, dict):
        sys.exit("%s must hold an object of podcast names" % path)
    for name, url in corrections.items():
        if url is not None and not (isinstance(url, str) and url.startswith(("http://", "https://"))):
            sys.exit("%s: '%s' needs an http(s) address or null" % (path, name))
    return corrections


def feed_addresses(feeds, corrections, online, report):
    addresses = {}
    names = set()
    for _, name, url, _, _, _ in feeds:
        if not url:
            continue
        title = display_name(name, url)
        names.add(title)
        address = url
        if title in corrections:
            address = corrections[title]
            if address is None:
                report["removed"].append(title)
                addresses[url] = None
                continue
        if online:
            address, problem = current_address(address)
            if problem is None:
                problem = app_problem(address)
                if problem:
                    problem = "Earmark gets " + problem
            if problem:
                report["problems"].append("%s: %s" % (title, problem))
        if address != url:
            report["moved"].append("%s: %s" % (title, shown(address)))
        addresses[url] = address
    for title in sorted(set(corrections) - names):
        report["problems"].append("%s: in the corrections file but not in the backup" % title)
    return addresses


def convert(db_path, primary_list, default_keep, settings_values, corrections, online, report):
    connection = sqlite3.connect("file:" + Path(db_path).resolve().as_posix() + "?mode=ro", uri=True)
    warnings = []

    feeds = connection.execute(
        "SELECT feedId, name, url, category, feedPlayer, maxTracks FROM feeds ORDER BY _id").fetchall()
    addresses = feed_addresses(feeds, corrections, online, report)
    url_by_id = {}
    removed_ids = set()
    subscriptions = []
    speeds = []
    keep_latest = []
    tags = defaultdict(list)
    for feed_id, name, url, category, feed_player, max_tracks in feeds:
        if not url:
            warnings.append("Feed without a URL skipped: " + str(name))
            continue
        title = display_name(name, url)
        url = addresses[url]
        if url is None:
            removed_ids.add(feed_id)
            continue
        url_by_id[feed_id] = url
        subscriptions.append((title, url))
        if feed_player is not None and feed_player > 0:
            speeds.append({"feedUrl": url, "speed": round(feed_player / 100.0, 2)})
        keep = max_tracks if max_tracks is not None else default_keep
        if keep is not None and keep > 0:
            keep_latest.append({"feedUrl": url, "keepLatest": keep})
        tag = primary_category(category)
        if tag:
            tags[tag].append(title)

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
            if feed_id in removed_ids:
                warnings.append("Rule for a removed feed in list %s skipped" % playlist_id)
                continue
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
    parser.add_argument("--corrections",
                        help="feed-corrections.json: podcast name to new address, or null to leave it out "
                             "(default: next to the database)")
    parser.add_argument("--offline", action="store_true",
                        help="keep BeyondPod's addresses instead of checking each feed for its current address")
    args = parser.parse_args()

    database = Path(args.database)
    if not database.is_file():
        sys.exit("No such file: %s" % database)
    settings = Path(args.settings) if args.settings else database.with_name("Settings.xml.autobak")
    if not settings.is_file():
        sys.exit("No such file: %s (pass --settings)" % settings)
    out = Path(args.out) if args.out else database.parent
    out.mkdir(parents=True, exist_ok=True)

    corrections_path = Path(args.corrections) if args.corrections else database.with_name("feed-corrections.json")
    if args.corrections and not corrections_path.is_file():
        sys.exit("No such file: %s" % corrections_path)
    corrections = read_corrections(corrections_path)

    primary_list, default_keep, settings_values = read_settings(settings)
    report = {"moved": [], "removed": [], "problems": []}
    if not args.offline:
        print("Checking each feed for its current address...")
    result, tags, rule_tags, subscriptions, warnings = convert(database, primary_list, default_keep, settings_values,
                                                               corrections, not args.offline, report)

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
    print("Corrections: %s" % (corrections_path if corrections else "none"))
    for heading, key in (("New addresses", "moved"), ("Left out", "removed"),
                         ("Feeds that need a correction", "problems")):
        if report[key]:
            print("%s: %d" % (heading, len(report[key])))
            for line in report[key]:
                print("  " + line)
    for warning in warnings:
        print("Warning: " + warning)
    print("Wrote %s, %s and %s" % (json_path, opml_path, tags_path))
    print("The JSON and OPML hold full feed URLs, including private tokens. Keep them out of the repository.")


if __name__ == "__main__":
    main()

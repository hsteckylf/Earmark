#!/usr/bin/env python3
"""Mark episodes played in an Earmark database export, keeping BeyondPod's unplayed downloads unplayed."""

import argparse
import re
import shutil
import sqlite3
import struct
import sys
import xml.etree.ElementTree as ElementTree
from collections import defaultdict
from datetime import datetime, timezone
from pathlib import Path

from beyondpod_import import display_name

PLAYED = 1
UNPLAYED = 0
MANIFEST_TIME = "%a, %d %b %Y %H:%M:%S %Z"


def java_hash(text):
    value = 0
    encoded = text.encode("utf-16-be")
    for unit in struct.unpack(">%dH" % (len(encoded) // 2), encoded):
        value = (31 * value + unit) & 0xFFFFFFFF
    return value - (1 << 32) if value >= 1 << 31 else value


def plain(title):
    return re.sub(r"[^0-9a-z]+", "", (title or "").lower())


def backup_time(manifest):
    lines = manifest.read_text(encoding="utf-8", errors="replace").splitlines()
    for index, line in enumerate(lines):
        if line.strip() == "[timeStamp]" and index + 1 < len(lines):
            parsed = datetime.strptime(lines[index + 1].strip(), MANIFEST_TIME)
            return int(parsed.replace(tzinfo=timezone.utc).timestamp() * 1000)
    sys.exit("No [timeStamp] in %s" % manifest)


def opml_addresses(path):
    return {outline.get("text"): outline.get("xmlUrl")
            for outline in ElementTree.parse(path).getroot().iter("outline") if outline.get("xmlUrl")}


def beyondpod_feeds(path, backup_ms):
    connection = sqlite3.connect("file:" + Path(path).resolve().as_posix() + "?mode=ro", uri=True)
    names = {}
    newest = {}
    for feed_id, name, url, pub_date in connection.execute("SELECT feedId, name, url, pubDate FROM feeds"):
        names[feed_id] = display_name(name, url or "")
        newest[names[feed_id]] = min(pub_date or backup_ms, backup_ms)
    tracks = defaultdict(list)
    for feed_id, item_id, url, title, played, played_seconds in connection.execute(
            "SELECT parentFeedID, orgRssItemID, url, COALESCE(NULLIF(postTitle, ''), name), played, playedTime "
            "FROM tracks"):
        tracks[names.get(feed_id)].append({
            "itemId": str(item_id) if item_id is not None else None,
            "url": url,
            "title": title,
            "played": played == 1,
            "positionMs": max(played_seconds or 0, 0) * 1000,
        })
    return tracks, newest


def match(track, episodes):
    for key, value in (("itemHash", track["itemId"]), ("url", track["url"]), ("title", plain(track["title"]))):
        if value:
            found = [episode for episode in episodes if episode[key] == value]
            if len(found) == 1:
                return found[0]
    return None


def mark(database, tracks, newest, addresses, report):
    feeds = {url: (feed_id, title) for feed_id, url, title in database.execute(
        "SELECT id, download_url, COALESCE(custom_title, title) FROM Feeds")}
    matched_feeds = set()
    for name, url in addresses.items():
        if url not in feeds:
            if tracks.get(name):
                report["notSubscribed"].append(name)
            continue
        if name not in newest:
            report["notInBackup"].append(name)
            continue
        feed_id, title = feeds[url]
        matched_feeds.add(feed_id)
        episodes = [{
            "id": item_id,
            "read": read,
            "pubDate": pub_date or 0,
            "itemHash": str(java_hash(identifier)) if identifier else None,
            "url": media_url,
            "title": plain(item_title),
            "position": position or 0,
            "downloaded": bool(downloaded),
        } for item_id, read, pub_date, identifier, item_title, media_url, position, downloaded in database.execute(
            "SELECT i.id, i.read, i.pubDate, i.item_identifier, i.title, m.download_url, m.position, m.downloaded "
            "FROM FeedItems i LEFT JOIN FeedMedia m ON m.feeditem = i.id WHERE i.feed = ?", (feed_id,))]
        keep = {}
        for track in tracks.get(name, []):
            episode = match(track, episodes)
            if episode is None:
                if not track["played"]:
                    report["unmatched"].append("%s: %s" % (title, track["title"]))
            elif not track["played"]:
                keep[episode["id"]] = track["positionMs"]
        played = newer = downloaded_played = 0
        for episode in episodes:
            if episode["id"] in keep:
                database.execute("UPDATE FeedItems SET read = ? WHERE id = ? AND read = ?",
                                 (UNPLAYED, episode["id"], PLAYED))
                database.execute("UPDATE FeedMedia SET position = ? WHERE feeditem = ?",
                                 (max(keep[episode["id"]], episode["position"]), episode["id"]))
            elif episode["pubDate"] > newest[name]:
                newer += 1
            elif episode["read"] != PLAYED:
                database.execute("UPDATE FeedItems SET read = ? WHERE id = ?", (PLAYED, episode["id"]))
                database.execute("UPDATE FeedMedia SET position = 0 WHERE feeditem = ?", (episode["id"],))
                database.execute("DELETE FROM Queue WHERE feeditem = ?", (episode["id"],))
                played += 1
                downloaded_played += episode["downloaded"]
        report["feeds"].append((title, played, len(keep), newer, downloaded_played))
    for feed_id, title in sorted(feeds.values()):
        if feed_id not in matched_feeds:
            report["untouched"].append(title)


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("export", help="Earmark database export (Settings, Backup & Restore, Database export)")
    parser.add_argument("backup", help="folder of an unpacked BeyondPod backup")
    parser.add_argument("opml", help="beyondpod-feeds.opml written by beyondpod_import.py")
    parser.add_argument("--out", help="database to write (default: the export's name with -played)")
    args = parser.parse_args()

    export = Path(args.export)
    backup = Path(args.backup)
    for path in (export, backup / "beyondpod.db.autobak", backup / "BackupManifest.txt", Path(args.opml)):
        if not path.is_file():
            sys.exit("No such file: %s" % path)
    out = Path(args.out) if args.out else export.with_name(export.stem + "-played" + export.suffix)
    if out.resolve() == export.resolve():
        sys.exit("--out must differ from the export")

    backup_ms = backup_time(backup / "BackupManifest.txt")
    tracks, newest = beyondpod_feeds(backup / "beyondpod.db.autobak", backup_ms)
    addresses = opml_addresses(args.opml)
    shutil.copyfile(export, out)
    database = sqlite3.connect(out)
    report = {"feeds": [], "unmatched": [], "notSubscribed": [], "notInBackup": [], "untouched": []}
    with database:
        mark(database, tracks, newest, addresses, report)
    database.close()

    print("BeyondPod backup made %s UTC. Episodes newer than the newest one BeyondPod knew for each podcast "
          "are left as they are." % datetime.fromtimestamp(backup_ms / 1000, timezone.utc).strftime("%Y-%m-%d %H:%M"))
    print("%-40s %7s %9s %6s" % ("Podcast", "Played", "Unplayed", "Newer"))
    for title, played, kept, newer, _ in sorted(report["feeds"], key=lambda row: row[0].lower()):
        print("%-40s %7d %9d %6d" % (title[:40], played, kept, newer))
    print("Marked played: %d episodes, %d of them downloaded"
          % (sum(row[1] for row in report["feeds"]), sum(row[4] for row in report["feeds"])))
    for heading, key in (("BeyondPod unplayed episodes not found in Earmark", "unmatched"),
                         ("BeyondPod podcasts not subscribed in Earmark", "notSubscribed"),
                         ("OPML podcasts not in this BeyondPod backup", "notInBackup"),
                         ("Earmark podcasts left untouched", "untouched")):
        if report[key]:
            print("%s: %d" % (heading, len(report[key])))
            for line in report[key]:
                print("  " + line)
    print("Wrote %s" % out)


if __name__ == "__main__":
    main()

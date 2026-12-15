#!/usr/bin/env python3
"""Build compact per-TMDb scene JSON from the public X-Ray research dataset."""
import argparse
import csv
import io
import json
import pathlib
import urllib.request
import zipfile
from collections import defaultdict

DATASET_URL = "https://zenodo.org/records/17659734/files/scene_level_movie_data_XRay_US.zip?download=1"
USER_AGENT = "BeatRaxus-XRay-Scene-Indexer/1.0"


def read_csv(zf, member):
    with zf.open(member) as raw:
        return list(csv.DictReader(io.TextIOWrapper(raw, encoding="utf-8-sig", newline="")))


def find_metadata(zf):
    candidates = [n for n in zf.namelist() if n.lower().endswith("metadata_with_subtitles_tmdb.csv")]
    if not candidates:
        raise RuntimeError("Dataset archive is missing metadata_with_subtitles_tmdb.csv")
    return candidates[0]


def clean(value):
    return (value or "").strip()


def build(archive, output):
    output.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(archive) as zf:
        metadata = read_csv(zf, find_metadata(zf))
        names = zf.namelist()
        scene_paths = [n for n in names if n.lower().endswith("/scenes.csv") or n.lower() == "scenes.csv"]
        scene_by_file = {}
        for path in scene_paths:
            parent = pathlib.PurePosixPath(path).parent.name
            scene_by_file[parent] = path

        manifest = {}
        count = 0
        for movie in metadata:
            tmdb_id = clean(movie.get("tmdb_id"))
            file_id = clean(movie.get("file"))
            title = clean(movie.get("title"))
            if not tmdb_id.isdigit() or not file_id or not title:
                continue
            scene_path = scene_by_file.get(file_id)
            if not scene_path:
                # Some archive versions put an extra directory level between the film id and scenes.csv.
                matches = [p for p in scene_paths if f"/{file_id}/" in p]
                scene_path = matches[0] if len(matches) == 1 else None
            if not scene_path:
                continue

            folder = str(pathlib.PurePosixPath(scene_path).parent)
            siblings = {pathlib.PurePosixPath(p).name.lower(): p for p in names if str(pathlib.PurePosixPath(p).parent) == folder}
            people_path = siblings.get("people.csv")
            appearances_path = siblings.get("people_in_scenes.csv")
            if not people_path or not appearances_path:
                continue

            people_rows = read_csv(zf, people_path)
            appearances = read_csv(zf, appearances_path)
            people = {}
            for row in people_rows:
                key = clean(row.get("name_id"))
                if key:
                    people[key] = {
                        "person": clean(row.get("person")),
                        "character": clean(row.get("character")),
                        "name_id": key,
                    }

            by_scene = defaultdict(list)
            for row in appearances:
                scene_key = clean(row.get("scene"))
                person = people.get(clean(row.get("name_id")))
                if scene_key and person and person["character"]:
                    by_scene[scene_key].append(person)

            scene_rows = read_csv(zf, scene_path)
            scenes = []
            for row in scene_rows:
                scene_no = clean(row.get("scene"))
                try:
                    start = int(float(row.get("start", "")))
                    end = int(float(row.get("end", "")))
                except (TypeError, ValueError):
                    continue
                if start < 0 or end <= start:
                    continue
                credits = []
                seen = set()
                for person in by_scene.get(scene_no, []):
                    key = (person["character"].casefold(), person["person"].casefold())
                    if key in seen:
                        continue
                    seen.add(key)
                    credits.append(person)
                scenes.append({
                    "scene": int(scene_no) if scene_no.isdigit() else len(scenes) + 1,
                    "startMs": start,
                    "endMs": end,
                    "characters": credits,
                })
            scenes.sort(key=lambda item: item["startMs"])
            if not scenes:
                continue
            payload = {
                "tmdbId": int(tmdb_id),
                "title": title,
                "year": clean(movie.get("year")),
                "durationMs": max(scene["endMs"] for scene in scenes),
                "scenes": scenes,
            }
            target = output / "data" / f"{tmdb_id}.json"
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
            manifest[tmdb_id] = {"title": title, "year": payload["year"], "scenes": len(scenes)}
            count += 1

    (output / "manifest.json").write_text(json.dumps({
        "schemaVersion": 1,
        "source": "https://doi.org/10.5281/zenodo.17659734",
        "movies": manifest,
        "count": count,
    }, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    if count == 0:
        raise RuntimeError("No movie scene files were generated; archive layout may have changed.")
    print(f"Generated scene timelines for {count} TMDb titles.")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--archive", required=True, type=pathlib.Path)
    parser.add_argument("--output", required=True, type=pathlib.Path)
    args = parser.parse_args()
    build(args.archive, args.output)


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""Build compact per-TMDb scene JSON from the public Amazon X-Ray dataset."""
import argparse
import csv
import io
import json
import pathlib
import re
import zipfile
from collections import defaultdict

SOURCE = "https://doi.org/10.5281/zenodo.17659734"
METADATA_NAMES = {
    "metadata_with_subtitles_tmdb.csv",
    "metadata_with_screenplay_subtitles_tmdb.csv",
}


def norm(value):
    return re.sub(r"[^a-z0-9]+", "", str(value or "").strip().lower())


def read_csv(zf, member):
    with zf.open(member) as raw:
        sample = raw.read(65536)
        raw.seek(0)
        try:
            dialect = csv.Sniffer().sniff(sample.decode("utf-8-sig", errors="replace"),
                                          delimiters=",;\t|")
        except csv.Error:
            dialect = csv.excel
        text = io.TextIOWrapper(raw, encoding="utf-8-sig", newline="")
        reader = csv.DictReader(text, dialect=dialect)
        if not reader.fieldnames:
            raise RuntimeError(f"{member}: CSV has no header row")
        reader.fieldnames = [str(name or "").strip().lstrip("\ufeff") for name in reader.fieldnames]
        rows = [
            {str(k or "").strip().lstrip("\ufeff"): (v or "").strip()
             for k, v in row.items() if k is not None}
            for row in reader
        ]
        return reader.fieldnames, rows


def field(row, *names):
    lookup = {norm(k): v for k, v in row.items()}
    for name in names:
        value = lookup.get(norm(name), "")
        if value:
            return str(value).strip()
    return ""


def find_metadata(zf):
    files = [n for n in zf.namelist() if pathlib.PurePosixPath(n).name.lower() in METADATA_NAMES]
    if not files:
        available = [pathlib.PurePosixPath(n).name for n in zf.namelist()
                     if "metadata" in pathlib.PurePosixPath(n).name.lower() and n.lower().endswith(".csv")]
        raise RuntimeError("Metadata CSV not found. Metadata-like files: " +
                           (", ".join(sorted(set(available))) or "<none>"))
    files.sort(key=lambda p: pathlib.PurePosixPath(p).name.lower() != "metadata_with_subtitles_tmdb.csv")
    return files[0]


def parse_id(value):
    value = str(value or "").strip()
    if re.fullmatch(r"\d+\.0+", value):
        value = value.split(".", 1)[0]
    return value if value.isdigit() else ""


def parse_ms(value):
    value = str(value or "").strip()
    if not value:
        raise ValueError("empty timestamp")
    number = float(value)
    if number < 0:
        raise ValueError("negative timestamp")
    return int(number)


def build(archive, output):
    output.mkdir(parents=True, exist_ok=True)
    stats = defaultdict(int)
    with zipfile.ZipFile(archive) as zf:
        names = zf.namelist()
        metadata_path = find_metadata(zf)
        metadata_headers, metadata = read_csv(zf, metadata_path)
        stats["metadata_rows"] = len(metadata)
        print(f"Metadata CSV: {metadata_path}")
        print("Metadata columns: " + ", ".join(metadata_headers))

        scene_files = [p for p in names if pathlib.PurePosixPath(p).name.lower() == "scenes.csv"]
        folder_by_key = defaultdict(list)
        for scene_path in scene_files:
            parts = pathlib.PurePosixPath(scene_path).parts
            folder = str(pathlib.PurePosixPath(scene_path).parent)
            for part in parts[:-1]:
                if norm(part) not in {"xray", "xrays"}:
                    folder_by_key[norm(part)].append(folder)
        stats["scene_files_found"] = len(scene_files)
        if not scene_files:
            raise RuntimeError("No scenes.csv files found in archive.")

        sibling_files = defaultdict(dict)
        for path in names:
            parent = str(pathlib.PurePosixPath(path).parent)
            sibling_files[parent][pathlib.PurePosixPath(path).name.lower()] = path

        manifest = {}
        data_dir = output / "data"
        for index, movie in enumerate(metadata):
            tmdb_id = parse_id(field(movie, "tmdb_id", "tmdb id", "themoviedb_id"))
            file_id = field(movie, "file", "file_id", "xray_file")
            title = field(movie, "title", "movie_title", "name")
            if not tmdb_id:
                stats["metadata_missing_tmdb_id"] += 1
            if not file_id:
                stats["metadata_missing_file_id"] += 1
            if not title:
                stats["metadata_missing_title"] += 1
            if not tmdb_id or not file_id or not title:
                if index == 0:
                    print("First metadata row keys: " + ", ".join(movie.keys()))
                    print("First metadata row sample: " + repr(movie)[:1200])
                continue

            candidates = folder_by_key.get(norm(file_id), [])
            if not candidates:
                candidates = folder_by_key.get(norm(pathlib.PurePosixPath(file_id).name), [])
            candidates = list(dict.fromkeys(candidates))
            if len(candidates) != 1:
                stats["scene_folder_unmatched_or_ambiguous"] += 1
                continue

            folder = candidates[0]
            siblings = sibling_files[folder]
            people_path = siblings.get("people.csv")
            appearances_path = siblings.get("people_in_scenes.csv")
            scene_path = siblings.get("scenes.csv")
            if not people_path or not appearances_path or not scene_path:
                stats["scene_folder_missing_companion_csv"] += 1
                continue

            _, people_rows = read_csv(zf, people_path)
            _, appearances = read_csv(zf, appearances_path)
            _, scene_rows = read_csv(zf, scene_path)
            people = {}
            for row in people_rows:
                key = field(row, "name_id")
                if key:
                    people[key] = {"person": field(row, "person"),
                                   "character": field(row, "character")}
            by_scene = defaultdict(list)
            for row in appearances:
                scene_key = field(row, "scene")
                person = people.get(field(row, "name_id"))
                if scene_key and person and person["character"]:
                    by_scene[scene_key].append(person)

            scenes = []
            for row in scene_rows:
                scene_no = field(row, "scene")
                try:
                    start = parse_ms(field(row, "start"))
                    end = parse_ms(field(row, "end"))
                except (TypeError, ValueError):
                    stats["invalid_scene_rows"] += 1
                    continue
                if end <= start:
                    stats["invalid_scene_rows"] += 1
                    continue
                credits, seen = [], set()
                for person in by_scene.get(scene_no, []):
                    key = (person["character"].casefold(), person["person"].casefold())
                    if key not in seen:
                        seen.add(key)
                        credits.append(person)
                scenes.append({"scene": int(scene_no) if scene_no.isdigit() else len(scenes) + 1,
                               "startMs": start, "endMs": end, "characters": credits})
            scenes.sort(key=lambda item: item["startMs"])
            if not scenes:
                stats["movies_without_valid_scenes"] += 1
                continue
            payload = {"tmdbId": int(tmdb_id), "title": title,
                       "year": field(movie, "year"),
                       "durationMs": max(scene["endMs"] for scene in scenes),
                       "scenes": scenes}
            (data_dir / f"{tmdb_id}.json").parent.mkdir(parents=True, exist_ok=True)
            (data_dir / f"{tmdb_id}.json").write_text(
                json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
            manifest[tmdb_id] = {"title": title, "year": payload["year"], "scenes": len(scenes)}
            stats["movies_generated"] += 1

    (output / "manifest.json").write_text(json.dumps({
        "schemaVersion": 1, "source": SOURCE, "count": len(manifest),
        "movies": manifest, "diagnostics": dict(stats)
    }, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print("X-Ray archive diagnostics:")
    for key in sorted(stats):
        print(f"  {key}: {stats[key]}")
    if not manifest:
        raise RuntimeError("No movie scene files generated. Review printed metadata columns and first-row sample.")
    print(f"Generated scene timelines for {len(manifest)} TMDb titles.")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--archive", required=True, type=pathlib.Path)
    parser.add_argument("--output", required=True, type=pathlib.Path)
    args = parser.parse_args()
    build(args.archive, args.output)


if __name__ == "__main__":
    main()

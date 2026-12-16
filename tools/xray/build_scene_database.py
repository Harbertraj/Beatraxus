#!/usr/bin/env python3
"""Build compact, validated per-TMDb scene JSON (schema v2) from the public Amazon X-Ray dataset.

Only titles present in the source dataset are generated; nothing is invented for other titles.
"""
import argparse
import csv
import datetime
import hashlib
import io
import json
import pathlib
import re
import zipfile
from collections import defaultdict

SOURCE = "https://doi.org/10.5281/zenodo.17659734"
SCHEMA_VERSION = 2
SOURCE_INFO = {
    "name": "Scene-level movie data from Amazon X-Ray in the US market combined with IMDb",
    "doi": SOURCE,
    "authors": "Safal Shrestha, Yeonie Heo, Alexander T. J. Barron, Minsu Park",
    "license": "CC BY 4.0",
    "attribution": ("Shrestha, Heo, Barron & Park - Scene-level movie data from Amazon X-Ray in the US market "
                    "combined with IMDb (doi:10.5281/zenodo.17659734), CC BY 4.0. Transformed into compact JSON by BeatRaxus."),
    "transformed": True,
}
COVERAGE_NOTE = ("Covers only titles present in the source dataset. A missing file means no verified scene data "
                 "exists for that title, not that the title has no scenes.")
THUMBNAILS = {"available": False,
              "reason": "The source dataset has no frames. Scene thumbnails are generated on the user's device from their own file."}
MAX_SKIP_SAMPLES = 50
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


def normalize_year(value):
    value = str(value or "").strip()
    match = re.fullmatch(r"(\d{4})(?:\.0+)?", value)
    return match.group(1) if match else ""


def scenes_digest(scenes):
    """SHA-256 over a canonical string. The Android parser (SceneDatabaseParser.digestOfJson) implements the same form:
    per scene `number|startMs|endMs|character\\u001fperson;...`, scenes joined by a newline."""
    lines = []
    for scene in scenes:
        people = ";".join(f"{c['character']}\x1f{c['person']}" for c in scene["characters"])
        lines.append(f"{scene['scene']}|{scene['startMs']}|{scene['endMs']}|{people}")
    return hashlib.sha256("\n".join(lines).encode("utf-8")).hexdigest()


def validate_payload(payload):
    """Returns a list of problems; an empty list means the payload is safe to publish."""
    errors = []
    if payload.get("schemaVersion") != SCHEMA_VERSION:
        errors.append("wrong schemaVersion")
    if not isinstance(payload.get("tmdbId"), int) or payload["tmdbId"] <= 0:
        errors.append("invalid tmdbId")
    if not payload.get("title"):
        errors.append("missing title")
    scenes = payload.get("scenes") or []
    if not scenes:
        errors.append("no scenes")
    previous_end = -1
    for i, scene in enumerate(scenes):
        if scene["startMs"] < 0 or scene["endMs"] <= scene["startMs"]:
            errors.append(f"scene {i}: invalid range")
        if scene["startMs"] < previous_end:
            errors.append(f"scene {i}: overlaps or is out of order")
        previous_end = scene["endMs"]
        for c in scene["characters"]:
            if not c.get("character") or not c.get("person"):
                errors.append(f"scene {i}: character without actor mapping")
    integrity = payload.get("integrity", {})
    if integrity.get("scenesDigest") != scenes_digest(scenes):
        errors.append("integrity digest mismatch")
    if payload.get("sceneSpanMs") != (scenes[-1]["endMs"] if scenes else None):
        errors.append("sceneSpanMs does not match the last scene")
    return errors


def build_scenes(scene_rows, by_scene, stats):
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
                credits.append({"person": person["person"], "character": person["character"]})
        scenes.append({"scene": int(scene_no) if scene_no.isdigit() else len(scenes) + 1,
                       "startMs": start, "endMs": end, "characters": credits})
    scenes.sort(key=lambda item: item["startMs"])
    # Overlaps are clamped (never extended); scenes that collapse to nothing are dropped and counted.
    cleaned = []
    for i, scene in enumerate(scenes):
        nxt = scenes[i + 1] if i + 1 < len(scenes) else None
        if nxt and nxt["startMs"] < scene["endMs"]:
            scene["endMs"] = nxt["startMs"]
            stats["scenes_overlap_clamped"] += 1
        if scene["endMs"] <= scene["startMs"]:
            stats["invalid_scene_rows"] += 1
            continue
        cleaned.append(scene)
    for number, scene in enumerate(cleaned, 1):
        scene["scene"] = number  # contiguous, stable numbering after cleaning
    return cleaned


def build_payload(movie, tmdb_id, title, scenes, version, generated_at):
    aliases = []
    original = field(movie, "original_title", "originaltitle")
    if original and original.casefold() != title.casefold():
        aliases.append(original)  # only when the dataset itself provides it; aliases are never invented
    return {
        "schemaVersion": SCHEMA_VERSION,
        "databaseVersion": version,
        "generatedAt": generated_at,
        "tmdbId": int(tmdb_id),
        "title": title,
        "year": normalize_year(field(movie, "year")),
        "aliases": aliases,
        "sceneSpanMs": scenes[-1]["endMs"],
        "durationMs": scenes[-1]["endMs"],  # kept for readers of schema v1
        "source": SOURCE_INFO,
        "thumbnails": THUMBNAILS,
        "integrity": {"algorithm": "sha256", "scenesDigest": scenes_digest(scenes)},
        "scenes": scenes,
    }


def build(archive, output, version=None, now=None):
    now = now or datetime.datetime.now(datetime.timezone.utc)
    generated_at = now.strftime("%Y-%m-%dT%H:%M:%SZ")
    version = version or now.strftime("%Y-%m-%d")
    output.mkdir(parents=True, exist_ok=True)
    stats = defaultdict(int)
    skipped = []

    def skip(reason, ident):
        stats[reason] += 1
        if len(skipped) < MAX_SKIP_SAMPLES:
            skipped.append({"reason": reason, "record": ident})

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
        total_scenes = 0
        data_dir = output / "data"
        data_dir.mkdir(parents=True, exist_ok=True)
        for index, movie in enumerate(metadata):
            tmdb_id = parse_id(field(movie, "tmdb_id", "tmdb id", "themoviedb_id"))
            file_id = field(movie, "file", "file_id", "xray_file")
            title = field(movie, "title", "movie_title", "name")
            ident = tmdb_id or file_id or title or f"row {index}"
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
                skip("skipped_incomplete_metadata", ident)
                continue

            candidates = folder_by_key.get(norm(file_id), [])
            if not candidates:
                candidates = folder_by_key.get(norm(pathlib.PurePosixPath(file_id).name), [])
            candidates = list(dict.fromkeys(candidates))
            if len(candidates) != 1:
                skip("scene_folder_unmatched_or_ambiguous", ident)
                continue

            folder = candidates[0]
            siblings = sibling_files[folder]
            people_path = siblings.get("people.csv")
            appearances_path = siblings.get("people_in_scenes.csv")
            scene_path = siblings.get("scenes.csv")
            if not people_path or not appearances_path or not scene_path:
                skip("scene_folder_missing_companion_csv", ident)
                continue

            _, people_rows = read_csv(zf, people_path)
            _, appearances = read_csv(zf, appearances_path)
            _, scene_rows = read_csv(zf, scene_path)
            people = {}
            for row in people_rows:
                key = field(row, "name_id")
                if key:
                    people[key] = {"person": field(row, "person"), "character": field(row, "character")}
            by_scene = defaultdict(list)
            for row in appearances:
                scene_key = field(row, "scene")
                person = people.get(field(row, "name_id"))
                if not scene_key or not person:
                    stats["appearances_unknown_person_id"] += 1
                    continue
                if not person["character"]:
                    stats["appearances_missing_character"] += 1
                    continue
                if not person["person"]:
                    stats["appearances_missing_actor_name"] += 1
                    continue
                by_scene[scene_key].append(person)

            scenes = build_scenes(scene_rows, by_scene, stats)
            if not scenes:
                skip("movies_without_valid_scenes", ident)
                continue
            if tmdb_id in manifest:
                skip("duplicate_tmdb_id", ident)
                continue
            payload = build_payload(movie, tmdb_id, title, scenes, version, generated_at)
            problems = validate_payload(payload)
            if problems:
                skip("skipped_failed_validation", f"{ident}: {problems[0]}")
                continue
            (data_dir / f"{tmdb_id}.json").write_text(
                json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
            manifest[tmdb_id] = {"title": title, "year": payload["year"], "scenes": len(scenes),
                                 "sceneSpanMs": payload["sceneSpanMs"], "digest": payload["integrity"]["scenesDigest"]}
            total_scenes += len(scenes)
            stats["movies_generated"] += 1

    stats["scenes_generated"] = total_scenes
    (output / "manifest.json").write_text(json.dumps({
        "schemaVersion": SCHEMA_VERSION, "databaseVersion": version, "generatedAt": generated_at,
        "source": SOURCE_INFO, "coverage": COVERAGE_NOTE, "count": len(manifest), "totalScenes": total_scenes,
        "movies": manifest, "diagnostics": dict(stats), "skippedSamples": skipped,
    }, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    write_report(output, version, generated_at, stats, skipped, len(manifest), total_scenes)
    print("X-Ray archive diagnostics:")
    for key in sorted(stats):
        print(f"  {key}: {stats[key]}")
    if not manifest:
        raise RuntimeError("No movie scene files generated. Review printed metadata columns and first-row sample.")
    print(f"Generated scene timelines for {len(manifest)} TMDb titles ({total_scenes} scenes).")
    return manifest, dict(stats)


def write_report(output, version, generated_at, stats, skipped, movies, scenes):
    lines = [f"## X-Ray scene database `{version}`", "",
             f"- Generated: {generated_at}", f"- Movies processed from metadata: {stats['metadata_rows']}",
             f"- Movies published: **{movies}**", f"- Scenes published: **{scenes}**", "",
             "| Diagnostic | Count |", "| --- | ---: |"]
    for key in sorted(stats):
        lines.append(f"| {key} | {stats[key]} |")
    if skipped:
        lines += ["", f"### Skipped / invalid records (first {len(skipped)})"]
        lines += [f"- `{s['reason']}`: {s['record']}" for s in skipped]
    lines += ["", COVERAGE_NOTE]
    (output / "report.md").write_text("\n".join(lines) + "\n", encoding="utf-8")


def validate_output(output):
    """Re-reads everything that was written and re-checks it; returns a list of problems (empty = valid)."""
    problems = []
    manifest = json.loads((output / "manifest.json").read_text(encoding="utf-8"))
    files = sorted((output / "data").glob("*.json"))
    if len(files) != manifest["count"]:
        problems.append(f"manifest lists {manifest['count']} movies but {len(files)} files exist")
    for path in files:
        payload = json.loads(path.read_text(encoding="utf-8"))
        for problem in validate_payload(payload):
            problems.append(f"{path.name}: {problem}")
        if path.stem != str(payload.get("tmdbId")):
            problems.append(f"{path.name}: file name does not match tmdbId")
        entry = manifest["movies"].get(path.stem)
        if not entry or entry["digest"] != payload["integrity"]["scenesDigest"]:
            problems.append(f"{path.name}: manifest digest mismatch")
    return problems


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--archive", required=True, type=pathlib.Path)
    parser.add_argument("--output", required=True, type=pathlib.Path)
    parser.add_argument("--version", help="databaseVersion (default: today's UTC date)")
    args = parser.parse_args()
    build(args.archive, args.output, version=args.version)
    problems = validate_output(args.output)
    if problems:
        for problem in problems[:50]:
            print("INVALID:", problem)
        raise SystemExit(f"{len(problems)} validation problem(s) in generated database")
    print("Validation passed: schema, timestamps, character/actor mappings, integrity digests.")


if __name__ == "__main__":
    main()

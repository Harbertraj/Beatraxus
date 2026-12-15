#!/usr/bin/env python3
"""Offline schema test for the X-Ray archive transformer."""
import csv
import json
import pathlib
import sys
import tempfile
import zipfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from build_scene_database import build


def add_csv(zf, path, headers, rows):
    import io
    buffer = io.StringIO()
    writer = csv.DictWriter(buffer, fieldnames=headers)
    writer.writeheader()
    writer.writerows(rows)
    zf.writestr(path, buffer.getvalue())


def main():
    with tempfile.TemporaryDirectory() as temp:
        root = pathlib.Path(temp)
        archive = root / "fixture.zip"
        output = root / "out"
        with zipfile.ZipFile(archive, "w") as zf:
            add_csv(zf, "metadata_with_subtitles_tmdb.csv",
                    ["title", "tmdb_id", "file", "dir", "year"],
                    [{"title": "Fixture Movie", "tmdb_id": "12345", "file": "movie_1", "dir": "com", "year": "2024"}])
            base = "xrays/com/movie_1/"
            add_csv(zf, base + "scenes.csv", ["scene", "start", "end"], [
                {"scene": "1", "start": "0", "end": "60000"},
                {"scene": "2", "start": "60000", "end": "120000"},
            ])
            add_csv(zf, base + "people.csv", ["name_id", "person", "character"], [
                {"name_id": "nm0000001", "person": "Actor One", "character": "Hero"},
                {"name_id": "nm0000002", "person": "Actor Two", "character": "Friend"},
            ])
            add_csv(zf, base + "people_in_scenes.csv", ["scene", "start", "end", "name_id", "timestamp"], [
                {"scene": "1", "start": "0", "end": "60000", "name_id": "nm0000001", "timestamp": "1000"},
                {"scene": "2", "start": "60000", "end": "120000", "name_id": "nm0000002", "timestamp": "61000"},
            ])
        build(archive, output)
        payload = json.loads((output / "data" / "12345.json").read_text(encoding="utf-8"))
        assert payload["tmdbId"] == 12345
        assert payload["durationMs"] == 120000
        assert len(payload["scenes"]) == 2
        assert payload["scenes"][0]["characters"][0]["person"] == "Actor One"
        manifest = json.loads((output / "manifest.json").read_text(encoding="utf-8"))
        assert manifest["count"] == 1
    print("X-Ray archive transformer fixture passed.")


if __name__ == "__main__":
    main()

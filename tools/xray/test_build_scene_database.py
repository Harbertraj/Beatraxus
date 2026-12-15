#!/usr/bin/env python3
"""Offline regression test for the X-Ray ZIP parser."""
import csv
import pathlib
import tempfile
import zipfile

from build_scene_database import build


def write_csv(zf, path, header, rows):
    import io
    buffer = io.StringIO(newline="")
    writer = csv.writer(buffer)
    writer.writerow(header)
    writer.writerows(rows)
    zf.writestr(path, buffer.getvalue())


def main():
    with tempfile.TemporaryDirectory() as temp:
        root = pathlib.Path(temp)
        archive = root / "fixture.zip"
        output = root / "out"
        with zipfile.ZipFile(archive, "w") as zf:
            write_csv(zf, "dataset/metadata_with_screenplay_subtitles_tmdb.csv",
                      ["title", "file", "year", "tmdb_id"],
                      [["Fixture Film", "movie-001", "2020", "12345"]])
            base = "dataset/xrays/batch-2020/movie-001/"
            write_csv(zf, base + "scenes.csv", ["scene", "start", "end"],
                      [["1", "0", "60000"], ["2", "60000", "120000"]])
            write_csv(zf, base + "people.csv", ["name_id", "person", "character"],
                      [["nm0001", "Test Actor", "Test Character"]])
            write_csv(zf, base + "people_in_scenes.csv", ["scene", "start", "end", "name_id", "timestamp"],
                      [["1", "0", "10000", "nm0001", "1000"],
                       ["2", "60000", "70000", "nm0001", "61000"]])
        build(archive, output)
        generated = output / "data" / "12345.json"
        assert generated.is_file(), "expected per-TMDb JSON file"
        import json
        payload = json.loads(generated.read_text(encoding="utf-8"))
        assert payload["tmdbId"] == 12345
        assert len(payload["scenes"]) == 2
        assert payload["scenes"][0]["characters"][0]["person"] == "Test Actor"
        manifest = json.loads((output / "manifest.json").read_text(encoding="utf-8"))
        assert manifest["diagnostics"]["movies_generated"] == 1
        print("X-Ray parser regression test passed.")


if __name__ == "__main__":
    main()

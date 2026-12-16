#!/usr/bin/env python3
"""Tests for the X-Ray scene database generator, using a small synthetic archive (no network)."""
import datetime
import io
import json
import pathlib
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import build_scene_database as db  # noqa: E402

NOW = datetime.datetime(2026, 12, 16, 0, 0, 0, tzinfo=datetime.timezone.utc)
# Same scenes and expected digest as app/src/test/.../SceneDatabaseParserTest.kt: both sides must agree.
GOLDEN_DIGEST = "68f5494f748189b5b4fdeb013e5d2e3b96f1c0d47157613f8a171d6f968aa4b3"


def make_archive(extra_movies=(), metadata_extra=()):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as zf:
        rows = ["tmdb_id,file,title,year",
                "10017.0,wraith_file,The Wraith,1986.0",
                *metadata_extra]
        zf.writestr("data/metadata_with_subtitles_tmdb.csv", "\n".join(rows) + "\n")
        zf.writestr("xray/wraith_file/scenes.csv",
                    "scene,start,end\n1,0,24000\n2,24000,130000\n3,130000,262000\n")
        zf.writestr("xray/wraith_file/people.csv",
                    "name_id,person,character\nnm1,Randy Quaid,Sheriff Loomis\nnm2,Nick Cassavetes,Packard Walsh\n"
                    "nm3,David Sherrill,Skank\nnm4,Extra Actor,\nnm5,,Nameless\n")
        zf.writestr("xray/wraith_file/people_in_scenes.csv",
                    "scene,name_id\n2,nm1\n3,nm2\n3,nm3\n3,nm3\n3,nm4\n3,nm5\n3,nm999\n")
        for name, scenes, people, apps in extra_movies:
            zf.writestr(f"xray/{name}/scenes.csv", scenes)
            if people is not None:
                zf.writestr(f"xray/{name}/people.csv", people)
            if apps is not None:
                zf.writestr(f"xray/{name}/people_in_scenes.csv", apps)
    buf.seek(0)
    return buf


class GeneratorTests(unittest.TestCase):
    def run_build(self, archive, **kwargs):
        out = pathlib.Path(tempfile.mkdtemp())
        manifest, stats = db.build(archive, out, version="2026-12-16", now=NOW, **kwargs)
        return out, manifest, stats

    def test_generates_schema_v2_with_metadata_and_attribution(self):
        out, manifest, _ = self.run_build(make_archive())
        payload = json.loads((out / "data" / "10017.json").read_text())
        self.assertEqual(payload["schemaVersion"], 2)
        self.assertEqual(payload["databaseVersion"], "2026-12-16")
        self.assertEqual(payload["generatedAt"], "2026-12-16T00:00:00Z")
        self.assertEqual(payload["year"], "1986")  # "1986.0" from the CSV is normalised
        self.assertEqual(payload["source"]["license"], "CC BY 4.0")
        self.assertIn("doi:10.5281/zenodo.17659734", payload["source"]["attribution"])
        self.assertFalse(payload["thumbnails"]["available"])
        self.assertEqual(payload["sceneSpanMs"], 262000)
        self.assertEqual(payload["durationMs"], 262000)  # schema v1 readers
        self.assertEqual(manifest["10017"]["scenes"], 3)

    def test_aliases_are_never_invented(self):
        out, _, _ = self.run_build(make_archive())
        self.assertEqual(json.loads((out / "data" / "10017.json").read_text())["aliases"], [])

    def test_digest_matches_the_kotlin_parser_golden_value(self):
        out, _, _ = self.run_build(make_archive())
        payload = json.loads((out / "data" / "10017.json").read_text())
        self.assertEqual(payload["integrity"]["scenesDigest"], GOLDEN_DIGEST)

    def test_character_mapping_drops_unmapped_appearances_and_counts_them(self):
        out, _, stats = self.run_build(make_archive())
        scene3 = json.loads((out / "data" / "10017.json").read_text())["scenes"][2]
        self.assertEqual([c["character"] for c in scene3["characters"]], ["Packard Walsh", "Skank"])  # deduped, ordered
        self.assertEqual(stats["appearances_missing_character"], 1)
        self.assertEqual(stats["appearances_missing_actor_name"], 1)
        self.assertEqual(stats["appearances_unknown_person_id"], 1)

    def test_invalid_overlapping_and_unordered_scenes_are_handled(self):
        scenes = "scene,start,end\n1,5000,9000\n2,0,6000\n3,abc,10\n4,9000,9000\n5,-5,10\n"
        archive = make_archive(extra_movies=[("bad_file", scenes, "name_id,person,character\n", "scene,name_id\n")],
                               metadata_extra=["777,bad_file,Messy Movie,2001"])
        out, _, stats = self.run_build(archive)
        payload = json.loads((out / "data" / "777.json").read_text())
        starts = [s["startMs"] for s in payload["scenes"]]
        self.assertEqual(starts, sorted(starts))
        for a, b in zip(payload["scenes"], payload["scenes"][1:]):
            self.assertLessEqual(a["endMs"], b["startMs"])
        self.assertEqual(payload["scenes"][0]["endMs"], 5000)  # clamped, not extended
        self.assertEqual([s["scene"] for s in payload["scenes"]], [1, 2])
        self.assertEqual(stats["invalid_scene_rows"], 3)
        self.assertEqual(stats["scenes_overlap_clamped"], 1)
        self.assertEqual(db.validate_payload(payload), [])

    def test_skipped_records_are_reported_with_reasons(self):
        archive = make_archive(
            extra_movies=[("no_people", "scene,start,end\n1,0,10\n", None, None)],
            metadata_extra=["888,no_people,No People,2000", ",orphan_file,No Id,2000", "999,ghost_file,Ghost,2000"])
        out, manifest, stats = self.run_build(archive)
        self.assertNotIn("888", manifest)
        self.assertNotIn("999", manifest)
        self.assertEqual(stats["scene_folder_missing_companion_csv"], 1)
        self.assertEqual(stats["scene_folder_unmatched_or_ambiguous"], 1)
        self.assertEqual(stats["skipped_incomplete_metadata"], 1)
        m = json.loads((out / "manifest.json").read_text())
        self.assertEqual(m["count"], 1)
        self.assertEqual(m["totalScenes"], 3)
        self.assertEqual(len(m["skippedSamples"]), 3)
        self.assertIn("only titles present", m["coverage"].lower())
        report = (out / "report.md").read_text()
        self.assertIn("Movies published: **1**", report)
        self.assertIn("skipped_incomplete_metadata", report)

    def test_duplicate_tmdb_ids_are_not_published_twice(self):
        archive = make_archive(metadata_extra=["10017,wraith_file,The Wraith Again,1986"])
        _, manifest, stats = self.run_build(archive)
        self.assertEqual(len(manifest), 1)
        self.assertEqual(stats["duplicate_tmdb_id"], 1)

    def test_validate_output_accepts_good_output_and_catches_tampering(self):
        out, _, _ = self.run_build(make_archive())
        self.assertEqual(db.validate_output(out), [])
        path = out / "data" / "10017.json"
        payload = json.loads(path.read_text())
        payload["scenes"][1]["characters"][0]["person"] = "Somebody Else"
        path.write_text(json.dumps(payload))
        problems = db.validate_output(out)
        self.assertTrue(any("integrity digest mismatch" in p for p in problems), problems)

    def test_validate_payload_rejects_bad_structures(self):
        out, _, _ = self.run_build(make_archive())
        good = json.loads((out / "data" / "10017.json").read_text())
        for mutate, expected in [
            (lambda p: p.update(schemaVersion=1), "wrong schemaVersion"),
            (lambda p: p.update(tmdbId=0), "invalid tmdbId"),
            (lambda p: p.update(title=""), "missing title"),
            (lambda p: p["scenes"][1].update(startMs=100), "overlaps or is out of order"),
            (lambda p: p["scenes"][0].update(endMs=0), "invalid range"),
            (lambda p: p.update(scenes=[]), "no scenes"),
        ]:
            bad = json.loads(json.dumps(good))
            mutate(bad)
            self.assertTrue(any(expected in e for e in db.validate_payload(bad)), expected)

    def test_missing_metadata_csv_reports_what_was_found(self):
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w") as zf:
            zf.writestr("x/other_metadata.csv", "a,b\n1,2\n")
        buf.seek(0)
        with self.assertRaises(RuntimeError) as ctx:
            db.build(buf, pathlib.Path(tempfile.mkdtemp()))
        self.assertIn("other_metadata.csv", str(ctx.exception))

    def test_archive_without_any_scene_files_fails_loudly(self):
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w") as zf:
            zf.writestr("metadata_with_subtitles_tmdb.csv", "tmdb_id,file,title\n1,a,A\n")
        buf.seek(0)
        with self.assertRaises(RuntimeError):
            db.build(buf, pathlib.Path(tempfile.mkdtemp()))

    def test_helpers(self):
        self.assertEqual(db.parse_id("123.0"), "123")
        self.assertEqual(db.parse_id("abc"), "")
        self.assertEqual(db.normalize_year("2023.0"), "2023")
        self.assertEqual(db.normalize_year("circa 2023"), "")
        with self.assertRaises(ValueError):
            db.parse_ms("-1")


if __name__ == "__main__":
    unittest.main(verbosity=2)

#!/usr/bin/env python3
"""Create and byte-verify Beatraxus APK delta assets with SmartAppUpdates."""
from __future__ import annotations
import argparse, hashlib, json, os, re, subprocess, sys, urllib.request
from pathlib import Path

ABIS = ("arm64-v8a", "armeabi-v7a")
PACKAGE = "com.beatraxus.app"

def run(cmd):
    return subprocess.run(cmd, check=True, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT).stdout.strip()

def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as f:
        for block in iter(lambda: f.read(1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()

def apk_info(path, aapt, apksigner):
    badging = run([aapt, "dump", "badging", str(path)])
    match = re.search(r"^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'", badging, re.M)
    if not match:
        raise RuntimeError(f"Could not read package/version from {path.name}")
    native = re.search(r"^native-code: (.+)$", badging, re.M)
    native_abis = re.findall(r"'([^']+)'", native.group(1)) if native else []
    certs = run([apksigner, "verify", "--print-certs", str(path)])
    cert = re.search(r"Signer #1 certificate SHA-256 digest: ([0-9a-fA-F]+)", certs)
    if not cert:
        raise RuntimeError(f"Signature verification failed: {path.name}")
    return {"packageName": match.group(1), "versionCode": int(match.group(2)),
            "versionName": match.group(3), "nativeAbis": native_abis, "sha256": digest(path),
            "certificateSha256": cert.group(1).lower(), "size": path.stat().st_size}

def api_json(url, token):
    req = urllib.request.Request(url, headers={"Authorization": f"Bearer {token}",
        "Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28",
        "User-Agent": "Beatraxus-Delta-Release"})
    with urllib.request.urlopen(req, timeout=90) as response:
        return json.load(response)

def download(url, target, token=None):
    # Public asset URLs need no token; sending one through GitHub's redirect can break the download.
    headers = {"Accept": "application/octet-stream", "User-Agent": "Beatraxus-Delta-Release"}
    if token:
        headers.update({"Authorization": f"Bearer {token}", "X-GitHub-Api-Version": "2022-11-28"})
    req = urllib.request.Request(url, headers=headers)
    target.parent.mkdir(parents=True, exist_ok=True)
    with urllib.request.urlopen(req, timeout=240) as response, target.open("wb") as out:
        while True:
            block = response.read(1024 * 1024)
            if not block: break
            out.write(block)

def version_from_tag(tag):
    # Handles both v3.5.0 and the older v.3.4.1 tag style.
    return re.sub(r"^v\.?", "", tag)

def is_beta(release):
    return bool(release.get("prerelease")) or "beta" in release.get("tag_name", "").lower()

def version_key(tag):
    numbers = [int(n) for n in re.findall(r"\d+", version_from_tag(tag).split("-")[0])]
    return tuple((numbers + [0, 0, 0, 0])[:4])

def patch_wanted(release, wanted):
    """Which of the still-missing patch sources this release can fill (None when it fills none)."""
    if "previous" in wanted:
        return "previous"
    kind = "beta" if is_beta(release) else "stable"
    return kind if kind in wanted else None

def human_size(n):
    return f"{n / 1048576:.1f} MB" if n >= 1048576 else f"{n / 1024:.0f} KB"

def write_release_body(path, args, version_name, notes, entries):
    """GitHub Release description: What's new only; downloads remain in release assets."""
    notes = notes.strip()
    lines = [f"## Beatraxus {args.tag}", ""]
    # Notes that start with their own heading (for example from RELEASE_NOTES.md) are used as written.
    if not notes.startswith("#"):
        lines += ["### What's new"]
    lines += [notes]
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")

def prepare(args):
    out = Path(args.output_dir); out.mkdir(parents=True, exist_ok=True)
    apk_dir = Path(args.apk_dir)
    targets = {}
    for abi in ABIS:
        found = sorted(apk_dir.glob(f"*{abi}*release*.apk"))
        if len(found) != 1:
            raise RuntimeError(f"Expected exactly one {abi} release split APK; found {[p.name for p in found]}")
        targets[abi] = found[0]
    target_meta = {abi: apk_info(p, args.aapt, args.apksigner) for abi, p in targets.items()}
    for abi, meta in target_meta.items():
        if meta["packageName"] != PACKAGE:
            raise RuntimeError(f"{abi} package mismatch: {meta['packageName']}")
        if abi not in meta["nativeAbis"]:
            raise RuntimeError(f"{abi} APK filename/native ABI mismatch: {meta['nativeAbis']}")
    versions = {(m["versionCode"], m["versionName"]) for m in target_meta.values()}
    if len(versions) != 1: raise RuntimeError("ABI APKs have different version metadata")
    version_code, version_name = next(iter(versions))
    if version_from_tag(args.tag).split("-")[0] != version_name.split("-")[0]:
        raise RuntimeError(f"Tag {args.tag} does not match Gradle versionName {version_name}")
    token = os.environ.get("GH_TOKEN")
    if not token: raise RuntimeError("GH_TOKEN is required")
    try:
        releases = api_json(f"https://api.github.com/repos/{args.repository}/releases?per_page=100", token)
        if not isinstance(releases, list): raise RuntimeError("Unexpected GitHub Releases API response")
    except Exception as error:
        print(f"Previous Releases unavailable; publishing full APK fallback only: {error}", file=sys.stderr)
        releases = []
    releases = [r for r in releases if not r.get("draft")]
    # A release with this very tag is being replaced. Its APKs are the previous build of this version: phones that
    # already have them get a patch (they have the same version code, so the app would not offer an update otherwise).
    same_tag = next((r for r in releases if r.get("tag_name") == args.tag), None)
    releases = [r for r in releases if r.get("tag_name") != args.tag]
    releases.sort(key=lambda r: (version_key(r.get("tag_name", "")),
                                 r.get("published_at") or r.get("created_at") or ""), reverse=True)
    target_is_beta = "beta" in args.tag.lower() or "beta" in version_name.lower()
    file_notes = ""
    if args.notes_file and Path(args.notes_file).is_file():
        file_notes = Path(args.notes_file).read_text(encoding="utf-8")
        file_notes = re.sub(r"<!--.*?-->", "", file_notes, flags=re.S).strip()
    if args.release_notes:
        notes = args.release_notes
    elif file_notes:
        notes = file_notes
    else:
        previous_tag = next((r.get("tag_name") for r in releases if r.get("tag_name")), None)
        if previous_tag:
            try:
                notes = run(["git", "log", "--no-merges", "--pretty=format:- %s", f"{previous_tag}..HEAD"])
            except subprocess.CalledProcessError:
                notes = ""
        else:
            notes = ""
        notes = notes or f"Beatraxus {version_name} (versionCode {version_code})."

    entries, checksums = [], []
    # Universal APK (all ABIs in one file). Published as a plain asset next to the per-ABI APKs;
    # it gets no delta patches and is not listed in the update manifest ABI entries.
    universal_found = sorted(apk_dir.glob("*universal*release*.apk"))
    if len(universal_found) != 1:
        raise RuntimeError(f"Expected exactly one universal release APK; found {[p.name for p in universal_found]}")
    universal_meta = apk_info(universal_found[0], args.aapt, args.apksigner)
    if universal_meta["packageName"] != PACKAGE or (universal_meta["versionCode"], universal_meta["versionName"]) != (version_code, version_name):
        raise RuntimeError("Universal APK package/version metadata differs from the ABI APKs")
    universal_name = f"Beatraxus-{version_name}-universal-release.apk"
    (out / universal_name).write_bytes(universal_found[0].read_bytes())
    checksums.append(f"{universal_meta['sha256']}  {universal_name}")
    def make_patch(release, abi, full, meta, slot, same_version=False):
        """Patch from the APK of [release] for [abi] to this build, rebuilt and byte-checked.

        Returns (manifest entry, checksum line), or None when that release cannot be a source. With [same_version] the
        source is the previous build of this very version (same version code); otherwise it must be an older version.
        """
        if not args.patcher:  # delta patches are off (see release.yml): full APKs only
            return None
        source_tag = release.get("tag_name", "")
        assets = release.get("assets", [])
        asset = next((a for a in assets if abi in a.get("name", "") and a.get("name", "").lower().endswith(".apk")
                      and "universal" not in a.get("name", "").lower()), None)
        if not asset: return None
        old = out / ".previous" / source_tag / asset["name"]
        if same_version:
            patch_name = f"{version_name}-previous-build-to-{version_name}-{abi}.patch"
        else:
            patch_name = f"{version_from_tag(source_tag)}-to-{version_name}-{abi}.patch"
        patch = out / patch_name
        rebuilt = out / f".rebuild-{slot}-{abi}.apk"
        try:
            try:
                download(asset["browser_download_url"], old)
            except OSError:
                old.unlink(missing_ok=True)
                download(asset["url"], old, token)
            old_meta = apk_info(old, args.aapt, args.apksigner)
            if old_meta["packageName"] != PACKAGE or abi not in old_meta["nativeAbis"]: return None
            if same_version:
                if old_meta["versionCode"] != meta["versionCode"]: return None
            elif old_meta["versionCode"] >= meta["versionCode"]: return None
            if old_meta["certificateSha256"] != meta["certificateSha256"]:
                print(f"Skipping {source_tag}/{abi}: signing certificate differs", file=sys.stderr); return None
            if old_meta["sha256"] == meta["sha256"]: return None
            run(["java", "-jar", args.patcher, "diff", str(old), str(full), str(patch)])
            run(["java", "-jar", args.patcher, "patch", str(old), str(rebuilt), str(patch)])
            rebuilt_meta = apk_info(rebuilt, args.aapt, args.apksigner)
            if rebuilt_meta["sha256"] != meta["sha256"]:
                raise RuntimeError(f"Reconstructed SHA-256 differs for {patch_name}")
            if rebuilt_meta["certificateSha256"] != meta["certificateSha256"]:
                raise RuntimeError(f"Reconstructed signing identity differs for {patch_name}")
            entry = {"sourceVersion": old_meta["versionName"], "sourceVersionCode": old_meta["versionCode"],
                "sourceApkSha256": old_meta["sha256"], "targetApkSha256": meta["sha256"],
                "patchFile": patch_name,
                "patchDownloadUrl": f"https://github.com/{args.repository}/releases/download/{args.tag}/{patch_name}",
                "patchFileSize": patch.stat().st_size, "reconstructionVerified": True}
            return entry, f"{digest(patch)}  {patch_name}"
        except (subprocess.CalledProcessError, OSError, RuntimeError) as error:
            print(f"Delta skipped for {source_tag}/{abi}: {error}", file=sys.stderr)
            patch.unlink(missing_ok=True)
            return None
        finally:
            rebuilt.unlink(missing_ok=True)

    for abi, target in targets.items():
        meta = target_meta[abi]
        full_name = f"Beatraxus-{version_name}-{abi}-release.apk"
        full = out / full_name
        full.write_bytes(target.read_bytes())
        checksums.append(f"{meta['sha256']}  {full_name}")
        patches, accepted = [], 0
        # A beta gets one patch, from the previous release. A stable release gets two: from the last beta (for beta
        # testers) and from the last stable (for stable-only users). Older versions update with the full APK.
        wanted = {"previous"} if target_is_beta else {"beta", "stable"}
        for release in releases:
            if not wanted: break
            kind = patch_wanted(release, wanted)
            if not kind: continue
            built = make_patch(release, abi, full, meta, accepted)
            if not built: continue
            patches.append(built[0]); checksums.append(built[1])
            accepted += 1
            wanted.discard(kind)
        # Replacing a release of the same version: phones that have the build being replaced get a patch from it. It
        # goes last, so the first patch (read by older app versions) is still the one from the previous version.
        if same_tag is not None:
            built = make_patch(same_tag, abi, full, meta, "same", same_version=True)
            if built:
                patches.append(built[0]); checksums.append(built[1])
        entries.append({"abi": abi, "fullApkFile": full_name,
            "fullApkDownloadUrl": f"https://github.com/{args.repository}/releases/download/{args.tag}/{full_name}",
            "fullApkSha256": meta["sha256"], "fullApkFileSize": meta["size"], "patches": patches,
            "patchDownloadUrl": patches[0]["patchDownloadUrl"] if patches else None,
            "sourceVersion": patches[0]["sourceVersion"] if patches else None,
            "sourceApkSha256": patches[0]["sourceApkSha256"] if patches else None,
            "targetApkSha256": meta["sha256"],
            "patchFileSize": patches[0]["patchFileSize"] if patches else None})
    all_source_patches = [p for e in entries for p in e["patches"]]
    oldest_source = min(all_source_patches, key=lambda p: p["sourceVersionCode"]) if all_source_patches else None
    manifest = {"schemaVersion": 1, "packageName": PACKAGE, "versionCode": version_code,
        "versionName": version_name, "tag": args.tag,
        "minimumSupportedVersion": oldest_source["sourceVersion"] if oldest_source else version_name,
        "minimumSupportedVersionCode": oldest_source["sourceVersionCode"] if oldest_source else version_code,
        "supportedAbis": list(ABIS), "universalApkFile": universal_name,
        # The app compares what is installed with these to tell a rebuilt release of the same version from the build it
        # already runs, and checks the signing key before offering it.
        "universalApkSha256": universal_meta["sha256"], "universalApkFileSize": universal_meta["size"],
        "certificateSha256": universal_meta["certificateSha256"],
        "releaseNotes": notes, "assets": entries,
        "generatedBy": "Beatraxus GitHub Actions"}
    manifest_path = out / "update-manifest.json"
    manifest_path.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    checksums.append(f"{digest(manifest_path)}  update-manifest.json")
    (out / "SHA256SUMS.txt").write_text("\n".join(checksums) + "\n", encoding="utf-8")
    write_release_body(out / ".release-notes.md", args, version_name, notes, entries)
    print(f"Validated both ABI APKs and the universal APK. {sum(len(e['patches']) for e in entries)} delta patch(es) passed reconstruction.")

def main():
    parser = argparse.ArgumentParser()
    subs = parser.add_subparsers(dest="command", required=True)
    p = subs.add_parser("prepare")
    for name in ("apk-dir", "output-dir", "aapt", "apksigner", "repository", "tag"):
        p.add_argument("--" + name, required=True)
    p.add_argument("--patcher", default="")  # empty = no delta patches
    p.add_argument("--release-notes", default="")
    p.add_argument("--notes-file", default="")
    args = parser.parse_args()
    prepare(args)

if __name__ == "__main__":
    try: main()
    except Exception as exc:
        print(f"::error::{exc}", file=sys.stderr); raise

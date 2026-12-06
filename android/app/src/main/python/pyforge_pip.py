"""
PyForge package manager.

A small, honest pip for Android: it resolves pure-Python wheels from PyPI,
verifies hashes, and unpacks them into an app-private site directory which the
runner prepends to sys.path. Packages with native extensions must be bundled at
build time (see android/app/build.gradle.kts -> chaquopy.pip).

All public functions return JSON strings so Kotlin never has to touch Python
objects.
"""

import hashlib
import importlib.util as importlib_util
import json
import os
import re
import shutil
import sys
import urllib.error
import urllib.parse
import urllib.request
import zipfile

from packaging.markers import Marker, default_environment
from packaging.requirements import Requirement
from packaging.specifiers import SpecifierSet
from packaging.utils import canonicalize_name
from packaging.version import InvalidVersion, Version

USER_AGENT = "PyForge/0.1 (Android; offline-first Python IDE)"
JSON_URL = "https://pypi.org/pypi/{name}/json"
JSON_VERSION_URL = "https://pypi.org/pypi/{name}/{version}/json"
VER = Version(".".join(str(x) for x in sys.version_info[:3]))
ENV = default_environment()
ENV["sys_platform"] = "linux"
ENV["platform_system"] = "Linux"
ENV["os_name"] = "posix"
ENV["extra"] = ""

MAX_PACKAGES = 60


class PipError(Exception):
    pass


# --------------------------------------------------------------------------- #
# HTTP / PyPI
# --------------------------------------------------------------------------- #

def _fetch(url, timeout=40):
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(request, timeout=timeout) as response:
            return response.read()
    except urllib.error.HTTPError as exc:
        if exc.code == 404:
            raise PipError("Package not found on PyPI")
        raise PipError("PyPI returned HTTP %s" % exc.code)
    except urllib.error.URLError as exc:
        raise PipError("Network error: %s" % getattr(exc, "reason", exc))
    except Exception as exc:
        raise PipError("Network error: %s" % exc)


def _project(name, version=None):
    if version:
        url = JSON_VERSION_URL.format(
            name=urllib.parse.quote(name, safe=""), version=urllib.parse.quote(version, safe="")
        )
    else:
        url = JSON_URL.format(name=urllib.parse.quote(name, safe=""))
    try:
        return json.loads(_fetch(url).decode("utf-8"))
    except PipError:
        raise
    except Exception as exc:
        raise PipError("Invalid response from PyPI: %s" % exc)


def _python_ok(requires_python):
    if not requires_python:
        return True
    try:
        return VER in SpecifierSet(requires_python, prereleases=True)
    except Exception:
        return True


def _is_pure_wheel(filename):
    if not filename.endswith(".whl"):
        return False
    parts = filename[:-4].split("-")
    if len(parts) < 5:
        return False
    py_tag, abi, platform = parts[-3], parts[-2], parts[-1]
    if abi != "none" or platform != "any":
        return False
    return any(tag.lower().startswith("py3") for tag in py_tag.lower().split("."))


def _wheel_rank(filename):
    # Prefer py3-only wheels over py2.py3, then shorter/simpler names.
    py_tag = filename[:-4].split("-")[-3].lower()
    if py_tag == "py3":
        return 0
    if py_tag.startswith("py3"):
        return 1
    return 2


def _pick_wheel(files):
    usable = [
        f for f in files
        if f.get("packagetype") == "bdist_wheel"
        and not f.get("yanked")
        and _is_pure_wheel(f.get("filename", ""))
        and _python_ok(f.get("requires_python"))
    ]
    if not usable:
        return None
    usable.sort(key=lambda f: _wheel_rank(f["filename"]))
    return usable[0]


def _pick_release(data, spec, allow_prerelease=False):
    releases = data.get("releases") or {}
    best = None
    best_version = None
    for raw_version, files in releases.items():
        try:
            version = Version(raw_version)
        except InvalidVersion:
            continue
        if version.is_prerelease and not allow_prerelease:
            continue
        try:
            if spec and not spec.contains(version, prereleases=allow_prerelease):
                continue
        except Exception:
            continue
        wheel = _pick_wheel(files)
        if wheel is None:
            continue
        if best_version is None or version > best_version:
            best_version = version
            best = (version, wheel)
    return best


def _versions(data, spec=None, limit=40):
    releases = data.get("releases") or {}
    found = []
    for raw_version, files in releases.items():
        try:
            version = Version(raw_version)
        except InvalidVersion:
            continue
        if version.is_prerelease:
            continue
        if spec:
            try:
                if not spec.contains(version):
                    continue
            except Exception:
                continue
        found.append((version, _pick_wheel(files) is not None))
    found.sort(key=lambda item: item[0], reverse=True)
    return [
        {"version": str(version), "installable": installable}
        for version, installable in found[:limit]
    ]


def _marker_ok(marker):
    try:
        return bool(Marker(str(marker)).evaluate(ENV))
    except Exception:
        return True


def _dep_specifier(requirement):
    try:
        return str(requirement.specifier) or "any"
    except Exception:
        return "any"


# --------------------------------------------------------------------------- #
# Resolve
# --------------------------------------------------------------------------- #

def _resolve(root_requirement):
    chosen = {}
    constraints = {}
    queue = [root_requirement]
    processed = 0

    while queue:
        if processed > MAX_PACKAGES:
            raise PipError("Dependency graph is too large (limit %d)" % MAX_PACKAGES)
        processed += 1
        requirement = queue.pop(0)

        if requirement.marker and not _marker_ok(requirement.marker):
            continue
        if requirement.extras:
            # Extras only matter to the package that requested them; the
            # top-level package is installed without extras by the UI.
            pass

        name = canonicalize_name(requirement.name)
        constraints[name] = constraints.get(name, SpecifierSet()) & requirement.specifier

        existing = chosen.get(name)
        if existing:
            try:
                if existing["_version"] in constraints[name]:
                    continue
            except Exception:
                pass

        data = _project(name)
        allow_pre = bool(constraints[name].prereleases)
        picked = _pick_release(data, constraints[name], allow_pre)
        if picked is None:
            raise PipError(
                "No pure-Python wheel for %s%s (native package? add it to the "
                "build's pip block)" % (name, str(constraints[name]) if str(constraints[name]) else "")
            )
        version, wheel = picked

        try:
            version_data = _project(name, str(version))
            info = version_data.get("info") or {}
        except PipError:
            info = data.get("info") or {}

        chosen[name] = {
            "_version": version,
            "name": info.get("name") or name,
            "version": str(version),
            "url": wheel.get("url"),
            "sha256": (wheel.get("digests") or {}).get("sha256", ""),
            "size": wheel.get("size") or 0,
            "requires_python": wheel.get("requires_python") or "",
            "summary": info.get("summary") or "",
            "license": (info.get("license") or "").strip()[:200],
        }

        requires = info.get("requires_dist") or []
        for raw in requires:
            try:
                dependency = Requirement(raw)
            except Exception:
                continue
            if dependency.marker and not _marker_ok(dependency.marker):
                continue
            queue.append(dependency)

    packages = []
    for entry in chosen.values():
        entry = dict(entry)
        entry.pop("_version", None)
        packages.append(entry)
    packages.sort(key=lambda item: canonicalize_name(item["name"]))
    return packages


def lookup_json(name, version=None):
    try:
        data = _project(name, version)
        info = data.get("info") or {}
        if version:
            release_files = (data.get("releases") or {}).get(version)
            if release_files is None:
                release_files = data.get("urls") or []
        else:
            release_files = data.get("urls") or []
        wheel = _pick_wheel(release_files)
        latest = info.get("version") or version or ""
        needs_python = (release_files[0].get("requires_python") if release_files else "") or ""
        payload = {
            "ok": True,
            "name": info.get("name") or name,
            "version": latest,
            "summary": info.get("summary") or "",
            "license": (info.get("license") or "").strip()[:300],
            "home": info.get("home_page") or (info.get("project_urls") or {}).get("Homepage") or "",
            "requires_python": needs_python,
            "installable": wheel is not None and _python_ok(needs_python),
            "size": (wheel or {}).get("size") or 0,
            "filename": (wheel or {}).get("filename") or "",
            "requires_dist": info.get("requires_dist") or [],
            "versions": _versions(data),
        }
        if wheel is None:
            payload["note"] = (
                "No pure-Python wheel for this Python/ABI. It probably contains "
                "native code; add it to the build-time pip block instead."
            )
        return json.dumps(payload, ensure_ascii=False)
    except PipError as exc:
        return json.dumps({"ok": False, "error": str(exc)})
    except Exception as exc:
        return json.dumps({"ok": False, "error": "Unexpected error: %s" % exc})


def resolve_json(name, version=None):
    try:
        spec = ""
        if version and version not in ("latest", "any"):
            spec = "==" + version
        requirement = Requirement(name.strip() + spec)
        packages = _resolve(requirement)
        total = sum(int(p.get("size") or 0) for p in packages)
        return json.dumps(
            {"ok": True, "packages": packages, "total_size": total},
            ensure_ascii=False,
        )
    except PipError as exc:
        return json.dumps({"ok": False, "error": str(exc)})
    except Exception as exc:
        return json.dumps({"ok": False, "error": "Unexpected error: %s" % exc})


# --------------------------------------------------------------------------- #
# Install / uninstall
# --------------------------------------------------------------------------- #

def _safe_target(target):
    target = os.path.abspath(target)
    os.makedirs(target, exist_ok=True)
    return target


def _download(url, destination, expected_sha256, bridge=None, label="", index=0, total=0):
    if os.path.exists(destination):
        if not expected_sha256 or _sha256(destination) == expected_sha256.lower():
            return
        os.remove(destination)

    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    tmp = destination + ".part"
    digest = hashlib.sha256()
    try:
        with urllib.request.urlopen(request, timeout=120) as response, open(tmp, "wb") as out:
            while True:
                chunk = response.read(64 * 1024)
                if not chunk:
                    break
                digest.update(chunk)
                out.write(chunk)
    except Exception as exc:
        if os.path.exists(tmp):
            os.remove(tmp)
        raise PipError("Download failed for %s: %s" % (label or url, exc))

    if expected_sha256 and digest.hexdigest().lower() != expected_sha256.lower():
        os.remove(tmp)
        raise PipError("Checksum mismatch for %s" % (label or url))
    os.replace(tmp, destination)


def _sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def _record_name(dist_dir):
    metadata = os.path.join(dist_dir, "METADATA")
    try:
        with open(metadata, "r", encoding="utf-8", errors="replace") as handle:
            for line in handle:
                if line.startswith("Name:"):
                    return line.split(":", 1)[1].strip()
    except Exception:
        pass
    return ""


def _find_dist_info(target, name):
    canonical = canonicalize_name(name)
    try:
        entries = os.listdir(target)
    except Exception:
        return None
    for entry in entries:
        if entry.endswith(".dist-info") and os.path.isdir(os.path.join(target, entry)):
            if canonicalize_name(_record_name(os.path.join(target, entry))) == canonical:
                return os.path.join(target, entry)
    return None


def _uninstall_files(target, name):
    dist_dir = _find_dist_info(target, name)
    if not dist_dir:
        return False
    record = os.path.join(dist_dir, "RECORD")
    target_abs = os.path.abspath(target)
    if os.path.exists(record):
        with open(record, "r", encoding="utf-8", errors="replace") as handle:
            for line in handle:
                path = line.split(",", 1)[0].strip()
                if not path:
                    continue
                absolute = os.path.abspath(os.path.join(target_abs, path))
                if absolute.startswith(target_abs + os.sep) and os.path.isfile(absolute):
                    try:
                        os.remove(absolute)
                    except Exception:
                        pass
    else:
        top_level = os.path.join(dist_dir, "top_level.txt")
        if os.path.exists(top_level):
            with open(top_level, "r", encoding="utf-8") as handle:
                for line in handle:
                    entry = line.strip()
                    if entry:
                        shutil.rmtree(os.path.join(target_abs, entry), ignore_errors=True)
    shutil.rmtree(dist_dir, ignore_errors=True)
    # Prune empty directories.
    for root, dirs, files in os.walk(target_abs, topdown=False):
        if root == target_abs:
            continue
        if not os.listdir(root):
            try:
                os.rmdir(root)
            except Exception:
                pass
    return True


def _extract(wheel_path, target):
    target_abs = os.path.abspath(target)
    with zipfile.ZipFile(wheel_path) as archive:
        for info in archive.infolist():
            if info.is_dir():
                continue
            arc = info.filename
            if "/" in arc:
                first = arc.split("/", 1)[0]
                if first.endswith(".data"):
                    rest = arc.split("/", 1)[1]
                    if not rest.startswith(("purelib/", "platlib/")):
                        # Scripts, headers and data dirs are not useful here.
                        continue
                    relative = rest.split("/", 1)[1]
                else:
                    relative = arc
            else:
                relative = arc
            if not relative:
                continue
            destination = os.path.abspath(os.path.join(target_abs, relative))
            if not (destination == target_abs or destination.startswith(target_abs + os.sep)):
                # Zip-slip attempt.
                continue
            os.makedirs(os.path.dirname(destination), exist_ok=True)
            with archive.open(info) as source, open(destination, "wb") as output:
                shutil.copyfileobj(source, output)


def install_json(plan_json, target, cache, bridge=None):
    installed = []
    log = []
    try:
        plan = json.loads(plan_json)
        packages = plan.get("packages") or []
        target = _safe_target(target)
        os.makedirs(cache, exist_ok=True)
        total = len(packages)

        for index, package in enumerate(packages, start=1):
            name = package.get("name") or "package"
            version = package.get("version") or "0"
            url = package.get("url")
            if not url:
                raise PipError("Missing download URL for %s" % name)
            if bridge:
                try:
                    bridge.progress(name, index, total)
                except Exception:
                    pass
            log.append("Downloading %s %s" % (name, version))
            filename = os.path.basename(urllib.parse.urlparse(url).path) or "%s-%s.whl" % (name, version)
            destination = os.path.join(cache, filename)
            _download(url, destination, package.get("sha256", ""), bridge, name, index, total)

            _uninstall_files(target, name)
            log.append("Installing %s %s" % (name, version))
            _extract(destination, target)
            installed.append({"name": name, "version": version})

        log.append("Done. Installed %d package(s)." % len(installed))
        return json.dumps({"ok": True, "installed": installed, "log": log}, ensure_ascii=False)
    except PipError as exc:
        return json.dumps({"ok": False, "error": str(exc), "log": log}, ensure_ascii=False)
    except Exception as exc:
        return json.dumps(
            {"ok": False, "error": "Unexpected error: %s" % exc, "log": log},
            ensure_ascii=False,
        )


def uninstall_json(name, target):
    try:
        removed = _uninstall_files(_safe_target(target), name)
        return json.dumps({"ok": True, "removed": removed}, ensure_ascii=False)
    except Exception as exc:
        return json.dumps({"ok": False, "error": str(exc)}, ensure_ascii=False)


def list_json(target):
    packages = {}
    target_abs = os.path.abspath(target)
    try:
        for entry in os.listdir(target_abs):
            if not entry.endswith(".dist-info"):
                continue
            dist = os.path.join(target_abs, entry)
            meta = _read_metadata(os.path.join(dist, "METADATA"))
            if not meta.get("name"):
                continue
            key = canonicalize_name(meta["name"])
            meta["source"] = "user"
            meta["location"] = "Personal"
            packages[key] = meta
    except Exception:
        pass

    try:
        import importlib.metadata as metadata

        for distribution in metadata.distributions():
            try:
                name = distribution.metadata.get("Name")
                if not name:
                    continue
                key = canonicalize_name(name)
                if key in packages:
                    continue
                packages[key] = {
                    "name": name,
                    "version": distribution.version,
                    "summary": distribution.metadata.get("Summary") or "",
                    "license": (distribution.metadata.get("License") or "")[:200],
                    "source": "bundled",
                    "location": "Built into the app",
                }
            except Exception:
                continue
    except Exception:
        pass

    result = sorted(packages.values(), key=lambda p: (p.get("name") or "").lower())
    return json.dumps({"ok": True, "packages": result}, ensure_ascii=False)


def _read_metadata(path):
    data = {"name": "", "version": "", "summary": "", "license": ""}
    try:
        with open(path, "r", encoding="utf-8", errors="replace") as handle:
            for line in handle:
                if line.startswith("Name:"):
                    data["name"] = line.split(":", 1)[1].strip()
                elif line.startswith("Version:"):
                    data["version"] = line.split(":", 1)[1].strip()
                elif line.startswith("Summary:"):
                    data["summary"] = line.split(":", 1)[1].strip()
                elif line.startswith("License:"):
                    data["license"] = line.split(":", 1)[1].strip()[:200]
    except Exception:
        pass
    return data


def clear_cache_json(cache):
    try:
        if os.path.isdir(cache):
            for entry in os.listdir(cache):
                path = os.path.join(cache, entry)
                if os.path.isdir(path):
                    shutil.rmtree(path, ignore_errors=True)
                else:
                    try:
                        os.remove(path)
                    except Exception:
                        pass
        return json.dumps({"ok": True})
    except Exception as exc:
        return json.dumps({"ok": False, "error": str(exc)})


# --------------------------------------------------------------------------- #
# On-demand extras
#
# Heavy packages with native code cannot be built on the device, so they are
# published as prebuilt Android wheels in GitHub Releases. The base APK stays
# small; users download an extra only if they need it.
# --------------------------------------------------------------------------- #

EXTRAS = {
    "pandas": {
        "title": "pandas",
        "version": "2.1.3",
        "summary": "Dataframes and data analysis (numpy is already bundled).",
        "requires": "numpy",
        "remove": ["pandas", "python-dateutil", "pytz", "tzdata", "six"],
        "abi": {
            "arm64-v8a": {
                "url": "https://github.com/abinashgogoi124421-cpu/pyforge/releases/download/extras-v1/pandas-arm64-v8a.zip",
                "sha256": "8f1752289399b893b182bed49ea0cca20340a89cba39a60b65a2132b2567ddad",
                "size": 11385561,
            },
            "x86_64": {
                "url": "https://github.com/abinashgogoi124421-cpu/pyforge/releases/download/extras-v1/pandas-x86_64.zip",
                "sha256": "b30dac2e0db5f2a58c68a626e1f90c7a49dfed86e86ed2b069611e456677d1be",
                "size": 12586266,
            },
        },
    },
}


def _extras_spec(name):
    spec = EXTRAS.get((name or "").strip().lower())
    if not spec:
        raise PipError("Unknown extra: %s" % name)
    return spec


def extras_json(target, abi):
    items = []
    for name, spec in EXTRAS.items():
        entry = spec["abi"].get(abi)
        dist = _find_dist_info(_safe_target(target), name)
        installed_version = ""
        if dist:
            installed_version = _read_metadata(os.path.join(dist, "METADATA")).get("version", "")
        items.append(
            {
                "name": name,
                "title": spec["title"],
                "version": spec["version"],
                "summary": spec["summary"],
                "requires": spec.get("requires", ""),
                "size": entry.get("size", 0) if entry else 0,
                "supported": entry is not None,
                "installed": bool(dist),
                "installedVersion": installed_version,
                "abi": abi,
            }
        )
    return json.dumps({"ok": True, "extras": items}, ensure_ascii=False)


def install_extras_json(name, target, cache, abi, bridge=None):
    log = []
    try:
        spec = _extras_spec(name)
        entry = spec["abi"].get(abi)
        if not entry:
            raise PipError("%s is not available for %s" % (spec["title"], abi or "this ABI"))

        requirement = spec.get("requires")
        if requirement and importlib_util.find_spec(requirement) is None:
            raise PipError("%s is required but not available" % requirement)

        target = _safe_target(target)
        os.makedirs(cache, exist_ok=True)
        archive = os.path.join(cache, "%s-%s.zip" % (name, abi))

        log.append("Downloading %s %s for %s" % (spec["title"], spec["version"], abi))
        _download(entry["url"], archive, entry["sha256"], bridge, spec["title"])
        log.append("Verified SHA-256")
        log.append("Unpacking into the private site-packages folder")
        _extract(archive, target)

        if not _find_dist_info(target, name):
            raise PipError("The archive did not contain %s" % spec["title"])
        try:
            os.remove(archive)
        except Exception:
            pass
        log.append("Installed %s %s" % (spec["title"], spec["version"]))
        return json.dumps({"ok": True, "installed": [name], "log": log}, ensure_ascii=False)
    except PipError as exc:
        return json.dumps({"ok": False, "error": str(exc), "log": log}, ensure_ascii=False)
    except Exception as exc:
        return json.dumps(
            {"ok": False, "error": "Unexpected error: %s" % exc, "log": log},
            ensure_ascii=False,
        )


def remove_extras_json(name, target):
    try:
        spec = _extras_spec(name)
        target = _safe_target(target)
        for package in spec.get("remove") or [name]:
            _uninstall_files(target, package)
        return json.dumps({"ok": True}, ensure_ascii=False)
    except Exception as exc:
        return json.dumps({"ok": False, "error": str(exc)}, ensure_ascii=False)


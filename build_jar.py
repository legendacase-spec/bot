#!/usr/bin/env python3
"""
Compiles the SortBot Fabric 1.16.5 mod into a ready-to-install .jar file.

Requirements:
  - Python 3.8+
  - JDK 16 or JDK 17 (required by Fabric Loom 0.10 / Gradle 7.3.3; output bytecode targets Java 8)
  - Internet access on first run to fetch Gradle 7.3.3 (if not installed) and Minecraft/Fabric deps.

Usage:
  python3 build_jar.py
  python3 build_jar.py --clean
"""

import argparse
import os
import platform
import re
import shutil
import ssl
import stat
import subprocess
import sys
import urllib.request
import zipfile
from pathlib import Path
from typing import Optional

DEFAULT_GRADLE_VERSION = "7.3.3"
PROJECT_DIR = Path(__file__).resolve().parent
LOCAL_GRADLE_DIR = PROJECT_DIR / ".gradle-local"
BUILD_LIBS_DIR = PROJECT_DIR / "build" / "libs"


def parse_java_major(java_exe: Path) -> int:
    try:
        proc = subprocess.run(
            [str(java_exe), "-version"],
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            check=False,
        )
    except OSError:
        return 0

    output = (proc.stderr or "") + "\n" + (proc.stdout or "")
    match = re.search(r'version\s+"(\d+)(?:\.(\d+))?', output)
    if not match:
        return 0
    first = int(match.group(1))
    if first == 1 and match.group(2):
        return int(match.group(2))
    return first


def is_valid_jdk(java_exe: Path) -> bool:
    javac_name = "javac.exe" if platform.system() == "Windows" else "javac"
    resolved = java_exe.resolve()
    return (resolved.parent / javac_name).is_file() or (java_exe.parent / javac_name).is_file()


def candidate_java_executables() -> list:
    exe_name = "java.exe" if platform.system() == "Windows" else "java"
    candidates = []

    java_home = os.environ.get("JAVA_HOME")
    if java_home:
        candidates.append(Path(java_home) / "bin" / exe_name)

    found = shutil.which("java")
    if found:
        candidates.append(Path(found))

    system = platform.system()
    roots = []
    if system == "Windows":
        for env_key in ("ProgramFiles", "ProgramFiles(x86)"):
            val = os.environ.get(env_key)
            if val:
                base = Path(val)
                for sub in ("Eclipse Adoptium", "Java", "Microsoft", "Zulu", "Amazon Corretto"):
                    roots.append(base / sub)
    elif system == "Darwin":
        roots.append(Path("/Library/Java/JavaVirtualMachines"))
    else:
        roots.extend([Path("/usr/lib/jvm"), Path("/opt/java")])

    for root in roots:
        if not root.is_dir():
            continue
        for child in root.iterdir():
            if system == "Darwin":
                candidates.append(child / "Contents" / "Home" / "bin" / exe_name)
            else:
                candidates.append(child / "bin" / exe_name)

    seen = set()
    unique = []
    for c in candidates:
        if c.is_file():
            key = str(c.resolve())
            if key not in seen:
                seen.add(key)
                unique.append(c)
    return unique


def find_compatible_jdk() -> Path:
    candidates = candidate_java_executables()
    if not candidates:
        print(
            "[ERROR] Java JDK was not found on PATH, JAVA_HOME, or standard install folders.\n"
            "Install Eclipse Temurin JDK 17 (https://adoptium.net/) and re-run this script.",
            file=sys.stderr,
        )
        sys.exit(1)

    found_info = []
    for c in candidates:
        major = parse_java_major(c)
        has_javac = is_valid_jdk(c)
        found_info.append((c, major, has_javac))
        if has_javac and major in (16, 17):
            return c

    print("[ERROR] No compatible JDK (Java 16 or 17) found for Gradle 7.3.3 / Fabric Loom 0.10.", file=sys.stderr)
    print("Note: The compiled mod JAR still targets Java 8 bytecode for Minecraft 1.16.5.", file=sys.stderr)
    print("Detected Java installs:", file=sys.stderr)
    for c, major, has_javac in found_info:
        kind = "JDK" if has_javac else "JRE (missing javac)"
        print(f"  - Java {major or 'unknown'} ({kind}): {c}", file=sys.stderr)
    print("Install Eclipse Temurin JDK 17 (https://adoptium.net/) and set JAVA_HOME to it.", file=sys.stderr)
    sys.exit(1)


def download_file(url: str, dest: Path) -> None:
    try:
        urllib.request.urlretrieve(url, str(dest))
        return
    except Exception as first_exc:
        if "CERTIFICATE_VERIFY_FAILED" in str(first_exc):
            print("[WARN] System SSL certificates failed; retrying download with fallback context...")
            try:
                ctx = ssl._create_unverified_context()
                with urllib.request.urlopen(url, context=ctx) as resp, open(dest, "wb") as out:
                    shutil.copyfileobj(resp, out)
                return
            except Exception as second_exc:
                first_exc = second_exc

        curl = shutil.which("curl")
        if curl:
            proc = subprocess.run([curl, "-fL", "-o", str(dest), url], check=False)
            if proc.returncode == 0 and dest.is_file() and dest.stat().st_size > 0:
                return

        if dest.exists():
            dest.unlink()
        print(f"[ERROR] Failed to download {url}: {first_exc}", file=sys.stderr)
        sys.exit(1)


def download_gradle(version: str) -> Path:
    gradle_folder = LOCAL_GRADLE_DIR / f"gradle-{version}"
    bin_name = "gradle.bat" if platform.system() == "Windows" else "gradle"
    gradle_bin = gradle_folder / "bin" / bin_name
    if gradle_bin.is_file():
        return gradle_bin

    LOCAL_GRADLE_DIR.mkdir(parents=True, exist_ok=True)
    zip_path = LOCAL_GRADLE_DIR / f"gradle-{version}-bin.zip"
    url = f"https://services.gradle.org/distributions/gradle-{version}-bin.zip"

    print(f"[INFO] Downloading Gradle {version} from {url} ...")
    download_file(url, zip_path)

    print(f"[INFO] Extracting Gradle {version} into {LOCAL_GRADLE_DIR} ...")
    try:
        with zipfile.ZipFile(zip_path, "r") as zf:
            zf.extractall(LOCAL_GRADLE_DIR)
    except zipfile.BadZipFile:
        zip_path.unlink(missing_ok=True)
        print("[ERROR] Downloaded Gradle archive is corrupted. Re-run to retry.", file=sys.stderr)
        sys.exit(1)
    zip_path.unlink(missing_ok=True)

    if platform.system() != "Windows":
        mode = gradle_bin.stat().st_mode
        gradle_bin.chmod(mode | stat.S_IXUSR | stat.S_IXGRP | stat.S_IXOTH)

    return gradle_bin


def resolve_gradle_command(gradle_version: str) -> Path:
    is_windows = platform.system() == "Windows"
    gradlew = PROJECT_DIR / ("gradlew.bat" if is_windows else "gradlew")
    if gradlew.is_file():
        return gradlew

    system_gradle = shutil.which("gradle")
    if system_gradle:
        proc = subprocess.run(
            [system_gradle, "--version"],
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            check=False,
        )
        match = re.search(r"Gradle\s+(\d+)\.", proc.stdout or "")
        if match and int(match.group(1)) == 7:
            return Path(system_gradle)
        print("[INFO] System Gradle is not 7.x; downloading local Gradle 7.3.3 for Fabric Loom 0.10.")

    return download_gradle(gradle_version)


def find_compiled_jar() -> Path:
    if not BUILD_LIBS_DIR.is_dir():
        print(f"[ERROR] Expected output directory not found: {BUILD_LIBS_DIR}", file=sys.stderr)
        sys.exit(1)

    candidates = [
        p for p in BUILD_LIBS_DIR.glob("*.jar")
        if not p.name.endswith("-sources.jar") and not p.name.endswith("-dev.jar")
    ]
    if not candidates:
        print(f"[ERROR] No compiled mod JAR found in {BUILD_LIBS_DIR}", file=sys.stderr)
        sys.exit(1)
    candidates.sort(key=lambda p: p.stat().st_mtime, reverse=True)
    return candidates[0]


def main() -> None:
    parser = argparse.ArgumentParser(description="Build the SortBot 1.16.5 Fabric mod JAR.")
    parser.add_argument("--clean", action="store_true", help="Run clean before building.")
    parser.add_argument(
        "--gradle-version",
        default=DEFAULT_GRADLE_VERSION,
        help=f"Gradle version to download if missing (default: {DEFAULT_GRADLE_VERSION}).",
    )
    args = parser.parse_args()

    if not (PROJECT_DIR / "build.gradle").is_file():
        print(
            f"[ERROR] build.gradle was not found next to build_jar.py ({PROJECT_DIR}).\n"
            "Make sure you extracted the entire sortbot-mod.zip archive and run build_jar.py from inside sortbot-mod/.",
            file=sys.stderr,
        )
        sys.exit(1)

    java_exe = find_compatible_jdk()
    resolved_java = java_exe.resolve()
    java_home = resolved_java.parent.parent
    major = parse_java_major(resolved_java)
    print(f"[INFO] Using JDK {major} at {java_home}")

    gradle_cmd = resolve_gradle_command(args.gradle_version)
    print(f"[INFO] Using Gradle: {gradle_cmd}")

    tasks = ["clean", "build"] if args.clean else ["build"]
    if platform.system() == "Windows":
        cmd = ["cmd.exe", "/c", str(gradle_cmd)] + tasks + ["--no-daemon"]
    else:
        cmd = [str(gradle_cmd)] + tasks + ["--no-daemon"]

    env = os.environ.copy()
    env["JAVA_HOME"] = str(java_home)
    env["PATH"] = str(java_home / "bin") + os.pathsep + env.get("PATH", "")

    print(f"[INFO] Running: {' '.join(cmd)}")
    result = subprocess.run(cmd, cwd=str(PROJECT_DIR), env=env, check=False)
    if result.returncode != 0:
        print(f"[ERROR] Build failed with exit code {result.returncode}.", file=sys.stderr)
        sys.exit(result.returncode)

    built_jar = find_compiled_jar()
    output_jar = PROJECT_DIR / built_jar.name
    shutil.copy2(built_jar, output_jar)
    size_kb = output_jar.stat().st_size / 1024.0
    print(f"\n[SUCCESS] Built mod JAR: {output_jar} ({size_kb:.1f} KB)")
    print("Drop this JAR into your Minecraft 1.16.5 mods/ folder alongside Fabric API 0.42.0+1.16.")


if __name__ == "__main__":
    main()

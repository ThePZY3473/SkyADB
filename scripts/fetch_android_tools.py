#!/usr/bin/env python3
"""按锁文件下载、校验并整理 Termux android-tools 为可打包的 jniLibs。

输出目录结构：
  <out>/jniLibs/<abi>/libskyadb_adb.so
  <out>/jniLibs/<abi>/libskyadb_fastboot.so
  <out>/jniLibs/<abi>/libskyadb_dep_*.so
  <out>/manifest.json
另外把 android-tools 的 LICENSE 写入 <notice-dir>/external-tools/LICENSE.txt。

所有非系统依赖库都会被重命名并改写 NEEDED/SONAME，因此可以放进 APK 的
lib/<abi>/ 目录（Android 10+ 只允许从只读的 nativeLibraryDir 执行文件）。
"""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import os
import re
import shutil
import subprocess
import sys
import tarfile
import tempfile
import time
import urllib.request

MIRRORS = [
    "https://packages.termux.dev/apt/termux-main/",
    "https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main/",
]
ARCH_TO_ABI = {
    "aarch64": "arm64-v8a",
    "arm": "armeabi-v7a",
    "x86_64": "x86_64",
    "i686": "x86",
}
ABI_TO_ARCH = {abi: arch for arch, abi in ARCH_TO_ABI.items()}
SYSTEM_LIBS = {
    "libc.so",
    "libm.so",
    "libdl.so",
    "liblog.so",
    "libandroid.so",
    "libstdc++.so",
    "libz.so",
    "libutils.so",
    "libcutils.so",
    "libbase.so",
    "libhardware.so",
}


def sha256_file(path: str) -> str:
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def download_verified(entry: dict, cache_dir: str, mirror_base: str | None) -> str:
    os.makedirs(cache_dir, exist_ok=True)
    cache_name = f"{entry['sha256']}_{os.path.basename(entry['filename'])}"
    cached = os.path.join(cache_dir, cache_name)
    if os.path.exists(cached) and sha256_file(cached) == entry["sha256"]:
        return cached
    bases = [mirror_base.rstrip("/") + "/"] if mirror_base else MIRRORS
    errors: list[str] = []
    for base in bases:
        url = base + entry["filename"]
        for attempt in range(2):
            tmp = cached + ".part"
            try:
                request = urllib.request.Request(url, headers={"User-Agent": "SkyADB-build/1.0"})
                with urllib.request.urlopen(request, timeout=120) as response, open(tmp, "wb") as output:
                    shutil.copyfileobj(response, output)
                actual = sha256_file(tmp)
                if actual != entry["sha256"]:
                    raise ValueError(f"SHA-256 不匹配：期望 {entry['sha256']}，实际 {actual}")
                os.replace(tmp, cached)
                return cached
            except Exception as error:  # noqa: BLE001
                errors.append(f"{url}（第 {attempt + 1} 次）：{error}")
                if os.path.exists(tmp):
                    os.remove(tmp)
                time.sleep(1)
    raise SystemExit("下载失败：\n" + "\n".join(errors))


def read_deb_data(deb_path: str) -> bytes:
    with open(deb_path, "rb") as handle:
        data = handle.read()
    if data[:8] != b"!<arch>\n":
        raise SystemExit(f"不是合法的 deb 文件：{deb_path}")
    pos = 8
    while pos + 60 <= len(data):
        header = data[pos : pos + 60]
        pos += 60
        name = header[:16].decode("ascii", errors="replace").strip().rstrip("/")
        size_text = header[48:58].decode("ascii", errors="replace").strip()
        if not size_text:
            break
        size = int(size_text)
        payload = data[pos : pos + size]
        pos += size + (size & 1)
        if name.startswith("data.tar"):
            return payload
    raise SystemExit(f"deb 中找不到 data.tar：{deb_path}")


def unpack_deb(deb_path: str, target_dir: str) -> None:
    payload = read_deb_data(deb_path)
    os.makedirs(target_dir, exist_ok=True)
    with tarfile.open(fileobj=io.BytesIO(payload), mode="r:*") as archive:
        safe_members = []
        for member in archive.getmembers():
            normalized = os.path.normpath(member.name)
            if normalized.startswith("..") or os.path.isabs(normalized):
                continue
            if not normalized.startswith("data/data/com.termux/files/usr/"):
                continue
            safe_members.append(member)
        for member in safe_members:
            archive.extract(member, target_dir, filter="tar")


def run_patchelf(patchelf: str, *args: str) -> str:
    completed = subprocess.run(
        [patchelf, *args], check=False, capture_output=True, text=True
    )
    if completed.returncode != 0:
        raise SystemExit(f"patchelf 失败（{' '.join(args)}）：{completed.stderr.strip()}")
    return completed.stdout


def needed_libs(patchelf: str, path: str) -> list[str]:
    output = run_patchelf(patchelf, "--print-needed", path)
    return [line.strip() for line in output.splitlines() if line.strip()]


def sanitized_lib_name(original: str) -> str:
    return "libskyadb_dep_" + re.sub(r"[^A-Za-z0-9]", "_", original) + ".so"


def collect_libraries(data_dir: str) -> dict[str, str]:
    """收集 deb 中的所有 lib/*.so* 文件，按 soname 别名建立映射（解引用软链接）。"""
    aliases: dict[str, str] = {}
    lib_dir = os.path.join(data_dir, "data/data/com.termux/files/usr/lib")
    if not os.path.isdir(lib_dir):
        return aliases
    entries: list[tuple[int, str, str]] = []
    for name in os.listdir(lib_dir):
        if ".so" not in name:
            continue
        full = os.path.join(lib_dir, name)
        try:
            real = os.path.realpath(full)
        except OSError:
            continue
        if not os.path.isfile(real):
            continue
        # 优先保留实际文件（非软链接）对应的名字，避免别名被覆盖。
        entries.append((0 if os.path.islink(full) else 1, name, full))
    for _, name, full in sorted(entries):
        try:
            with open(full, "rb") as handle:
                magic = handle.read(4)
        except OSError:
            continue
        if magic != b"\x7fELF":
            continue
        aliases.setdefault(name, os.path.realpath(full))
    return aliases


def build_abi(lock: dict, abi: str, out_dir: str, cache_dir: str, patchelf: str, mirror: str | None, notice_dir: str | None) -> dict:
    arch = ABI_TO_ARCH[abi]
    entries = lock["arches"][arch]["packages"]
    jni_dir = os.path.join(out_dir, "jniLibs", abi)
    temp_root = tempfile.mkdtemp(prefix=f"skyadb-tools-{abi}-")
    try:
        data_dir = os.path.join(temp_root, "root")
        license_text = None
        for entry in entries:
            deb = download_verified(entry, cache_dir, mirror)
            unpack_deb(deb, data_dir)
            if entry["package"] == "android-tools":
                license_file = os.path.join(data_dir, "data/data/com.termux/files/usr/share/doc/android-tools/LICENSE")
                if os.path.isfile(license_file):
                    with open(license_file, "r", encoding="utf-8", errors="replace") as handle:
                        license_text = handle.read()
        prefix = os.path.join(data_dir, "data/data/com.termux/files/usr")
        adb_src = os.path.join(prefix, "bin", "adb")
        fastboot_src = os.path.join(prefix, "bin", "fastboot")
        for binary in (adb_src, fastboot_src):
            if not os.path.isfile(binary):
                raise SystemExit(f"android-tools 包中缺少 {os.path.basename(binary)}")

        aliases = collect_libraries(data_dir)
        if not aliases:
            raise SystemExit("未在依赖包中找到任何动态库")

        # 从 adb/fastboot 出发计算可达的非系统依赖闭包。
        reachable: list[str] = []
        seen: set[str] = set()
        queue: list[str] = []

        def enqueue_needed(path: str) -> None:
            for lib in needed_libs(patchelf, path):
                if lib in SYSTEM_LIBS or lib not in aliases or lib in seen:
                    continue
                seen.add(lib)
                queue.append(lib)

        enqueue_needed(adb_src)
        enqueue_needed(fastboot_src)
        while queue:
            lib = queue.pop(0)
            reachable.append(lib)
            enqueue_needed(aliases[lib])
        rename_map = {lib: sanitized_lib_name(lib) for lib in reachable}

        if os.path.isdir(jni_dir):
            shutil.rmtree(jni_dir)
        os.makedirs(jni_dir, exist_ok=True)

        def rewrite(path: str, output_name: str, is_library: bool) -> None:
            work = os.path.join(temp_root, output_name)
            shutil.copyfile(path, work)
            os.chmod(work, 0o755)
            for lib in needed_libs(patchelf, work):
                replacement = rename_map.get(lib)
                if replacement:
                    run_patchelf(patchelf, "--replace-needed", lib, replacement, work)
            if is_library:
                run_patchelf(patchelf, "--set-soname", output_name, work)
            run_patchelf(patchelf, "--set-rpath", "$ORIGIN", work)
            shutil.copyfile(work, os.path.join(jni_dir, output_name))
            os.chmod(os.path.join(jni_dir, output_name), 0o755)

        rewrite(adb_src, "libskyadb_adb.so", False)
        rewrite(fastboot_src, "libskyadb_fastboot.so", False)
        for lib in reachable:
            rewrite(aliases[lib], rename_map[lib], True)

        # 记录并校验所有依赖均已改名、系统库依赖保留。
        files = sorted(os.listdir(jni_dir))
        for name in files:
            if not name.endswith(".so"):
                raise SystemExit(f"输出文件名不符合 jniLibs 约定：{name}")
            for lib in needed_libs(patchelf, os.path.join(jni_dir, name)):
                if not (lib in SYSTEM_LIBS and lib not in rename_map.values()) and lib not in files:
                    raise SystemExit(f"{name} 仍依赖未打包的库：{lib}")

        if notice_dir and license_text:
            notice_target = os.path.join(notice_dir, "external-tools")
            os.makedirs(notice_target, exist_ok=True)
            with open(os.path.join(notice_target, "LICENSE.txt"), "w", encoding="utf-8") as handle:
                handle.write(license_text)

        return {
            "abi": abi,
            "arch": arch,
            "toolVersion": lock["version"],
            "files": files,
            "totalBytes": sum(os.path.getsize(os.path.join(jni_dir, name)) for name in files),
        }
    finally:
        shutil.rmtree(temp_root, ignore_errors=True)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--lock", required=True)
    parser.add_argument("--abi", required=True, choices=["all", *ABI_TO_ARCH.keys()])
    parser.add_argument("--out", required=True)
    parser.add_argument("--cache", required=True)
    parser.add_argument("--patchelf", default=os.environ.get("PATCHELF", "patchelf"))
    parser.add_argument("--mirror", default=None)
    parser.add_argument("--notice-dir", default=None)
    args = parser.parse_args()

    with open(args.lock, "r", encoding="utf-8") as handle:
        lock = json.load(handle)
    for abi in (ABI_TO_ARCH if args.abi == "all" else [args.abi]):
        if ABI_TO_ARCH[abi] not in lock["arches"]:
            raise SystemExit(f"锁文件不支持 ABI：{abi}")

    abis = list(ABI_TO_ARCH.keys()) if args.abi == "all" else [args.abi]
    results = [build_abi(lock, abi, args.out, args.cache, args.patchelf, args.mirror, args.notice_dir) for abi in abis]
    manifest_path = os.path.join(args.out, "manifest.json")
    manifest = {
        "schema": 1,
        "tool": lock["tool"],
        "version": lock["version"],
        "source": lock["source"],
        "abis": {item["abi"]: item for item in results},
    }
    os.makedirs(args.out, exist_ok=True)
    with open(manifest_path, "w", encoding="utf-8") as handle:
        json.dump(manifest, handle, ensure_ascii=False, indent=2)
        handle.write("\n")
    for item in results:
        print(f"{item['abi']}: {len(item['files'])} 个文件，{item['totalBytes'] / 1024 / 1024:.1f} MB")


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""生成 android-tools 的依赖锁文件。

从 Termux 软件源索引解析 android-tools 及其全部依赖，固定每个 .deb 的
下载路径与 SHA-256，供 fetch_android_tools.py 在构建时离线校验后解包。
仅维护者在升级内置 adb/fastboot 版本时手动运行本脚本。
"""
from __future__ import annotations

import argparse
import gzip
import json
import re
import urllib.parse
import urllib.request

DEFAULT_BASE = "https://packages.termux.dev/apt/termux-main/"
ARCH_TO_ABI = {
    "aarch64": "arm64-v8a",
    "arm": "armeabi-v7a",
    "x86_64": "x86_64",
    "i686": "x86",
}


def fetch(url: str) -> bytes:
    last_error: Exception | None = None
    for _ in range(3):
        try:
            with urllib.request.urlopen(url, timeout=60) as response:
                return response.read()
        except Exception as error:  # noqa: BLE001
            last_error = error
    raise SystemExit(f"下载失败：{url}：{last_error}")


def parse_packages(raw: bytes) -> dict[str, dict[str, str]]:
    text = gzip.decompress(raw).decode("utf-8", errors="replace")
    packages: dict[str, dict[str, str]] = {}
    for block in text.split("\n\n"):
        fields = dict(re.findall(r"^([A-Za-z0-9-]+): (.+)$", block, re.M))
        name = fields.get("Package")
        if name:
            packages[name] = fields
    return packages


def dependency_names(fields: dict[str, str]) -> list[str]:
    names: list[str] = []
    for key in ("Pre-Depends", "Depends"):
        for item in fields.get(key, "").split(","):
            item = item.strip()
            if not item:
                continue
            name = re.split(r"[\s(:]", item, maxsplit=1)[0]
            if name:
                names.append(name)
    return names


def resolve_closure(packages: dict[str, dict[str, str]]) -> list[str]:
    if "android-tools" not in packages:
        raise SystemExit("软件源索引中找不到 android-tools")
    seen: set[str] = set()
    ordered: list[str] = []

    def visit(name: str) -> None:
        if name in seen:
            return
        seen.add(name)
        fields = packages.get(name)
        if fields is None:
            raise SystemExit(f"缺少依赖包信息：{name}")
        ordered.append(name)
        for dependency in dependency_names(fields):
            visit(dependency)

    visit("android-tools")
    return ordered


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base", default=DEFAULT_BASE)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    base = args.base.rstrip("/") + "/"

    arches: dict[str, dict[str, object]] = {}
    tool_version = ""
    for arch, abi in ARCH_TO_ABI.items():
        index_url = f"{base}dists/stable/main/binary-{arch}/Packages.gz"
        print(f"读取索引：{index_url}")
        packages = parse_packages(fetch(index_url))
        closure = resolve_closure(packages)
        entries = []
        for name in closure:
            fields = packages[name]
            entries.append(
                {
                    "package": name,
                    "version": fields["Version"],
                    "filename": fields["Filename"],
                    "size": int(fields["Size"]),
                    "sha256": fields["SHA256"],
                }
            )
            if name == "android-tools":
                tool_version = fields["Version"]
        arches[arch] = {"abi": abi, "packages": entries}
        print(f"  {arch} -> {abi}：{len(entries)} 个包")

    lock = {
        "schema": 1,
        "tool": "android-tools",
        "version": tool_version,
        "source": args.base,
        "sourceDescription": "Termux android-tools 预编译包（AOSP platform-tools，bionic 可执行文件与依赖库）",
        "license": "Apache-2.0（android-tools 二进制内附带 LICENSE）",
        "arches": arches,
    }
    with open(args.output, "w", encoding="utf-8") as handle:
        json.dump(lock, handle, ensure_ascii=False, indent=2)
        handle.write("\n")
    print(f"已写入 {args.output}（android-tools {tool_version}）")


if __name__ == "__main__":
    main()

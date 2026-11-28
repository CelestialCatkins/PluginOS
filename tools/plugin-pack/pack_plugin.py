#!/usr/bin/env python3
"""PluginOS 插件打包与哈希签名工具（开发者文档 §2 tools/plugin-pack）。

规范化签名算法（与宿主 SignatureVerifier.kt 严格一致）：
1. 收集包内全部文件（排除 signature.sha256），按相对路径字典序排序；
2. 依次向 SHA-256 写入：UTF-8(相对路径) + 0x00 + 文件字节 + 0x00；
3. signature.sha256 = 最终摘要的小写十六进制。

用法：
    python3 pack_plugin.py <插件目录> [-o 输出.zip]
"""
import argparse
import hashlib
import sys
import zipfile
from pathlib import Path

SIGNATURE_FILE = "signature.sha256"


def collect_files(root: Path):
    files = [
        p for p in root.rglob("*")
        if p.is_file() and p.name != SIGNATURE_FILE
    ]
    return sorted(files, key=lambda p: p.relative_to(root).as_posix())


def compute_digest(root: Path) -> str:
    digest = hashlib.sha256()
    for f in collect_files(root):
        digest.update(f.relative_to(root).as_posix().encode("utf-8"))
        digest.update(b"\x00")
        digest.update(f.read_bytes())
        digest.update(b"\x00")
    return digest.hexdigest()


def main():
    parser = argparse.ArgumentParser(description="PluginOS 插件打包与签名")
    parser.add_argument("plugin_dir", help="插件目录（含 manifest.json / plugin.wasm）")
    parser.add_argument("-o", "--output", help="输出 zip 路径", default=None)
    args = parser.parse_args()

    root = Path(args.plugin_dir).resolve()
    if not (root / "manifest.json").exists():
        sys.exit("错误：目录中缺少 manifest.json")

    digest = compute_digest(root)
    (root / SIGNATURE_FILE).write_text(digest + "\n", encoding="utf-8")
    print(f"签名哈希：{digest}")

    out = Path(args.output) if args.output else root.with_suffix(".zip")
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as zf:
        for f in sorted(root.rglob("*")):
            if f.is_file():
                zf.write(f, f.relative_to(root).as_posix())
    print(f"已打包：{out}")


if __name__ == "__main__":
    main()

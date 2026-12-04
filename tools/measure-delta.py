#!/usr/bin/env python3
"""How much would the phone download going from each APK to the next?

    python3 tools/measure-delta.py old.apk new.apk [newer.apk ...]

Chunks each APK the way `teleport` does and counts the bytes of chunks the one before didn't have.
"""
import sys
import time
from importlib.machinery import SourceFileLoader
from pathlib import Path

teleport = SourceFileLoader("teleport", str(Path(__file__).resolve().parent.parent / "cli" / "teleport")).load_module()

have = None
for path in sys.argv[1:]:
    start = time.time()
    chunks, _, size = teleport.chunk_file(path)
    took = time.time() - start
    line = f"{Path(path).name}: {size / 1e6:.1f} MB, {len(chunks)} chunks, chunked in {took:.1f} s"
    if have is not None:
        missing = sum(length for sha, length in chunks if sha not in have)
        line += f"; download {missing / 1e6:.1f} MB ({100 * missing / size:.0f}%)"
    print(line, flush=True)
    have = {sha for sha, _ in chunks}

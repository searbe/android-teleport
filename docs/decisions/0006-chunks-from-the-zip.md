---
kind: decision
---

# 0006. Chunks follow the APK's zip entries and are fetched as byte ranges

- Amends: [0004](0004-chunked-delta-transfer.md)

## Context

0004 chose a FastCDC-style rolling hash, with the relay storing chunks by hash. Two things changed.
The CLI is Python with the standard library only, where a rolling hash over 300 MB takes minutes.
And the server is now on the dev machine, next to the APK ([0005](0005-tailscale-and-polling.md)).

## Decision

- **Chunk boundaries come from the zip.** An APK is a zip, and an unchanged entry is byte-identical
  wherever it lands in the file. The CLI reads the entry table and cuts:
  - **A large entry's data** (64 KB or more) is its own run of chunks, cut every 4 MB (1 MB since pause and resume, so a paused download loses
    little). Its header
    stays outside, because the alignment padding in the header changes when the entry moves.
  - **Small entries** are grouped into runs. A run ends where the entry name's checksum says so, or
    at 1 MB, so adding a file moves only the boundaries next to it.
  - **Everything after the last entry** (the signing block and the entry table) is the last chunks.
    It always changes.
- **Each chunk is still named by its SHA-256,** and the manifest is still the ordered list of
  `(sha256, length)` with the whole-file hash.
- **The server keeps whole APKs, not a chunk store.** The phone knows every chunk's offset from the
  manifest and fetches the missing ones as HTTP byte ranges of the APK, joining neighbours into one
  request.
- **The phone still never chunks.** It keeps the last 2 APKs and manifests per app, as in 0004.
- **The server keeps the last 3 builds per app** (5 since the phone can go back to older builds).

## Consequences

- Chunking a 300 MB APK is one hashing pass.
- A file that isn't a zip is sent as fixed 4 MB chunks, which is a full download whenever anything
  moves.
- A compressed entry that changes at all is re-sent whole. That is true of any chunking: compressed
  data changes throughout.
- Measured on real builds on 4 Dec 2026: 11-23% of a 352 MB Unity APK per build, 38-53% of a 121 MB
  app whose dex files change every build ([v1](../plans/v1.md), P-07).

## Alternatives considered

- **FastCDC in pure Python:** too slow. A compiled helper would break "standard library only".
- **A chunk store by hash on the server:** it saves disk when builds share chunks, but doubles it for
  the newest build and needs garbage collection.

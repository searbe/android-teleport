---
kind: decision
---

# 0004. Delta transfer by content-defined chunking

Decided 21 Oct 2026. Amended by [0006](0006-chunks-from-the-zip.md): how chunks are cut and stored.

## Context

Debug APKs are about 300 MB. An APK is a zip, and between agent iterations usually only some entries
change (`classes*.dex`, say). Native libraries, assets and resources are byte-identical, but stored
at shifted offsets.

## Decision

Only transfer the parts of the APK that changed since the build the phone already has.

- **Content-defined chunking** (a FastCDC-style rolling hash; minimum 256 KB, average 1 MB, maximum
  4 MB). Chunk boundaries are picked from the content itself, so an insertion early in the file
  changes only the chunks around it, not every chunk after it. Each chunk is named by its SHA-256.
- **A manifest per build:** the ordered list of `(sha256, length)`, plus the whole-file SHA-256 and
  size. About 300 chunks at about 40 bytes each is roughly 12 KB.
- **Only the CLI chunks.** The relay stores chunks by hash, deduplicated across builds. The phone
  never runs the chunking algorithm: it keeps the previous APK files for each package and their
  manifests, so it knows the offset of every chunk it already holds. The delta is the chunks in the
  new manifest that aren't in its local index.
- **Upload is delta too.** It matters on home upload bandwidth.
- **Assembly:** write chunks in manifest order, copying local ones from the old APK and fetching the
  rest (in batches, or one at a time). Verify each chunk hash, then the whole-file SHA-256.
- **Fallback:** with no previous build locally, or on any verification failure, download every
  chunk, which is the full APK. A corrupted build can never reach the installer.
- **Phone storage:** keep the last 2 APKs and manifests per package (about 600 MB for a 300 MB app).

## Consequences

- The saving is unknown until measured on real consecutive builds. The guess is 5-30 MB per typical
  iteration.
- Building debug APKs for `arm64-v8a` only (the Pixel) helps further: it can shrink a 300 MB debug
  APK dramatically if it bundles native libraries for every ABI.
- Chunk and whole-file hashes make the source of a chunk irrelevant for integrity.

## Alternatives considered

None recorded.

# PDF OCR and full-text search

**Objective:** uploaded PDFs become searchable by their text.
**Problem:** `files.content` is only filled for `.txt`/`.md`.
**Scope:** api-keep code, tests, migration, Dockerfile. No commits, no Pi changes.
**Constraints:** one OCR process at a time; Pi must keep 1 GB free; upload must not wait for OCR.
**Route:** delegated direct (one writer, 2+ non-trivial files).

## Tasks
- [x] T1 Migration: `content` MEDIUMTEXT, OCR status, FULLTEXT index
- [x] T2 Background OCR with LiteParse, resumes pending files after restart
- [x] T3 Search content with FULLTEXT
- [ ] T4 Docker image with LiteParse 2.26.0 and OCRia-nano, same runtime uid

## Acceptance
Uploading a PDF returns immediately; its text is later found by search. Failures mark the file failed, never break the upload.

## Checks
`./gradlew test` and checkstyle. Docker image build (needs Docker).

## Out of scope
Backfill of existing PDFs, images, vectors, compose memory limit (deploy step).

## Evidence (2026-12-28, uncommitted)
- `./gradlew test checkstyleMain checkstyleTest`: successful, 153 tests passed.
- `./gradlew processAot compileAotJava`: successful. `nativeCompile` not run.
- `LiteParseReader` read a generated A4 PDF with local `lit` 2.22.0 (not 2.26.0).
- T2 verified with mocks (no database).
- T1 and T3: migration files and FULLTEXT queries run on MySQL 8.0 and latest (mysql client, not through Liquibase or Hibernate).
- T4: runtime stages built on x64; lit 2.26.0 parsed a PDF as uid 65532. Native and arm64 build not run.

## Next step
Build the arm64 image in CI, then add the compose memory limit on the Pi.

# Changelog

All notable changes to this standalone fork of PigeonPod will be documented in this file.

## [1.31.1] - 2026-12-27

### Fixed
- **YouTube `@handle` Channel Resolution (`backend/src/main/java/top/asimov/pigeon/helper/YoutubeHelper.java`)**:
  - Replaced `search.list` (`query=<handle>`, `type=channel`, `maxResults=1`) with exact `channels.list` `forHandle` lookups (`forHandle=@<handle>`), fixing false matches to unrelated channels (such as empty auto-generated Topic channels returning `404 playlistNotFound`).
  - Consolidated `channels.list` execution logic into a shared helper (`fetchYoutubeChannelByRequest`) and improved `getHandleFromUrl` to strip `/path`, `?query`, `#fragment` suffixes and decode percent-encoded handles.
  - Reduced YouTube Data API quota cost per `@handle` lookup from `101` units (`search.list` + `channels.list`) to `1` unit (`channels.list`).

### Tests
- Added `backend/src/test/java/top/asimov/pigeon/helper/YoutubeHelperTest.java` verifying `forHandle` query parameter serialization, URL suffix stripping, `/channel/UC...` handling, and invalid empty handle rejection.

## [1.31.0] - 2026-10-09
- Upstream baseline release (`aizhimou/pigeon-pod` `1.31.0`). See `dev-docs/release-notes/v1.31.0_2026-10-09.md`.

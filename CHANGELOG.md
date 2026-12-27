# Changelog

All notable changes to this standalone fork of PigeonPod will be documented in this file.

## [1.32.1] - 2026-12-27

### Added & Improved
- **SPA Cache-Control Fix (`StaticCacheControlFilter.java`)**:
  - Added `no-store, no-cache, must-revalidate` headers for `/`, `/index.html`, and SPA routes so browsers never serve stale cached `index.html` after upgrades, while marking hashed `/assets/**` as `immutable`.
- **Repository Rename (`tbdavid2019/888-pigeon-pod`)**:
  - Updated all repository, GitHub release check, and GHCR image references (`ghcr.io/tbdavid2019/888-pigeon-pod:latest`) to match the renamed repository.
- **Traditional Chinese UI (`frontend/src/locales/zh-TW.json`, `i18n.js`, `Header.jsx`)**:
  - Added full `zh-TW` (`繁體中文`) locale alongside `en.json` and `zh.json` updates for all `v1.32.0` features and automatic browser `zh-TW`/`zh-Hant` detection.
- **Node.js 24 (`Dockerfile`)**:
  - Upgraded `frontend-build` base image from `node:22` to `node:24`.
- **Standalone Image & Repo Branding (`README*.md`, `.github/FUNDING.yml`, `EditFeedModal.jsx`, `ShareEpisode`, `SharePageHtmlService.java`, `dev-docs/wiki-drafts/`)**:
  - Replaced `ghcr.io/aizhimou/pigeon-pod:latest`, upstream issue/release/clone URLs, and `pigeonpod.cloud` branding with `ghcr.io/tbdavid2019/888-pigeon-pod:latest` and `tbdavid2019/888-pigeon-pod` across all localized READMEs and UI links while retaining upstream attribution.
  - Added `README-ZH-TW.md`.
- **Passkey UI Visibility (`LoginForm.jsx`, `Setting/index.jsx`)**:
  - Always display the Passkey sign-in button on `/login` (showing an HTTPS/localhost hint in non-secure contexts) and highlight the Passkey management row with status badge and setup hint in Account Settings.

## [1.32.0] - 2026-12-27

### Added
- **Public RSS Links (`RssController`, `FeedService`, `SubscribeModal.jsx`)**:
  - Added global (`publicRssEnabled`) and per-feed (`publicLinkEnabled`, `unifiedFeedPublic`) controls so RSS feeds can be accessed cleanly without `?apikey=`.
  - Replaced plain clipboard copy with a unified `SubscribeModal` offering one-click Public Link, Private Link, and Pocket Casts follow link, plus an `Include API Key` toggle in OPML export.
- **Passkey (WebAuthn) Login (`PasskeyService`, `UserPasskey`, `webauthn.js`, `LoginForm.jsx`, `Setting/index.jsx`)**:
  - Added `webauthn4j-core` registration/authentication flows with `user_passkey` persistence, one-click Passkey sign-in, and device Passkey management in Settings.
- **Podcast Description Footer (`RssService`, `SystemConfig`, `Setting/index.jsx`)**:
  - Added editable global footer text (e.g., `david888.com PigeonPod Host 提供`) with independent toggles to append to channel/playlist/unified feed descriptions and/or episode descriptions.
- **`yt-dlp` Auto-Update Check & Schedule (`YtDlpRuntimeService`, `YtDlpUpdateScheduler`, `Setting/index.jsx`)**:
  - Added PyPI latest version checks (`stable` / `nightly`), scheduled auto-update execution, and an interval slider (`6h-168h`) in Settings.
- **Experimental Pocket Casts Integration (`PocketCastsService`, `PocketCastsController`, `PocketCasts/index.jsx`)**:
  - Implemented Pocket Casts API client mirroring `madisonrickert/pocketcasts-api` (session JWT only, no plaintext password storage) with subscriptions, episodes (`in_progress`/`starred`/`new_releases`/`history`), star/played sync, discovery/search, stats, and one-click `pocketcasts.com/follow/...` feed pushing.
- **Standalone Maintenance & Attribution (`README.md`, `README-ZH.md`, `Header.jsx`, `VersionUpdateAlert.jsx`, `backend/pom.xml`)**:
  - Credited upstream `aizhimou/pigeon-pod` and configured repository links & update alerts for standalone maintenance at `tbdavid2019/888-pigeon-pod`.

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

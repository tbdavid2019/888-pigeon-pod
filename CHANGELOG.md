# Changelog

All notable changes to this standalone fork of PigeonPod (`tbdavid2019/888-pigeon-pod`) are documented in this file.
Detailed bilingual release notes per version are also maintained under [`dev-docs/release-notes/`](dev-docs/release-notes/).

## Release Index / 版本總覽

| Version | Date | Highlights | Release Notes |
| --- | --- | --- | --- |
| **v1.37.6** | 2026-12-28 | Separate GitHub Actions `ci` job (`main` push & PR test/lint/build) from `release` GHCR Docker publishing; clear all frontend Dependabot vulnerabilities (`axios 1.23.0`, `react-router 7.18.8`, `vite 7.3.8`, `i18next 26.7.2`); fix `ShareEpisode` ESLint `no-unsafe-finally` error & remove stray root PNG | [v1.37.6](dev-docs/release-notes/v1.37.6_2026-12-28.md) |
| **v1.37.5** | 2026-12-28 | Passkey-first login card with collapsible password fallback + unauthenticated Public RSS Directory showcase (`GET /api/public/feeds`) on `/login` | [v1.37.5](dev-docs/release-notes/v1.37.5_2026-12-28.md) |
| **v1.37.4** | 2026-12-28 | Triple Code Review security & reliability hardening: separate Agent/MCP token (`pp_agent_*`) from read-only RSS keys, remove wildcard `/mcp` CORS, atomic LLM batch locks & transactions, MyBatis `llmApiKey` null clearing, safe tag taxonomy merge | [v1.37.4](dev-docs/release-notes/v1.37.4_2026-12-28.md) |
| **v1.37.3** | 2026-12-28 | Increase CJK font scale (`fontSizes`, `Badge`, `Table`, `Button`) & remove x-height distortion for crisp Chinese readability; update GitHub Star footer to `888PigeonPod` across READMEs | [v1.37.3](dev-docs/release-notes/v1.37.3_2026-12-28.md) |
| **v1.37.2** | 2026-12-28 | Rebrand title to **888PigeonPod 鴿子收音機** across UI/HTML/share metadata and replace app icon with custom `david888.com`-styled pigeon-radio SVG badge | [v1.37.2](dev-docs/release-notes/v1.37.2_2026-12-28.md) |
| **v1.37.1** | 2026-12-28 | `david888.com` visual theme (Saffron Gold `#FFB010`, Deep Blue `#17324D`, Warm Cream `#FFF0CC` / Ocean Navy `#0C1927` dark mode) + `JetBrains Mono` & `Noto Sans TC` typography | [v1.37.1](dev-docs/release-notes/v1.37.1_2026-12-28.md) |
| **v1.37.0** | 2026-12-27 | Built-in Streamable HTTP MCP Server (`/mcp`), dynamic `SKILL.md` / `llms.txt` discovery, API Key Bearer/Header auth across all REST endpoints, partial `PATCH` feed config, Pocket Casts SSO Web JWT Token login | [v1.37.0](dev-docs/release-notes/v1.37.0_2026-12-27.md) |
| **v1.36.0** | 2026-12-27 | AI Global Taxonomy Discovery (scan full subscription catalog before tagging), async 3-worker Full Scan with live progress bar, zero-friction Save & Scan actions | [v1.36.0](dev-docs/release-notes/v1.36.0_2026-12-27.md) |
| **v1.35.1** | 2026-12-27 | Fix `/login` white-screen crash (`loginWithPasskey` scope bug) and add fingerprint icon to Passkey button | [v1.35.1](dev-docs/release-notes/v1.35.1_2026-12-27.md) |
| **v1.35.0** | 2026-12-27 | Configurable OpenAI-compatible LLM (`llm.glsoft.ai/v1` `group/lite` preset & custom providers), closed-vocabulary pre-defined `feed_tag` taxonomy, tag-filtered bundles, feed/episode AI summaries | [v1.35.0](dev-docs/release-notes/v1.35.0_2026-12-27.md) |
| **v1.34.0** | 2026-12-27 | Frosted-glass bottom player modeled after `podcast.david888.com` with `0.5×–2.5×` speed popover/slider, `5s–30s` skip forward/backward, resume progress, `?t=` share links | [v1.34.0](dev-docs/release-notes/v1.34.0_2026-12-27.md) |
| **v1.33.0** | 2026-12-27 | Home Cards / List & Parameters switcher, custom dynamic/manual/hybrid Aggregation Bundles (`/api/rss/bundle/*.xml`), 3-state per-feed API key policy (`PUBLIC`/`PRIVATE`/`INHERIT`) | [v1.33.0](dev-docs/release-notes/v1.33.0_2026-12-27.md) |
| **v1.32.1** | 2026-12-27 | Traditional Chinese (`zh-TW`) UI, Node.js 24 Docker build, Passkey UI visibility, repo/GHCR rename (`888-pigeon-pod`), SPA `no-store` cache headers | [v1.32.1](dev-docs/release-notes/v1.32.1_2026-12-27.md) |
| **v1.32.0** | 2026-12-27 | Public RSS links (no API key option), Passkey (WebAuthn) login, Podcast description footer, `yt-dlp` update check & schedule, experimental Pocket Casts integration | [v1.32.0](dev-docs/release-notes/v1.32.0_2026-12-27.md) |
| **v1.31.1** | 2026-12-27 | Exact YouTube `@handle` resolution via `channels.list` `forHandle` (fixes `404 playlistNotFound` & reduces quota from 101 to 1) | [v1.31.1](dev-docs/release-notes/v1.31.1_2026-12-27.md) |
| **v1.31.0** | 2026-10-09 | Upstream baseline release (`aizhimou/pigeon-pod`) | [v1.31.0](dev-docs/release-notes/v1.31.0_2026-10-09.md) |

---

## [Unreleased]

### Changed & Documented
- **Lightweight Versioning Policy (`AGENTS.md`, `.github/workflows/docker-ghcr.yml`)**:
  - Standardized routine bugfixes, UI polish, and dependency updates to log under `[Unreleased]` without bumping version numbers across 4 files on every push; version bumps remain reserved for major feature releases and GitHub Release milestones.
  - Added immutable `:sha-<7chars>` GHCR Docker tags alongside `:latest`, `:<branch>`, and `:<branch>-<version>` so routine pushes remain rollback-safe without version increments.

## [1.37.6] - 2026-12-28

### Fixed, Security & CI
- **GitHub Actions CI/CD Workflow (`.github/workflows/docker-ghcr.yml`)**:
  - Replaced legacy workflow file with `.github/workflows/docker-ghcr.yml` (`ci` running Node 24 lint/build + Java 17 `mvn -B test`, followed by `build-and-push-image` pushing multi-arch GHCR `:latest`, `:<branch>`, and `:<branch>-<version>` images on every push to `main` or `release`).
- **Frontend Dependency Security Remediation (`807f6f8`, `1504149`, `frontend/package.json`, `frontend/package-lock.json`)**:
  - Upgraded `axios` (`1.23.0`), `react-router` (`7.18.8`), `vite` (`7.3.8`), and `i18next` (`^26.7.2` / `26.7.2`, peer-compatible with `react-i18next@15.7.4`), reducing open Dependabot alerts to `0` (`npm audit` 0 vulnerabilities).
- **Code Cleanup (`frontend/src/pages/ShareEpisode/index.jsx`)**:
  - Fixed ESLint `no-unsafe-finally` error (`return` inside `finally`) so `npm run lint` passes with 0 errors repo-wide, and removed the unused root screenshot artifact `orca-paste-1798421038195-1d9b0a0a-d400-496b-a597-b61c321478e4.png`.

## [1.37.5] - 2026-12-28

### Added & Changed
- **Unauthenticated Public RSS Directory (`PublicFeedService`, `PublicEpisodeController`, `LoginForm.jsx`)**:
  - Added `GET /api/public/feeds` returning ONLY channels, playlists, bundles, and unified feeds whose effective RSS access policy is public (`PUBLIC`, or `INHERIT` when global public RSS is enabled; `PRIVATE` is strictly omitted and zero `?apikey=` tokens are ever exposed).
  - Rendered the responsive Public Podcast RSS card showcase directly on `/login` with cover thumbnails, tag badges, live keyword filter, one-click RSS URL copy (plus manual copy modal fallback), and direct XML feed links.
- **Passkey-First Login & Collapsible Password Fallback (`LoginForm.jsx`, `locales/*.json`)**:
  - Promoted **Sign in with Passkey** as the primary button at the top of the sign-in card.
  - Folded the username/password form inside a collapsible disclosure (`aria-expanded`, auto-collapsed when Passkeys exist and WebAuthn is supported, auto-expanded when no Passkey is registered yet) with `autocomplete="username webauthn"`, `autocomplete="current-password"`, and `spellCheck={false}`.

## [1.37.4] - 2026-12-28

### Security & Reliability (Triple Code Review Hardening)
- **Dedicated Agent / MCP Token Separation (`V61__Add_agent_api_key.sql`, `ApiKeyAuthInterceptor`, `AccountService`, `Setting/index.jsx`)**:
  - Separated `user.agent_api_key` (`pp_agent_...`) for `/mcp` and management APIs from `user.api_key` (strictly scoped to `/api/rss/**`), prevented `User` JSON responses from serializing `agentApiKey`, used column-scoped `LambdaUpdateWrapper` writes in `AccountService` to avoid token restoration races, and blocked path-traversal variants in `ApiKeyAuthInterceptor`.
  - Blocked Agent tokens from account/credential endpoints (Passkeys, passwords, user management, LLM provider credentials) with explicit HTTP `403`, and preloaded existing Agent tokens cleanly in Settings without risking accidental rotation.
- **MCP Protocol, CORS & RBAC Hardening (`McpController`, `GlobalCorsConfig`, `McpService`, `AgentDiscoveryService`)**:
  - Removed `/mcp` from wildcard browser CORS; rejected non-notification JSON-RPC requests missing `id` with HTTP `400`; enforced admin role on `pigeon_status` and dashboard-mode `pigeon_list_episodes`; converted `ruleTagIds` arrays to CSV cleanly in `pigeon_manage_bundle`.
  - Stopped trusting unvalidated `X-Forwarded-Host` / `X-Forwarded-Proto` headers in `AgentDiscoveryService.resolveBaseUrl` and removed query-param `?apikey=` recommendations from `SKILL.md` management instructions.
- **LLM Batch Concurrency, Transactions & Key Isolation (`LlmService`, `SystemConfigService`, `SystemConfig`, `FeedTagService`, `FeedService`)**:
  - Added `AtomicBoolean` + synchronized status transitions, monotonic progress snapshots, `@PreDestroy` daemon shutdown, `TransactionTemplate` atomicity across `setFeedTags` + `aiTaggedAt`, and malformed JSON / empty taxonomy protection so bad LLM replies or concurrent taxonomy edits never wipe existing tags.
  - Preserved all `llm*` fields in `SystemConfigService.cloneConfig` so general settings updates never null out LLM config under `FieldStrategy.ALWAYS`, and unified URI validation/canonicalization (`?query` preserved, `#fragment` rejected) in `LlmService`.
  - Preserved existing `FeedTag.id` (with slug/name fallback and rename cleanup) and `feed_bundle.rule_tag_ids` when replacing taxonomy, restored explicit `accessMode` updates on API `PUT` while omitting `accessMode`/`publicLinkEnabled` from UI `PUT` saves, and kept `FeedService.patchConfig` `@Transactional` even when `baseUrl` is unset.

## [1.37.3] - 2026-12-28

### Improved & Branded
- **CJK Font Size & Proportion Tuning (`frontend/src/main.jsx`, `frontend/src/theme/david888.css`)**:
  - Removed `font-size-adjust: from-font` on root `html, body` so `JetBrains Mono` no longer shrinks `Noto Sans TC` optically.
  - Raised Mantine global `fontSizes` (`xs: 0.84rem`, `sm: 0.94rem`, `md: 1.05rem`, `lg: 1.2rem`, `xl: 1.38rem`) and enlarged `Badge`, `Button`, `SegmentedControl`, and `Table` cell sizes so Traditional Chinese badges and tables remain comfortable to read.
- **README Brand Alignment (`README*.md`)**:
  - Updated the GitHub Star footer across `README.md`, `README-ZH-TW.md`, `README-ZH.md`, and all localized README copies to **`888PigeonPod`**.

## [1.37.2] - 2026-12-28

### Changed & Branded
- **Brand Title (`index.html`, `Header.jsx`, `LoginForm.jsx`, `locales/*.json`, `SharePageHtmlService.java`)**:
  - Updated application title, navbar brand text, login title, and shared episode OpenGraph metadata to **`888PigeonPod 鴿子收音機`**.
- **Custom Pigeon-Radio SVG Icon (`frontend/public/pigeonpod.svg`, `frontend/src/assets/pigeonpod.svg`)**:
  - Replaced the original pigeon icon with a custom vector emblem designed in the `david888.com` palette (`#17324D` deep navy chassis, `#FFB010` saffron frame & radio headphones, `#FFF9E8` warm cream pigeon, radio broadcast arcs, tuning dial, and `888` frequency pill).

## [1.37.1] - 2026-12-28

### Changed & Styled
- **`david888.com` Color System (`frontend/src/theme/david888.css`, `main.jsx`, `Header.jsx`, `LoginForm.jsx`, `GlobalPlayer/index.jsx`)**:
  - Matched `david888.com`'s Saffron Gold (`#FFB010`), Deep Navy (`#17324D`), Warm Cream canvas (`#FFF0CC` / `#FFF9E8`), Warm Ink (`#2B251A`), and border (`#D6BC7C`) in Light Mode, plus Deep Ocean Navy (`#0C1927` / `#13273C` / `#1B3450` / `#2B4A6B` / Saffron `#FFB010`) in Dark Mode.
  - Styled the sticky header after `david888.com`, updated `LoginForm` primary sign-in CTA, and aligned the frosted-glass bottom player bar & video Plyr highlight with `david888` tokens.
- **Google Fonts Typography (`frontend/index.html`, `main.jsx`, `david888.css`)**:
  - Loaded `JetBrains Mono` (400–800) for English/numbers and `Noto Sans TC` (400/500/700/900) for Traditional Chinese / CJK, with `font-size-adjust: from-font` (and `@supports` fallback) for balanced mixed-script sizing.

## [1.37.0] - 2026-12-27

### Added & Improved
- **Built-in Streamable HTTP MCP Server (`McpController`, `McpService`)**:
  - Exposed `/mcp` (MCP JSON-RPC 2.0 `2025-03-26` & `2024-11-05`) with 14 typed tools (`pigeon_status`, `pigeon_list_feeds`, `pigeon_get_feed`, `pigeon_preview_feed`, `pigeon_add_feed`, `pigeon_update_feed_config`, `pigeon_set_feed_access_mode`, `pigeon_refresh_feed`, `pigeon_delete_feed`, `pigeon_list_episodes`, `pigeon_episode_action`, `pigeon_list_tags`, `pigeon_manage_bundle`, `pigeon_analyze_feed`) and `pigeonpod://skill.md` resource.
- **Dynamic Agent Discovery (`AgentDiscoveryController`, `AgentDiscoveryService`)**:
  - Exposed public zero-secret `/skill.md`, `/api/skill.md`, `/.well-known/skill.md`, and `/llms.txt` documents tailored for **OpenClaw**, **Muse**, and MCP clients, dynamically reflecting the instance's `Base URL` and version.
- **Global API Key Authentication & Partial Feed Patch (`ApiKeyAuthInterceptor`, `SaTokenConfigure`, `FeedController.patchConfig`)**:
  - Authenticated `/api/**` and `/mcp` statelessly via `Authorization: Bearer <API_KEY>`, `X-API-Key: <API_KEY>`, or `?apikey=<API_KEY>` using Sa-Token `switchTo`/`endSwitch`.
  - Added `PATCH /api/feed/{type}/config/{id}` so external agents can safely adjust selected parameters without overwriting unspecified settings.
- **Settings Agent Integration Card & Pocket Casts Google/Apple SSO Support (`Setting/index.jsx`, `PocketCastsService`, `PocketCasts/index.jsx`)**:
  - Added one-click copy buttons in **Settings -> Account** for MCP URL, `SKILL.md` URL, MCP JSON config, and Muse/OpenClaw prompt.
  - Added `POST /api/pocketcasts/connect-token` and Web JWT Token mode + Google/Apple SSO password-reset guidance in the Pocket Casts page.

## [1.36.0] - 2026-12-27

### Added & Improved
- **AI Global Taxonomy Discovery (`LlmService.suggestGlobalTaxonomy`, `FeedTagService.applyTaxonomy`, `AiController`, `TagManagerModal.jsx`)**:
  - Added `/api/ai/tags/suggest-global` & `/api/ai/tags/apply-taxonomy` so the LLM inspects all subscribed channels & playlists together globally first and proposes a balanced closed-set taxonomy (`4–18` tag count slider) tailored to the full library.
- **Asynchronous Full Scan & Progress Tracking (`LlmService.startBatchAnalyzeFeeds`, `GET /api/ai/feeds/batch-status`)**:
  - Converted batch classification to an async 3-worker job with live progress polling (`<Progress>` bar + current feed title), preventing reverse-proxy/Cloudflare timeouts across large subscription lists.
- **Zero-Friction Save & Scan (`Setting/index.jsx`)**:
  - Added direct `Save & Suggest Global Tags` and `Save & Full Scan All` actions inside the LLM Provider modal so users can go straight from `Test Connection` to global tag discovery or full-library scan in one click.

## [1.35.1] - 2026-12-27

### Fixed
- **Login Page White-Screen Crash (`frontend/src/components/LoginForm.jsx`)**:
  - Moved `loginWithPasskey` out of `useEffect` into the component body so `/login` and `/login?expired=true` render normally without throwing `ReferenceError: loginWithPasskey is not defined`.
  - Added `IconFingerprint` to the Passkey sign-in button on `/login`.
- **Bundle Builder Modal & Updated Screenshots (`FeedBundleModal.jsx`, `README*.md`, `.github/docs-assets/`)**:
  - Placed the 3-way `API Key Policy` segmented control on its own full-width row in `FeedBundleModal.jsx` so option labels never truncate.
  - Replaced legacy 2025 screenshots with fresh 2026 Retina captures showcasing Card Grid, List & Parameters View, Custom Aggregation Bundles, `podcast.david888.com`-style Frosted-Glass Player, LLM Provider Settings, and Passkey Login across `README.md`, `README-ZH.md`, and `README-ZH-TW.md`.

## [1.35.0] - 2026-12-27

### Added & Improved
- **Configurable OpenAI-Compatible LLM Provider (`LlmService`, `AiController`, `SystemConfigService`, `Setting/index.jsx`)**:
  - Added customizable LLM provider settings (`llmEnabled`, `llmBaseUrl`, `llmApiKey` write-only masked, `llmModel`, `llmMaxTagsPerFeed` slider `1–6`, `llmAutoSummaryEnabled`) with quick-fill presets including `https://llm.glsoft.ai/v1` (`group/lite`), OpenAI, and Ollama, plus live connection testing and batch untagged analysis.
- **Closed-Vocabulary Tag Taxonomy (`V60__Add_llm_tagging_and_summaries.sql`, `FeedTagService`, `TagManagerModal.jsx`)**:
  - Added pre-defined `feed_tag` and `feed_tag_mapping` persistence with 8 seeded categories and full CRUD management (name, slug, semantic description for LLM guidance, color).
  - Enforced strict closed-set allowlist filtering server-side in `LlmService.parseClassificationReply` so AI tagging only assigns defined categories and never produces arbitrary word-sliced tags.
- **Tag-Filtered Aggregation Bundles & AI Description Summary Helper (`FeedBundleService`, `FeedBundleModal.jsx`, `Feed/index.jsx`, `Home/index.jsx`)**:
  - Added `rule_tag_ids` matching to `feed_bundle` (`AUTO` / `HYBRID`), tag badges across `FeedCard` & `FeedListView`, Home tag filtering, feed-level AI Tag & Summary actions, and per-episode `AI Summary` generation (`episode.ai_summary`).

## [1.34.0] - 2026-12-27

### Added & Improved
- **Redesigned Podcast Player Bar (`GlobalPlayer`, `PlayerContext`, `Layout`)**:
  - Replaced the single-line Plyr bar with a frosted-glass bottom player bar modeled after `podcast.david888.com`, featuring a full-width scrubbing progress bar and click-to-toggle elapsed / remaining / total duration display.
  - Added prominent **Rewind / Play-Pause / Forward** transport controls with configurable skip steps (`5s`, `10s`, `15s`, `30s`) across both the audio bar and video modal.
  - Added a **Playback Speed Popover (`0.5×–2.5×`)** featuring one-click Listening Practice presets (`0.5×`, `0.75×`, `0.9×`), Standard & Fast presets (`1×`, `1.25×`, `1.5×`, `2×`), and a fine-tuning speed slider (`0.05×` step), persisted in `localStorage`.
  - Added volume control popover, **Share This Moment** (`/share/episode/{id}?t={sec}`), per-episode resume progress persistence in `localStorage`, keyboard shortcuts (`Space` / `ArrowLeft` / `ArrowRight`), and browser `MediaSession` metadata & lockscreen seek handlers.
- **Public Share Player Enhancements (`ShareEpisode`)**:
  - Added support for `?t=<seconds>` deep-link timestamps and an inline playback speed cycler (`0.75×–2×`).

## [1.33.0] - 2026-12-27

### Added & Improved
- **Home List View with Full Feed Parameters (`FeedListView.jsx`, `Home/index.jsx`, `ChannelMapper.java`, `PlaylistMapper.java`)**:
  - Added a persisted `Cards` / `List & Params` view switcher (`localStorage`) plus desktop/mobile search & filter selector (`All`, `Aggregation Feeds`, `Channel`, `Playlist`, `Public (No Key)`, `API Key Required`).
  - Updated `/api/feed/list` queries (`ChannelMapper.selectChannelsByLastUploadedAt`, `PlaylistMapper.selectPlaylistsByLastPublishedAt`) to return complete feed configuration columns (`downloadType`, `videoQuality`, `videoEncoding`, `audioQuality`, `autoDownloadLimit`, `maximumEpisodes`, keyword/duration/live filters, `subtitleLanguages`, `language`, `ytDlpArgs`, `accessMode`).
  - Displayed all feed parameters, API key badges, quick RSS subscribe trigger, and mobile-responsive parameter cards directly on the home screen.
- **Custom Aggregation Feeds / Bundles (`V59__Add_custom_feed_bundles.sql`, `FeedBundleService.java`, `FeedBundleController.java`, `FeedBundleModal.jsx`, `RssService.java`, `RssController.java`, `Feed/index.jsx`)**:
  - Added named custom aggregation feeds served at `/api/rss/bundle/{idOrSlug}.xml` alongside `/api/rss/all.xml`.
  - Supported three aggregation modes: `AUTO` (dynamic rules by source, feed type, download type, title include/exclude keywords, and auto-download status so newly added matching feeds join automatically), `MANUAL` (explicit feed selection), and `HYBRID` (auto rules + force include/exclude overrides) with live matched-feed preview and an episode-limit slider (`20–1000`).
  - Added `/bundle/:id` detail view support with matched feeds summary, rule editing, custom title/language/cover, episode search/sort, and deletion.
- **Per-Feed & Per-Bundle API Key Access Policy (`RssAccessMode.java`, `RssController.java`, `SubscribeModal.jsx`)**:
  - Introduced 3-state `accessMode` (`PUBLIC`, `PRIVATE`, `INHERIT`) across channels, playlists, built-in unified `all`, and custom bundles so administrators can allow some feeds without an API key (`PUBLIC`) while strictly enforcing an API key on others (`PRIVATE`) even if global Public RSS is enabled.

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

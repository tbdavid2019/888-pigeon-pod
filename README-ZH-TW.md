<div align="center">
  <img src=".github/docs-assets/logo-with-brand.png" alt="pigeonpod" width="260" />
  <h2>隨時隨地收聽 YouTube 與 Bilibili。</h2>
</div>

> [!NOTE]
> **獨立維護版本（`tbdavid2019/888-pigeon-pod`）與上游致謝**
>
> 本倉庫基於上游開源專案 [**aizhimou/pigeon-pod**](https://github.com/aizhimou/pigeon-pod)（`v1.31.0`）分支演化而來，後續將作為獨立版本自行維護與迭代。衷心感謝原作者 [@aizhimou](https://github.com/aizhimou) 及所有社群貢獻者打造了如此優秀的 PigeonPod！
>
> **獨立版新增功能（`v1.31.1+` / `v1.32.0`）**：
> - **YouTube `@handle` 精確解析**：改用 `channels.list` `forHandle` 精確查詢，避免 `search.list` 誤匹配無關頻道，並將單次配額消耗由 101 降至 1。
> - **Public RSS 公開訂閱連結（免 API Key）**：支援全域或單頻道／播放清單開啟免 API Key 公開 RSS 連結，並在訂閱彈窗與 OPML 匯出中一鍵切換。
> - **Passkey（WebAuthn）無密碼登入**：支援在帳號設定中註冊與管理多個 Passkey（Touch ID / Face ID / 硬體金鑰），登入頁支援一鍵 Passkey 登入。
> - **Podcast 描述 Footer 自訂標示**：可在系統設定編輯頁尾標示（如 `david888.com PigeonPod Host 提供`），並選擇附加到頻道或單集描述結尾。
> - **yt-dlp 更新檢查與定時自動更新**：支援即時檢查 PyPI 最新 `stable`／`nightly` 版本，並透過時間間隔滑桿設定定時自動更新。
> - **Pocket Casts 整合（實驗性）**：參考 [madisonrickert/pocketcasts-api](https://github.com/madisonrickert/pocketcasts-api) 實作，支援連線帳號查看訂閱／收聽統計／單集進度、加星與標記已播、搜尋探索，以及一鍵跳轉 Pocket Casts 訂閱 PigeonPod 頻道。
> - **列表參數檢視與自訂整合源（`v1.33.0`）**：支援卡片／列表參數雙檢視切換，可建立自動規則、手動或混合模式自訂整合源（`/api/rss/bundle/*.xml`），並可針對每個源獨立設定是否需要 API Key。
> - **播客播放器全面升級（`v1.34.0`）**：參考 `podcast.david888.com` 重新設計底部毛玻璃播放器，提供 `0.5×–2.5×` 倍數調整、可調秒數快轉／倒轉、斷點續播與時間戳記分享（`?t=`）。
> - **LLM 封閉詞庫標籤、全局建議與摘要輔助（`v1.35.0`–`v1.36.0`）**：支援自訂 OpenAI 相容供應商（內建 `https://llm.glsoft.ai/v1` `group/lite` 快速帶入）、AI 全局檢視全部訂閱並建議均衡詞庫、背景非同步全掃進度條、整合源依標籤自動納入與頻道／單集 AI 摘要。
> - **AI Agent 原生接入：MCP Server 與 `SKILL.md`（`v1.37.0`）**：內建 Streamable HTTP MCP 端點（`/mcp`，提供 14 個工具）與動態 `/skill.md`、`/llms.txt` 說明檔，全 REST API 支援 `Authorization: Bearer <API_KEY>` / `X-API-Key` 認證與部分欄位 `PATCH`，搭配 Pocket Casts Google／Apple SSO Web JWT Token 連線支援，讓 Muse、OpenClaw 等 Agent 只要拿到網址＋API Key 即可自動新增與調整訂閱。
>
> 完整版本歷程與日期請參閱 [CHANGELOG.md](CHANGELOG.md) 與 [`dev-docs/release-notes/`](dev-docs/release-notes/)。

<div align="center">

[English](README.md) | [简体中文](README-ZH.md) | [Español](README-ES.md) | [Português](README-PT.md) | [日本語](README-JA.md) | [Deutsch](README-DE.md) | [Français](README-FR.md) | [한국어](README-KO.md)
</div>

> [!NOTE]
> 詳細使用文件目前統一維護在英文 GitHub Wiki 與 [CHANGELOG.md](CHANGELOG.md) 中。
> 本繁體中文 README 作為快速專案入口。

## 介面預覽

![首頁卡片檢視](.github/docs-assets/home-cards-2026.png)
![首頁列表與參數檢視](.github/docs-assets/home-list-params-2026.png)
![頻道詳情與毛玻璃倍速播放器](.github/docs-assets/feed-detail-player-2026.png)
![自訂整合源規則設定](.github/docs-assets/bundle-builder-2026.png)
![LLM 供應商與封閉標籤設定](.github/docs-assets/llm-settings-2026.png)
![Passkey 無密碼登入頁](.github/docs-assets/login-passkey-2026.png)

## PigeonPod 是什麼

PigeonPod 是一個面向進階使用者的自託管專案，可以把 YouTube 頻道、YouTube 播放清單與 Bilibili 內容轉換成標準播客 RSS，並依你的規則自動同步、下載與管理節目。

它更適合這類使用者：

- 願意自己部署並維護服務
- 希望把 YouTube / Bilibili 內容整合進各式 Podcast 用戶端
- 需要對自動下載、過濾、保留數量、儲存方式擁有細緻控制權

## 核心功能

- **🎯 智慧訂閱與預覽**：幾秒內訂閱 YouTube 或 Bilibili 的頻道與播放清單。
- **🎞 單一 YouTube 影片訂閱**：將單一 YouTube 影片轉成自動產生的播放清單訂閱。
- **📻 安全的 RSS 播客訂閱**：為各類 Podcast 用戶端產生標準 RSS（支援個別免 Key 或強制 API Key）。
- **🎦 彈性的音訊／影片輸出**：依需求下載音訊或影片，並控制品質、編碼與自訂 `yt-dlp` 參數。
- **🤖 自動同步與歷史補齊**：持續更新訂閱內容，並依需求補齊歷史單集。
- **👥 多使用者及權限控制**：支援多帳號與角色權限管理，系統與訂閱設定僅限管理員操作。
- **🍪 自訂 Cookie 支援**：支援 YouTube 與 Bilibili Cookies，穩定存取受限內容。
- **🌍 代理支援的網路存取**：讓 YouTube API 與 yt-dlp 支援自訂代理。
- **🔗 單集一鍵分享（含時間戳記）**：透過公開頁面分享單集與指定播放時間點，免登入即可直接收聽。
- **📦 快速批次下載**：支援搜尋、勾選與批次排隊下載歷史節目。
- **📊 下載儀表板與批次操作**：即時追蹤任務狀態，並可批次重試、取消或刪除。
- **🔔 下载失败摘要与通知**：当自动重试耗尽后，通过 Email 或 Webhook 接收失败任务摘要。
- **🔍 按订阅过滤与保留策略**：用关键词、时长和集数限制控制同步范围。
- **⏱ 更智能的新节目下载**：延迟自动下载，提升新视频处理效果。
- **🎛 可定制订阅与内置播放器**：自定义标题和封面，并在网页中直接播放节目。
- **🧩 节目管理与控制**：下载、重试、取消和删除节目时同步清理文件。
- **🔓 受信环境自动登录**：在受信访问控制后方部署时可跳过手动登录。
- **🔒 内置 SSL/TLS 加密**：支持内置 SSL 配置，为 Web 访问及 RSS 流量提供原生加密保障。
- **📈 YouTube API 用量洞察**：在同步触及限额前监控配额使用情况。
- **🔄 OPML 订阅导出**：轻松导出订阅，便于迁移到其他播客客户端。
- **⬆️ 应用内 yt-dlp 管理**：无需离开应用即可管理运行时、切换生效版本并更新 yt-dlp。
- **🛠 高级 yt-dlp 参数**：通过自定义 yt-dlp 参数精细调整下载行为。
- **📚 Podcasting 2.0 章节支持**：生成章节文件，带来更丰富的播放导航。
- **🌐 多语言自适应界面**：支持八种界面语言，桌面和移动端均可流畅使用。

## 快速開始

推荐使用 Docker Compose 部署：

```yml
services:
  pigeon-pod:
    image: 'ghcr.io/tbdavid2019/888-pigeon-pod:latest'
    restart: unless-stopped
    container_name: pigeon-pod
    ports:
      - '8834:8080'
    environment:
      - SPRING_DATASOURCE_URL=jdbc:sqlite:/data/pigeon-pod.db
      # 可选：只有在你已使用其他可信认证层保护实例时，才关闭内置认证
      # - PIGEON_AUTH_ENABLED=false
    volumes:
      # 数据与配置（SQLite 数据库、日志、配置等，建议置于高速存储/SSD）
      - ./data:/data
      # 可选：将音视频媒体目录单独挂载至大容量硬盘或 NAS 共享目录
      # - /path/to/media/audio:/data/audio
      # - /path/to/media/video:/data/video
```

> [!TIP]
> **目录挂载与数据分离说明**：
> - 默认通过 `./data:/data` 挂载宿主机目录，包含 SQLite 数据库、日志与配置，便于快照与轻量化日常备份。
> - 若希望将体积庞大的音视频下载文件存放在机械硬盘阵列或 NAS 独立媒体存储池，可取消注释并配置 `/data/audio` 与 `/data/video` 的独立挂载路径。
> - 若此前使用了旧版命名卷（`data:/data`），可继续保留原命名卷配置，或使用 `docker cp pigeon-pod:/data ./data` 将数据拷贝至宿主机后再切换为目录挂载。

启动：

```bash
docker compose up -d
```

访问：

```text
http://localhost:8834
```

默认账号：

- 用户名：`root`
- 密码：`Root@123`

> [!WARNING]
> `PIGEON_AUTH_ENABLED` 默认值为 `true`。只有在已有其他可信保护层守护 Web UI 时，例如 auth proxy、反向代理访问控制、VPN 或私有网络，才应将其设置为 `false`。
>
> 不要将关闭认证的实例直接暴露在公网。

## 文档入口

英文 Wiki 是当前唯一的正式用户文档入口：

- [Wiki Home](https://github.com/aizhimou/PigeonPod/wiki)
- [Quick Start](https://github.com/aizhimou/PigeonPod/wiki/Quick-Start)
- [Installation](https://github.com/aizhimou/PigeonPod/wiki/Installation)
- [Configuration Overview](https://github.com/aizhimou/PigeonPod/wiki/Configuration-Overview)
- [Troubleshooting](https://github.com/aizhimou/PigeonPod/wiki/Troubleshooting)
- [Advanced Customization](https://github.com/aizhimou/PigeonPod/wiki/Advanced-Customization)

## 你接下来最可能需要的链接

- [英文主 README](README.md)
- [GitHub Wiki](https://github.com/aizhimou/PigeonPod/wiki)
- [Releases](https://github.com/tbdavid2019/888-pigeon-pod/releases)
- [Issues](https://github.com/tbdavid2019/888-pigeon-pod/issues)

## 补充说明

- 当前推荐部署方式是 Docker，不再推荐直接运行 JAR。
- 如果你只是想快速判断项目是否适合自己，先看本页和英文 Wiki 即可。
- 如果你要做更深的定制、开发或架构理解，请回到仓库中的 `dev-docs/`。

---

<div align="center">
  <p>为播客爱好者用 ❤️ 制作！</p>
  <p>⭐ 如果你喜歡 888PigeonPod，請在 GitHub 上給我們一個 Star。</p>
</div>

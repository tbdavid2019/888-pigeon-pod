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
> - **LLM 封閉詞庫標籤與摘要輔助（`v1.35.0`）**：支援自訂 OpenAI 相容供應商（內建 `https://llm.glsoft.ai/v1` `group/lite` 快速帶入）、預定義封閉標籤庫避免變成隨意字詞截取器、整合源依標籤自動納入與頻道／單集 AI 摘要。
>
> 完整版本歷程與日期請參閱 [CHANGELOG.md](CHANGELOG.md) 與 [`dev-docs/release-notes/`](dev-docs/release-notes/)。

<div align="center">

[English](README.md) | [简体中文](README-ZH.md) | [Español](README-ES.md) | [Português](README-PT.md) | [日本語](README-JA.md) | [Deutsch](README-DE.md) | [Français](README-FR.md) | [한국어](README-KO.md)
</div>

> [!NOTE]
> 詳細使用文件目前統一維護在英文 GitHub Wiki 與 [CHANGELOG.md](CHANGELOG.md) 中。
> 本繁體中文 README 作為快速專案入口。

## PigeonPod 是什麼

PigeonPod 是一個面向進階使用者的自託管專案，可以把 YouTube 頻道、YouTube 播放清單與 Bilibili 內容轉換成標準播客 RSS，並依你的規則自動同步、下載與管理節目。

它更适合这类用户：

- 愿意自己部署和维护服务
- 希望把 YouTube / Bilibili 内容接入播客客户端
- 需要对自动下载、过滤、保留策略、存储方式有控制权

## 核心功能

- **🎯 智能订阅与预览**：几秒内订阅 YouTube 或 Bilibili 的频道与播放列表。
- **🎞 单个 YouTube 视频订阅**：将单个 YouTube 视频转换为自动生成的播放列表订阅。
- **📻 安全的 RSS 播客订阅**：为任何播客客户端生成受保护的标准 RSS。
- **🎦 灵活的音视频输出**：按需下载音频或视频，并控制质量与格式。
- **🤖 自动同步与历史补齐**：持续更新订阅内容，并按需补齐历史节目。
- **👥 多用户及权限控制**：支持多用户账号管理与角色权限控制，仅限管理员修改系统配置与订阅内容。
- **🍪 自定义 Cookie 支持**：使用 YouTube 和 Bilibili Cookies，更稳定访问受限内容。
- **🌍 代理支持的网络访问**：让 YouTube API 与 yt-dlp 支持自定义代理。
- **🔗 单集节目一键分享**：通过公开页面分享单集，无需登录即可直接播放。
- **📦 快速批量下载**：高效搜索、勾选并排队历史节目。
- **📊 下载面板与批量操作**：跟踪任务状态，并批量重试、取消或删除。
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
  <p>⭐ 如果你喜欢 PigeonPod，请在 GitHub 上给我们一个 Star。</p>
</div>

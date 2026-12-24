# 公开 API

前台数据通过 `/showcase-api` 公开访问，主题模板也可以通过 `SkillFinder` Bean 读取同样的数据。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/showcase-api/skills` | 已发布的技能列表（支持 `?category=` 筛选） |
| GET | `/showcase-api/skills/{name}` | 技能详情 |
| GET | `/showcase-api/skills/{name}/tree` | ZIP 技能文件树 |
| GET | `/showcase-api/skills/{name}/download` | 下载 ZIP（自动计数） |
| GET | `/showcase-api/skills/{name}/related` | 相关技能推荐 |
| GET | `/showcase-api/categories` | 分类列表 |
| GET | `/showcase-api/stats` | 平台统计 |
| GET | `/showcase-api/prompt-topics` | 至少有一条已发布提示词的主题（含提示词数） |
| GET | `/showcase-api/prompts` | 已发布的提示词列表（支持 `?topic=` 筛选） |
| GET | `/showcase-api/prompts/{name}` | 单条已发布提示词；未发布或不存在返回 404 |
| GET | `/showcase-api/prompts/{name}/raw` | 提示词原文，`text/plain; charset=utf-8` 原样返回正文；未发布或不存在返回 404 |

技能包文件不走 `/showcase-api`，直接按原始路径读取：

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/showcase/{name}/{path}` | 已发布的 ZIP / GitHub 导入技能的包内文件 |
| GET | `/showcase/{name}/` | 网站包的 `index.html`（项目包没有这个入口，返回 404） |

浏览量 / 下载量自动统计，埋点为 `/showcase-api/skills/{name}/view`。

## 技能库页面的真实地址

0.5.0 起，技能库页面下的每个视图都有不带 `#` 的真实地址。它们返回的是 HTML（主题的 `skill` 模板），不是数据接口；抓链接预览的爬虫不执行脚本，也能从页面里拿到这一条自己的标题和摘要。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/{页面 slug}/prompts` | 提示词列表 |
| GET | `/{页面 slug}/pt/{name}` | 某个主题下的提示词 |
| GET | `/{页面 slug}/c/{name}` | 某个分类下的技能 |
| GET | `/{页面 slug}/p/{name}` | 单条提示词；未发布或不存在返回 404 |
| GET | `/{页面 slug}/d/{name}` | 单个技能；未发布或不存在返回 404 |

页面 slug 取的是选了 `skill` 模板的已发布页面；末尾带不带斜杠都可以。当前主题没有 `skill` 模板时，这些地址 307 回页面本身。

渲染主题的 `skill` 模板时，模型里除了页面本身（`singlePage`），还有 `skillRoute`：

| 字段 | 含义 |
|---|---|
| `base` | 技能库页面的路径，如 `/skill`；主题页 slug 改了跟着变 |
| `path` | 当前视图相对 `base` 的路径，如 `/p/xxx`、`/prompts`；主题用它决定首屏渲染哪个视图 |
| `kind` | `prompt` / `skill` / `topic` / `category` / `prompts` |
| `name` | 条目的 name；列表视图为空 |
| `found` | 条目存在且已发布；false 时只有 `title`、`type`、空的 `description` 和 `body` |
| `heading` | 条目自己的标题，不带视图名和站点名 |
| `title` | 页面标题，不带站点名；主题在后面拼站点名，格式与文章页一致 |
| `description` | 分享摘要：提示词 / 技能的说明，没填说明时取正文开头；主题没写说明时是一句兜底 |
| `type` | Open Graph 类型：单条提示词 / 技能是 `article`，其余是 `website` |
| `body` | 条目正文：提示词是全文，技能是简介；列表视图为空 |

条目不存在或未发布时模型里另有 `noindex`（值为 true），主题据此输出 `<meta name="noindex">`，状态码是 404。

> 模型里故意不带 `_templateId`：带了的话 Halo 会按这个页面的摘要重写 `<meta name="description">`，分享出去的摘要又变回通用的。

# Halo Plugin Skill Showcase

在 [Halo](https://halo.run) 博客中管理技能作品集（Skill），支持 **GitHub 仓库导入**、**Markdown 文档**、**ZIP 演示站 / 项目包** 和 **外链** 四种内容形态；前台展示由主题模板页负责，插件提供数据接口与技能包文件。从 0.3.0 起支持**按主题收藏提示词**（Prompt），前台一键复制；0.4.0 起提示词可以**标注来源**，并且每条都有可分享的**页面链接**和**原文链接**；0.5.0 起技能库的每个视图都有**真实地址**，链接发到聊天软件时显示的是这一条自己的标题，不再是整个技能库的标题。

> 在线示例：<https://boommanpro.cn/skill>

## 功能特性

- **GitHub 导入与同步（0.2.0 新增）**
  - 管理端粘贴 GitHub 仓库地址（支持 `owner/repo`、`github.com/owner/repo/tree/branch/subdir`），一键解析 SKILL.md frontmatter（名称 / 描述 / 版本）并导入
  - 「检查更新」比对上游 HEAD commit，「同步」一键拉取上游最新内容（分类 / 标签 / 发布状态保留）
  - 下载策略（国内主机实测优化）：GitHub trees API 列文件 + raw.githubusercontent 逐文件并行下载（不占 API 配额），contents API 兜底
  - 可选：创建 ConfigMap `skill-showcase-config`（data 键 `githubToken`）配置 GitHub Token —— **匿名 API 限流 60 次/小时，频繁导入建议配置**
  - 网络排查：`GET /apis/console.api.skill-showcase.halo.run/v1alpha1/net-diag` 一键探测服务器到 GitHub 各通道的连通性与延迟
- **四种内容类型**
  - `github`：仓库导入的技能包，前台展示 GitHub 徽标与 `npx skills add owner/repo` 一键安装命令
  - `markdown`：直接填写/导入 Markdown 内容，前台渲染为图文文档
  - `zip`：上传 ZIP 包，支持两种子类型
    - 网站包：包含 `index.html`，前台直接打开为可交互演示站（带 iframe 预览）
    - 项目包（skillhub 风格）：以 `SKILL.md → README.md → 首个 .md` 作为入口，前台以 VSCode 风格文件树 + 代码查看器浏览
  - `external`：外链，前台一键跳转访问
- **管理端可视化**：Skill 管理 + 分类管理，内置在 Halo 后台
  - 增删改查、发布/下架、搜索、分类筛选、浏览/下载统计列
  - ZIP 类型支持**在线更新**（重新上传替换，slug 不变）
  - 所有类型均支持**预览**
  - 标签可直接内联编辑，分类可配置显示名
- **前台数据接口（供主题模板页使用）**
  - 已发布的技能列表（分类筛选）、详情、文件树、ZIP 下载、相关技能推荐与平台统计
  - 技能包文件通过 `/showcase/{name}/{path}` 读取（ZIP 上传 / GitHub 导入），网站包的 `/showcase/{name}/` 即其 `index.html`
  - 浏览量 / 下载量自动统计（`/showcase-api/skills/{name}/view` 埋点）
  - 插件不自带前台页面（0.3.1 起移除 `/showcase` 下的内置页面，见下方「前台展示」）
- **Prompt 收藏（0.3.0 新增）**
  - 按「主题」收纳提示词，一个主题下可放多条；每条含标题、正文、说明、标签、来源名称、来源链接
  - 管理端独立的「Prompt 收藏」页签：主题管理、提示词增删改查、发布 / 下架、主题筛选与搜索
  - 主题下还有提示词时不可删除，避免出现没有主题的孤儿提示词
  - 主题模板页按主题浏览（如示例站的 `/skill/prompts`），正文一键复制、可展开
- **提示词的来源与链接（0.4.0 新增）**
  - 来源 = 来源名称 + 来源链接（都可选）：前台显示「来源：名称 ↗」，只填名称时是不可点的文字，只填链接时仍是「来源 ↗」
  - 页面链接：主题模板页里这条提示词的独立视图（示例站 `/skill/p/{name}`），全文展开，适合分享给人
  - 原文链接：`/showcase-api/prompts/{name}/raw`，`text/plain` 原样返回正文，可以直接丢给 AI 工具、`curl` 或脚本
  - 管理端列表的「链接 ▾」可一键复制两种链接；未发布的提示词两种链接都是 404
- **可分享的真实地址（0.5.0 新增）**
  - 技能库页面的每个视图都有不带 `#` 的地址：`/{页面 slug}/prompts`（提示词列表）、`/pt/{主题}`、`/c/{分类}`、`/p/{提示词}`、`/d/{技能}`
  - 这些地址由插件按路径渲染主题的 `skill` 模板，并把这一条的标题和摘要交给模板输出 `<title>`、Open Graph 标签；聊天软件、社交平台的抓取方不执行脚本，也能拿到这一条自己的标题和摘要
  - 条目的正文也随页面输出了一份，不执行脚本的访客和搜索引擎都能读到
  - 页面路径以「选了 `skill` 模板的已发布页面」的 slug 为准，主题页 slug 改了也跟着对；当前主题没有 `skill` 模板时，这些地址退回页面本身
- **示例集成**：直接挂在主题下作为自定义页面（如下方示例网站的 `/skill`）

## 环境要求

- Halo `>= 2.20.0`
- Java `21`
- pnpm `9`（构建前端）

## 快速开始

### 1. 安装插件

在 Halo 后台 **插件 → 已安装 → 安装**，上传构建产物 `halo-plugin-skill-showcase-{version}.jar`。

> JAR 需在 `build/libs/` 下构建，详见下方「本地构建」。

### 2. 使用管理端

安装后进入 Halo 后台，在插件管理页的 **Skill 展示** 标签下操作：

- **Skill 管理**：创建/编辑/删除 Skill，选择分类、填写标签与描述、控制发布状态
- **Category 管理**：维护分类（显示名、图标等）
- **Prompt 收藏**：先建主题（名称、图标、颜色、排序），再在主题下新增提示词；未发布的提示词前台不可见。提示词可以填来源名称 / 链接；列表里的「链接 ▾」复制这条提示词的页面链接或原文链接（页面链接指向主题里用 `skill.html` 模板的页面，本站是 `/skill`，路径写在 `ui/src/utils/promptLinks.ts`）

#### 创建 Skill

| 类型 | 操作 |
|---|---|
| GitHub | 点击「GitHub 导入」，粘贴仓库地址（如 `anthropics/skills` 或 `github.com/owner/repo/tree/main/skills/xxx`），解析预览后选择分类即可导入；之后可随时「检查更新 / 同步」 |
| Markdown | 在编辑器中填写或粘贴 Markdown 内容 |
| ZIP | 上传 ZIP 文件（需在根目录或单层顶层目录包含 `index.html` 或 Markdown 入口文件，≤ 50MB），可自定义 slug；后续可「更新」重新上传 |
| 外链 | 填写外部 URL 地址 |

### 3. 前台展示

前台由**主题自定义页面**提供：在主题的 `theme.yaml` 中注册自定义模板（如 `skill`），然后在 Halo 后台「页面」创建页面并选择对应模板即可。示例站点的实现方式即为该方案。
- 主题模板通过 `SkillFinder` Bean 或下方的公开接口读取已发布的 Skill / Prompt 数据
- 技能包文件（Markdown、代码、演示站资源）由插件从 `/showcase/{name}/{path}` 提供
- 示例站点使用的是 `halo-theme-boommanpro` 的 `templates/skill.html`；`halo-theme-chirpy` 的 `templates/skill.html` 可作参考

> 注意：页面的自定义模板值存的是**模板名称**（如 `skill`），不是模板文件路径（如 `templates/skill.html`），配置错误会导致回退到默认模板。

#### 真实地址与分享预览（主题模板需要配合）

页面里的站内跳转如果用 hash 路由（`/skill#/p/xxx`），`#` 后面的部分不会发给服务器，分享出去只能显示 `/skill` 自己的标题。插件从 0.5.0 起接管技能库页面下的真实地址，主题模板这样配合即可：

| 地址 | 视图 | 模型变量 `skillRoute` 里的标题 |
|---|---|---|
| `/{页面 slug}/prompts` | 提示词列表 | `提示词 · 技能库` |
| `/{页面 slug}/pt/{主题 name}` | 某个主题下的提示词 | `{主题名} · 提示词` |
| `/{页面 slug}/c/{分类 name}` | 某个分类下的技能 | `{分类名} · 技能库` |
| `/{页面 slug}/p/{提示词 name}` | 单条提示词 | `{提示词标题} · 提示词` |
| `/{页面 slug}/d/{技能 name}` | 单个技能 | `{技能名} · 技能` |

- 页面 slug 取的是**选了 `skill` 模板的已发布页面**；页面没发布、被回收，或者选了别的模板，这些地址都不生效（404）
- 渲染用的是主题的 `skill` 模板（`templates/skill.html`），模型里有 `singlePage`（页面本身）和 `skillRoute`（下表）；当前主题没有这个模板时，这些地址跳回页面本身
- 条目不存在或未发布时照样渲染页面（脚本可以给出提示和返回按钮），但状态码是 404，并带 `noindex` 模型变量，抓取方不会生成预览

`skillRoute` 的字段：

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

> 模型里故意不带 `_templateId`：带了的话 Halo 会按这个页面的摘要重写 `<meta name="description">`，分享出去的摘要又变回通用的。

> 旧的 hash 链接（`/skill#/p/xxx`）是否还能用由主题决定；`halo-theme-boommanpro` 从 1.8.0 起会在页面里把它换成对应的真实地址。

> 0.3.1 起插件不再自带前台页面：`/showcase`、`/showcase/prompts`、`/showcase/categories`、`/showcase/stats` 等地址一律返回 404；`/showcase/{name}` 与 `/showcase/{name}/` 只在技能是网站包（含 `index.html`）时返回该文件，其余情况也是 404。

## 示例项目

在线示例站点：<https://boommanpro.cn/skill>

演示内容包括：

- 技能卡片列表与分类筛选
- Skill 详情页（Markdown 渲染 + ZIP 演示站 iframe 预览）

### ZIP 包结构示例

**网站演示包**（前台直接预览）：

```text
my-demo.zip
└── index.html          # 必须包含，前台作为 iframe 直接打开
    ├── style.css
    └── app.js
```

**项目/Skill 包**（前台文件树浏览）：

```text
my-skill.zip
├── SKILL.md            # 入口文件优先于 README.md
├── README.md
├── src/
│   └── main.py
└── requirements.txt
```

## 公开 API

前台数据通过 `/showcase-api` 公开访问：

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

技能库页面的视图地址返回的是 HTML（主题的 `skill` 模板），不是数据接口，见上方「真实地址与分享预览」：

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/{页面 slug}/prompts` | 提示词列表 |
| GET | `/{页面 slug}/pt/{name}` | 某个主题下的提示词 |
| GET | `/{页面 slug}/c/{name}` | 某个分类下的技能 |
| GET | `/{页面 slug}/p/{name}` | 单条提示词；未发布或不存在返回 404 |
| GET | `/{页面 slug}/d/{name}` | 单个技能；未发布或不存在返回 404 |

## 本地构建

```bash
# 构建前端 UI（pnpm 9）
cd ui
pnpm install
pnpm run build
cd ..

# 构建插件 JAR
./gradlew clean build
```

产物输出至 `build/libs/halo-plugin-skill-showcase-{version}.jar`。

### 本地开发

```bash
# 启动本地 Halo 并以开发模式加载插件（端口 8090，管理员 admin/admin）
./gradlew haloServer

# 前端热更新开发
cd ui && pnpm run dev
```

Halo 版本与本地端口在 `build.gradle` 的 `halo { version = '2.25.0'; port = 8090 }` 中配置。

## 项目结构

```text
.
├── src/main/java/run/halo/skillshowcase
│   ├── SkillShowcasePlugin.java       # 插件入口，注册 Skill / SkillCategory / PromptTopic / Prompt
│   ├── extension/                     # Skill、SkillCategory、PromptTopic、Prompt 自定义模型
│   ├── endpoint/                      # 管理端 API + 公开路由（/showcase-api 接口、/showcase/{name} 技能包文件、技能库页面的真实地址）
│   ├── service/                       # 业务逻辑、ZIP 存储与解压
│   └── finder/SkillFinder.java        # 供主题模板读取数据
├── ui/                                # 管理端 Vue 组件（SkillListTab、PromptCollectionTab 等）
└── src/test/                          # 集成测试
```

## 参考

- [Halo 插件开发文档](https://docs.halo.run/developer-guide/plugin/introduction)
- 配套主题 [halo-theme-chirpy](https://github.com/AirboZH/halo-theme-chirpy)

## License

[MIT](./LICENSE)
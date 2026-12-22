# 使用说明

Skill Showcase 插件的详细使用说明。快速上手请看 [README](../README.md)。

## 管理端

安装后进入 Halo 后台，在插件管理页的 **Skill 展示** 标签下操作。

### Skill 管理

创建 / 编辑 / 删除 Skill，选择分类、填写标签与描述、控制发布状态。列表支持搜索、分类筛选和预览，带浏览量与下载量；标签可直接内联编辑。

| 类型 | 说明 |
|---|---|
| `github` | 仓库导入的技能包，前台展示 GitHub 徽标与 `npx skills add owner/repo` 一键安装命令 |
| `markdown` | 直接填写或导入 Markdown 内容，前台渲染为图文文档 |
| `zip` | 上传 ZIP 包，分网站包与项目包两种子类型，见下方「ZIP 包结构」 |
| `external` | 外链，前台一键跳转访问 |

- **GitHub 导入**：点击「GitHub 导入」，粘贴仓库地址（支持 `owner/repo`、`github.com/owner/repo/tree/branch/subdir`），解析预览后选择分类即可导入。
- **检查更新 / 同步**：「检查更新」比对上游 HEAD commit，「同步」一键拉取上游最新内容，分类、标签、发布状态保留。
- **下载策略**：GitHub trees API 列文件 + raw.githubusercontent 逐文件并行下载（不占 API 配额），contents API 兜底。
- **GitHub Token（可选）**：匿名 API 限流 60 次 / 小时，频繁导入建议创建 ConfigMap `skill-showcase-config`（data 键 `githubToken`）配置 Token。
- **网络排查**：`GET /apis/console.api.skill-showcase.halo.run/v1alpha1/net-diag` 一键探测服务器到 GitHub 各通道的连通性与延迟。
- **ZIP 在线更新**：重新上传替换，slug 不变。

### Category 管理

维护分类（显示名、图标等），分类可配置显示名。

### Prompt 收藏

- 按「主题」收纳提示词，一个主题下可放多条；每条含标题、正文、说明、标签、来源名称、来源链接。
- 先建主题（名称、图标、颜色、排序），再在主题下新增提示词；未发布的提示词前台不可见。
- 主题下还有提示词时不可删除，避免出现没有主题的孤儿提示词。
- 主题模板页按主题浏览（如示例站的 `/skill#/prompts`），正文一键复制、可展开。

### 提示词的来源与链接

- **来源** = 来源名称 + 来源链接（都可选）。前台显示「来源：名称 ↗」，只填名称时是不可点的文字，只填链接时显示「来源 ↗」。
- **页面链接**：主题模板页里这条提示词的独立视图（如 `/skill#/p/{name}`），全文展开，适合分享给人。页面链接指向主题里使用 `skill.html` 模板的页面，路径写在 `ui/src/utils/promptLinks.ts`，示例站为 `/skill`。
- **原文链接**：`/showcase-api/prompts/{name}/raw`，以 `text/plain` 原样返回正文，可以直接丢给 AI 工具、`curl` 或脚本。
- 管理端列表的「链接 ▾」可一键复制两种链接；未发布的提示词两种链接都是 404。

## ZIP 包结构

ZIP 需在根目录或单层顶层目录包含 `index.html` 或 Markdown 入口文件，大小 ≤ 50MB，可自定义 slug。

**网站演示包**（前台直接预览）：

```text
my-demo.zip
└── index.html          # 必须包含，前台作为 iframe 直接打开
    ├── style.css
    └── app.js
```

**项目 / Skill 包**（前台文件树浏览）：入口依次为 `SKILL.md → README.md → 首个 .md`，前台以 VSCode 风格文件树 + 代码查看器浏览。

```text
my-skill.zip
├── SKILL.md            # 入口文件优先于 README.md
├── README.md
├── src/
│   └── main.py
└── requirements.txt
```

## 前台展示

前台由**主题自定义页面**提供：主题在 `theme.yaml` 中注册自定义模板（如 `skill`），然后在 Halo 后台「页面」创建页面并选择对应模板。

- 主题模板通过 `SkillFinder` Bean 或公开接口读取已发布的 Skill / Prompt 数据。
- 技能包文件（Markdown、代码、演示站资源）由插件从 `/showcase/{name}/{path}` 提供，网站包的 `/showcase/{name}/` 即其 `index.html`。
- 示例站点使用的是 `halo-theme-boommanpro` 的 `templates/skill.html`。

> 注意：页面的自定义模板值存的是**模板名称**（如 `skill`），不是模板文件路径（如 `templates/skill.html`），配置错误会导致回退到默认模板。

> 0.3.1 起插件不再自带前台页面：`/showcase`、`/showcase/prompts`、`/showcase/categories`、`/showcase/stats` 等地址一律返回 404；`/showcase/{name}` 与 `/showcase/{name}/` 只在技能是网站包（含 `index.html`）时返回该文件，其余情况也是 404。

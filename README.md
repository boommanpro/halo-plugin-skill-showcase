# Halo Plugin Skill Showcase

在 [Halo](https://halo.run) 中管理技能（Skill）作品集与提示词收藏的插件。插件提供管理端、数据接口和技能包文件，前台页面由主题模板渲染。

- **演示站**：<https://boommanpro.cn/>（技能中心见 [/skill](https://boommanpro.cn/skill)）
- **主主题**：[halo-theme-boommanpro](https://github.com/boommanpro/halo-theme-boommanpro)
- **环境要求**：Halo `>= 2.20.0`，Java 21，pnpm 9（构建前端）

## 功能

- **四种技能类型**：GitHub 仓库导入、Markdown、ZIP（演示站 / 项目包）、外链
- **GitHub 导入与同步**：粘贴仓库地址即可解析 SKILL.md 并导入，可检查更新、一键同步上游
- **前台展示**：分类筛选、文件树浏览、演示站预览、`npx skills add owner/repo` 一键安装命令、浏览与下载统计
- **Prompt 收藏**：按主题收纳提示词，可标注来源；每条提示词都有可分享的页面链接和原文链接，前台一键复制
- **可分享的真实地址**：提示词 / 技能的每个视图都有不带 `#` 的地址（`/skill/p/{name}`、`/skill/d/{name}` 等），由插件按路径渲染主题的 `skill` 模板并输出这一条自己的标题与摘要；聊天软件、社交平台抓预览时拿到的就是条目标题
- **管理端**：技能与分类的增删改查、发布 / 下架、搜索与预览，ZIP 可在线替换

## 安装

1. 从 [Releases](https://github.com/boommanpro/halo-plugin-skill-showcase/releases) 下载 `halo-plugin-skill-showcase-{version}.jar`
2. Halo Console → **插件** → **安装** → 上传 JAR，启用插件

## 使用

### 添加技能

安装后进入 Halo 后台，在插件管理页的 **Skill 展示** 标签下管理技能与分类：

| 类型 | 操作 |
|---|---|
| GitHub | 点击「GitHub 导入」，粘贴仓库地址（如 `anthropics/skills` 或 `github.com/owner/repo/tree/main/skills/xxx`），解析预览后选择分类导入；之后可随时「检查更新 / 同步」 |
| Markdown | 在编辑器中填写或粘贴 Markdown 内容 |
| ZIP | 上传 ZIP 文件（≤ 50MB，入口为 `index.html` 或 Markdown 文件），可自定义 slug；后续可「更新」重新上传 |
| 外链 | 填写外部 URL 地址 |

### 收藏提示词

在 **Prompt 收藏** 页签先建主题（名称、图标、颜色、排序），再在主题下新增提示词。提示词可填写来源名称与来源链接；发布后，主题模板页会提供这条提示词的页面链接与原文链接。

### 前台展示

插件不自带前台页面，前台由主题的自定义页面模板提供：

1. 确认主题提供 `skill` 页面模板，[halo-theme-boommanpro](https://github.com/boommanpro/halo-theme-boommanpro) 已内置
2. Console → **页面** → 新建页面，模板选择 **「Skill 技能中心」**（示例站的 slug 为 `skill`），发布

主题模板通过 `SkillFinder` Bean 或公开接口读取已发布的数据；技能包文件（Markdown、代码、演示站资源）由插件从 `/showcase/{name}/{path}` 提供。

插件 `>= 0.5.0` 且主题 `>= 1.8.0` 时，技能库页面下的每个视图都有可分享的真实地址（如 `/skill/p/{name}`），由插件按路径渲染主题的 `skill` 模板，分享到聊天软件时显示的是这一条自己的标题。地址与模型变量见[公开 API](docs/api.md#技能库页面的真实地址)，主题模板怎么配合见[使用说明](docs/usage.md#可分享的真实地址)。

## 文档

- [使用说明](docs/usage.md)：GitHub 导入与同步、ZIP 包结构、提示词的来源与链接、可分享的真实地址
- [公开 API](docs/api.md)
- [本地构建与开发](docs/development.md)

## 许可

[MIT](https://opensource.org/licenses/MIT)

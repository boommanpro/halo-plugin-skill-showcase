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

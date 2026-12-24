# 本地构建与开发

## 构建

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

## 本地开发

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
- 前台模板实现：[halo-theme-boommanpro](https://github.com/boommanpro/halo-theme-boommanpro) 的 `templates/skill.html`

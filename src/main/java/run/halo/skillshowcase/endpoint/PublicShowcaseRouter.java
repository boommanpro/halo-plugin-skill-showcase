package run.halo.skillshowcase.endpoint;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.HandlerFunction;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import run.halo.skillshowcase.dto.PromptTopicVo;
import run.halo.skillshowcase.dto.PromptVo;
import run.halo.skillshowcase.dto.SkillCategoryVo;
import run.halo.skillshowcase.dto.SkillVo;
import run.halo.skillshowcase.extension.Skill;
import run.halo.skillshowcase.service.PromptService;
import run.halo.skillshowcase.service.PromptTopicService;
import run.halo.skillshowcase.service.SkillCategoryService;
import run.halo.skillshowcase.service.SkillService;
import run.halo.skillshowcase.service.ZipExtractorService;

@Slf4j
@Component
@RequiredArgsConstructor
public class PublicShowcaseRouter implements RouterFunction<ServerResponse> {

    private static final String API_PREFIX = "/showcase-api";
    private static final String PUBLIC_PREFIX = "/showcase";

    private final SkillService skillService;
    private final SkillCategoryService categoryService;
    private final PromptService promptService;
    private final PromptTopicService promptTopicService;

    @Override
    public Mono<HandlerFunction<ServerResponse>> route(ServerRequest request) {
        String path = request.path();
        
        // Public API routes
        if (path.startsWith(API_PREFIX)) {
            return routeApi(request);
        }

        // /showcase/{name}...：只对外提供已发布包技能的文件，供主题页读取内容 / 预览演示站。
        // 插件不自带前台页面，其余 /showcase 路径一律不处理（返回 404）
        if (path.startsWith(PUBLIC_PREFIX)) {
            return routePackageFile(request);
        }

        return Mono.empty();
    }

    private Mono<HandlerFunction<ServerResponse>> routeApi(ServerRequest request) {
        String path = request.path();
        String relativePath = path.substring(API_PREFIX.length());
        
        // Match specific patterns first
        if (relativePath.matches("/skills/[^/]+/related")) {
            String name = extractPathSegment(relativePath, 2);
            request.attributes().put("name", name);
            return Mono.just(this::getRelatedSkills);
        }
        if (relativePath.matches("/skills/[^/]+/tree")) {
            String name = extractPathSegment(relativePath, 2);
            request.attributes().put("name", name);
            return Mono.just(this::getFileTree);
        }
        if (relativePath.matches("/skills/[^/]+/download")) {
            String name = extractPathSegment(relativePath, 2);
            request.attributes().put("name", name);
            return Mono.just(this::downloadZip);
        }
        if (relativePath.matches("/skills/[^/]+/view")) {
            String name = extractPathSegment(relativePath, 2);
            request.attributes().put("name", name);
            return Mono.just(this::countView);
        }
        if (relativePath.matches("/skills/[^/]+")) {
            String name = extractPathSegment(relativePath, 2);
            request.attributes().put("name", name);
            return Mono.just(this::getSkill);
        }
        if (relativePath.equals("/skills") || relativePath.equals("/skills/")) {
            return Mono.just(this::listSkills);
        }
        if (relativePath.equals("/prompt-topics") || relativePath.equals("/prompt-topics/")) {
            return Mono.just(this::listPromptTopics);
        }
        if (relativePath.equals("/prompts") || relativePath.equals("/prompts/")) {
            return Mono.just(this::listPrompts);
        }
        // 单条提示词：先匹配更具体的原文链接，再匹配单条 JSON
        if (relativePath.matches("/prompts/[^/]+/raw")) {
            String name = extractPathSegment(relativePath, 2);
            request.attributes().put("name", name);
            return Mono.just(this::getPromptRaw);
        }
        if (relativePath.matches("/prompts/[^/]+")) {
            String name = extractPathSegment(relativePath, 2);
            request.attributes().put("name", name);
            return Mono.just(this::getPrompt);
        }
        if (relativePath.equals("/categories") || relativePath.equals("/categories/")) {
            return Mono.just(this::listCategories);
        }
        if (relativePath.equals("/stats") || relativePath.equals("/stats/")) {
            return Mono.just(this::getStats);
        }
        
        return Mono.empty();
    }

    private String extractPathSegment(String path, int segmentIndex) {
        String[] parts = path.split("/");
        // parts[0] is empty string due to leading slash
        if (segmentIndex < parts.length) {
            return parts[segmentIndex];
        }
        return "";
    }

    /**
     * /showcase/{name} 与 /showcase/{name}/ 指向网站包的 index.html，
     * /showcase/{name}/{file} 读取包内文件；其余路径不处理。
     */
    private Mono<HandlerFunction<ServerResponse>> routePackageFile(ServerRequest request) {
        String relativePath = request.path().substring(PUBLIC_PREFIX.length());
        if (!relativePath.startsWith("/") || relativePath.length() <= 1) {
            return Mono.empty();
        }

        String afterSlash = relativePath.substring(1);
        int nextSlash = afterSlash.indexOf("/");
        String name = nextSlash < 0 ? afterSlash : afterSlash.substring(0, nextSlash);
        if (name.isBlank()) {
            return Mono.empty();
        }
        request.attributes().put("name", name);
        if (nextSlash < 0) {
            // /showcase/{name}
            return Mono.just(this::servePackageIndex);
        }
        // /showcase/{name}/ 或 /showcase/{name}/{file}
        request.attributes().put("rest", afterSlash.substring(nextSlash + 1));
        return Mono.just(this::serveShowcaseFile);
    }

    /**
     * 只有网站包（含 index.html）才有可直接打开的入口；
     * skillhub 风格的项目包没有独立页面，由主题的详情页浏览。
     */
    private Mono<ServerResponse> servePackageIndex(ServerRequest request) {
        String name = getPathVar(request, "name");
        return skillService.getPublicByName(name)
            .filter(s -> SkillService.isPackageType(s.sourceType()))
            .flatMap(s -> {
                Path dir = skillService.skillDir(name);
                Path index = dir.resolve("index.html");
                return Files.isRegularFile(index)
                    ? writeFile(index)
                    : ServerResponse.<ServerResponse>notFound().build();
            })
            .switchIfEmpty(ServerResponse.notFound().build());
    }

    private Mono<ServerResponse> listSkills(ServerRequest request) {
        String category = request.queryParam("category").orElse(null);
        if (category != null && !category.isBlank()) {
            return ServerResponse.ok().body(skillService.listPublishedByCategory(category), SkillVo.class);
        }
        return ServerResponse.ok().body(skillService.listPublished(), SkillVo.class);
    }

    private Mono<ServerResponse> getSkill(ServerRequest request) {
        String name = getPathVar(request, "name");
        return skillService.getPublicByName(name)
            .flatMap(vo -> ServerResponse.ok().bodyValue(vo))
            .switchIfEmpty(ServerResponse.notFound().build());
    }

    private Mono<ServerResponse> listCategories(ServerRequest request) {
        return ServerResponse.ok().body(categoryService.listAll(), SkillCategoryVo.class);
    }

    private Mono<ServerResponse> listPromptTopics(ServerRequest request) {
        return ServerResponse.ok().body(promptTopicService.listPublic(), PromptTopicVo.class);
    }

    private Mono<ServerResponse> listPrompts(ServerRequest request) {
        // 只返回已发布的提示词；topic 为空时返回全部
        String topic = request.queryParam("topic").orElse(null);
        return ServerResponse.ok().body(promptService.listPublished(topic), PromptVo.class);
    }

    private Mono<ServerResponse> getPrompt(ServerRequest request) {
        String name = getPathVar(request, "name");
        return promptService.getPublicByName(name)
            .flatMap(vo -> ServerResponse.ok().bodyValue(vo))
            .switchIfEmpty(ServerResponse.notFound().build());
    }

    /**
     * 提示词原文：text/plain 原样返回正文，供 AI 工具、curl 或脚本直接读取。
     * 未发布的提示词与不存在的一样返回 404。
     */
    private Mono<ServerResponse> getPromptRaw(ServerRequest request) {
        String name = getPathVar(request, "name");
        return promptService.getPublicByName(name)
            .flatMap(vo -> ServerResponse.ok()
                .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8))
                .header("X-Content-Type-Options", "nosniff")
                .bodyValue(vo.content() == null ? "" : vo.content()))
            .switchIfEmpty(ServerResponse.notFound().build());
    }

    private Mono<ServerResponse> getStats(ServerRequest request) {
        return ServerResponse.ok().body(skillService.getStats(), Map.class);
    }

    private Mono<ServerResponse> getRelatedSkills(ServerRequest request) {
        String name = getPathVar(request, "name");
        int limit = request.queryParam("limit").map(PublicShowcaseRouter::parseLimit).orElse(4);
        return ServerResponse.ok().body(skillService.getRelatedSkills(name, limit), SkillVo.class);
    }

    /**
     * 解析 limit 参数：非法输入回退默认值 4，并限制在 [1, 50] 防止异常与超大查询。
     */
    private static int parseLimit(String raw) {
        try {
            return Math.max(1, Math.min(50, Integer.parseInt(raw.trim())));
        } catch (NumberFormatException e) {
            return 4;
        }
    }

    private Mono<ServerResponse> getFileTree(ServerRequest request) {
        String name = getPathVar(request, "name");
        return skillService.getPublicByName(name)
            .filter(s -> SkillService.isPackageType(s.sourceType()))
            .flatMap(s -> ServerResponse.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(skillService.buildFileTree(name)))
            .switchIfEmpty(ServerResponse.notFound().build());
    }

    /**
     * Count a detail-page view. GET on purpose (anonymous role template only
     * grants "get" on non-resource URLs); errors never surface to the visitor.
     */
    private Mono<ServerResponse> countView(ServerRequest request) {
        String name = getPathVar(request, "name");
        return skillService.incrementViews(name)
            .flatMap(s -> ServerResponse.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(java.util.Map.of("views", s.views() != null ? s.views() : 0L)))
            .onErrorResume(e -> {
                log.debug("view count failed for {}: {}", name, e.getMessage());
                return ServerResponse.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(java.util.Map.of("views", 0L));
            })
            .switchIfEmpty(ServerResponse.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(java.util.Map.of("views", 0L)));
    }

    private Mono<ServerResponse> downloadZip(ServerRequest request) {
        String name = getPathVar(request, "name");
        return skillService.getPublicByName(name)
            .flatMap(s -> {
                byte[] bytes = skillService.zipContent(toExtension(s));
                String filename = name + "-" + (s.skillVersion() != null ? s.skillVersion() : "v1").replace('/', '_') + ".zip";
                return ServerResponse.ok()
                    .header("Content-Disposition", "attachment; filename=\"" + filename + "\"")
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .bodyValue(bytes);
            })
            // increment the download counter in the background; never let counter
            // errors break the download response
            .doOnSuccess(resp -> skillService.incrementDownloads(name)
                .doOnError(err -> log.warn("Failed to increment downloads for {}: {}",
                    name, err.getMessage()))
                .onErrorResume(err -> Mono.empty())
                .subscribe())
            .switchIfEmpty(ServerResponse.notFound().build());
    }

    /** Rebuild the minimal Skill extension view zipContent(Skill) expects. */
    private Skill toExtension(SkillVo vo) {
        Skill skill = new Skill();
        skill.getMetadata().setName(vo.name());
        Skill.Spec spec = new Skill.Spec();
        spec.setSourceType(vo.sourceType());
        spec.setContent(vo.content());
        if (vo.files() != null) {
            spec.setFiles(vo.files().stream()
                .map(f -> {
                    Skill.SkillFile sf = new Skill.SkillFile();
                    sf.setPath(f.path());
                    sf.setName(f.name());
                    sf.setLanguage(f.language());
                    sf.setContent(f.content());
                    sf.setSize(f.size());
                    return sf;
                })
                .collect(java.util.stream.Collectors.toList()));
        }
        skill.setSpec(spec);
        return skill;
    }

    private String getPathVar(ServerRequest request, String name) {
        Object val = request.attributes().get(name);
        return val != null ? val.toString() : request.pathVariable(name);
    }

    private Mono<ServerResponse> serveShowcaseFile(ServerRequest request) {
        String name = getPathVar(request, "name");
        String rest = request.attributes().getOrDefault("rest", "").toString();

        if (rest.isEmpty()) {
            return servePackageIndex(request);
        }

        String safe = ZipExtractorService.sanitizeForUrlPath(rest);
        if (safe == null) {
            return ServerResponse.badRequest().bodyValue("invalid path");
        }
        // 隐藏文件（.env / .git/config / .DS_Store 等）不对外提供，与文件树的过滤保持一致
        for (String seg : safe.split("/")) {
            if (SkillService.isHiddenOrMetaName(seg)) {
                return ServerResponse.notFound().build();
            }
        }
        // 仅已发布的包技能（ZIP 上传 / GitHub 导入）允许对外提供文件，防止草稿内容被匿名访问
        return skillService.getPublicByName(name)
            .filter(s -> SkillService.isPackageType(s.sourceType()))
            .flatMap(s -> {
                Path dir = skillService.skillDir(name);
                Path target = dir.resolve(safe).normalize();
                if (!target.startsWith(dir) || !Files.exists(target) || Files.isDirectory(target)) {
                    return ServerResponse.notFound().build();
                }
                return writeFile(target);
            })
            .switchIfEmpty(ServerResponse.notFound().build());
    }

    /**
     * 包文件跑在博客主域上但内容可能来自第三方，因此必须做来源隔离：
     * nosniff 防止 MIME 嗅探，HTML / SVG / XML 按类型加 CSP sandbox（HTML 刻意
     * 不带 allow-same-origin），并允许 sandbox 里的 opaque origin 页面 fetch
     * 同包内的兄弟文件（这些文件本身就是公开内容）。
     */
    private Mono<ServerResponse> writeFile(Path file) {
        String filename = file.getFileName().toString();
        Resource resource = new FileSystemResource(file);
        MediaType mediaType = MediaType.parseMediaType(
            ZipExtractorService.guessContentType(filename));
        ServerResponse.BodyBuilder builder = ServerResponse.ok()
            .header("X-Content-Type-Options", "nosniff")
            .contentType(mediaType);
        String sandbox = ZipExtractorService.sandboxPolicyFor(filename);
        if (sandbox != null) {
            builder.header("Content-Security-Policy", sandbox);
        }
        builder.header("Access-Control-Allow-Origin", "null");
        try {
            builder.header("Last-Modified", DateTimeFormatter.RFC_1123_DATE_TIME.format(
                Files.getLastModifiedTime(file).toInstant().atZone(ZoneOffset.UTC)));
        } catch (IOException ignored) {
            // 拿不到修改时间就跳过 Last-Modified，不影响响应
        }
        return builder.bodyValue(resource);
    }
}

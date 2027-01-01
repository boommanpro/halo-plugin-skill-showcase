package run.halo.skillshowcase.endpoint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.server.HandlerFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import run.halo.skillshowcase.dto.PromptVo;
import run.halo.skillshowcase.dto.SkillVo;
import run.halo.skillshowcase.service.PromptService;
import run.halo.skillshowcase.service.PromptTopicService;
import run.halo.skillshowcase.service.SkillCategoryService;
import run.halo.skillshowcase.service.SkillService;

/**
 * 插件不自带前台页面：/showcase 下只提供技能包文件，供主题的详情页读取。
 */
class PublicShowcaseRouterTest {

    private static final int OK = 200;
    private static final int NOT_FOUND = 404;
    /** 没有匹配的路由，由 Halo 返回 404。 */
    private static final int NO_ROUTE = -1;

    @TempDir
    Path skillDir;

    private SkillService skillService;
    private PromptService promptService;
    private PromptTopicService promptTopicService;
    private PublicShowcaseRouter router;

    private final Map<String, Object> attributes = new HashMap<>();
    private ServerRequest request;

    @BeforeEach
    void setUp() {
        skillService = mock(SkillService.class);
        promptService = mock(PromptService.class);
        promptTopicService = mock(PromptTopicService.class);
        router = new PublicShowcaseRouter(
            skillService, mock(SkillCategoryService.class), promptService, promptTopicService);

        request = mock(ServerRequest.class);
        when(request.attributes()).thenReturn(attributes);
        when(skillService.getPublicByName(anyString())).thenReturn(Mono.empty());
        when(promptService.getPublicByName(anyString())).thenReturn(Mono.empty());
        when(skillService.skillDir(anyString())).thenReturn(skillDir);
    }

    @Test
    void bundledPagesAreGone() throws Exception {
        for (String path : List.of("/showcase", "/showcase/", "/showcase//")) {
            assertThat(serve(path)).as(path).isEqualTo(NO_ROUTE);
        }
        // 这些地址现在只会被当成技能名，找不到对应技能就是 404，不再回落到内置页面
        for (String path : List.of("/showcase/categories", "/showcase/stats", "/showcase/prompts",
            "/showcase/prompts/writing", "/showcase/skill/x", "/showcase/category/y")) {
            assertThat(serve(path)).as(path).isEqualTo(NOT_FOUND);
        }
    }

    @Test
    void publicApiIsStillRouted() throws Exception {
        when(promptService.listPublished(null)).thenReturn(Mono.just(List.of()));
        when(promptTopicService.listPublic()).thenReturn(Mono.just(List.of()));

        assertThat(serve("/showcase-api/prompts")).isEqualTo(OK);
        assertThat(serve("/showcase-api/prompt-topics")).isEqualTo(OK);
    }

    @Test
    void singlePromptAndRawAreServed() throws Exception {
        when(promptService.getPublicByName("p1"))
            .thenReturn(Mono.just(prompt("p1", "你是一名周报助手")));

        assertThat(serve("/showcase-api/prompts/p1")).isEqualTo(OK);
        assertThat(attributes).containsEntry("name", "p1");

        ServerResponse raw = handle("/showcase-api/prompts/p1/raw");
        assertThat(raw.statusCode().value()).isEqualTo(OK);
        assertThat(attributes).containsEntry("name", "p1");
        // 原文必须是带 UTF-8 的纯文本，否则中文正文在浏览器里会乱码
        MediaType type = raw.headers().getContentType();
        assertThat(type).isNotNull();
        assertThat(type.isCompatibleWith(MediaType.TEXT_PLAIN)).isTrue();
        assertThat(type.getCharset()).isEqualTo(StandardCharsets.UTF_8);
    }

    @Test
    void missingOrUnpublishedPromptIsNotFound() throws Exception {
        // service 对未发布和不存在都返回空，路由层一律 404
        assertThat(serve("/showcase-api/prompts/nope")).isEqualTo(NOT_FOUND);
        assertThat(serve("/showcase-api/prompts/nope/raw")).isEqualTo(NOT_FOUND);
    }

    @Test
    void skillPackageFilesAreStillServed() throws Exception {
        SkillVo demo = skill("demo", "zip");
        Files.writeString(skillDir.resolve("SKILL.md"), "# demo");
        when(skillService.getPublicByName("demo")).thenReturn(Mono.just(demo));

        assertThat(serve("/showcase/demo/SKILL.md")).isEqualTo(OK);
        assertThat(attributes).containsEntry("name", "demo").containsEntry("rest", "SKILL.md");
        assertThat(serve("/showcase/demo/missing.md")).isEqualTo(NOT_FOUND);
        // 没有同名已发布技能时不对外提供文件
        assertThat(serve("/showcase/other/SKILL.md")).isEqualTo(NOT_FOUND);
    }

    @Test
    void websitePackageServesItsIndex() throws Exception {
        SkillVo site = skill("site", "zip");
        Files.writeString(skillDir.resolve("index.html"), "<html></html>");
        when(skillService.getPublicByName("site")).thenReturn(Mono.just(site));

        assertThat(serve("/showcase/site")).isEqualTo(OK);
        assertThat(serve("/showcase/site/")).isEqualTo(OK);
    }

    @Test
    void projectPackageHasNoStandalonePage() throws Exception {
        // skillhub 风格的包没有 index.html：文件可读，但没有可以直接打开的页面
        SkillVo hub = skill("hub", "zip");
        when(skillService.getPublicByName("hub")).thenReturn(Mono.just(hub));

        assertThat(serve("/showcase/hub")).isEqualTo(NOT_FOUND);
        assertThat(serve("/showcase/hub/")).isEqualTo(NOT_FOUND);
    }

    @Test
    void hiddenFilesAreNotFound() throws Exception {
        SkillVo demo = skill("demo", "zip");
        Files.writeString(skillDir.resolve(".env"), "SECRET=1");
        Files.createDirectories(skillDir.resolve(".git"));
        Files.writeString(skillDir.resolve(".git/config"), "[core]");
        Files.writeString(skillDir.resolve(".DS_Store"), "junk");
        when(skillService.getPublicByName("demo")).thenReturn(Mono.just(demo));

        // 与文件树一致的隐藏文件过滤：直接拼 URL 也读不到
        assertThat(serve("/showcase/demo/.env")).isEqualTo(NOT_FOUND);
        assertThat(serve("/showcase/demo/.git/config")).isEqualTo(NOT_FOUND);
        assertThat(serve("/showcase/demo/.DS_Store")).isEqualTo(NOT_FOUND);
        // 根 index 预览不受影响
        Files.writeString(skillDir.resolve("index.html"), "<html></html>");
        assertThat(serve("/showcase/demo/")).isEqualTo(OK);
    }

    @Test
    void fileResponsesCarryIsolationHeaders() throws Exception {
        SkillVo site = skill("site", "zip");
        Files.writeString(skillDir.resolve("index.html"), "<html></html>");
        Files.writeString(skillDir.resolve("chart.svg"), "<svg xmlns='http://www.w3.org/2000/svg'/>");
        Files.writeString(skillDir.resolve("data.json"), "{}");
        when(skillService.getPublicByName("site")).thenReturn(Mono.just(site));

        ServerResponse html = handle("/showcase/site/index.html");
        assertThat(html.statusCode().value()).isEqualTo(OK);
        assertThat(html.headers().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        // HTML 是第三方内容：sandbox 但刻意不带 allow-same-origin
        assertThat(html.headers().getFirst("Content-Security-Policy"))
            .isEqualTo("sandbox allow-scripts allow-forms allow-popups allow-modals");
        assertThat(html.headers().getFirst("Access-Control-Allow-Origin")).isEqualTo("null");
        assertThat(html.headers().getFirst("Last-Modified")).isNotNull();

        ServerResponse svg = handle("/showcase/site/chart.svg");
        assertThat(svg.headers().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(svg.headers().getFirst("Content-Security-Policy")).isEqualTo("sandbox");
        assertThat(svg.headers().getFirst("Access-Control-Allow-Origin")).isEqualTo("null");

        // 其他类型：nosniff + 跨域允许，但不需要 sandbox
        ServerResponse json = handle("/showcase/site/data.json");
        assertThat(json.statusCode().value()).isEqualTo(OK);
        assertThat(json.headers().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(json.headers().getFirst("Content-Security-Policy")).isNull();
        assertThat(json.headers().getFirst("Access-Control-Allow-Origin")).isEqualTo("null");

        // 根 index 走同一个 writeFile，也要带上隔离头
        ServerResponse index = handle("/showcase/site/");
        assertThat(index.statusCode().value()).isEqualTo(OK);
        assertThat(index.headers().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(index.headers().getFirst("Content-Security-Policy"))
            .isEqualTo("sandbox allow-scripts allow-forms allow-popups allow-modals");
        assertThat(index.headers().getFirst("Access-Control-Allow-Origin")).isEqualTo("null");
    }

    @Test
    void nonPackageSkillsAreNotFound() throws Exception {
        SkillVo notes = skill("notes", "markdown");
        when(skillService.getPublicByName("notes")).thenReturn(Mono.just(notes));

        assertThat(serve("/showcase/notes")).isEqualTo(NOT_FOUND);
        assertThat(serve("/showcase/notes/")).isEqualTo(NOT_FOUND);
    }

    @Test
    void pathsOutsidePackageRoutesAreIgnored() throws Exception {
        assertThat(serve("/skill")).isEqualTo(NO_ROUTE);
        assertThat(serve("/showcase-api")).isEqualTo(NO_ROUTE);
    }

    private SkillVo skill(String name, String sourceType) {
        SkillVo vo = mock(SkillVo.class);
        when(vo.name()).thenReturn(name);
        when(vo.sourceType()).thenReturn(sourceType);
        return vo;
    }

    private static PromptVo prompt(String name, String content) {
        return new PromptVo(name, 1L, "prompt " + name, "writing", "写作", "✍", "#000",
            content, null, List.of(), "炼金台 @Timojoy713", null, 0, true, null, null);
    }

    /** 走完路由并执行处理器，返回状态码；没有匹配的路由时返回 NO_ROUTE。 */
    private int serve(String path) throws Exception {
        ServerResponse response = handle(path);
        return response == null ? NO_ROUTE : response.statusCode().value();
    }

    private ServerResponse handle(String path) throws Exception {
        HandlerFunction<ServerResponse> handler = route(path).block();
        if (handler == null) {
            return null;
        }
        ServerResponse response = handler.handle(request).block();
        assertThat(response).as(path).isNotNull();
        return response;
    }

    private Mono<HandlerFunction<ServerResponse>> route(String path) {
        attributes.clear();
        when(request.path()).thenReturn(path);
        return router.route(request);
    }
}

package run.halo.skillshowcase.endpoint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.reactive.function.server.HandlerFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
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

    /** 走完路由并执行处理器，返回状态码；没有匹配的路由时返回 NO_ROUTE。 */
    private int serve(String path) throws Exception {
        HandlerFunction<ServerResponse> handler = route(path).block();
        if (handler == null) {
            return NO_ROUTE;
        }
        ServerResponse response = handler.handle(request).block();
        assertThat(response).as(path).isNotNull();
        return response.statusCode().value();
    }

    private Mono<HandlerFunction<ServerResponse>> route(String path) {
        attributes.clear();
        when(request.path()).thenReturn(path);
        return router.route(request);
    }
}

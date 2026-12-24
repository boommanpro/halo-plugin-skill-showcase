package run.halo.skillshowcase.endpoint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.server.HandlerFunction;
import org.springframework.web.reactive.function.server.RenderingResponse;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.content.SinglePage;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.Metadata;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.app.theme.TemplateNameResolver;
import run.halo.skillshowcase.dto.PromptTopicVo;
import run.halo.skillshowcase.dto.PromptVo;
import run.halo.skillshowcase.dto.SkillCategoryVo;
import run.halo.skillshowcase.dto.SkillVo;
import run.halo.skillshowcase.service.PromptService;
import run.halo.skillshowcase.service.PromptTopicService;
import run.halo.skillshowcase.service.SkillCategoryService;
import run.halo.skillshowcase.service.SkillService;

/**
 * 技能库页面的真实路径：按路径渲染主题的 skill 模板，并把这一条的标题、摘要交给模板。
 */
class SkillPageRouterTest {

    private static final int OK = 200;
    private static final int NOT_FOUND = 404;
    private static final int REDIRECT = 307;
    /** 没有匹配的路由，由 Halo 返回 404。 */
    private static final int NO_ROUTE = -1;

    private ReactiveExtensionClient client;
    private PromptService promptService;
    private PromptTopicService promptTopicService;
    private SkillService skillService;
    private SkillCategoryService categoryService;
    private TemplateNameResolver templateNameResolver;
    private SkillPageRouter router;

    private ServerRequest request;

    @BeforeEach
    void setUp() {
        client = mock(ReactiveExtensionClient.class);
        promptService = mock(PromptService.class);
        promptTopicService = mock(PromptTopicService.class);
        skillService = mock(SkillService.class);
        categoryService = mock(SkillCategoryService.class);
        templateNameResolver = mock(TemplateNameResolver.class);
        router = new SkillPageRouter(client, promptService, promptTopicService, skillService,
            categoryService, Optional.of(templateNameResolver));

        request = mock(ServerRequest.class);
        when(request.exchange()).thenReturn(mock(ServerWebExchange.class));
        when(templateNameResolver.isTemplateAvailableInTheme(any(), anyString()))
            .thenReturn(Mono.just(true));
        when(promptService.getPublicByName(anyString())).thenReturn(Mono.empty());
        when(promptTopicService.getByName(anyString())).thenReturn(Mono.empty());
        when(skillService.getPublicByName(anyString())).thenReturn(Mono.empty());
        when(categoryService.getByName(anyString())).thenReturn(Mono.empty());
        // 默认只有 /skill 这一个技能库页面
        pages(page("skill-page", "skill", "skill", true));
    }

    @Test
    void promptEntryCarriesItsOwnTitleAndSummary() throws Exception {
        when(promptService.getPublicByName("p1"))
            .thenReturn(Mono.just(prompt("p1", "一人公司 AI 变现顾问", "先逐个问清你的职业")));

        ServerResponse response = handle("/skill/p/p1");

        assertThat(response.statusCode().value()).isEqualTo(OK);
        assertThat(viewName(response)).isEqualTo("skill");
        // 不带 _templateId，否则 Halo 会按页面摘要重写 description
        assertThat(model(response)).doesNotContainKey("_templateId");
        assertThat(model(response)).containsKey("singlePage");
        assertThat(info(response)).containsEntry("title", "一人公司 AI 变现顾问 · 提示词")
            .containsEntry("heading", "一人公司 AI 变现顾问")
            .containsEntry("description", "先逐个问清你的职业")
            .containsEntry("type", "article")
            .containsEntry("base", "/skill")
            .containsEntry("path", "/p/p1")
            .containsEntry("found", true);
        assertThat(model(response)).doesNotContainKey("noindex");
    }

    @Test
    void promptSummaryFallsBackToAnExcerpt() throws Exception {
        String content = "# 周报助手\n\n你是一名周报助手，帮我    把流水账整理成周报。\n第二段不用出现在摘要里。";
        when(promptService.getPublicByName("p2"))
            .thenReturn(Mono.just(prompt("p2", "周报助手", content)));

        ServerResponse response = handle("/skill/p/p2/");

        assertThat(response.statusCode().value()).isEqualTo(OK);
        assertThat(info(response)).containsEntry("description", "# 周报助手 你是一名周报助手，帮我 把流水账整理成周报。 第二段不用出现在摘要里。")
            .containsEntry("body", content);
    }

    @Test
    void promptExcerptIsCutOnCodePointBoundaryAndBodyIsKeptWhole() throws Exception {
        // 全是 emoji：每个占两个 char，截断不能切成半个
        String content = "😀".repeat(200);
        when(promptService.getPublicByName("p3"))
            .thenReturn(Mono.just(prompt("p3", "表情", content)));

        ServerResponse response = handle("/skill/p/p3");

        String description = (String) info(response).get("description");
        // 120 个 emoji + 省略号，没有落单的代理项
        assertThat(description.codePointCount(0, description.length())).isEqualTo(121);
        assertThat(Character.isHighSurrogate(description.charAt(description.length() - 2))).isFalse();
        assertThat(info(response)).containsEntry("body", content);
    }

    @Test
    void blankHeadingFallsBackToName() throws Exception {
        when(promptService.getPublicByName("p4"))
            .thenReturn(Mono.just(prompt("p4", "  ", null, "正文")));

        ServerResponse response = handle("/skill/p/p4");

        // 显示名是空白时用条目的 name 当标题
        assertThat(info(response)).containsEntry("heading", "p4")
            .containsEntry("title", "p4 · 提示词")
            // 没有说明时用正文开头做摘要
            .containsEntry("description", "正文");
    }

    @Test
    void skillEntryUsesItsSummary() throws Exception {
        SkillVo skill = mock(SkillVo.class);
        when(skill.name()).thenReturn("avatar-3d");
        when(skill.displayName()).thenReturn("Avatar 3D 头像立体化技能");
        when(skill.summary()).thenReturn("把 2D 头像做成可交互的 3D 网页模型");
        when(skillService.getPublicByName("avatar-3d")).thenReturn(Mono.just(skill));

        ServerResponse response = handle("/skill/d/avatar-3d");

        assertThat(response.statusCode().value()).isEqualTo(OK);
        assertThat(info(response)).containsEntry("title", "Avatar 3D 头像立体化技能 · 技能")
            .containsEntry("heading", "Avatar 3D 头像立体化技能")
            .containsEntry("description", "把 2D 头像做成可交互的 3D 网页模型")
            .containsEntry("body", "把 2D 头像做成可交互的 3D 网页模型")
            .containsEntry("type", "article")
            .containsEntry("kind", "skill");
    }

    @Test
    void listViewsWithoutBodyAreWebsite() throws Exception {
        when(promptTopicService.getByName("life-mzlmbyez")).thenReturn(Mono.just(
            new PromptTopicVo("life-mzlmbyez", "生活与思考", null, "🌿", "#0f766e", 1, 2L)));
        when(categoryService.getByName("ai")).thenReturn(Mono.just(
            new SkillCategoryVo("ai", "AI", "AI相关", "📂", "#3b82f6", 0)));

        ServerResponse prompts = handle("/skill/prompts");
        assertThat(prompts.statusCode().value()).isEqualTo(OK);
        assertThat(info(prompts)).containsEntry("title", "提示词 · 技能库")
            .containsEntry("description", "值得复用的提示词，按主题整理，一键复制。")
            .containsEntry("type", "website")
            .containsEntry("body", "")
            .containsEntry("path", "/prompts");

        ServerResponse topic = handle("/skill/pt/life-mzlmbyez");
        assertThat(info(topic)).containsEntry("title", "生活与思考 · 提示词")
            // 主题没写说明时给一句兜底
            .containsEntry("description", "主题「生活与思考」下收藏的提示词")
            .containsEntry("path", "/pt/life-mzlmbyez");

        ServerResponse category = handle("/skill/c/ai");
        assertThat(info(category)).containsEntry("title", "AI · 技能库")
            .containsEntry("description", "AI相关")
            .containsEntry("path", "/c/ai");
    }

    @Test
    void missingOrUnpublishedEntriesRenderThePageWithNotFound() throws Exception {
        // service 对未发布和不存在都返回空
        for (String path : List.of("/skill/p/nope", "/skill/d/nope", "/skill/pt/nope",
            "/skill/c/nope")) {
            ServerResponse response = handle(path);
            assertThat(response.statusCode().value()).as(path).isEqualTo(NOT_FOUND);
            assertThat(viewName(response)).as(path).isEqualTo("skill");
            assertThat(model(response)).as(path).containsKey("noindex");
            assertThat(info(response)).as(path).containsEntry("found", false)
                .containsEntry("type", "website")
                .containsEntry("description", "");
        }
        assertThat(info(handle("/skill/p/nope"))).containsEntry("title", "未找到提示词");
        assertThat(info(handle("/skill/d/nope"))).containsEntry("title", "未找到技能");
    }

    @Test
    void onlyPublishedSkillPagesGetEntryRoutes() throws Exception {
        pages(
            page("skill-page", "skill", "skill", true),
            page("other-template", "life", "life", true),
            page("draft", "drafts", "skill", false),
            page("default-template", "about", null, true));

        assertThat(serve("/life/p/p1")).isEqualTo(NO_ROUTE);
        assertThat(serve("/drafts/p/p1")).isEqualTo(NO_ROUTE);
        assertThat(serve("/about/p/p1")).isEqualTo(NO_ROUTE);
        assertThat(serve("/nope/p/p1")).isEqualTo(NO_ROUTE);
        assertThat(serve("/skill/prompts")).isEqualTo(OK);
    }

    @Test
    void basePathFollowsThePageSlug() throws Exception {
        pages(page("skills-page", "skills", "skill", true));

        ServerResponse response = handle("/skills/prompts");

        assertThat(response.statusCode().value()).isEqualTo(OK);
        assertThat(info(response)).containsEntry("base", "/skills");
    }

    @Test
    void recycledPageHasNoEntryRoutes() throws Exception {
        SinglePage recycled = page("skill-page", "skill", "skill", true);
        recycled.getSpec().setDeleted(true);
        pages(recycled);

        assertThat(serve("/skill/prompts")).isEqualTo(NO_ROUTE);
    }

    @Test
    void themeWithoutSkillTemplateRedirectsToThePageItself() throws Exception {
        when(templateNameResolver.isTemplateAvailableInTheme(any(), anyString()))
            .thenReturn(Mono.just(false));

        ServerResponse response = handle("/skill/p/p1");

        assertThat(response.statusCode().value()).isEqualTo(REDIRECT);
        assertThat(response.headers().getLocation()).isEqualTo(URI.create("/skill"));
    }

    @Test
    void missingTemplateNameResolverSkipsTheTemplateCheck() throws Exception {
        SkillPageRouter bare = new SkillPageRouter(client, promptService, promptTopicService,
            skillService, categoryService, Optional.empty());
        when(request.path()).thenReturn("/skill/prompts");

        HandlerFunction<ServerResponse> handler = bare.route(request).block();

        assertThat(handler).isNotNull();
        assertThat(handler.handle(request).block().statusCode().value()).isEqualTo(OK);
    }

    @Test
    void incompleteOrForeignPathsAreIgnored() throws Exception {
        // p / d / pt / c 必须带名称；提示词列表不带名称
        for (String path : List.of("/skill", "/skill/", "/skill/p", "/skill/p/", "/skill/prompts/x",
            "/skill/x/p1", "/skill/p/a/b", "/showcase-api/prompts", "/post/p1")) {
            assertThat(serve(path)).as(path).isEqualTo(NO_ROUTE);
        }
    }

    private void pages(SinglePage... pages) {
        when(client.listAll(eq(SinglePage.class), any(ListOptions.class), any(Sort.class)))
            .thenReturn(Flux.just(pages));
    }

    private static SinglePage page(String name, String slug, String template, boolean published) {
        SinglePage page = new SinglePage();
        Metadata metadata = new Metadata();
        metadata.setName(name);
        if (published) {
            metadata.setLabels(Map.of(SinglePage.PUBLISHED_LABEL, "true"));
        }
        page.setMetadata(metadata);
        SinglePage.SinglePageSpec spec = new SinglePage.SinglePageSpec();
        spec.setTitle("Skill · 技能库");
        spec.setSlug(slug);
        spec.setTemplate(template);
        spec.setDeleted(false);
        page.setSpec(spec);
        return page;
    }

    private static PromptVo prompt(String name, String displayName, String content) {
        return prompt(name, displayName, null, content);
    }

    private static PromptVo prompt(String name, String displayName, String description,
        String content) {
        return new PromptVo(name, 1L, displayName, "life-mzlmbyez", "生活与思考", "🌿", "#0f766e",
            content, description, List.of(), "炼金台 @Timojoy713", null, 0, true, null, null);
    }

    private static String viewName(ServerResponse response) {
        return ((RenderingResponse) response).name();
    }

    private static Map<String, Object> model(ServerResponse response) {
        return ((RenderingResponse) response).model();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> info(ServerResponse response) {
        return (Map<String, Object>) model(response).get(SkillPageRouter.ROUTE_MODEL_KEY);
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
        when(request.path()).thenReturn(path);
        return router.route(request);
    }
}

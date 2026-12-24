package run.halo.skillshowcase.endpoint;

import java.lang.reflect.Method;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.HandlerFunction;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import run.halo.app.core.extension.content.SinglePage;
import run.halo.app.extension.ListOptions;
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
 * 技能库页面每个视图的真实路径：/{页面 slug}/prompts、/pt/{主题}、/c/{分类}、/p/{提示词}、/d/{技能}。
 *
 * <p>页面的站内跳转原来是 hash 路由（/skill#/p/xxx）。# 后面的部分不会发给服务器，分享到聊天软件时
 * 抓取方只能拿到 /skill 自己的标题。这里按路径把主题的 skill 模板再渲染一遍，把这一条的标题、摘要和
 * 首屏路由交给模板：不执行脚本的抓取方拿得到标题，浏览器直达也能直接进到对应的视图。
 */
@Component
@RequiredArgsConstructor
public class SkillPageRouter implements RouterFunction<ServerResponse> {

    /** 主题里技能库页面的自定义模板名；页面选了它才按技能库页面处理 */
    static final String SKILL_TEMPLATE = "skill";

    /** 模板里的变量名：主题的 skill.html 从这里读标题、分享信息和首屏路由 */
    static final String ROUTE_MODEL_KEY = "skillRoute";

    /** 让主题在 head 里输出 noindex */
    static final String NOINDEX_MODEL_KEY = "noindex";

    /** 分享摘要没有可用的内容时用的兜底长度 */
    private static final int DESCRIPTION_LIMIT = 120;

    private static final String PROMPTS_DESCRIPTION = "值得复用的提示词，按主题整理，一键复制。";

    /** /{页面 slug}/{视图} 或 /{页面 slug}/{视图}/{名称}，末尾的斜杠可有可无 */
    private static final Pattern ROUTE = Pattern.compile("^/([^/]+)/(prompts|p|d|pt|c)(?:/([^/]+))?/?$");

    private static final Method RENDER_METHOD = findRenderMethod();

    private final ReactiveExtensionClient client;
    private final PromptService promptService;
    private final PromptTopicService promptTopicService;
    private final SkillService skillService;
    private final SkillCategoryService categoryService;

    /** Halo 注入的模板名解析器；个别版本没有时跳过「主题里有没有这个模板」的检查 */
    private final Optional<TemplateNameResolver> templateNameResolver;

    @Override
    public Mono<HandlerFunction<ServerResponse>> route(ServerRequest request) {
        Matcher matcher = ROUTE.matcher(request.path());
        if (!matcher.matches()) {
            return Mono.empty();
        }
        String view = matcher.group(2);
        String name = matcher.group(3);
        // 提示词列表不带名称，其余四个视图必须带
        if ("prompts".equals(view) ? name != null : name == null) {
            return Mono.empty();
        }
        return skillPage(matcher.group(1))
            .flatMap(page -> response(request, page, view, name))
            .map(SkillPageRouter::fixed);
    }

    /**
     * 用了 skill 模板的已发布页面。技能库的真实路径以它的 slug 为准，主题页的 slug 改了也跟着对；
     * 页面没发布或被回收时这里也找不到，和页面本身的 404 一致。
     */
    private Mono<SinglePage> skillPage(String slug) {
        return client.listAll(SinglePage.class, new ListOptions(), Sort.unsorted())
            .filter(page -> page.getSpec() != null)
            .filter(SinglePage::isPublished)
            .filter(page -> !Boolean.TRUE.equals(page.getSpec().getDeleted()))
            .filter(page -> slug.equals(page.getSpec().getSlug()))
            .filter(page -> SKILL_TEMPLATE.equals(page.getSpec().getTemplate()))
            .next();
    }

    private Mono<ServerResponse> response(ServerRequest request, SinglePage page, String view,
        String name) {
        return routeInfo(page, view, name).flatMap(info -> {
            String base = (String) info.get("base");
            // 当前主题没有这个模板（比如临时切到了别的主题）时，退回页面本身的地址
            Mono<Boolean> available = templateNameResolver
                .map(resolver -> resolver.isTemplateAvailableInTheme(request.exchange(), SKILL_TEMPLATE))
                .orElse(Mono.just(true));
            return available.flatMap(inTheme -> Boolean.TRUE.equals(inTheme)
                ? render(page, info)
                : ServerResponse.temporaryRedirect(URI.create(base)).build());
        });
    }

    private Mono<ServerResponse> render(SinglePage page, Map<String, Object> info) {
        boolean found = Boolean.TRUE.equals(info.get("found"));
        Map<String, Object> model = new HashMap<>();
        model.put("name", page.getMetadata().getName());
        model.put("singlePage", page);
        model.put(ROUTE_MODEL_KEY, info);
        if (!found) {
            // 照常渲染页面，让脚本给出「不存在或未发布」的提示和返回按钮；状态码仍是 404，抓取方不会生成预览
            model.put(NOINDEX_MODEL_KEY, true);
        }
        // 不带 _templateId：带了的话 Halo 会按这个页面的摘要重写 description，分享出去的摘要又变回通用的
        return renderView(found ? ServerResponse.ok() : ServerResponse.status(HttpStatus.NOT_FOUND),
            SKILL_TEMPLATE, model);
    }

    /**
     * 用主题模板渲染。Spring 6（Halo 2.20–2.24）的 render 直接返回 ServerResponse，Spring 7（Halo 2.25 起）
     * 返回 Mono；插件声明支持 >= 2.20，两种返回值都要接得住，所以按反射调用，不把任何一种签名写进字节码。
     */
    private static Mono<ServerResponse> renderView(ServerResponse.BodyBuilder builder, String view,
        Map<String, Object> model) {
        if (RENDER_METHOD == null) {
            return Mono.error(new IllegalStateException("ServerResponse.BodyBuilder.render not found"));
        }
        try {
            Object rendered = RENDER_METHOD.invoke(builder, view, model);
            return rendered instanceof Mono<?> mono
                ? mono.cast(ServerResponse.class)
                : Mono.just((ServerResponse) rendered);
        } catch (ReflectiveOperationException e) {
            return Mono.error(e);
        }
    }

    /** 找不到方法时留到调用时再报错，不让类初始化失败 */
    private static Method findRenderMethod() {
        try {
            return ServerResponse.BodyBuilder.class.getMethod("render", String.class, Map.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    /** 这一条的标题、摘要和路由信息；不存在或未发布的条目也照样给一份，只是 found 为 false。 */
    private Mono<Map<String, Object>> routeInfo(SinglePage page, String view, String name) {
        String base = "/" + page.getSpec().getSlug();
        String path = "/" + view + (name == null ? "" : "/" + name);
        return switch (view) {
            case "p" -> promptService.getPublicByName(name)
                .map(prompt -> found(base, path, "prompt", prompt.name(),
                    firstNonBlank(prompt.displayName(), prompt.name()),
                    firstNonBlank(prompt.description(), excerpt(prompt.content())),
                    "article", prompt.content()))
                .defaultIfEmpty(missing(base, path, "未找到提示词"));
            case "d" -> skillService.getPublicByName(name)
                .map(skill -> found(base, path, "skill", skill.name(),
                    firstNonBlank(skill.displayName(), skill.name()),
                    firstNonBlank(skill.summary(), excerpt(skill.content())),
                    "article", skill.summary()))
                .defaultIfEmpty(missing(base, path, "未找到技能"));
            case "pt" -> promptTopicService.getByName(name)
                .map(topic -> found(base, path, "topic", topic.name(), topic.displayName(),
                    firstNonBlank(topic.description(), "主题「" + topic.displayName() + "」下收藏的提示词"),
                    "website", null))
                .defaultIfEmpty(missing(base, path, "未找到主题"));
            case "c" -> categoryService.getByName(name)
                .map(category -> found(base, path, "category", category.name(), category.displayName(),
                    firstNonBlank(category.description(), "分类「" + category.displayName() + "」下的技能"),
                    "website", null))
                .defaultIfEmpty(missing(base, path, "未找到分类"));
            default -> Mono.just(found(base, path, "prompts", null, "提示词",
                PROMPTS_DESCRIPTION, "website", null));
        };
    }

    /** 标题 = 条目标题 + 视图名；主题的 head 会在后面拼上站点名，和文章页保持一个格式 */
    private static Map<String, Object> found(String base, String path, String kind, String name,
        String heading, String description, String type, String body) {
        String title = isBlank(heading) ? "技能库" : heading.strip();
        Map<String, Object> info = new HashMap<>();
        info.put("base", base);
        info.put("path", path);
        info.put("kind", kind);
        info.put("name", name);
        info.put("found", true);
        info.put("heading", title);
        info.put("title", switch (kind) {
            case "prompt", "topic" -> title + " · 提示词";
            case "skill" -> title + " · 技能";
            default -> title + " · 技能库";
        });
        info.put("description", isBlank(description) ? "" : description.strip());
        info.put("type", type);
        info.put("body", isBlank(body) ? "" : body);
        return info;
    }

    private static Map<String, Object> missing(String base, String path, String title) {
        Map<String, Object> info = new HashMap<>();
        info.put("base", base);
        info.put("path", path);
        info.put("found", false);
        info.put("title", title);
        info.put("description", "");
        info.put("type", "website");
        info.put("body", "");
        return info;
    }

    private static HandlerFunction<ServerResponse> fixed(ServerResponse response) {
        return request -> Mono.just(response);
    }

    private static String excerpt(String text) {
        String flat = isBlank(text) ? "" : text.strip().replaceAll("\\s+", " ");
        // 按码点截断，别把 emoji 这类代理对切成两半
        if (flat.isEmpty() || flat.codePointCount(0, flat.length()) <= DESCRIPTION_LIMIT) {
            return flat;
        }
        return flat.substring(0, flat.offsetByCodePoints(0, DESCRIPTION_LIMIT)) + "…";
    }

    private static String firstNonBlank(String first, String fallback) {
        return isBlank(first) ? fallback : first.strip();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}

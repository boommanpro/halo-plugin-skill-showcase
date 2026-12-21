package run.halo.skillshowcase.endpoint;

import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.HandlerFunction;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;
import run.halo.skillshowcase.dto.PromptTopicVo;
import run.halo.skillshowcase.extension.PromptTopic;
import run.halo.skillshowcase.service.PromptTopicService;

@Component
public class PromptTopicEndpoint implements RouterFunction<ServerResponse> {

    private static final String BASE =
        "/apis/console.api.skill-showcase.halo.run/v1alpha1/prompt-topics";

    private final PromptTopicService service;

    public PromptTopicEndpoint(PromptTopicService service) {
        this.service = service;
    }

    private final RouterFunction<ServerResponse> delegate = RouterFunctions.route()
        .GET(BASE, this::list)
        .POST(BASE, this::create)
        .GET(BASE + "/{name}", this::get)
        .PUT(BASE + "/{name}", this::update)
        .DELETE(BASE + "/{name}", this::delete)
        .build();

    @Override
    public Mono<HandlerFunction<ServerResponse>> route(ServerRequest request) {
        return delegate.route(request);
    }

    private Mono<ServerResponse> list(ServerRequest request) {
        return ServerResponse.ok().body(service.listAll(), PromptTopicVo.class);
    }

    private Mono<ServerResponse> create(ServerRequest request) {
        return request.bodyToMono(PromptTopic.class)
            .flatMap(service::create)
            .flatMap(vo -> ServerResponse.ok().bodyValue(vo))
            .onErrorResume(ServerWebInputException.class, PromptTopicEndpoint::badRequest);
    }

    private Mono<ServerResponse> get(ServerRequest request) {
        String name = request.pathVariable("name");
        return service.getByName(name)
            .flatMap(vo -> ServerResponse.ok().bodyValue(vo))
            .switchIfEmpty(ServerResponse.notFound().build());
    }

    private Mono<ServerResponse> update(ServerRequest request) {
        String name = request.pathVariable("name");
        return request.bodyToMono(PromptTopic.class)
            .flatMap(topic -> service.update(name, topic))
            .flatMap(vo -> ServerResponse.ok().bodyValue(vo))
            // 仅「不存在」映射为 404，其余异常如实上抛
            .onErrorResume(IllegalArgumentException.class, e -> ServerResponse.notFound().build())
            .onErrorResume(ServerWebInputException.class, PromptTopicEndpoint::badRequest);
    }

    private Mono<ServerResponse> delete(ServerRequest request) {
        String name = request.pathVariable("name");
        return service.delete(name)
            .then(ServerResponse.ok().build())
            .onErrorResume(IllegalArgumentException.class, e -> ServerResponse.notFound().build())
            // 主题下还有提示词时返回 400，把原因带给前端
            .onErrorResume(ServerWebInputException.class, PromptTopicEndpoint::badRequest);
    }

    private static Mono<ServerResponse> badRequest(ServerWebInputException e) {
        return ServerResponse.badRequest().bodyValue(Map.of("detail", reasonOf(e)));
    }

    /** getReason() 是构造时传入的原文；getMessage() 会带上 "400 BAD_REQUEST ..." 前缀。 */
    private static String reasonOf(ServerWebInputException e) {
        return e.getReason() != null ? e.getReason() : String.valueOf(e.getMessage());
    }
}

package run.halo.skillshowcase.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.skillshowcase.dto.PromptVo;
import run.halo.skillshowcase.extension.Prompt;
import run.halo.skillshowcase.extension.PromptTopic;

@Service
public class PromptService {

    private static final Comparator<PromptVo> ORDER = Comparator
        .comparingInt((PromptVo p) -> p.sortOrder() != null ? p.sortOrder() : 0)
        .thenComparing(PromptVo::name);

    private final ReactiveExtensionClient client;

    public PromptService(ReactiveExtensionClient client) {
        this.client = client;
    }

    public Mono<PromptVo> create(Prompt prompt) {
        Prompt.Spec spec = prompt.getSpec();
        Mono<PromptVo> invalid = validationError(spec);
        if (invalid != null) {
            return invalid;
        }
        if (isBlank(prompt.getMetadata().getName()) && isBlank(prompt.getMetadata().getGenerateName())) {
            prompt.getMetadata().setGenerateName("prompt-");
        }
        if (spec.getCreatedAt() == null) {
            spec.setCreatedAt(Instant.now());
        }
        applyDefaults(spec);
        return requireTopic(spec.getTopic())
            .flatMap(ignored -> client.create(prompt))
            .flatMap(this::toVo);
    }

    public Mono<PromptVo> update(String name, Prompt prompt) {
        Prompt.Spec spec = prompt.getSpec();
        Mono<PromptVo> invalid = validationError(spec);
        if (invalid != null) {
            return invalid;
        }
        return client.fetch(Prompt.class, name)
            .switchIfEmpty(Mono.error(new IllegalArgumentException("Prompt not found: " + name)))
            .flatMap(existing -> requireTopic(spec.getTopic()).flatMap(ignored -> {
                prompt.getMetadata().setName(name);
                prompt.getMetadata().setVersion(existing.getMetadata().getVersion());
                spec.setCreatedAt(existing.getSpec().getCreatedAt());
                spec.setUpdatedAt(Instant.now());
                applyDefaults(spec);
                return client.update(prompt);
            }))
            .flatMap(this::toVo);
    }

    public Mono<Void> delete(String name) {
        return client.fetch(Prompt.class, name)
            .switchIfEmpty(Mono.error(new IllegalArgumentException("Prompt not found: " + name)))
            .flatMap(client::delete)
            .then();
    }

    public Mono<PromptVo> getByName(String name) {
        return client.fetch(Prompt.class, name).flatMap(this::toVo);
    }

    /** 前台用：只返回已发布的提示词；未发布和不存在一样返回空。 */
    public Mono<PromptVo> getPublicByName(String name) {
        return client.fetch(Prompt.class, name)
            .filter(p -> p.getSpec() != null && Boolean.TRUE.equals(p.getSpec().getPublished()))
            .flatMap(this::toVo);
    }

    /** 管理端用：全部提示词；topic 非空时只返回该主题下的。 */
    public Mono<List<PromptVo>> listAll(String topic) {
        return list(false, topic);
    }

    /** 前台用：只返回已发布的提示词；topic 非空时只返回该主题下的。 */
    public Mono<List<PromptVo>> listPublished(String topic) {
        return list(true, topic);
    }

    private Mono<List<PromptVo>> list(boolean publishedOnly, String topic) {
        String topicFilter = isBlank(topic) ? null : topic;
        return topicMap().flatMap(topics ->
            client.listAll(Prompt.class, new ListOptions(),
                    Sort.by(Sort.Order.asc("metadata.name")))
                .filter(p -> p.getSpec() != null)
                .filter(p -> !publishedOnly || Boolean.TRUE.equals(p.getSpec().getPublished()))
                .filter(p -> topicFilter == null || topicFilter.equals(p.getSpec().getTopic()))
                .map(p -> toVo(p, topics))
                .collectList()
                .map(list -> {
                    list.sort(ORDER);
                    return list;
                }));
    }

    private Mono<PromptTopic> requireTopic(String topic) {
        return client.fetch(PromptTopic.class, topic)
            .switchIfEmpty(Mono.error(
                new ServerWebInputException("Prompt topic not found: " + topic)));
    }

    private Mono<Map<String, PromptTopic>> topicMap() {
        return client.listAll(PromptTopic.class, new ListOptions(), Sort.unsorted())
            .collectMap(t -> t.getMetadata().getName());
    }

    private Mono<PromptVo> toVo(Prompt prompt) {
        return topicMap().map(topics -> toVo(prompt, topics));
    }

    /** 必填项缺失时返回一个 400 错误信号，校验通过返回 null。 */
    /** 必填项缺失时返回一个 400 错误信号，校验通过返回 null。 */
    private static Mono<PromptVo> validationError(Prompt.Spec spec) {
        if (spec == null || isBlank(spec.getDisplayName())) {
            return Mono.error(new ServerWebInputException("Prompt displayName is required"));
        }
        if (isBlank(spec.getTopic())) {
            return Mono.error(new ServerWebInputException("Prompt topic is required"));
        }
        if (isBlank(spec.getContent())) {
            return Mono.error(new ServerWebInputException("Prompt content is required"));
        }
        return null;
    }

    private static void applyDefaults(Prompt.Spec spec) {
        if (spec.getTags() == null) {
            spec.setTags(new ArrayList<>());
        }
        if (spec.getSortOrder() == null) {
            spec.setSortOrder(0);
        }
        if (spec.getPublished() == null) {
            spec.setPublished(true);
        }
        // 来源留空时存 null，前台不用再区分 "" 和 null
        spec.setSourceName(blankToNull(spec.getSourceName()));
        spec.setSourceUrl(blankToNull(spec.getSourceUrl()));
    }

    private static String blankToNull(String value) {
        return isBlank(value) ? null : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static PromptVo toVo(Prompt p, Map<String, PromptTopic> topics) {
        Prompt.Spec spec = p.getSpec();
        PromptTopic topic = spec.getTopic() == null ? null : topics.get(spec.getTopic());
        PromptTopic.Spec topicSpec = topic != null ? topic.getSpec() : null;
        return new PromptVo(
            p.getMetadata().getName(),
            p.getMetadata().getVersion(),
            spec.getDisplayName(),
            spec.getTopic(),
            topicSpec != null ? topicSpec.getDisplayName() : null,
            topicSpec != null ? topicSpec.getIcon() : null,
            topicSpec != null ? topicSpec.getColor() : null,
            spec.getContent(),
            spec.getDescription(),
            spec.getTags(),
            spec.getSourceName(),
            spec.getSourceUrl(),
            spec.getSortOrder(),
            spec.getPublished(),
            spec.getCreatedAt(),
            spec.getUpdatedAt()
        );
    }
}

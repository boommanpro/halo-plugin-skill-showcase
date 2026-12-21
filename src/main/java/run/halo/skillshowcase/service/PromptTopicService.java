package run.halo.skillshowcase.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;
import run.halo.app.extension.ListOptions;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.skillshowcase.dto.PromptTopicVo;
import run.halo.skillshowcase.extension.Prompt;
import run.halo.skillshowcase.extension.PromptTopic;

@Service
public class PromptTopicService {

    private static final Comparator<PromptTopicVo> ORDER = Comparator
        .comparingInt((PromptTopicVo t) -> t.sortOrder() != null ? t.sortOrder() : 0)
        .thenComparing(PromptTopicVo::name);

    private final ReactiveExtensionClient client;

    public PromptTopicService(ReactiveExtensionClient client) {
        this.client = client;
    }

    public Mono<PromptTopicVo> create(PromptTopic topic) {
        PromptTopic.Spec spec = topic.getSpec();
        if (spec == null || spec.getDisplayName() == null || spec.getDisplayName().isBlank()) {
            return Mono.error(new ServerWebInputException("PromptTopic displayName is required"));
        }
        if (isBlank(topic.getMetadata().getName()) && isBlank(topic.getMetadata().getGenerateName())) {
            topic.getMetadata().setGenerateName("prompt-topic-");
        }
        if (spec.getSortOrder() == null) {
            spec.setSortOrder(0);
        }
        return client.create(topic).map(t -> toVo(t, 0L));
    }

    public Mono<PromptTopicVo> update(String name, PromptTopic topic) {
        PromptTopic.Spec spec = topic.getSpec();
        if (spec == null || spec.getDisplayName() == null || spec.getDisplayName().isBlank()) {
            return Mono.error(new ServerWebInputException("PromptTopic displayName is required"));
        }
        return client.fetch(PromptTopic.class, name)
            .switchIfEmpty(Mono.error(new IllegalArgumentException("PromptTopic not found: " + name)))
            .flatMap(existing -> countPrompts(name).flatMap(count -> {
                topic.getMetadata().setName(name);
                topic.getMetadata().setVersion(existing.getMetadata().getVersion());
                if (spec.getSortOrder() == null) {
                    spec.setSortOrder(0);
                }
                return client.update(topic).map(t -> toVo(t, count));
            }));
    }

    /**
     * 主题下还有提示词时拒绝删除，避免留下没有主题的孤儿提示词。
     */
    public Mono<Void> delete(String name) {
        return client.fetch(PromptTopic.class, name)
            .switchIfEmpty(Mono.error(new IllegalArgumentException("PromptTopic not found: " + name)))
            .flatMap(topic -> countPrompts(name).flatMap(count -> {
                if (count > 0) {
                    return Mono.<Void>error(new ServerWebInputException(
                        "该主题下还有 " + count + " 条提示词，请先删除或移走"));
                }
                return client.delete(topic).then();
            }));
    }

    public Mono<PromptTopicVo> getByName(String name) {
        return client.fetch(PromptTopic.class, name)
            .flatMap(topic -> countPrompts(name).map(count -> toVo(topic, count)));
    }

    /** 管理端用：全部主题，promptCount 为该主题下的全部提示词数。 */
    public Mono<List<PromptTopicVo>> listAll() {
        return list(false);
    }

    /** 前台用：只返回至少有一条已发布提示词的主题，promptCount 只统计已发布的。 */
    public Mono<List<PromptTopicVo>> listPublic() {
        return list(true);
    }

    private Mono<List<PromptTopicVo>> list(boolean publishedOnly) {
        return client.listAll(Prompt.class, new ListOptions(), Sort.unsorted())
            .filter(p -> p.getSpec() != null)
            .filter(p -> !publishedOnly || Boolean.TRUE.equals(p.getSpec().getPublished()))
            .map(p -> p.getSpec().getTopic())
            .filter(topic -> topic != null)
            .collect(Collectors.groupingBy(topic -> topic, Collectors.counting()))
            .flatMap(this::listTopicsWithCounts)
            .map(list -> {
                if (publishedOnly) {
                    list.removeIf(vo -> vo.promptCount() == 0L);
                }
                list.sort(ORDER);
                return list;
            });
    }

    private Mono<List<PromptTopicVo>> listTopicsWithCounts(Map<String, Long> counts) {
        return client.listAll(PromptTopic.class, new ListOptions(),
                Sort.by(Sort.Order.asc("metadata.name")))
            .map(t -> toVo(t, counts.getOrDefault(t.getMetadata().getName(), 0L)))
            .collectList();
    }

    private Mono<Long> countPrompts(String topic) {
        return client.listAll(Prompt.class, new ListOptions(), Sort.unsorted())
            .filter(p -> p.getSpec() != null && topic.equals(p.getSpec().getTopic()))
            .count();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static PromptTopicVo toVo(PromptTopic t, Long promptCount) {
        PromptTopic.Spec spec = t.getSpec();
        return new PromptTopicVo(
            t.getMetadata().getName(),
            spec.getDisplayName(),
            spec.getDescription(),
            spec.getIcon(),
            spec.getColor(),
            spec.getSortOrder(),
            promptCount
        );
    }
}

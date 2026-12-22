package run.halo.skillshowcase.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Signal;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.skillshowcase.dto.PromptVo;
import run.halo.skillshowcase.extension.Prompt;
import run.halo.skillshowcase.extension.PromptTopic;

class PromptServiceTest {

    private ReactiveExtensionClient client;
    private PromptService promptService;

    private PromptTopic writing;
    private PromptTopic image;

    @BeforeEach
    void setUp() {
        client = mock(ReactiveExtensionClient.class);
        promptService = new PromptService(client);

        writing = topic("writing", "写作");
        image = topic("image", "生图");

        when(client.listAll(eq(PromptTopic.class), any(), any()))
            .thenReturn(Flux.just(writing, image));
        when(client.listAll(eq(Prompt.class), any(), any())).thenReturn(Flux.empty());
        when(client.fetch(eq(PromptTopic.class), anyString())).thenReturn(Mono.empty());
        when(client.fetch(eq(Prompt.class), anyString())).thenReturn(Mono.empty());
        when(client.create(any(Prompt.class)))
            .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(client.update(any(Prompt.class)))
            .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(client.delete(any(Prompt.class))).thenReturn(Mono.empty());
    }

    @Test
    void createAppliesDefaultsAndResolvesTopic() {
        when(client.fetch(eq(PromptTopic.class), eq("writing"))).thenReturn(Mono.just(writing));
        Prompt prompt = prompt("p1", "writing", null, null);

        PromptVo vo = promptService.create(prompt).block();

        assertThat(vo).isNotNull();
        assertThat(vo.published()).isTrue();
        assertThat(vo.sortOrder()).isZero();
        assertThat(prompt.getSpec().getTags()).isEmpty();
        assertThat(prompt.getSpec().getCreatedAt()).isNotNull();
        assertThat(vo.topicName()).isEqualTo("写作");
        assertThat(vo.topicIcon()).isEqualTo(writing.getSpec().getIcon());
        assertThat(vo.topicColor()).isEqualTo(writing.getSpec().getColor());
    }

    @Test
    void createFallsBackToGenerateName() {
        when(client.fetch(eq(PromptTopic.class), eq("writing"))).thenReturn(Mono.just(writing));
        Prompt prompt = prompt(null, "writing", true, 0);
        promptService.create(prompt).block();

        assertThat(prompt.getMetadata().getGenerateName()).isEqualTo("prompt-");
    }

    @Test
    void createRejectsMissingRequiredFields() {
        Prompt noContent = prompt("p1", "writing", true, 0);
        noContent.getSpec().setContent("  ");

        assertThat(errorOf(promptService.create(noContent)))
            .isInstanceOf(ServerWebInputException.class)
            .hasMessageContaining("content");

        Prompt noTopic = prompt("p2", "", true, 0);

        assertThat(errorOf(promptService.create(noTopic)))
            .isInstanceOf(ServerWebInputException.class)
            .hasMessageContaining("topic");
    }

    @Test
    void createRejectsUnknownTopic() {
        Prompt prompt = prompt("p1", "ghost", true, 0);

        assertThat(errorOf(promptService.create(prompt)))
            .isInstanceOf(ServerWebInputException.class)
            .hasMessageContaining("not found");
    }

    @Test
    void updateKeepsVersionAndCreationTime() {
        Prompt existing = prompt("p1", "writing", true, 0);
        existing.getMetadata().setVersion(3L);
        Instant createdAt = Instant.parse("2026-01-01T00:00:00Z");
        existing.getSpec().setCreatedAt(createdAt);
        when(client.fetch(eq(Prompt.class), eq("p1"))).thenReturn(Mono.just(existing));
        when(client.fetch(eq(PromptTopic.class), eq("writing"))).thenReturn(Mono.just(writing));

        Prompt incoming = prompt("p1", "writing", false, 5);
        incoming.getSpec().setContent("new content");
        incoming.getSpec().setSourceName("炼金台 @Timojoy713");
        PromptVo vo = promptService.update("p1", incoming).block();

        assertThat(vo).isNotNull();
        assertThat(vo.published()).isFalse();
        assertThat(vo.content()).isEqualTo("new content");
        assertThat(vo.sourceName()).isEqualTo("炼金台 @Timojoy713");
        assertThat(incoming.getMetadata().getVersion()).isEqualTo(3L);
        assertThat(incoming.getSpec().getCreatedAt()).isEqualTo(createdAt);
        assertThat(incoming.getSpec().getUpdatedAt()).isNotNull();
    }

    @Test
    void sourceIsKeptAndBlankSourceIsNormalized() {
        when(client.fetch(eq(PromptTopic.class), eq("writing"))).thenReturn(Mono.just(writing));
        Prompt prompt = prompt("p1", "writing", true, 0);
        prompt.getSpec().setSourceName("炼金台 @Timojoy713");
        prompt.getSpec().setSourceUrl("  ");

        PromptVo vo = promptService.create(prompt).block();

        assertThat(vo).isNotNull();
        assertThat(vo.sourceName()).isEqualTo("炼金台 @Timojoy713");
        // 空白链接存成 null，前台只用判断有没有值
        assertThat(vo.sourceUrl()).isNull();
        assertThat(prompt.getSpec().getSourceUrl()).isNull();
    }

    @Test
    void getPublicByNameHidesUnpublishedAndMissing() {
        when(client.fetch(eq(Prompt.class), eq("p1"))).thenReturn(Mono.just(prompt("p1", "writing", true, 0)));
        when(client.fetch(eq(Prompt.class), eq("draft"))).thenReturn(Mono.just(prompt("draft", "writing", false, 0)));

        assertThat(promptService.getPublicByName("p1").block()).isNotNull()
            .extracting(PromptVo::name).isEqualTo("p1");
        // 未发布与不存在对前台一个样
        assertThat(promptService.getPublicByName("draft").block()).isNull();
        assertThat(promptService.getPublicByName("nope").block()).isNull();
    }

    @Test
    void updateRejectsMissingPrompt() {
        Prompt incoming = prompt("p1", "writing", true, 0);

        assertThat(errorOf(promptService.update("p1", incoming)))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listPublishedHidesUnpublishedAndSortsByOrderThenName() {
        when(client.listAll(eq(Prompt.class), any(), any())).thenReturn(Flux.just(
            prompt("z-first", "writing", true, 0),
            prompt("a-second", "writing", true, 0),
            prompt("b-later", "image", true, 2),
            prompt("c-draft", "writing", false, 0),
            prompt("d-draft", "image", false, 1)));

        List<PromptVo> published = promptService.listPublished(null).block();
        List<PromptVo> all = promptService.listAll(null).block();

        assertThat(published).extracting(PromptVo::name)
            .containsExactly("a-second", "z-first", "b-later");
        assertThat(all).hasSize(5);
        assertThat(published.get(2).topicName()).isEqualTo("生图");
    }

    @Test
    void listFiltersByTopic() {
        when(client.listAll(eq(Prompt.class), any(), any())).thenReturn(Flux.just(
            prompt("p1", "writing", true, 0),
            prompt("p2", "image", true, 0),
            prompt("p3", "writing", false, 1)));

        List<PromptVo> result = promptService.listAll("writing").block();

        assertThat(result).extracting(PromptVo::name).containsExactly("p1", "p3");
        assertThat(promptService.listPublished("writing").block())
            .extracting(PromptVo::name).containsExactly("p1");
    }

    @Test
    void promptWithMissingTopicStillMaps() {
        when(client.listAll(eq(Prompt.class), any(), any()))
            .thenReturn(Flux.just(prompt("p1", "ghost", true, 0)));

        PromptVo vo = promptService.listPublished(null).block().get(0);

        assertThat(vo.topic()).isEqualTo("ghost");
        assertThat(vo.topicName()).isNull();
    }

    @Test
    void deleteRejectsMissingPrompt() {
        assertThat(errorOf(promptService.delete("nope")))
            .isInstanceOf(IllegalArgumentException.class);
    }

    private static Throwable errorOf(Mono<?> mono) {
        Signal<?> signal = mono.materialize().block();
        assertThat(signal).isNotNull();
        return signal.getThrowable();
    }

    private static PromptTopic topic(String name, String displayName) {
        PromptTopic topic = new PromptTopic();
        topic.getMetadata().setName(name);
        PromptTopic.Spec spec = new PromptTopic.Spec();
        spec.setDisplayName(displayName);
        spec.setIcon("icon-" + name);
        spec.setColor("#3b82f6");
        topic.setSpec(spec);
        return topic;
    }

    private static Prompt prompt(String name, String topic, Boolean published, Integer sortOrder) {
        Prompt prompt = new Prompt();
        prompt.getMetadata().setName(name);
        Prompt.Spec spec = new Prompt.Spec();
        spec.setDisplayName("prompt " + name);
        spec.setTopic(topic);
        spec.setContent("content of " + name);
        spec.setPublished(published);
        spec.setSortOrder(sortOrder);
        prompt.setSpec(spec);
        return prompt;
    }
}

package run.halo.skillshowcase.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Signal;
import run.halo.app.extension.ReactiveExtensionClient;
import run.halo.skillshowcase.dto.PromptTopicVo;
import run.halo.skillshowcase.extension.Prompt;
import run.halo.skillshowcase.extension.PromptTopic;

class PromptTopicServiceTest {

    private ReactiveExtensionClient client;
    private PromptTopicService topicService;

    private PromptTopic writing;
    private PromptTopic image;
    private PromptTopic empty;

    @BeforeEach
    void setUp() {
        client = mock(ReactiveExtensionClient.class);
        topicService = new PromptTopicService(client);

        // 元数据名按字母序：empty、image、writing；sortOrder 故意打乱，验证排序
        empty = topic("empty", "空主题", 0);
        image = topic("image", "生图", 2);
        writing = topic("writing", "写作", 1);

        when(client.listAll(eq(PromptTopic.class), any(), any()))
            .thenReturn(Flux.just(empty, image, writing));
        when(client.listAll(eq(Prompt.class), any(), any())).thenReturn(Flux.empty());
        when(client.fetch(eq(PromptTopic.class), anyString())).thenReturn(Mono.empty());
        when(client.create(any(PromptTopic.class)))
            .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(client.update(any(PromptTopic.class)))
            .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        when(client.delete(any(PromptTopic.class))).thenReturn(Mono.empty());
    }

    @Test
    void createRequiresDisplayName() {
        PromptTopic topic = topic("t1", null, 0);

        assertThat(errorOf(topicService.create(topic)))
            .isInstanceOf(ServerWebInputException.class);
    }

    @Test
    void createFallsBackToGenerateName() {
        PromptTopic topic = topic(null, "新主题", null);

        PromptTopicVo vo = topicService.create(topic).block();

        assertThat(vo).isNotNull();
        assertThat(topic.getMetadata().getGenerateName()).isEqualTo("prompt-topic-");
        assertThat(vo.sortOrder()).isZero();
    }

    @Test
    void listAllCountsEveryPromptAndSortsByOrder() {
        when(client.listAll(eq(Prompt.class), any(), any())).thenReturn(Flux.just(
            prompt("p1", "writing", true),
            prompt("p2", "writing", false),
            prompt("p3", "image", false)));

        List<PromptTopicVo> topics = topicService.listAll().block();

        // empty(0) < writing(1) < image(2)
        assertThat(topics).extracting(PromptTopicVo::name).containsExactly("empty", "writing", "image");
        assertThat(topics).extracting(PromptTopicVo::promptCount).containsExactly(0L, 2L, 1L);
    }

    @Test
    void listPublicKeepsOnlyTopicsWithPublishedPrompts() {
        when(client.listAll(eq(Prompt.class), any(), any())).thenReturn(Flux.just(
            prompt("p1", "writing", true),
            prompt("p2", "writing", false),
            prompt("p3", "image", false)));

        List<PromptTopicVo> topics = topicService.listPublic().block();

        assertThat(topics).hasSize(1);
        assertThat(topics.get(0).name()).isEqualTo("writing");
        assertThat(topics.get(0).promptCount()).isEqualTo(1L);
    }

    @Test
    void deleteIsBlockedWhilePromptsExist() {
        when(client.fetch(eq(PromptTopic.class), eq("writing"))).thenReturn(Mono.just(writing));
        when(client.listAll(eq(Prompt.class), any(), any()))
            .thenReturn(Flux.just(prompt("p1", "writing", true)));

        assertThat(errorOf(topicService.delete("writing")))
            .isInstanceOf(ServerWebInputException.class)
            .hasMessageContaining("1");

        verify(client, never()).delete(any(PromptTopic.class));
    }

    @Test
    void deleteSucceedsWhenNoPrompts() {
        when(client.fetch(eq(PromptTopic.class), eq("empty"))).thenReturn(Mono.just(empty));

        topicService.delete("empty").block();

        verify(client).delete(empty);
    }

    @Test
    void deleteRejectsMissingTopic() {
        assertThat(errorOf(topicService.delete("nope")))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void updateKeepsVersionAndCurrentPromptCount() {
        writing.getMetadata().setVersion(7L);
        when(client.fetch(eq(PromptTopic.class), eq("writing"))).thenReturn(Mono.just(writing));
        when(client.listAll(eq(Prompt.class), any(), any()))
            .thenReturn(Flux.just(prompt("p1", "writing", true)));

        PromptTopic incoming = topic("writing", "写作进阶", 3);
        PromptTopicVo vo = topicService.update("writing", incoming).block();

        assertThat(vo).isNotNull();
        assertThat(vo.displayName()).isEqualTo("写作进阶");
        assertThat(vo.promptCount()).isEqualTo(1L);
        assertThat(incoming.getMetadata().getVersion()).isEqualTo(7L);
    }

    private static Throwable errorOf(Mono<?> mono) {
        Signal<?> signal = mono.materialize().block();
        assertThat(signal).isNotNull();
        return signal.getThrowable();
    }

    private static PromptTopic topic(String name, String displayName, Integer sortOrder) {
        PromptTopic topic = new PromptTopic();
        topic.getMetadata().setName(name);
        PromptTopic.Spec spec = new PromptTopic.Spec();
        spec.setDisplayName(displayName);
        spec.setSortOrder(sortOrder);
        topic.setSpec(spec);
        return topic;
    }

    private static Prompt prompt(String name, String topic, boolean published) {
        Prompt prompt = new Prompt();
        prompt.getMetadata().setName(name);
        Prompt.Spec spec = new Prompt.Spec();
        spec.setDisplayName("prompt " + name);
        spec.setTopic(topic);
        spec.setContent("content");
        spec.setPublished(published);
        prompt.setSpec(spec);
        return prompt;
    }
}

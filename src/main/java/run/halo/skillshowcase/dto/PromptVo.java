package run.halo.skillshowcase.dto;

import java.time.Instant;
import java.util.List;

public record PromptVo(
        String name,
        Long version,
        String displayName,
        String topic,
        String topicName,
        String topicIcon,
        String topicColor,
        String content,
        String description,
        List<String> tags,
        String sourceName,
        String sourceUrl,
        Integer sortOrder,
        Boolean published,
        Instant createdAt,
        Instant updatedAt
) {}

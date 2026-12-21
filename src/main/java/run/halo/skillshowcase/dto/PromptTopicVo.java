package run.halo.skillshowcase.dto;

/**
 * promptCount：该主题下的提示词数。公开接口只统计已发布的提示词。
 */
public record PromptTopicVo(
        String name,
        String displayName,
        String description,
        String icon,
        String color,
        Integer sortOrder,
        Long promptCount
) {}

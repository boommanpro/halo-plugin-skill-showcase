package run.halo.skillshowcase.extension;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;
import run.halo.app.extension.Metadata;

/**
 * 提示词主题：一个主题下收纳多条 {@link Prompt}，字段与 {@link SkillCategory} 保持一致。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@GVK(group = "skill-showcase.halo.run",
     version = "v1alpha1",
     kind = "PromptTopic",
     plural = "prompttopics",
     singular = "prompttopic")
public class PromptTopic extends AbstractExtension {

    public PromptTopic() {
        setMetadata(new Metadata());
    }

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private Spec spec;

    @Data
    public static class Spec {
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 50)
        private String displayName;

        @Schema
        private String description;

        @Schema
        private String icon;

        @Schema
        private String color;

        @Schema
        private Integer sortOrder = 0;
    }
}

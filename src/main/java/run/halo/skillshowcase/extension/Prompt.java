package run.halo.skillshowcase.extension;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import run.halo.app.extension.AbstractExtension;
import run.halo.app.extension.GVK;
import run.halo.app.extension.Metadata;

@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@GVK(group = "skill-showcase.halo.run",
     version = "v1alpha1",
     kind = "Prompt",
     plural = "prompts",
     singular = "prompt")
public class Prompt extends AbstractExtension {

    public Prompt() {
        setMetadata(new Metadata());
    }

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    private Spec spec;

    @Data
    public static class Spec {
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 100)
        private String displayName;

        /**
         * 所属主题，存 PromptTopic 的 metadata.name。
         */
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        private String topic;

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        private String content;

        @Schema(maxLength = 500)
        private String description;

        @Schema
        private List<String> tags = new ArrayList<>();

        /**
         * 来源名称：这条提示词是谁的、出自哪里，例如作者、公众号或文章标题。
         */
        @Schema(maxLength = 100)
        private String sourceName;

        /**
         * 来源链接，收藏自他人时标注出处；可与 sourceName 搭配，也可单独使用。
         */
        @Schema(maxLength = 500)
        private String sourceUrl;

        @Schema
        private Integer sortOrder = 0;

        @Schema
        private Boolean published = true;

        @Schema
        private Instant createdAt;

        @Schema
        private Instant updatedAt;
    }
}

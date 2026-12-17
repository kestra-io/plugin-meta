package io.kestra.plugin.meta.muse;

import java.net.URI;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import io.kestra.core.models.annotations.Example;
import io.kestra.core.models.annotations.Plugin;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.Output;
import io.kestra.core.models.tasks.RunnableTask;
import io.kestra.core.runners.RunContext;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import lombok.Builder;
import lombok.Getter;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

@SuperBuilder
@Getter
@NoArgsConstructor
@ToString
@EqualsAndHashCode
@Schema(
    title = "Muse Image Generation",
    description = "Generate images using the Meta Muse Image API. If Contributor Mode is enabled in Meta, submitted content may be used to train or improve its models. Review Meta's data-use terms and avoid submitting sensitive or confidential information when this mode is enabled."
)
@Plugin(
    examples = {
        @Example(
            title = "Generate an image",
            full = true,
            code = """
                id: muse_image
                namespace: company.team

                tasks:
                  - id: generate
                    type: io.kestra.plugin.meta.muse.CreateImage
                    apiKey: "{{ secret('META_API_KEY') }}"
                    prompt: "A futuristic city at sunset"
                    n: 1
                    outputFormat: png
                """
        )
    }
)
public class CreateImage extends AbstractMuseImageTask implements RunnableTask<CreateImage.Output> {


    @Schema(
        title = "Prompt",
        description = "Text description of the image to generate."
    )
    @NotNull
    @NotBlank
    @PluginProperty(group = "main")
    protected Property<String> prompt;


    @Override
    public Output run(RunContext runContext) throws Exception {
        String resolvedPrompt = runContext.render(this.prompt).as(String.class).filter(value -> !value.isBlank()).orElseThrow(() -> new IllegalArgumentException("prompt is required."));
        ImageSettings settings = resolveImageSettings(runContext);
        Request payload = new Request(settings.model(), resolvedPrompt, settings.n(), settings.size(), "b64_json", settings.outputFormat());
        JsonNode root = postJson(runContext, "images/generations", payload);
        List<URI> imageUris = storeImages(runContext, root, "Muse Image API", settings.outputFormat());
        return Output.builder().images(imageUris).model(root.path("model").asText(settings.model())).outputFormat(root.path("output_format").asText(settings.outputFormat())).created(root.path("created").isNumber() ? root.path("created").asLong() : null).build();
    }
    public record Request(
        String model,
        String prompt,
        Integer n,
        String size,
        @JsonProperty("response_format") String responseFormat,
        @JsonProperty("output_format") String outputFormat
    ) {
    }

    @Builder
    @Getter
    public static class Output implements io.kestra.core.models.tasks.Output {

        @Schema(
            title = "Generated image URIs",
            description = "Kestra internal storage URIs of the generated images."
        )
        private final List<URI> images;

        @Schema(title = "Model", description = "Model used for image generation.")
        private final String model;

        @Schema(title = "Output format")
        private final String outputFormat;

        @Schema(title = "Creation timestamp")
        private final Long created;
    }
}

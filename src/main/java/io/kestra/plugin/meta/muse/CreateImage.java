package io.kestra.plugin.meta.muse;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import io.kestra.core.exceptions.IllegalVariableEvaluationException;
import io.kestra.core.http.HttpRequest;
import io.kestra.core.http.HttpResponse;
import io.kestra.core.http.client.HttpClient;
import io.kestra.core.models.annotations.Example;
import io.kestra.core.models.annotations.Plugin;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.Output;
import io.kestra.core.models.tasks.RunnableTask;
import io.kestra.core.runners.RunContext;
import io.kestra.core.serializers.JacksonMapper;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

@SuperBuilder
@Getter
@NoArgsConstructor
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
public class CreateImage extends AbstractMuseTask implements RunnableTask<CreateImage.Output> {

    private static final String DEFAULT_MODEL = "muse-image-1.0";

    @Schema(
        title = "Prompt",
        description = "Text description of the image to generate."
    )
    @NotNull
    @NotBlank
    @PluginProperty(group = "main")
    protected Property<String> prompt;

    @Schema(title = "Model", description = "Meta image generation model.")
    @Builder.Default
    @PluginProperty(group = "main")
    protected Property<String> model = Property.ofValue(DEFAULT_MODEL);

    @Schema(
        title = "Number of images",
        description = "Number of images to generate, from 1 to 10."
    )
    @Builder.Default
    @PluginProperty(group = "main")
    protected Property<Integer> n = Property.ofValue(1);

    @Schema(
        title = "Image size",
        description = "Requested aspect ratio, for example 1024x1024 or 1792x1024."
    )
    @PluginProperty(group = "main")
    protected Property<String> size;

    @Schema(
        title = "Output format",
        description = "Image format: webp, png, or jpeg."
    )
    @Builder.Default
    @PluginProperty(group = "main")
    protected Property<String> outputFormat = Property.ofValue("webp");

    @Override
    public Output run(RunContext runContext) throws Exception {
        String resolvedPrompt = runContext.render(this.prompt)
            .as(String.class)
            .filter(value -> !value.isBlank())
            .orElseThrow(() -> new IllegalArgumentException("'prompt' is required."));

        String resolvedModel = runContext.render(this.model)
            .as(String.class)
            .orElse(DEFAULT_MODEL);

        int resolvedN = runContext.render(this.n)
            .as(Integer.class)
            .orElse(1);

        if (resolvedN < 1 || resolvedN > 10) {
            throw new IllegalArgumentException("'n' must be between 1 and 10.");
        }

        String resolvedFormat = runContext.render(this.outputFormat)
            .as(String.class)
            .orElse("webp")
            .toLowerCase();

        if (!List.of("png", "jpeg", "webp").contains(resolvedFormat)) {
            throw new IllegalArgumentException(
                "'outputFormat' must be png, jpeg, or webp."
            );
        }

        String resolvedSize = runContext.render(this.size)
            .as(String.class)
            .orElse(null);

        Request payload = new Request(
            resolvedModel,
            resolvedPrompt,
            resolvedN,
            resolvedSize,
            "b64_json",
            resolvedFormat
        );

        String requestBody = JacksonMapper.ofJson()
            .writeValueAsString(payload);

        try (HttpClient httpClient = createHttpClient(runContext)) {
            HttpRequest request = createAuthenticatedRequestBuilder(runContext)
                .uri(buildUri(runContext, "images/generations"))
                .method("POST")
                .addHeader("Content-Type", "application/json")
                .body(
                    HttpRequest.StringRequestBody.builder()
                        .content(requestBody)
                        .build()
                )
                .build();

            HttpResponse<String> response = httpClient.request(
                request,
                String.class
            );

            int statusCode = response.getStatus().getCode();

            if (statusCode < 200 || statusCode >= 300) {
                throw new IllegalStateException(
                    "Muse Image API returned HTTP " + statusCode
                );
            }

            JsonNode root = JacksonMapper.ofJson()
                .readTree(response.getBody());

            JsonNode data = root.path("data");

            if (!data.isArray() || data.isEmpty()) {
                throw new IllegalStateException(
                    "Muse Image API returned no generated images."
                );
            }

            List<URI> imageUris = new ArrayList<>();

            for (JsonNode image : data) {
                String base64 = image.path("b64_json").asText(null);

                if (base64 == null || base64.isBlank()) {
                    throw new IllegalStateException(
                        "Muse Image API response did not contain image data."
                    );
                }

                byte[] imageBytes;

                try {
                    imageBytes = Base64.getDecoder().decode(base64);
                } catch (IllegalArgumentException e) {
                    throw new IllegalStateException(
                        "Muse Image API returned invalid Base64 image data.",
                        e
                    );
                }

                var tempFile = runContext.workingDir()
                    .createTempFile("." + resolvedFormat)
                    .toFile();

                Files.write(tempFile.toPath(), imageBytes);

                URI imageUri = runContext.storage().putFile(tempFile);
                imageUris.add(imageUri);
            }

            return Output.builder()
                .images(imageUris)
                .model(root.path("model").asText(resolvedModel))
                .outputFormat(root.path("output_format").asText(resolvedFormat))
                .created(root.path("created").isNumber()
                    ? root.path("created").asLong()
                    : null)
                .build();
        }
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

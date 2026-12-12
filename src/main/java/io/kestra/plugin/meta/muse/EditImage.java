package io.kestra.plugin.meta.muse;

import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import io.kestra.core.http.HttpRequest;
import io.kestra.core.http.HttpResponse;
import io.kestra.core.http.client.HttpClient;
import io.kestra.core.models.annotations.Example;
import io.kestra.core.models.annotations.Plugin;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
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
    title = "Muse Image Editing",
    description = "Edit existing images using the Meta Muse Image API. If Contributor Mode is enabled in Meta, submitted content may be used to train or improve its models. Review Meta's data-use terms and avoid submitting sensitive or confidential information when this mode is enabled."
)
@Plugin(
    examples = {
        @Example(
            title = "Edit an image",
            full = true,
            code = """
                id: muse_image_edit
                namespace: company.team

                tasks:
                  - id: edit
                    type: io.kestra.plugin.meta.muse.EditImage
                    apiKey: "{{ secret('META_API_KEY') }}"
                    image: "https://example.com/image.png"
                    prompt: "Add a red hat to the subject"
                    n: 1
                    outputFormat: png
                """
        )
    }
)
public class EditImage extends AbstractMuseTask implements RunnableTask<EditImage.Output> {

    private static final String DEFAULT_MODEL = "muse-image-1.0";

    @Schema(
        title = "Input image",
        description = "External HTTP/HTTPS image URL, Base64 data URL, or Kestra internal storage URI."
    )
    @NotNull
    @NotBlank
    @PluginProperty(group = "main")
    protected Property<String> image;

    @Schema(
        title = "Prompt",
        description = "Instructions describing how the input image should be edited."
    )
    @NotNull
    @NotBlank
    @PluginProperty(group = "main")
    protected Property<String> prompt;

    @Schema(title = "Model", description = "Meta image editing model.")
    @Builder.Default
    @PluginProperty(group = "main")
    protected Property<String> model = Property.ofValue(DEFAULT_MODEL);

    @Schema(
        title = "Number of images",
        description = "Number of edited images to generate, from 1 to 10."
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
        String resolvedImage = runContext.render(this.image)
            .as(String.class)
            .filter(value -> !value.isBlank())
            .orElseThrow(() -> new IllegalArgumentException("'image' is required."));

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
            .toLowerCase(Locale.ROOT);

        if (!List.of("png", "jpeg", "webp").contains(resolvedFormat)) {
            throw new IllegalArgumentException(
                "'outputFormat' must be png, jpeg, or webp."
            );
        }

        String resolvedSize = runContext.render(this.size)
            .as(String.class)
            .orElse(null);

        String imageUrl = resolveImageUrl(runContext, resolvedImage);

        Request payload = new Request(
            resolvedModel,
            resolvedPrompt,
            List.of(new ImageInput(imageUrl)),
            resolvedN,
            resolvedSize,
            "b64_json",
            resolvedFormat
        );

        String requestBody = JacksonMapper.ofJson()
            .writeValueAsString(payload);

        try (HttpClient httpClient = createHttpClient(runContext)) {
            HttpRequest request = createAuthenticatedRequestBuilder(runContext)
                .uri(buildUri(runContext, "images/edits"))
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
                    "Muse Image Edit API returned HTTP " + statusCode
                );
            }

            JsonNode root = JacksonMapper.ofJson()
                .readTree(response.getBody());

            JsonNode data = root.path("data");

            if (!data.isArray() || data.isEmpty()) {
                throw new IllegalStateException(
                    "Muse Image Edit API returned no edited images."
                );
            }

            List<URI> imageUris = new ArrayList<>();

            for (JsonNode editedImage : data) {
                String base64 = editedImage.path("b64_json").asText(null);

                if (base64 == null || base64.isBlank()) {
                    throw new IllegalStateException(
                        "Muse Image Edit API response did not contain image data."
                    );
                }

                byte[] imageBytes;

                try {
                    imageBytes = Base64.getDecoder().decode(base64);
                } catch (IllegalArgumentException e) {
                    throw new IllegalStateException(
                        "Muse Image Edit API returned invalid Base64 image data.",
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

    private String resolveImageUrl(
        RunContext runContext,
        String input
    ) throws Exception {

        if (input.startsWith("data:")) {
            return input;
        }

        URI inputUri = URI.create(input);
        String scheme = inputUri.getScheme();

        if ("http".equalsIgnoreCase(scheme)
            || "https".equalsIgnoreCase(scheme)) {
            return input;
        }

        String mimeType = resolveMimeType(inputUri);

        try (InputStream file = runContext.storage().getFile(inputUri)) {
            byte[] imageBytes = file.readAllBytes();

            if (imageBytes.length == 0) {
                throw new IllegalArgumentException(
                    "The input image stored in Kestra is empty."
                );
            }

            return "data:" + mimeType + ";base64,"
                + Base64.getEncoder().encodeToString(imageBytes);
        }
    }

    private String resolveMimeType(URI uri) {
        String path = uri.getPath();

        if (path == null) {
            throw new IllegalArgumentException(
                "Cannot determine the input image format."
            );
        }

        String lowerPath = path.toLowerCase(Locale.ROOT);

        if (lowerPath.endsWith(".png")) {
            return "image/png";
        }

        if (lowerPath.endsWith(".jpg") || lowerPath.endsWith(".jpeg")) {
            return "image/jpeg";
        }

        if (lowerPath.endsWith(".webp")) {
            return "image/webp";
        }

        throw new IllegalArgumentException(
            "Unsupported input image format. Supported formats: png, jpg, jpeg, webp."
        );
    }

    public record ImageInput(
        @JsonProperty("image_url") String imageUrl
    ) {
    }

    public record Request(
        String model,
        String prompt,
        List<ImageInput> images,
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
            title = "Edited image URIs",
            description = "Kestra internal storage URIs of the edited images."
        )
        private final List<URI> images;

        @Schema(title = "Model", description = "Model used for image editing.")
        private final String model;

        @Schema(title = "Output format")
        private final String outputFormat;

        @Schema(title = "Creation timestamp")
        private final Long created;
    }
}

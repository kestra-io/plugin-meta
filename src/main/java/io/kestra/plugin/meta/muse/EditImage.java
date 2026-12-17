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
public class EditImage extends AbstractMuseImageTask implements RunnableTask<EditImage.Output> {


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


    @Override
    public Output run(RunContext runContext) throws Exception {
        String resolvedImage = runContext.render(this.image).as(String.class).filter(value -> !value.isBlank()).orElseThrow(() -> new IllegalArgumentException("image is required."));
        String resolvedPrompt = runContext.render(this.prompt).as(String.class).filter(value -> !value.isBlank()).orElseThrow(() -> new IllegalArgumentException("prompt is required."));
        ImageSettings settings = resolveImageSettings(runContext);
        String imageUrl = resolveImageUrl(runContext, resolvedImage);
        Request payload = new Request(settings.model(), resolvedPrompt, List.of(new ImageInput(imageUrl)), settings.n(), settings.size(), "b64_json", settings.outputFormat());
        JsonNode root = postJson(runContext, "images/edits", payload);
        List<URI> imageUris = storeImages(runContext, root, "Muse Image Edit API", settings.outputFormat());
        return Output.builder().images(imageUris).model(root.path("model").asText(settings.model())).outputFormat(root.path("output_format").asText(settings.outputFormat())).created(root.path("created").isNumber() ? root.path("created").asLong() : null).build();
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

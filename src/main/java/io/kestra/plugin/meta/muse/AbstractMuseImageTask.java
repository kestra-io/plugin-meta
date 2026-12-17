package io.kestra.plugin.meta.muse;

import java.net.URI;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContext;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

@SuperBuilder
@Getter
@NoArgsConstructor
@ToString
@EqualsAndHashCode
public abstract class AbstractMuseImageTask extends AbstractMuseTask {
    protected static final String DEFAULT_MODEL = "muse-image-1.0";

    @Schema(title = "Model", description = """
        Meta image generation or editing model. Defaults to muse-image-1.0.
        """)
    @Builder.Default
    @PluginProperty(group = "main")
    protected Property<String> model = Property.ofValue(DEFAULT_MODEL);

    @Schema(title = "Number of images", description = """
        Number of images to generate, from 1 to 10. Defaults to 1.
        """)
    @Min(1)
    @Max(10)
    @Builder.Default
    @PluginProperty(group = "main")
    protected Property<Integer> n = Property.ofValue(1);

    @Schema(title = "Image size", description = """
        Requested aspect ratio, for example 1024x1024 or 1792x1024. If omitted, the API default is used.
        """)
    @PluginProperty(group = "main")
    protected Property<String> size;

    @Schema(title = "Output format", description = """
        Image format: PNG, JPEG, or WEBP. Defaults to WEBP.
        """)
    @Builder.Default
    @PluginProperty(group = "main")
    protected Property<OutputFormat> outputFormat = Property.ofValue(OutputFormat.WEBP);

    protected ImageSettings resolveImageSettings(RunContext runContext) throws Exception {
        String resolvedModel = runContext.render(this.model).as(String.class).orElse(DEFAULT_MODEL);
        int resolvedN = runContext.render(this.n).as(Integer.class).orElse(1);
        OutputFormat resolvedFormat = runContext.render(this.outputFormat).as(OutputFormat.class).orElse(OutputFormat.WEBP);
        String resolvedSize = runContext.render(this.size).as(String.class).orElse(null);
        return new ImageSettings(resolvedModel, resolvedN, resolvedSize, resolvedFormat.apiValue());
    }

    protected List<URI> storeImages(RunContext runContext, JsonNode root, String apiName, String format) throws Exception {
        JsonNode data = root.path("data");
        if (!data.isArray() || data.isEmpty()) {
            throw new IllegalStateException(apiName + " returned no images.");
        }
        List<URI> imageUris = new ArrayList<>();
        for (JsonNode image : data) {
            String base64 = image.path("b64_json").asText(null);
            if (base64 == null || base64.isBlank()) {
                throw new IllegalStateException(apiName + " response did not contain image data.");
            }
            var tempFile = runContext.workingDir().createTempFile("." + format).toFile();
            try (var encoded = new java.io.ByteArrayInputStream(base64.getBytes(java.nio.charset.StandardCharsets.US_ASCII)); var decoded = Base64.getDecoder().wrap(encoded)) {
                Files.copy(decoded, tempFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException(apiName + " returned invalid Base64 image data.", e);
            }
            imageUris.add(runContext.storage().putFile(tempFile));
        }
        return imageUris;
    }

    public enum OutputFormat {
        PNG, JPEG, WEBP;
        public String apiValue() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    protected record ImageSettings(String model, int n, String size, String outputFormat) {
    }
}

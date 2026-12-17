package io.kestra.plugin.meta.muse;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;

import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContext;
import io.kestra.core.runners.RunContextFactory;
import jakarta.inject.Inject;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EditImageTest extends AbstractMuseTest {

    @Inject
    private RunContextFactory runContextFactory;

    @Test
    void editImageSuccess() throws Exception {
        RunContext runContext = runContextFactory.of();

        String inputImage = "data:image/png;base64,SGVsbG8=";

        EditImage task = EditImage.builder()
            .apiKey(Property.ofValue("test-api-key"))
            .baseUrl(Property.ofValue(
                embeddedServer.getURL().toString() + "/v1"
            ))
            .image(Property.ofValue(inputImage))
            .prompt(Property.ofValue("Add a blue sky to the image"))
            .model(Property.ofValue("muse-image-1.0"))
            .n(Property.ofValue(1))
            .outputFormat(Property.ofValue(
                AbstractMuseImageTask.OutputFormat.PNG
            ))
            .build();

        EditImage.Output output = task.run(runContext);

        assertThat(output, notNullValue());
        assertThat(output.getImages(), hasSize(1));
        assertThat(output.getImages().get(0), notNullValue());
        assertThat(output.getModel(), is("muse-image-1.0"));
        assertThat(output.getOutputFormat(), is("png"));
        assertThat(output.getCreated(), is(1797072000L));

        assertThat(
            MockMuseApiServer.lastAuthorization,
            is("Bearer test-api-key")
        );

        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("\"model\":\"muse-image-1.0\"")
        );

        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("Add a blue sky to the image")
        );

        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("\"image_url\":\"" + inputImage + "\"")
        );

        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("\"output_format\":\"png\"")
        );
    }

    @Test
    void editImageResolvesInternalStorageUri() throws Exception {
        RunContext runContext = runContextFactory.of();

        var imageFile = runContext.workingDir()
            .createTempFile(".png")
            .toFile();

        Files.write(imageFile.toPath(), new byte[] { 1, 2, 3 });

        var imageUri = runContext.storage().putFile(imageFile);

        EditImage task = EditImage.builder()
            .apiKey(Property.ofValue("test-api-key"))
            .baseUrl(Property.ofValue(
                embeddedServer.getURL().toString() + "/v1"
            ))
            .image(Property.ofValue(imageUri.toString()))
            .prompt(Property.ofValue("Edit this image"))
            .model(Property.ofValue("muse-image-1.0"))
            .outputFormat(Property.ofValue(
                AbstractMuseImageTask.OutputFormat.PNG
            ))
            .build();

        task.run(runContext);

        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("data:image/png;base64,AQID")
        );
    }

    @Test
    void editImageRejectsEmptyResponse() throws Exception {
        MockMuseApiServer.emptyImageResponse = true;

        RunContext runContext = runContextFactory.of();

        EditImage task = EditImage.builder()
            .apiKey(Property.ofValue("test-api-key"))
            .baseUrl(Property.ofValue(
                embeddedServer.getURL().toString() + "/v1"
            ))
            .image(Property.ofValue("data:image/png;base64,SGVsbG8="))
            .prompt(Property.ofValue("Edit this image"))
            .model(Property.ofValue("muse-image-1.0"))
            .outputFormat(Property.ofValue(
                AbstractMuseImageTask.OutputFormat.PNG
            ))
            .build();

        var exception = assertThrows(
            IllegalStateException.class,
            () -> task.run(runContext)
        );

        assertThat(
            exception.getMessage(),
            containsString("empty response")
        );
    }

    @Test
    void editImageRejectsMalformedResponse() throws Exception {
        MockMuseApiServer.malformedImageResponse = true;

        RunContext runContext = runContextFactory.of();

        EditImage task = EditImage.builder()
            .apiKey(Property.ofValue("test-api-key"))
            .baseUrl(Property.ofValue(
                embeddedServer.getURL().toString() + "/v1"
            ))
            .image(Property.ofValue("data:image/png;base64,SGVsbG8="))
            .prompt(Property.ofValue("Edit this image"))
            .model(Property.ofValue("muse-image-1.0"))
            .outputFormat(Property.ofValue(
                AbstractMuseImageTask.OutputFormat.PNG
            ))
            .build();

        var exception = assertThrows(
            IllegalStateException.class,
            () -> task.run(runContext)
        );

        assertThat(
            exception.getMessage(),
            containsString("did not contain image data")
        );
    }
}

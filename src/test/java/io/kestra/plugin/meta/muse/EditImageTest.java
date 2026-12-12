package io.kestra.plugin.meta.muse;

import org.junit.jupiter.api.Test;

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

        String inputImage =
            "data:image/png;base64,SGVsbG8=";

        EditImage task = EditImage.builder()
            .apiKey(Property.ofValue("test-api-key"))
            .baseUrl(Property.ofValue(
                embeddedServer.getURL().toString() + "/v1"
            ))
            .image(Property.ofValue(inputImage))
            .prompt(Property.ofValue("Add a blue sky to the image"))
            .model(Property.ofValue("muse-image-1.0"))
            .n(Property.ofValue(1))
            .outputFormat(Property.ofValue("png"))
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
    void editImageRejectsInvalidImageCount() throws Exception {
        RunContext runContext = runContextFactory.of();

        EditImage task = EditImage.builder()
            .apiKey(Property.ofValue("test-api-key"))
            .baseUrl(Property.ofValue(
                embeddedServer.getURL().toString() + "/v1"
            ))
            .image(Property.ofValue(
                "data:image/png;base64,SGVsbG8="
            ))
            .prompt(Property.ofValue("Edit this image"))
            .n(Property.ofValue(11))
            .build();

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> task.run(runContext)
        );

        assertThat(
            exception.getMessage(),
            is("'n' must be between 1 and 10.")
        );

        assertThat(MockMuseApiServer.lastRequestBody, nullValue());
    }
}

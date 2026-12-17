package io.kestra.plugin.meta.muse;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContext;
import io.kestra.core.runners.RunContextFactory;
import jakarta.inject.Inject;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CreateImageTest extends AbstractMuseTest {

    @Inject
    private RunContextFactory runContextFactory;

    private CreateImage createTask(int n) {
        return CreateImage.builder()
            .apiKey(Property.ofValue("test-api-key"))
            .baseUrl(Property.ofValue(
                embeddedServer.getURL().toString() + "/v1"
            ))
            .prompt(Property.ofValue("A futuristic city at sunset"))
            .model(Property.ofValue("muse-image-1.0"))
            .n(Property.ofValue(n))
            .outputFormat(Property.ofExpression("{{ \"PNG\" }}"))
            .build();
    }

    @Test
    void createImageSuccess() throws Exception {
        RunContext runContext = runContextFactory.of();

        CreateImage task = createTask(1);

        CreateImage.Output output = task.run(runContext);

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
            containsString("A futuristic city at sunset")
        );

        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("\"n\":1")
        );

        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("\"output_format\":\"png\"")
        );
    }

    @Test
    void createImageAcceptsMaximumN() throws Exception {
        RunContext runContext = runContextFactory.of();

        CreateImage task = createTask(10);

        CreateImage.Output output = task.run(runContext);

        assertThat(output, notNullValue());
        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("\"n\":10")
        );
    }

    @Test
    void createImageRejectsNBelowMinimum() throws Exception {
        RunContext runContext = runContextFactory.of();

        CreateImage task = createTask(0);

        assertThrows(
            IllegalArgumentException.class,
            () -> task.run(runContext)
        );
    }

    @Test
    void createImageRejectsNAboveMaximum() throws Exception {
        RunContext runContext = runContextFactory.of();

        CreateImage task = createTask(11);

        assertThrows(
            IllegalArgumentException.class,
            () -> task.run(runContext)
        );
    }
}

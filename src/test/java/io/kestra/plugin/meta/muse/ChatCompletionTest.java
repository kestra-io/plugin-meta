package io.kestra.plugin.meta.muse;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.kestra.core.http.client.HttpClientResponseException;
import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContext;
import io.kestra.core.runners.RunContextFactory;
import jakarta.inject.Inject;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ChatCompletionTest extends AbstractMuseTest {

    @Inject
    private RunContextFactory runContextFactory;

    @Test
    void chatCompletionSuccess() throws Exception {
        RunContext runContext = runContextFactory.of();

        ChatCompletion task = ChatCompletion.builder()
            .apiKey(Property.ofValue("test-api-key"))
            .baseUrl(Property.ofValue(
                embeddedServer.getURL().toString() + "/v1"
            ))
            .model(Property.ofValue("muse-spark-1.3"))
            .messages(Property.ofValue(List.of(
                ChatCompletion.Message.builder()
                    .role("user")
                    .content("Explain REST APIs.")
                    .build()
            )))
            .build();

        ChatCompletion.Output output = task.run(runContext);

        assertThat(output, notNullValue());
        assertThat(output.getContent(),
            is("REST APIs allow applications to communicate."));
        assertThat(output.getModel(), is("muse-spark-1.3"));
        assertThat(output.getFinishReason(), is("stop"));
        assertThat(output.getPromptTokens(), is(12));
        assertThat(output.getCompletionTokens(), is(9));
        assertThat(output.getTotalTokens(), is(21));

        assertThat(MockMuseApiServer.lastAuthorization,
            is("Bearer test-api-key"));

        assertThat(MockMuseApiServer.lastRequestBody,
            containsString("\"model\":\"muse-spark-1.3\""));

        assertThat(MockMuseApiServer.lastRequestBody,
            containsString("Explain REST APIs."));
    }

    @Test
    void chatCompletionApiError() throws Exception {
        MockMuseApiServer.responseStatus = 500;

        RunContext runContext = runContextFactory.of();

        ChatCompletion task = ChatCompletion.builder()
            .apiKey(Property.ofValue("test-api-key"))
            .baseUrl(Property.ofValue(
                embeddedServer.getURL().toString() + "/v1"
            ))
            .messages(Property.ofValue(List.of(
                ChatCompletion.Message.builder()
                    .role("user")
                    .content("Hello")
                    .build()
            )))
            .build();

        HttpClientResponseException exception = assertThrows(
            HttpClientResponseException.class,
            () -> task.run(runContext)
        );

        assertThat(exception.getMessage(), containsString("500"));
    }

    @Test
    void chatCompletionRejectsEmptyMessages() throws Exception {
        RunContext runContext = runContextFactory.of();

        ChatCompletion task = ChatCompletion.builder()
            .apiKey(Property.ofValue("test-api-key"))
            .baseUrl(Property.ofValue(
                embeddedServer.getURL().toString() + "/v1"
            ))
            .messages(Property.ofValue(List.of()))
            .build();

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> task.run(runContext)
        );

        assertThat(exception.getMessage(),
            is("At least one message is required."));

        assertThat(MockMuseApiServer.lastRequestBody, nullValue());
    }
}

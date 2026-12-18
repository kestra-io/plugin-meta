package io.kestra.plugin.meta.muse;

import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContext;
import io.kestra.core.runners.RunContextFactory;
import io.kestra.core.junit.annotations.KestraTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

@KestraTest
@EnabledIfEnvironmentVariable(named = "META_API_KEY", matches = ".+")
class MuseApiIntegrationTest {

    @Inject
    private RunContextFactory runContextFactory;

    @Test
    void chatCompletionAgainstLiveApi() throws Exception {
        String apiKey = System.getenv("META_API_KEY");
        if (apiKey == null || apiKey.isBlank ()) {
            throw new IllegalStateException("META_API_KEY must be configured.");
        }

        RunContext runContext = runContextFactory.of();

        ChatCompletion task = ChatCompletion.builder()
            .apiKey(Property.ofValue(apiKey))
            .model(Property.ofValue("muse-spark-1.3"))
            .messages(Property.ofValue(java.util.List.of(
                ChatCompletion.Message.builder()
                    .role("user")
                    .content("Reply with exactly: Muse API integration test passed.")
                    .build()
            )))
            .build();

        ChatCompletion.Output output = task.run(runContext);

        assertThat(output, notNullValue());
        assertThat(output.getContent(), notNullValue());
        assertThat(output.getContent().isBlank (), is(false));
        assertThat(output.getModel(), is("muse-spark-1.3"));
    }
}

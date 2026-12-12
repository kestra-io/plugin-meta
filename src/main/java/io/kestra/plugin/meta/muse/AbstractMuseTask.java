package io.kestra.plugin.meta.muse;

import java.net.URI;
import java.time.Duration;

import io.kestra.core.exceptions.IllegalVariableEvaluationException;
import io.kestra.core.http.HttpRequest;
import io.kestra.core.http.client.HttpClient;
import io.kestra.core.http.client.configurations.HttpConfiguration;
import io.kestra.core.http.client.configurations.TimeoutConfiguration;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.Task;
import io.kestra.core.runners.RunContext;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

@SuperBuilder
@EqualsAndHashCode
@Getter
@NoArgsConstructor
@ToString(exclude = "apiKey")
public abstract class AbstractMuseTask extends Task {
    private static final String DEFAULT_BASE_URL = "https://api.meta.ai/v1";

    @Schema(title = "API Key", description = "Meta Muse API key used to authenticate requests.")
    @NotNull
    @PluginProperty(secret = true, group = "connection")
    protected Property<String> apiKey;

    @Schema(title = "Base URL", description = "Muse API base URL.")
    @Builder.Default
    @PluginProperty(group = "connection")
    protected Property<String> baseUrl = Property.ofValue(DEFAULT_BASE_URL);

    @Schema(title = "Connection timeout")
    @Builder.Default
    @PluginProperty(group = "advanced")
    protected Property<Duration> connectTimeout = Property.ofValue(Duration.ofSeconds(10));

    @Schema(title = "Read idle timeout")
    @Builder.Default
    @PluginProperty(group = "advanced")
    protected Property<Duration> readIdleTimeout = Property.ofValue(Duration.ofMinutes(5));

    protected String resolveApiKey(RunContext runContext) throws IllegalVariableEvaluationException {
        return runContext.render(this.apiKey).as(String.class)
            .filter(value -> !value.isBlank())
            .orElseThrow(() -> new IllegalArgumentException("'apiKey' is required."));
    }

    protected URI buildUri(RunContext runContext, String endpoint) throws IllegalVariableEvaluationException {
        String url = runContext.render(this.baseUrl).as(String.class).orElse(DEFAULT_BASE_URL);
        return URI.create(url.replaceAll("/+$", "") + "/" + endpoint.replaceAll("^/+", ""));
    }

    protected HttpClient createHttpClient(RunContext runContext) throws IllegalVariableEvaluationException {
        return HttpClient.builder()
            .runContext(runContext)
            .configuration(HttpConfiguration.builder()
                .timeout(TimeoutConfiguration.builder()
                    .connectTimeout(this.connectTimeout)
                    .readIdleTimeout(this.readIdleTimeout)
                    .build())
                .build())
            .build();
    }

    protected HttpRequest.HttpRequestBuilder createAuthenticatedRequestBuilder(RunContext runContext)
        throws IllegalVariableEvaluationException {
        return HttpRequest.builder()
            .addHeader("Authorization", "Bearer " + resolveApiKey(runContext))
            .addHeader("Accept", "application/json");
    }
}

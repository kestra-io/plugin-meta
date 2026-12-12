package io.kestra.plugin.meta.muse;

import java.util.List;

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
import jakarta.validation.constraints.NotNull;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

@SuperBuilder
@Getter
@NoArgsConstructor
@Schema(
    title = "Muse Chat Completion",
    description = "Generate conversational responses using the Meta Muse API. If Contributor Mode is enabled in Meta, submitted content may be used to train or improve its models. Review Meta's data-use terms and avoid submitting sensitive or confidential information when this mode is enabled."
)
@Plugin(
    examples = {
        @Example(
            title = "Generate a chat completion",
            full = true,
            code = """
                id: muse_chat_completion
                namespace: company.team

                tasks:
                  - id: chat
                    type: io.kestra.plugin.meta.muse.ChatCompletion
                    apiKey: "{{ secret('META_API_KEY') }}"
                    model: muse-spark-1.3
                    messages:
                      - role: system
                        content: You are a helpful assistant.
                      - role: user
                        content: Explain how REST APIs work.
                """
        )
    }
)
public class ChatCompletion extends AbstractMuseTask
    implements RunnableTask<ChatCompletion.Output> {

    private static final String DEFAULT_MODEL = "muse-spark-1.3";

    @Schema(
        title = "Model",
        description = "Meta Muse language model used for chat completion."
    )
    @Builder.Default
    @PluginProperty(group = "main")
    protected Property<String> model = Property.ofValue(DEFAULT_MODEL);

    @Schema(
        title = "Messages",
        description = "Conversation messages containing a role and text content."
    )
    @NotNull
    @PluginProperty(group = "main")
    protected Property<List<Message>> messages;

    @Override
    public Output run(RunContext runContext) throws Exception {

        List<Message> resolvedMessages = runContext.render(this.messages)
            .asList(Message.class);

        if (resolvedMessages == null || resolvedMessages.isEmpty()) {
            throw new IllegalArgumentException(
                "At least one message is required."
            );
        }

        for (Message message : resolvedMessages) {
            if (message == null
                || message.getRole() == null
                || message.getRole().isBlank()
                || message.getContent() == null
                || message.getContent().isBlank()) {

                throw new IllegalArgumentException(
                    "Every message must have a non-empty role and content."
                );
            }
        }

        String resolvedModel = runContext.render(this.model)
            .as(String.class)
            .filter(value -> !value.isBlank())
            .orElse(DEFAULT_MODEL);

        Request payload = new Request(
            resolvedModel,
            resolvedMessages
        );

        String requestBody = JacksonMapper.ofJson()
            .writeValueAsString(payload);

        try (HttpClient httpClient = createHttpClient(runContext)) {

            HttpRequest request = createAuthenticatedRequestBuilder(runContext)
                .uri(buildUri(runContext, "chat/completions"))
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
                    "Muse Chat API returned HTTP " + statusCode
                );
            }

            JsonNode root = JacksonMapper.ofJson()
                .readTree(response.getBody());

            JsonNode choices = root.path("choices");

            if (!choices.isArray() || choices.isEmpty()) {
                throw new IllegalStateException(
                    "Muse Chat API returned no completion choices."
                );
            }

            JsonNode choice = choices.get(0);
            JsonNode message = choice.path("message");
            JsonNode usage = root.path("usage");

            String content = message.path("content").asText(null);

            if (content == null) {
                throw new IllegalStateException(
                    "Muse Chat API response did not contain message content."
                );
            }

            return Output.builder()
                .content(content)
                .model(root.path("model").asText(resolvedModel))
                .finishReason(choice.path("finish_reason").asText(null))
                .promptTokens(readInteger(usage, "prompt_tokens"))
                .completionTokens(readInteger(usage, "completion_tokens"))
                .totalTokens(readInteger(usage, "total_tokens"))
                .build();
        }
    }

    private static Integer readInteger(JsonNode node, String field) {
        JsonNode value = node.path(field);

        return value.isNumber() ? value.asInt() : null;
    }

    public record Request(
        String model,
        List<Message> messages
    ) {
    }

    @Builder
    @Getter
    public static class Message {

        private final String role;

        private final String content;
    }

    @Builder
    @Getter
    public static class Output implements io.kestra.core.models.tasks.Output {

        @Schema(title = "Generated content")
        @JsonProperty("content")
        private final String content;

        @Schema(title = "Model used")
        @JsonProperty("model")
        private final String model;

        @Schema(title = "Completion finish reason")
        @JsonProperty("finishReason")
        private final String finishReason;

        @Schema(title = "Prompt token count")
        @JsonProperty("promptTokens")
        private final Integer promptTokens;

        @Schema(title = "Completion token count")
        @JsonProperty("completionTokens")
        private final Integer completionTokens;

        @Schema(title = "Total token count")
        @JsonProperty("totalTokens")
        private final Integer totalTokens;
    }
}

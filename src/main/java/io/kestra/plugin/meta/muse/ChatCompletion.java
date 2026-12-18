package io.kestra.plugin.meta.muse;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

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
@Schema(
    title = "Muse Chat Completion",
    description = """
        Generate conversational responses using the Meta Muse API.
        If Contributor Mode is enabled in Meta, submitted content may be used
        to train or improve its models. Review Meta's data-use terms and avoid
        submitting sensitive or confidential information when this mode is enabled.
        """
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

    @Schema(title = "Model", description = """
        Meta Muse language model used to generate conversational responses.
        Defaults to muse-spark-1.3.
        """)
    @Builder.Default
    @PluginProperty(group = "main")
    protected Property<String> model = Property.ofValue(DEFAULT_MODEL);

    @Schema(title = "Messages", description = """
        Ordered conversation messages sent to the Muse Chat API.
        Each message contains a role and its corresponding text content.
        At least one non-empty message is required.
        """)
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

        JsonNode root = postJson(runContext, "chat/completions", payload);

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

        @Schema(title = "Role", description = """
            Message role identifying the speaker, such as system, user,
            or assistant.
            """)
        private final String role;

        @Schema(title = "Content", description = """
            Text content of the conversation message. Must not be blank.
            """)
        private final String content;
    }

    @Builder
    @Getter
    public static class Output implements io.kestra.core.models.tasks.Output {

        @Schema(title = "Generated content", description = """
            Text generated by the Muse Chat API.
            """)
        @JsonProperty("content")
        private final String content;

        @Schema(title = "Model used", description = """
            Model identifier returned by the Muse Chat API.
            """)
        @JsonProperty("model")
        private final String model;

        @Schema(title = "Completion finish reason", description = """
            Reason the model stopped generating the completion.
            """)
        @JsonProperty("finishReason")
        private final String finishReason;

        @Schema(title = "Prompt token count", description = """
            Number of tokens used by the input messages, when provided.
            """)
        @JsonProperty("promptTokens")
        private final Integer promptTokens;

        @Schema(title = "Completion token count", description = """
            Number of tokens generated in the completion, when provided.
            """)
        @JsonProperty("completionTokens")
        private final Integer completionTokens;

        @Schema(title = "Total token count", description = """
            Total number of prompt and completion tokens, when provided.
            """)
        @JsonProperty("totalTokens")
        private final Integer totalTokens;
    }
}

package io.kestra.plugin.meta.muse;

import java.io.InputStream;
import java.io.PushbackInputStream;
import java.net.URI;
import java.util.List;
import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;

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
    title = "Muse Audio Transcription",
    description = "Transcribe audio using the Meta Muse Audio API. If Contributor Mode is enabled in Meta, submitted content may be used to train or improve its models. Review Meta's data-use terms and avoid submitting sensitive or confidential information when this mode is enabled."
)
@Plugin(
    examples = {
        @Example(
            title = "Transcribe an audio file",
            full = true,
            code = """
                id: muse_transcription
                namespace: company.team

                inputs:
                  - id: audio
                    type: FILE

                tasks:
                  - id: transcribe
                    type: io.kestra.plugin.meta.muse.TranscribeAudio
                    apiKey: "{{ secret('META_API_KEY') }}"
                    audio: "{{ inputs.audio }}"
                    mode: DIARIZATION
                """
        )
    }
)
public class TranscribeAudio extends AbstractMuseTask
    implements RunnableTask<TranscribeAudio.Output> {

    private static final String DEFAULT_MODEL = "muse-voice-transcribe-1.0";

    @Schema(
        title = "Audio file",
        description = "Kestra storage URI of the audio file to transcribe."
    )
    @NotNull
    @PluginProperty(group = "source", internalStorageURI = true)
    private Property<String> audio;

    @Schema(
        title = "Model",
        description = """
        Muse audio transcription model. Defaults to muse-voice-transcribe-1.0.
        """
    )
    @Builder.Default
    @PluginProperty(group = "main")
    private Property<String> model =
        Property.ofValue(DEFAULT_MODEL);

    @Schema(
        title = "Transcription mode",
        description = """
        Transcription mode: PUSH_TO_TALK, ENDPOINTING, or DIARIZATION. Defaults to PUSH_TO_TALK.
        """
    )
    @Builder.Default
    @PluginProperty(group = "main")
    private Property<Mode> mode =
        Property.ofValue(Mode.PUSH_TO_TALK);

    public enum Mode {
        PUSH_TO_TALK,
        ENDPOINTING,
        DIARIZATION
    }

    @Override
    public Output run(RunContext runContext)
        throws Exception {

        String audioValue = runContext.render(this.audio)
            .as(String.class)
            .filter(value -> !value.isBlank())
            .orElseThrow(() ->
                new IllegalArgumentException("'audio' is required.")
            );

        String modelValue = runContext.render(this.model)
            .as(String.class)
            .filter(value -> !value.isBlank())
            .orElse(DEFAULT_MODEL);

        Mode modeValue = runContext.render(this.mode)
            .as(Mode.class)
            .orElse(Mode.PUSH_TO_TALK);

        String modeValueForApi = modeValue.name();

        URI audioUri = URI.create(audioValue);

        try (PushbackInputStream audioStream = new PushbackInputStream(runContext.storage().getFile(audioUri));
             HttpClient httpClient = createHttpClient(runContext)) {
            int firstByte = audioStream.read();
            if (firstByte == -1) {
                throw new IllegalArgumentException("The supplied audio file is empty.");
            }
            audioStream.unread(firstByte);

            TranscriptionRequest payload = new TranscriptionRequest(modelValue, "WAV", modeValueForApi);
            String requestJson = JacksonMapper.ofJson().writeValueAsString(payload);

            HttpEntity multipartEntity = MultipartEntityBuilder.create()
                .addTextBody("request", requestJson, ContentType.APPLICATION_JSON)
                .addBinaryBody("audio", audioStream, ContentType.create("audio/wav"), "audio.wav")
                .build();

            HttpRequest request =
                createAuthenticatedRequestBuilder(runContext)
                    .uri(buildUri(runContext, "asr/transcribe"))
                    .method("POST")
                    .body(HttpRequest.RequestBody.from(multipartEntity))
                    .build();

            HttpResponse<String> response =
                httpClient.request(request, String.class);

            String responseBody = response.getBody();
            if (responseBody == null || responseBody.isBlank()) {
                throw new IllegalStateException("empty response from Muse API");
            }

            JsonNode root = JacksonMapper.ofJson()
                .readTree(responseBody);

            List<Turn> turns = JacksonMapper.ofJson()
                .convertValue(
                    root.path("turns"),
                    JacksonMapper.ofJson().getTypeFactory()
                        .constructCollectionType(List.class, Turn.class)
                );

            return Output.builder()
                .sessionId(root.path("sessionId").asText(null))
                .transcript(root.path("transcript").asText(null))
                .audioDurationMs(
                    root.path("audioDurationMs").isNumber()
                        ? root.path("audioDurationMs").asLong()
                        : null
                )
                .turns(turns)
                .model(root.path("model").asText(modelValue))
                .build();
        }
    }

    private record TranscriptionRequest(
        @JsonProperty("model") String model,
        @JsonProperty("audioEncoding") String audioEncoding,
        @JsonProperty("mode") String mode
    ) {
    }

    public record Turn(
        @Schema(description = "Unique identifier of the transcription turn.")
        @JsonProperty("turnId") Integer turnId,
        @Schema(description = "Start time of the turn in milliseconds.")
        @JsonProperty("startMs") Long startMs,
        @Schema(description = "End time of the turn in milliseconds.")
        @JsonProperty("endMs") Long endMs,
        @Schema(description = "Transcribed text for this turn.")
        @JsonProperty("transcript") String transcript,
        @Schema(description = "Speaker identifier associated with this turn.")
        @JsonProperty("speaker") String speaker
    ) {
    }

    @Builder
    @Getter
    public static class Output implements io.kestra.core.models.tasks.Output {
        @Schema(title = "Transcription session ID")
        @JsonProperty("sessionId")
        private final String sessionId;

        @Schema(title = "Transcribed text")
        @JsonProperty("transcript")
        private final String transcript;

        @Schema(title = "Audio duration in milliseconds")
        @JsonProperty("audioDurationMs")
        private final Long audioDurationMs;

        @Schema(title = "Transcription turns")
        @JsonProperty("turns")
        private final List<Turn> turns;

        @Schema(title = "Transcription model")
        @JsonProperty("model")
        private final String model;
    }
}
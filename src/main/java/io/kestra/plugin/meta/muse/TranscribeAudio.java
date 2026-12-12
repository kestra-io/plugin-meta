package io.kestra.plugin.meta.muse;

import java.io.InputStream;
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
    private Property<String> audio;

    @Schema(
        title = "Model",
        description = "Muse audio transcription model."
    )
    @Builder.Default
    private Property<String> model =
        Property.ofValue(DEFAULT_MODEL);

    @Schema(
        title = "Transcription mode",
        description = "Transcription mode: PUSH_TO_TALK, ENDPOINTING, or DIARIZATION."
    )
    @Builder.Default
    private Property<String> mode =
        Property.ofValue("PUSH_TO_TALK");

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

        String modeValue = runContext.render(this.mode)
            .as(String.class)
            .filter(value -> !value.isBlank())
            .orElse("PUSH_TO_TALK")
            .toUpperCase(Locale.ROOT);

        if (!List.of(
            "PUSH_TO_TALK",
            "ENDPOINTING",
            "DIARIZATION"
        ).contains(modeValue)) {
            throw new IllegalArgumentException(
                "'mode' must be PUSH_TO_TALK, ENDPOINTING, or DIARIZATION."
            );
        }

        URI audioUri = URI.create(audioValue);

        byte[] audioBytes;

        try (InputStream inputStream =
                 runContext.storage().getFile(audioUri)) {
            audioBytes = inputStream.readAllBytes();
        }

        if (audioBytes.length == 0) {
            throw new IllegalArgumentException(
                "The supplied audio file is empty."
            );
        }

        TranscriptionRequest payload = new TranscriptionRequest(
            modelValue,
            "WAV",
            modeValue
        );

        String requestJson = JacksonMapper.ofJson()
            .writeValueAsString(payload);

        HttpEntity multipartEntity = MultipartEntityBuilder.create()
            .addTextBody(
                "request",
                requestJson,
                ContentType.APPLICATION_JSON
            )
            .addBinaryBody(
                "audio",
                audioBytes,
                ContentType.create("audio/wav"),
                "audio.wav"
            )
            .build();

        try (HttpClient httpClient = createHttpClient(runContext)) {

            HttpRequest request =
                createAuthenticatedRequestBuilder(runContext)
                    .uri(buildUri(runContext, "asr/transcribe"))
                    .method("POST")
                    .body(HttpRequest.RequestBody.from(multipartEntity))
                    .build();

            HttpResponse<String> response =
                httpClient.request(request, String.class);

            int statusCode = response.getStatus().getCode();

            if (statusCode < 200 || statusCode >= 300) {
                throw new IllegalStateException(
                    "Muse Audio API returned HTTP " + statusCode
                );
            }

            JsonNode root = JacksonMapper.ofJson()
                .readTree(response.getBody());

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
        @JsonProperty("turnId") Integer turnId,
        @JsonProperty("startMs") Long startMs,
        @JsonProperty("endMs") Long endMs,
        @JsonProperty("transcript") String transcript,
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
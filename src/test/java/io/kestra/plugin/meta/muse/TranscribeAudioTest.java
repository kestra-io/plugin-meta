package io.kestra.plugin.meta.muse;

import java.nio.file.Files;
import java.net.URI;

import org.junit.jupiter.api.Test;

import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContext;
import io.kestra.core.runners.RunContextFactory;
import jakarta.inject.Inject;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

class TranscribeAudioTest extends AbstractMuseTest {

    @Inject
    private RunContextFactory runContextFactory;

    @Test
    void transcribeAudioSuccess() throws Exception {
        RunContext runContext = runContextFactory.of();

        var audioFile = runContext.workingDir()
            .createTempFile(".wav")
            .toFile();

        Files.write(
            audioFile.toPath(),
            new byte[] { 82, 73, 70, 70, 1, 2, 3, 4 }
        );

        URI audioUri = runContext.storage().putFile(audioFile);

        TranscribeAudio task = TranscribeAudio.builder()
            .apiKey(Property.ofValue("test-api-key"))
            .baseUrl(Property.ofValue(
                embeddedServer.getURL().toString() + "/v1"
            ))
            .audio(Property.ofValue(audioUri.toString()))
            .model(Property.ofValue("muse-voice-transcribe-1.0"))
            .mode(Property.ofValue(TranscribeAudio.Mode.DIARIZATION))
            .build();

        TranscribeAudio.Output output = task.run(runContext);

        assertThat(output, notNullValue());
        assertThat(output.getSessionId(), is("test-session-001"));
        assertThat(
            output.getTranscript(),
            is("Hello, this is a transcription test.")
        );
        assertThat(output.getAudioDurationMs(), is(2500L));
        assertThat(output.getModel(), is("muse-voice-transcribe-1.0"));

        assertThat(output.getTurns(), hasSize(1));
        assertThat(output.getTurns().get(0).turnId(), is(1));
        assertThat(output.getTurns().get(0).startMs(), is(0L));
        assertThat(output.getTurns().get(0).endMs(), is(2500L));
        assertThat(
            output.getTurns().get(0).speaker(),
            is("speaker_1")
        );

        assertThat(
            MockMuseApiServer.lastAuthorization,
            is("Bearer test-api-key")
        );

        assertThat(
            MockMuseApiServer.lastContentType,
            startsWith("multipart/form-data")
        );

        assertThat(
            MockMuseApiServer.lastContentType,
            containsString("boundary=")
        );

        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("name=\"request\"")
        );

        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("name=\"audio\"")
        );

        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("\"model\":\"muse-voice-transcribe-1.0\"")
        );

        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("\"audioEncoding\":\"WAV\"")
        );

        assertThat(
            MockMuseApiServer.lastRequestBody,
            containsString("\"mode\":\"DIARIZATION\"")
        );
    }

}

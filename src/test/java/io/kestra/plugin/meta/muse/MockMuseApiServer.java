package io.kestra.plugin.meta.muse;

import io.micronaut.context.annotation.Requires;
import io.micronaut.core.annotation.Nullable;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.MediaType;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Consumes;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Header;
import io.micronaut.http.annotation.Post;

import java.nio.charset.StandardCharsets;

@Controller("/v1")
@Requires(property = "mock.muse.enabled", value = "true")
public class MockMuseApiServer {

    public static volatile String lastAuthorization;
    public static volatile String lastRequestBody;
    public static volatile String lastContentType;
    public static volatile int responseStatus = 200;
    public static volatile boolean emptyImageResponse = false;
    public static volatile boolean malformedImageResponse = false;

    private static final String TEST_PNG_BASE64 =
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/lWQAAAAASUVORK5CYII=";

    public static void reset() {
        lastAuthorization = null;
        lastRequestBody = null;
        lastContentType = null;
        responseStatus = 200;
        emptyImageResponse = false;
        malformedImageResponse = false;
    }

    @Post("/chat/completions")
    @Consumes(MediaType.APPLICATION_JSON)
    public HttpResponse<String> chatCompletion(
        @Header("Authorization") @Nullable String authorization,
        @Body String requestBody
    ) {
        lastAuthorization = authorization;
        lastRequestBody = requestBody;

        if (responseStatus != 200) {
            return HttpResponse.status(
                responseStatus,
                "{\"error\":\"Mock Muse API error\"}"
            );
        }

        String response = """
            {
              "id": "chatcmpl-test-001",
              "model": "muse-spark-1.3",
              "choices": [
                {
                  "index": 0,
                  "message": {
                    "role": "assistant",
                    "content": "REST APIs allow applications to communicate."
                  },
                  "finish_reason": "stop"
                }
              ],
              "usage": {
                "prompt_tokens": 12,
                "completion_tokens": 9,
                "total_tokens": 21
              }
            }
            """;

        return HttpResponse.ok(response);
    }

    @Post("/images/generations")
    @Consumes(MediaType.APPLICATION_JSON)
    public HttpResponse<String> createImage(
        @Header("Authorization") @Nullable String authorization,
        @Body String requestBody
    ) {
        lastAuthorization = authorization;
        lastRequestBody = requestBody;

        if (responseStatus != 200) {
            return HttpResponse.status(
                responseStatus,
                "{\"error\":\"Mock Muse API error\"}"
            );
        }

        return imageResponse();
    }

    @Post("/images/edits")
    @Consumes(MediaType.APPLICATION_JSON)
    public HttpResponse<String> editImage(
        @Header("Authorization") @Nullable String authorization,
        @Body String requestBody
    ) {
        lastAuthorization = authorization;
        lastRequestBody = requestBody;

        if (responseStatus != 200) {
            return HttpResponse.status(
                responseStatus,
                "{\"error\":\"Mock Muse API error\"}"
            );
        }

        return imageResponse();
    }

    private HttpResponse<String> imageResponse() {
        if (emptyImageResponse) {
            return HttpResponse.ok("");
        }

        if (malformedImageResponse) {
            return HttpResponse.ok("""
                {
                  "created": 1797072000,
                  "model": "muse-image-1.0",
                  "output_format": "png",
                  "data": [{}]
                }
                """);
        }

        String response = """
            {
              "created": 1797072000,
              "model": "muse-image-1.0",
              "output_format": "png",
              "data": [
                {
                  "b64_json": "%s"
                }
              ]
            }
            """.formatted(TEST_PNG_BASE64);

        return HttpResponse.ok(response);
    }

    @Post("/asr/transcribe")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public HttpResponse<String> transcribeAudio(
        @Header("Authorization") @Nullable String authorization,
        @Header("Content-Type") @Nullable String contentType,
        @Body byte[] requestBody
    ) {
        lastAuthorization = authorization;
        lastContentType = contentType;
        lastRequestBody = new String(
            requestBody,
            StandardCharsets.ISO_8859_1
        );

        if (responseStatus != 200) {
            return HttpResponse.status(
                responseStatus,
                "{\"error\":\"Mock Muse API error\"}"
            );
        }

        String response = """
            {
              "sessionId": "test-session-001",
              "transcript": "Hello, this is a transcription test.",
              "audioDurationMs": 2500,
              "turns": [
                {
                  "turnId": 1,
                  "startMs": 0,
                  "endMs": 2500,
                  "transcript": "Hello, this is a transcription test.",
                  "speaker": "speaker_1"
                }
              ]
            }
            """;

        return HttpResponse.ok(response);
    }
}

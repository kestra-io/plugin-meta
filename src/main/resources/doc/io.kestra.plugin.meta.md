# How to use the Meta plugin

Publish to Facebook and Instagram, send Messenger and WhatsApp messages, and integrate Meta Muse AI capabilities into Kestra workflows.

## Authentication

**Facebook posts and Messenger**: Set `pageId` (your Facebook Page ID) and `accessToken` (a page access token with the required permissions) on each task. Store `accessToken` in a [Kestra secret](https://kestra.io/docs/concepts/secret).

**Instagram media**: Set `igId` (your Instagram professional account ID) and `accessToken`.

**WhatsApp**: Set `url` to a WhatsApp incoming webhook URL. Authentication is embedded in the URL.

**Meta Muse**: Set `apiKey` to your Meta Muse API key. Store it as a Kestra secret and reference it with `{{ secret('META_API_KEY') }}`. The Muse tasks use the `https://api.meta.ai/v1` API base URL by default. You can override it with `baseUrl` when required.

## Facebook and Instagram tasks

`facebook.posts.Create` publishes a post to a Facebook Page. Set `message` and optionally `link`.

`facebook.posts.Schedule` schedules a post using `scheduledPublishTime` (Unix timestamp or ISO-8601).

`facebook.posts.List` retrieves recent posts. Use `fields` to select Graph API fields and `fetchType` to control output format.

`facebook.posts.Delete` removes posts by `postIds`.

`facebook.posts.GetInsights` fetches engagement metrics for a list of `postIds`.

`instagram.media.CreateImage` publishes a single image from a public image URL. `instagram.media.CreateVideo` publishes a video or Reel. `instagram.media.CreateCarousel` publishes a carousel from 2–10 media URLs. `instagram.media.GetInsights` fetches media performance metrics.

## Messenger and WhatsApp tasks

`messenger.MessengerExecution` sends messages to Messenger recipients identified by page-scoped user IDs. Set `textBody` for a direct message or use `templateUri` with `templateRenderMap` for a templated message.

`whatsapp.WhatsAppIncomingWebhook` sends a message through a WhatsApp webhook. Set `payload` to a JSON body in the WhatsApp Cloud API message format.

`whatsapp.WhatsAppExecution` sends a structured execution summary and is designed for use with a Flow trigger in a dedicated monitoring namespace.

## Meta Muse tasks

The Muse integration provides chat completion, image generation, image editing, and audio transcription.

### Chat completion

`muse.ChatCompletion` sends a conversation to the Muse chat completion endpoint and returns the generated content, model, finish reason, and token usage when available.

Example:

```yaml
id: muse_chat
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
        content: Explain REST APIs.
```

### Image generation

`muse.CreateImage` generates images from a text prompt. The generated image files are stored in Kestra internal storage, and their URIs are returned in the `images` output.

```yaml
id: muse_image
namespace: company.team

tasks:
  - id: generate
    type: io.kestra.plugin.meta.muse.CreateImage
    apiKey: "{{ secret('META_API_KEY') }}"
    prompt: "A futuristic city at sunset"
    n: 1
    outputFormat: png
```

### Image editing

`muse.EditImage` edits an input image according to a text prompt. The `image` property accepts an external HTTP/HTTPS image URL, a Base64 data URL, or a Kestra internal storage URI.

```yaml
id: muse_image_edit
namespace: company.team

tasks:
  - id: edit
    type: io.kestra.plugin.meta.muse.EditImage
    apiKey: "{{ secret('META_API_KEY') }}"
    image: "https://example.com/image.png"
    prompt: "Add a red hat to the subject"
    outputFormat: png
```

### Audio transcription

`muse.TranscribeAudio` transcribes an audio file from Kestra internal storage. It returns the transcript, session ID, audio duration, and speaker turns when available.

The API expects a WAV file containing mono, 16-bit PCM audio sampled at 16 kHz or 24 kHz. The file must not exceed 10 minutes or 32 MB.

```yaml
id: muse_transcription
namespace: company.team

tasks:
  - id: transcribe
    type: io.kestra.plugin.meta.muse.TranscribeAudio
    apiKey: "{{ secret('META_API_KEY') }}"
    audio: "{{ outputs.download.uri }}"
    mode: DIARIZATION
```

Supported transcription modes are `PUSH_TO_TALK`, `ENDPOINTING`, and `DIARIZATION`.

## Messenger endpoint

`MessengerExecution` and `MessengerTemplate` send through the Meta Business SDK by default. `apiBaseUrl` and `apiVersion` configure the Graph API endpoint. Setting `url`, or any `options`, sends the request directly instead.

## Access tokens in request URLs

The Facebook and Messenger SDK sends `access_token` as a request parameter rather than an `Authorization` header. On GET and DELETE requests, it can therefore appear in the query string. If you use an outbound proxy that records full URLs, ensure those logs are protected.

<p align="center">
  <a href="https://www.kestra.io">
    <img src="https://kestra.io/banner.png" alt="Kestra workflow orchestrator" />
  </a>
</p>

<h1 align="center" style="border-bottom: none">
  Event-Driven Declarative Orchestrator
</h1>

<div align="center">
  <a href="https://github.com/kestra-io/kestra/releases"><img src="https://img.shields.io/github/tag-pre/kestra-io/kestra.svg?color=blueviolet" alt="Last Version" /></a>
  <a href="https://github.com/kestra-io/kestra/blob/develop/LICENSE"><img src="https://img.shields.io/github/license/kestra-io/kestra?color=blueviolet" alt="License" /></a>
  <a href="https://github.com/kestra-io/kestra/stargazers"><img src="https://img.shields.io/github/stars/kestra-io/kestra?color=blueviolet&logo=github" alt="Github star" /></a>
  <br>
  <a href="https://kestra.io"><img src="https://img.shields.io/badge/Website-kestra.io-192A4E?color=blueviolet" alt="Kestra infinitely scalable orchestration and scheduling platform"></a>
  <a href="https://kestra.io/slack"><img src="https://img.shields.io/badge/Slack-Join%20Community-blueviolet?logo=slack" alt="Slack"></a>
</div>

<br />

<p align="center">
  <a href="https://twitter.com/kestra_io" style="margin: 0 10px;">
    <img src="https://kestra.io/twitter.svg" alt="twitter" width="35" height="25" />
  </a>
  <a href="https://www.linkedin.com/company/kestra/" style="margin: 0 10px;">
    <img src="https://kestra.io/linkedin.svg" alt="linkedin" width="35" height="25" />
  </a>
  <a href="https://www.youtube.com/@kestra-io" style="margin: 0 10px;">
    <img src="https://kestra.io/youtube.svg" alt="youtube" width="35" height="25" />
  </a>
</p>

<br />

<p align="center">
  <a href="https://go.kestra.io/video/product-overview" target="_blank">
    <img src="https://kestra.io/startvideo.png" alt="Get started in 4 minutes with Kestra" width="640px" />
  </a>
</p>
<p align="center" style="color:grey;"><i>Get started with Kestra in 4 minutes.</i></p>

# Meta Plugin for Kestra

The Meta Plugin integrates Meta platform services and AI capabilities into Kestra workflows. It enables automation of Facebook, Instagram, Messenger, and WhatsApp operations, alongside AI-powered chat completion, image generation, image editing, and audio transcription through Meta Muse.

## Why

Teams often rely on manual operations, standalone scripts, and disconnected tools to interact with Meta services.

This plugin brings these operations into Kestra workflows, allowing teams to combine Meta integrations with upstream data processing, scheduling, retries, approvals, notifications, and downstream systems.

It helps improve workflow automation, traceability, and operational consistency.

## What

The plugin provides components under the `io.kestra.plugin.meta` namespace.

### Supported integrations

- **Facebook:** Automate Facebook publishing and related operations.
- **Instagram:** Publish and inspect Instagram Business media.
- **Messenger:** Integrate Messenger messaging operations.
- **WhatsApp:** Send messages, manage templates, and handle incoming webhook events.
- **Meta Muse:** Use AI capabilities for chat completion, image generation, image editing, and audio transcription.

### Meta Muse tasks

| Task | Description |
|---|---|
| `ChatCompletion` | Generate AI chat responses using conversational messages. |
| `CreateImage` | Generate images from text prompts. |
| `EditImage` | Edit existing images using text instructions. |
| `TranscribeAudio` | Convert supported audio recordings into text, with optional speaker diarization. |

Muse tasks use an API key configured as a secret in Kestra.

Example:

```yaml
id: muse_chat_completion
namespace: company.team

tasks:
  - id: chat
    type: io.kestra.plugin.meta.muse.ChatCompletion
    apiKey: "{{ secret('META_API_KEY') }}"
    messages:
      - role: user
        content: Explain how REST APIs work.
```

For audio transcription, provide a WAV file through a Kestra `FILE` input. The transcription API supports mono, 16-bit PCM WAV audio at 16 kHz or 24 kHz.

## Documentation

- [Kestra Documentation](https://kestra.io/docs)
- [Plugin Developer Guide](https://kestra.io/docs/plugin-developer-guide/)

## License

Apache 2.0 © [Kestra Technologies](https://kestra.io)

## Stay up to date

We release new versions every month. Give the [main repository](https://github.com/kestra-io/kestra) a star to stay up to date with the latest releases and get notified about future updates.

![Star the repo](https://kestra.io/star.gif)

# Kelvin

A calm, consumer-minimal AI workstation rewritten as a React + TypeScript + Tailwind CSS web application.

## Features

- **Chat & Agent Mode** — Local-first multi-conversation chat with Safe, Common, and Unrestricted execution modes, `/goal` approval prompts, Activity & Rollback history, and explicit manual model selection (never silently switches models on failure).
- **Models Hub (Live Hugging Face)** — Browse and search Hugging Face models in real time with sort options (`Latest`, `Trending`, `Popular`, `Most Liked`), category filters, file inspection, compatibility warnings against browser storage/RAM headroom, direct downloads, and a local saved catalog.
- **Generative Studio** — Quick creative prompt launcher connected to your active model and Hugging Face image model discovery.
- **Kelvin Code Sandbox** — Isolated in-browser terminal sandbox (`~/kelvin_sandbox`) with `ls`, `tree`, `cat`, `grep`, `write`, `append`, `rm` (with confirmation in Safe/Common modes), `diff`, `undo`, file explorer, code editor, and Agent mode with reviewable proposed file edits.
- **Orchestrator & Diagnostics** — Live browser hardware headroom (RAM, storage quota, battery, CPU cores), Head Orchestrator model selector, `/goal` task priority/protection controls, and the Avoid List accountability log.
- **Community Hub** — Live GitHub repository search with non-disableable security warning banner and confirmation gate before opening external repositories.
- **Data & Sync** — Local-first browser storage with context pooling toggle, selective derived memory deletion, and JSON export.
- **Settings** — Manage BYOK cloud providers (OpenAI, Google Gemini, Anthropic Claude, OpenRouter, Hugging Face Router), local OpenAI-compatible servers (Ollama / llama.cpp), optional Hugging Face token, per-provider history privacy toggles, and safety limits.
- **Device Adaptation** — Live hardware readout with Warm Light, Warm Dark, and System theme switching, optimization goal, and layout rhythm controls.

## Development

```bash
npm install
npm run dev
```

The development server listens on `0.0.0.0:3000`.

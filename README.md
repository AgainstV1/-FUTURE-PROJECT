# Kelvin

Calm, local-first Android AI workstation supporting phones, foldables, and tablets.

## Download APK from GitHub

1. Push this repository to GitHub (or connect it from the AI Studio GitHub panel).
2. GitHub Actions automatically runs **Build Kelvin APK** on pushes to `main`/`master`, tags (`v*`), or manual runs in the **Actions** tab.
3. Download **`Kelvin.apk`** directly from:
   - **Releases** → **Kelvin Latest APK** (direct installable link), or
   - **Actions** → latest **Build Kelvin APK** run → **Artifacts** → **`Kelvin-APK`**.

> Tip: To install on Android, allow "Install unknown apps" for your browser or file manager when opening `Kelvin.apk`.

## Large Screen & Tablet Support

- **Compact (`< 600dp`)**: Navigation drawer and modal adaptation sheet.
- **Medium (`600–839dp`)**: Persistent scrollable navigation rail with two-column cards.
- **Expanded (`≥ 840dp`)**: Persistent left sidebar, split-pane **Kelvin Code** terminal sandbox + file editor, inline model details pane in **Models**, docked right **Device Adaptation** panel, and two-column grids across Settings, Models, Orchestrator, and Community.
- Explicit multi-screen and resizeable split-screen/freeform support declared in `AndroidManifest.xml`.

## On-device local models (background service)

Downloaded models run inside Kelvin itself — no Ollama, no Termux server needed.

- **Started on demand.** Picking a downloaded model (or tapping **Run on device** in
  **Models → Downloaded**) starts `LocalModelService`, a foreground service with a
  notification (and a **Stop** action). It loads the weights, serves them on
  `http://127.0.0.1:11434/v1/` (OpenAI-compatible: `/v1/models`,
  `/v1/chat/completions`, `/health`), and answers chat in-process.
- **Runtimes.** GGUF files go to **llama.cpp** (`dev.ffmpegkit-maintained:llama-android`),
  which covers every architecture llama.cpp supports. `.litertlm` and `.task` files go
  to **LiteRT-LM** (`com.google.ai.edge.litertlm:litertlm-android`, CPU backend).
  ONNX and Safetensors files are not executable on a phone in this build and say so.
- **Mixture-of-experts on low-RAM devices.** llama.cpp mmaps the GGUF, so all experts
  stay in the file on disk and only the experts a token actually routes to are paged
  into RAM. Kelvin reads the GGUF header to show the expert count and active experts per
  token. Context size and thread count are chosen from the device's total RAM
  (≤4 GB → 1024-token context, ≤6 GB → 2048, larger → 4096).

## Kelvin Code terminal

Kelvin Code runs a real shell: a command goes to `/system/bin/sh -c` inside the
app's private workspace (`filesDir/kelvin_sandbox`), not to a simulated command
list. `help`, `clear`, `tree`, `status`, `diff`, `undo` and `ask <prompt>` are
Kelvin built-ins; everything else is the device's own shell (toybox: ls, cat,
grep, sed, awk, find, pipes, redirects). A workspace snapshot is taken before
every command, so `undo` reverts it. Commands run without a per-command
permission prompt. Android limits: the shell runs as the app's UID (no /sdcard,
no root) and there is no PTY (no vim/top/interactive REPL).

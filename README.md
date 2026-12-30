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

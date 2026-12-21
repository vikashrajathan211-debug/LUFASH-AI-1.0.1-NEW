# Lufash AI (React + Express Web Studio)

This project was rewritten from the imported Android (Kotlin / Jetpack Compose) repository into a **React (Vite) + Express** web application while preserving its core studio features, pearl-white 3D crystal-glass aesthetic, real cinema gear catalog, and Node.js backend contract.

## Key Features
- **Two-Engine Architecture**: Switch cleanly between `LUFASH 1.0.0 — SERVER` (self-hosted GPU backend) and `LUFASH 1.0.0 — MOBILE DEVICE` (honest local hardware capability checks — zero fake slideshows or hidden cloud fallbacks).
- **Five Generation Modes**: Text to Video, Image to Video, Omni Reference (up to 5 images), First Frame / Last Frame, and Character Reference with per-mode drafts.
- **Cinema Mode**: Collapsible optics rig with 12 camera lenses, 11 cinema cameras (using the original verified product photography), quick FOV cones (14–135mm), aperture look, focus behavior, and framing presets.
- **Director Plan Preview**: Deterministic client-side scene breakdown showing detected actions, dialogue segments, lighting/camera framing, and 24fps frame segments.
- **My Creations & Video Preview**: Local guest library, dark `#0A0D14` video stage inside a crystal-glass bezel, download, save, and Quality Control metrics when returned by the backend.
- **Device Compatibility & Local Models**: Local browser hardware/WebGPU/codec/storage scan and quantized model catalog with real SHA-256 verification for imported files.
- **Auth Flows**: Guest Mode (persistent local browser session), Email OTP via backend, and server-verified Admin Login. Google Sign-In and Phone SMS OTP report required Firebase Web credentials honestly.

## Running Locally
```bash
npm install
npm run dev      # Express + Vite dev server on http://0.0.0.0:3000
npm run build    # Builds React frontend into dist/
npm start        # Runs server.ts serving dist/ + /api/v1
npm run lint     # TypeScript type-check (tsc --noEmit)
npm run test:backend
```

## Environment Variables
Configure optional backend variables in your environment (see `.env.example`):
- `GPU_SERVER_URL` / `GPU_SERVER_API_KEY`: Self-hosted Lufash GPU inference endpoint. Without it, `/api/v1/health` honestly reports `SERVER OFFLINE`.
- `ADMIN_NAME`, `OWNER_PHONE`, `ADMIN_PIN`: Required for server-verified Admin Login.
- `RESEND_API_KEY` or `SMTP_HOST`/`SMTP_USER`/`SMTP_PASS`/`EMAIL_FROM`: Required for Email OTP delivery.
- `ALLOW_GUEST_GENERATION`: Toggle guest video generation (defaults to enabled in local dev).

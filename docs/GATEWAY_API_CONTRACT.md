# GEN Z VID Gateway API Contract (v1)

This contract is the integration boundary for optional services hosted later on the GEN Z VID VPS or another trusted host. The Android client already has a configurable HTTPS gateway client. The server implementation and provider credentials are deliberately not embedded in the APK.

## Security rules

- Every gateway must expose `GET /health` and return HTTP 2xx when ready.
- Use HTTPS only. Authenticate app requests with a short-lived user-scoped bearer token; validate it server-side against the GEN Z VID identity/session.
- Never send Telegram bot tokens, payment secret keys, webhook signing secrets, private AI provider keys, TURN credentials, or database service-role keys to Android.
- Store privileged secrets in the host's environment/secret manager. Enforce ownership and authorization for every resource ID.
- Return JSON errors using `{ "error": { "code": "CODE", "message": "Human-readable message", "request_id": "..." } }`.
- Use idempotency keys for create/payment/upload operations. Apply rate limits, request-size limits, audit logging and replay protection.
- Do not trust MIME type, file extension, client-reported size, user ID or channel ID supplied by the client. Verify all values server-side.

## Common

- Base URL: configured per service in the native app.
- Health: `GET /health`
- Success: HTTP 2xx with JSON response.
- Error: HTTP 4xx/5xx with the common error object above.
- Optional request headers: `Authorization: Bearer <user-scoped-client-token>`, `Idempotency-Key: <unique-value>`, `X-Request-ID: <uuid>`.

## VPS Media Gateway

| Method | Route | Purpose |
|---|---|---|
| POST | `/v1/media/uploads` | Create an authorized upload session; return upload ID, signed upload URL or chunk protocol |
| GET | `/v1/media/uploads/{upload_id}` | Read upload state and acknowledged byte ranges |
| POST | `/v1/media/jobs` | Queue transcode, thumbnail, compression or media validation |

Upload creation request example:

```json
{
  "channel_id": "website-channel-id",
  "file_name": "clip.mp4",
  "mime_type": "video/mp4",
  "size_bytes": 104857600,
  "visibility": "public",
  "upload_mode": "resumable"
}
```

The server must return a resumable session or a signed upload target, allowed chunk size, expiry and upload ID. The server verifies the completed object before publishing it to the canonical GEN Z VID Supabase document model. Do not create a public feed entry before validation and processing finish.

## Calling and Live Gateway

| Method | Route | Purpose |
|---|---|---|
| POST | `/v1/calls/sessions` | Create a one-to-one or group call session |
| POST | `/v1/calls/signals` | Exchange authenticated WebRTC signalling events |
| POST | `/v1/live/sessions` | Create a live broadcast session and return publish/watch connection details |

Call session request example:

```json
{
  "channel_id": "caller-channel-id",
  "peer_channel_id": "callee-channel-id",
  "media": "audio_video",
  "room_type": "one_to_one"
}
```

The server is responsible for room membership, call invitations, TURN credentials, signalling authorization, recording consent, participant limits, and cleanup. Never place a TURN shared secret in the APK.

## Telegram Storage Gateway

| Method | Route | Purpose |
|---|---|---|
| GET | `/v1/storage/objects/{object_id}` | Resolve a permitted media object to a short-lived download URL or stream |

The Telegram bot token and private channel ID remain server-side. The gateway checks the signed-in user's permission before returning any object. Never return raw Telegram bot credentials or permanent public file links.

## Push Notification Gateway

| Method | Route | Purpose |
|---|---|---|
| POST | `/v1/devices/register` | Register or rotate the current device push token |
| POST | `/v1/notifications` | Internal/server-only notification dispatch |

Device registration example:

```json
{
  "installation_id": "random-installation-uuid",
  "platform": "android",
  "push_token": "device-token",
  "app_version": "native-version"
}
```

The app sends only its device token to the authenticated gateway. Firebase/FCM or other push-provider credentials stay on the server.

## CDN and Media Processing

| Method | Route | Purpose |
|---|---|---|
| POST | `/v1/media/process` | Queue media processing |
| GET | `/v1/media/stream/{media_id}` | Resolve an authorized adaptive stream or signed CDN URL |

## AI Services

| Method | Route | Purpose |
|---|---|---|
| POST | `/v1/ai/captions` | Caption/subtitle generation |
| POST | `/v1/ai/moderation` | Moderation assistance |
| POST | `/v1/ai/assist` | Approved creator assistant tasks |

AI provider keys, quotas, model selection and safety policies are server-side. The app must show unavailable/error states when a route is not deployed.

## Payments and Monetization

| Method | Route | Purpose |
|---|---|---|
| POST | `/v1/payments/checkout` | Create a hosted checkout session |
| GET | `/v1/payments/status/{payment_id}` | Read verified payment status |

Payment completion is confirmed only by a verified server webhook/provider lookup, never by trusting a client callback. Payouts and wallet balances must be calculated and persisted server-side.

## Other integrations

- `GET /v1/integrations` returns only integrations enabled for the current account.
- External provider OAuth callbacks and webhook verification run on the server.
- Never accept arbitrary webhook destinations from an untrusted client.

## Android client status

The app includes a shared gateway client, HTTPS validation, encrypted local storage for endpoint/client-token configuration, health checks and typed methods for the routes above. A configured URL is not proof that a service is deployed. Features requiring a missing server route must remain clearly unavailable until the host implementation is installed and verified.

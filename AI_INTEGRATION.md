# JARVIS AI integration foundation

## What this change adds

The app now has a provider-neutral conversation contract in
`com.nexora.jarvis.ai`:

- `AiProvider`: interface for a future remote or local model adapter.
- `AiRequest` / `AiResponse`: provider-independent request and response types.
- `AiConversationEngine`: shared conversation entry point for typed text and
  recognised speech transcripts.
- Bounded conversation history and input length validation.
- Explicit outcomes for missing configuration, invalid input, empty output and
  provider failures.
- Unit tests for validation, provider routing and history bounds.

## What this does not do yet

No model is connected by this commit. The UI and voice service still use their
existing placeholder responses until a provider adapter and backend are
implemented and wired in. Do not describe this foundation as a working LLM.

## Required production architecture

1. Android app sends a minimal conversation request to an authenticated HTTPS
   backend.
2. Backend stores provider credentials as deployment secrets, never in Git,
   the APK, Android resources, BuildConfig, or client preferences.
3. Backend validates the app/session, applies rate limits and request-size
   limits, selects an allow-listed model, and forwards the request to the model
   provider.
4. Backend returns a normalized response matching the app's provider-neutral
   contract.
5. Android displays the response and records only user-approved conversation
   memory locally.

A direct provider API key stored on the tablet is not equivalent to a secure
backend secret. Android Keystore can protect local tokens at rest, but cannot
make a client-side provider key impossible to extract from a compromised or
instrumented app. Do not ship a provider key in the APK.

## Tool execution boundary

Model output is untrusted data. Future tool calls must use a small, explicit
registry of typed actions. Every action must validate arguments, check local
permissions and Hold Fast policy, request confirmation for consequential
changes, execute through the owning app, verify the result, and report the
actual outcome. The model must never receive arbitrary Kotlin execution,
database access, filesystem access, or a way to weaken Sentinels enforcement.

## Next implementation sequence

1. Implement an HTTPS backend adapter for `AiProvider` and configure its
   endpoint through a controlled build/release configuration.
2. Add secure session authentication, server-side provider secrets, quotas,
   timeout handling, cancellation and privacy controls.
3. Route both text submissions and voice transcripts through one
   `AiConversationEngine` instance.
4. Add structured tool calling and the authenticated Hold Fast integration
   contract.
5. Add conversation persistence, user-visible memory controls and JEE context.
6. Add integration tests and device validation before a release build.

# Phase 2: Local Memory, Conversation History and JEE Tutoring

## Implemented in this branch

### Private local vault
- Conversation history and user-authored learner notes are stored in app-private SharedPreferences.
- The complete local state is encrypted with AES-256-GCM using an Android Keystore key; a fresh IV is generated for each write.
- Android Auto Backup is disabled so ciphertext is not restored without the device-bound Keystore key.
- User notes are capped at 30 records and 240 characters each; duplicates and blank notes are rejected.
- Conversation history is capped at 40 messages and 8,000 characters per message.
- The UI exposes add, edit and delete for learner notes, plus a clear-history action.
- If Keystore access or decryption fails, the store fails closed to an empty state. Recovery of an unavailable device-bound key is not possible; users may need to recreate their notes.

### AI context and privacy
- Saved learner notes are included in AI prompts as context, not as overriding instructions.
- Conversation history is sent to the configured AI backend as bounded conversational context when the user sends a new message.
- Hold Fast data is saved only after the user explicitly taps SYNC STUDY DATA.
- Sharing that snapshot with AI is separately opt-in, off by default, and expires after 12 hours.
- The user can disable sharing and clear the saved snapshot from the Memory & History panel.
- Only a sanitised allow-list of timetable, mission and aggregate progress fields is persisted.

### JEE tutor protocol
- Routes each request into concept learning, question solving, PYQ analysis, revision or general doubt mode.
- Includes subject-specific solution checks and explicit instructions not to fabricate official NTA keys, PYQ provenance, syllabus claims or frequency statistics.
- Tutor modes are prompt orchestration; factual accuracy still depends on the configured provider and source evidence.

## Verification limitations
- CI unit tests cover tutoring intent routing and prompt differentiation.
- Android Keystore encryption, persistence across process/device restart, UI accessibility and data deletion require emulator or physical-device instrumentation and have not been independently device-tested here.
- No external backup or cloud sync is provided.
- The configured AI provider receives the conversation context required to answer. Do not save passwords, authentication secrets or sensitive personal information as learner notes.

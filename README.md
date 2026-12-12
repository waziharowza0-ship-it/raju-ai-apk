# RAJU AI – English Speaking Tutor (AI-connected starter)

Android Studio project for **RAJU AI – English Speaking Tutor**, branded “Created by Raju”, with the supplied portrait and photo-based launcher icon.

## What's implemented
- Kotlin + Jetpack Compose Android app.
- Speech capture through Android's speech recognizer (`en-US`).
- Sends the recognized English sentence to a private Node.js backend.
- Backend calls OpenAI Responses API and returns a conversational reply, corrected sentence, Bangla explanation, Bangla meaning, and the sentence to read aloud.
- Android Text-to-Speech reads the teacher's reply and corrected sentence.
- Keeps the OpenAI secret key on the backend, not in the APK.

## Important: this is not yet a deployed/live APK
The project includes the Android client and backend source. It will not contact the AI until you deploy the backend and set the HTTPS URL in `app/src/main/java/com/raju/english/MainActivity.kt`:

`private const val API_BASE_URL = "https://YOUR-BACKEND-DOMAIN.example.com"`

Replace that placeholder with your actual deployed backend URL, then rebuild the APK in Android Studio.

## Start the backend
1. Install Node.js 20 or newer.
2. Open a terminal in the `backend` folder and run `npm install`.
3. Copy `.env.example` to `.env`.
4. Put your OpenAI API key in `.env` as `OPENAI_API_KEY=...`.
5. Run `npm start`.
6. Deploy this server to a hosting provider with HTTPS. Do not use a public HTTP endpoint for the release app.
7. Set `OPENAI_MODEL` to a model enabled for your OpenAI API account. The starter default is `gpt-6-luna`.

## Build the Android APK
1. Open this project folder in Android Studio.
2. Let Gradle sync.
3. Set `API_BASE_URL` to your deployed HTTPS backend.
4. Build > Build Bundle(s) / APK(s) > Build APK(s).

## Voice and pronunciation limitations
The Android speech recognizer converts your speech to text before the AI checks the sentence. Android Text-to-Speech reads the corrected sentence aloud. This starter does **not** yet measure phoneme-level accent/pronunciation accuracy from the original audio, and the first version does not use continuous real-time speech-to-speech. Those require a dedicated audio-analysis or live voice integration.

## Before public release
Add rate limiting, user authentication/abuse protection, monitoring, consent and a privacy policy. Do not commit `.env` or publish your API key. API usage may incur charges; set a budget/usage limit in your API provider account.

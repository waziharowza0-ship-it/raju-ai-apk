# RAJU AI backend

This small Node.js server keeps the OpenAI API key off the Android device. It exposes:
- `GET /health`
- `POST /api/tutor/chat` with `{ "message": "...", "history": "..." }`

## Run locally
1. Install Node.js 20+.
2. In this folder run `npm install`.
3. Copy `.env.example` to `.env` and add your OpenAI API key.
4. Run `npm start`.
5. Deploy behind HTTPS before using from a real Android phone.

Set `OPENAI_MODEL` to an available Responses API model for your account. The starter default is `gpt-6-luna` for cost-conscious tutoring.

## Security before public launch
Add rate limiting, authentication or abuse protection, request size limits, monitoring, and a privacy notice. Never put the OpenAI API key in the Android app. Restrict CORS if a browser client is added.

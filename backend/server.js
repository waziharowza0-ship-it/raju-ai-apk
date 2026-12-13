import express from 'express';

const app = express();
app.use(express.json({ limit: '100kb' }));

app.get('/health', (_req, res) => res.json({ ok: true, service: 'RAJU AI Tutor' }));

app.post('/api/tutor/chat', async (req, res) => {
  try {
    const { message, history = '' } = req.body ?? {};
    if (typeof message !== 'string' || !message.trim()) {
      return res.status(400).json({ error: 'message is required' });
    }
    if (!process.env.GEMINI_API_KEY) {
      return res.status(503).json({ error: 'Server is missing GEMINI_API_KEY' });
    }

    const instructions = `You are RAJU AI, a patient, friendly English-speaking tutor for a Bengali-speaking beginner. Reply ONLY with one JSON object with these string keys: "reply" (a short friendly English reply that continues the conversation and asks one simple follow-up question), "corrected" (the learner's sentence corrected in natural English; if already correct, repeat it), "explanation" (a short simple explanation in Bengali of what was wrong, or praise if correct), "bengali" (the Bengali meaning of the corrected sentence), "pronunciation_text" (the corrected sentence to read aloud). No markdown, no extra text.`;

    const model = process.env.GEMINI_MODEL || 'gemini-2.0-flash';
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`;
    const prompt = `Recent conversation:\n${String(history).slice(-5000)}\n\nLearner's latest sentence (transcribed from speech): ${message}`;

    const response = await fetch(url, {
      method: 'POST',
      headers: {
        'x-goog-api-key': process.env.GEMINI_API_KEY,
        'Content-Type': 'application/json'
      },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: instructions }] },
        contents: [{ role: 'user', parts: [{ text: prompt }] }],
        generationConfig: { maxOutputTokens: 600, responseMimeType: 'application/json' }
      })
    });

    const data = await response.json();
    if (!response.ok) {
      console.error('Gemini API error:', JSON.stringify(data));
      return res.status(502).json({ error: 'AI provider request failed' });
    }

    const outputText = (data.candidates?.[0]?.content?.parts || [])
      .map(part => part.text || '')
      .join('\n')
      .trim();

    const jsonStart = outputText.indexOf('{');
    const jsonEnd = outputText.lastIndexOf('}');
    if (jsonStart < 0 || jsonEnd <= jsonStart) throw new Error('AI returned no JSON object');
    const tutor = JSON.parse(outputText.slice(jsonStart, jsonEnd + 1));
    for (const key of ['reply', 'corrected', 'explanation', 'bengali', 'pronunciation_text']) {
      if (typeof tutor[key] !== 'string') tutor[key] = '';
    }
    return res.json(tutor);
  } catch (error) {
    console.error(error);
    return res.status(500).json({ error: 'Tutor service temporarily unavailable' });
  }
});

const port = Number(process.env.PORT || 3000);
app.listen(port, () => console.log(`RAJU AI backend listening on ${port}`));

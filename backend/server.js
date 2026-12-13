import express from 'express';

const app = express();
app.use(express.json({ limit: '100kb' }));

app.get('/health', (_req, res) => res.json({ ok: true, service: 'RAJU AI Tutor' }));

const GEMINI_BASE = 'https://generativelanguage.googleapis.com/v1beta/models';

function pcmToWav(pcm, sampleRate = 24000) {
  const header = Buffer.alloc(44);
  header.write('RIFF', 0);
  header.writeUInt32LE(36 + pcm.length, 4);
  header.write('WAVE', 8);
  header.write('fmt ', 12);
  header.writeUInt32LE(16, 16);
  header.writeUInt16LE(1, 20);
  header.writeUInt16LE(1, 22);
  header.writeUInt32LE(sampleRate, 24);
  header.writeUInt32LE(sampleRate * 2, 28);
  header.writeUInt16LE(2, 32);
  header.writeUInt16LE(16, 34);
  header.write('data', 36);
  header.writeUInt32LE(pcm.length, 40);
  return Buffer.concat([header, pcm]);
}

app.post('/api/tutor/chat', async (req, res) => {
  try {
    const { message, history = '' } = req.body ?? {};
    if (typeof message !== 'string' || !message.trim()) {
      return res.status(400).json({ error: 'message is required' });
    }
    if (!process.env.GEMINI_API_KEY) {
      return res.status(503).json({ error: 'Server is missing GEMINI_API_KEY' });
    }

    const instructions = `You are RAJU AI, a warm, patient, friendly male English teacher talking to a Bengali-speaking beginner. Reply ONLY with one JSON object with these string keys: "reply" (what you say aloud next: 2 to 3 short, natural sentences mostly in Bengali, like a real teacher talking, reacting kindly to what the learner said, and ending with ONE simple question or ONE short English sentence for the learner to repeat; write English words in English letters), "corrected" (the learner's sentence corrected in natural English; if already correct, repeat it), "explanation" (a short simple explanation in Bengali of what was wrong, or praise if it was correct), "bengali" (the Bengali meaning of the corrected sentence), "pronunciation_text" (the corrected English sentence to read aloud). No markdown, no extra text.`;

    const model = process.env.GEMINI_MODEL || 'gemini-2.0-flash';
    const url = `${GEMINI_BASE}/${model}:generateContent`;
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
        generationConfig: { maxOutputTokens: 700, responseMimeType: 'application/json' }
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

app.get('/api/tutor/speak', async (req, res) => {
  try {
    const text = String(req.query.text || '').trim().slice(0, 600);
    if (!text) return res.status(400).json({ error: 'text is required' });
    if (!process.env.GEMINI_API_KEY) {
      return res.status(503).json({ error: 'Server is missing GEMINI_API_KEY' });
    }

    const model = process.env.GEMINI_TTS_MODEL || 'gemini-2.5-flash-preview-tts';
    const voice = process.env.GEMINI_VOICE || 'Charon';
    const response = await fetch(`${GEMINI_BASE}/${model}:generateContent`, {
      method: 'POST',
      headers: {
        'x-goog-api-key': process.env.GEMINI_API_KEY,
        'Content-Type': 'application/json'
      },
      body: JSON.stringify({
        contents: [{ parts: [{ text: `Say warmly and naturally, like a friendly male teacher: ${text}` }] }],
        generationConfig: {
          responseModalities: ['AUDIO'],
          speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName: voice } } }
        }
      })
    });

    const data = await response.json();
    if (!response.ok) {
      console.error('Gemini TTS error:', JSON.stringify(data));
      return res.status(502).json({ error: 'Voice request failed' });
    }
    const b64 = data.candidates?.[0]?.content?.parts?.find(p => p.inlineData)?.inlineData?.data;
    if (!b64) {
      console.error('Gemini TTS returned no audio:', JSON.stringify(data));
      return res.status(502).json({ error: 'No audio returned' });
    }
    const wav = pcmToWav(Buffer.from(b64, 'base64'));
    res.set('Content-Type', 'audio/wav');
    return res.send(wav);
  } catch (error) {
    console.error(error);
    return res.status(500).json({ error: 'Voice service temporarily unavailable' });
  }
});

const port = Number(process.env.PORT || 3000);
app.listen(port, () => console.log(`RAJU AI backend listening on ${port}`));

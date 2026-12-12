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
    if (!process.env.OPENAI_API_KEY) {
      return res.status(503).json({ error: 'Server is missing OPENAI_API_KEY' });
    }

    const instructions = `You are RAJU AI, a patient, friendly English-speaking tutor for a Bengali-speaking beginner. Speak to the learner in simple natural English, one short turn at a time. Evaluate the learner's latest spoken English. Correct grammar and word choice without shaming them. If the sentence is already correct, say so and offer a more natural alternative only if useful. Explain the key mistake in simple Bangla. Give a faithful Bengali meaning. Include a short natural next question or prompt to continue the conversation. Do not claim to evaluate accent or exact pronunciation from text transcription; you only receive a transcript. Return ONLY valid JSON with these exact keys: reply, corrected, explanation, bengali, pronunciation_text. All values must be strings. reply is the next thing the tutor should say in simple English. corrected is the best corrected English version of the learner's sentence. explanation is a concise Bangla explanation of mistakes or why it is correct. bengali is the Bengali meaning. pronunciation_text must equal corrected exactly.`;

    const response = await fetch('https://api.openai.com/v1/responses', {
      method: 'POST',
      headers: {
        'Authorization': `Bearer ${process.env.OPENAI_API_KEY}`,
        'Content-Type': 'application/json'
      },
      body: JSON.stringify({
        model: process.env.OPENAI_MODEL || 'gpt-6-luna',
        instructions,
        input: `Recent conversation:\n${String(history).slice(-5000)}\n\nLearner's latest sentence (transcribed from speech): ${message.trim()}`,
        max_output_tokens: 500
      })
    });

    const data = await response.json();
    if (!response.ok) {
      console.error('OpenAI API error:', data);
      return res.status(502).json({ error: 'AI provider request failed' });
    }
    const outputText = (data.output || [])
      .filter(item => item.type === 'message')
      .flatMap(item => item.content || [])
      .filter(item => item.type === 'output_text')
      .map(item => item.text)
      .join('\n').trim();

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

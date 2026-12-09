import 'dotenv/config';
import express from 'express';
import cors from 'cors';
import { GoogleGenAI, Modality, type AuthToken } from '@google/genai';
import {
  buildKikiSystemPrompt,
  CHARACTER_MOODS,
  SET_CHARACTER_MOOD_DECLARATION,
  type CharacterMood,
  type PromptContextInput,
} from './promptBuilder.ts';

const app = express();
app.use(cors());
app.use(express.json({ limit: '1mb' }));

const PORT = Number(process.env.PORT || 3001);
const LIVE_MODEL = process.env.GEMINI_LIVE_MODEL || 'gemini-3.8-live';
const TEXT_MODEL = process.env.GEMINI_TEXT_MODEL || 'gemini-2.5-flash';

function getApiKey(): string | undefined {
  const key = process.env.GEMINI_API_KEY?.trim();
  if (!key || key === 'your_gemini_api_key_here') return undefined;
  return key;
}

app.get('/api/health', (_req, res) => {
  res.json({
    ok: true,
    hasApiKey: Boolean(getApiKey()),
    liveModel: LIVE_MODEL,
    textModel: TEXT_MODEL,
  });
});

app.post('/api/prompt-preview', (req, res) => {
  try {
    const ctx = (req.body || {}) as PromptContextInput;
    const prompt = buildKikiSystemPrompt(ctx);
    res.json({ prompt });
  } catch (err) {
    res.status(500).json({ error: (err as Error).message });
  }
});

app.post('/api/live-token', async (req, res) => {
  const apiKey = getApiKey();
  if (!apiKey) {
    res.status(400).json({
      error: 'GEMINI_API_KEY is not configured in .env on the server.',
    });
    return;
  }

  try {
    const ctx = (req.body || {}) as PromptContextInput;
    const systemPrompt = buildKikiSystemPrompt(ctx);

    const client = new GoogleGenAI({
      apiKey,
      apiVersion: 'v1alpha',
    });

    const token: AuthToken = await client.authTokens.create({
      config: {
        uses: 1,
        liveConnectConstraints: {
          model: LIVE_MODEL,
          config: {
            responseModalities: [Modality.AUDIO],
            systemInstruction: {
              parts: [{ text: systemPrompt }],
            },
            tools: [{ functionDeclarations: [SET_CHARACTER_MOOD_DECLARATION] }],
            inputAudioTranscription: {},
            outputAudioTranscription: {},
          },
        },
      },
    });

    res.json({
      token: token.name,
      model: LIVE_MODEL,
    });
  } catch (err) {
    console.error('Error creating live token:', err);
    res.status(500).json({
      error: (err as Error).message || 'Failed to create ephemeral live token.',
    });
  }
});

interface ChatRequestBody {
  message: string;
  history?: Array<{ role: 'user' | 'kiki'; text: string }>;
  context?: PromptContextInput;
}

app.post('/api/chat', async (req, res) => {
  const apiKey = getApiKey();
  if (!apiKey) {
    res.status(400).json({
      error: 'GEMINI_API_KEY is not configured in .env on the server.',
    });
    return;
  }

  try {
    const { message, history = [], context = {} } = req.body as ChatRequestBody;
    if (!message || !message.trim()) {
      res.status(400).json({ error: 'Message is required.' });
      return;
    }

    const systemPrompt = buildKikiSystemPrompt(context);
    const ai = new GoogleGenAI({ apiKey });

    const contents = [
      ...history.slice(-12).map((turn) => ({
        role: turn.role === 'user' ? 'user' : 'model',
        parts: [{ text: turn.text }],
      })),
      {
        role: 'user',
        parts: [{ text: message.trim() }],
      },
    ];

    const firstResponse = await ai.models.generateContent({
      model: TEXT_MODEL,
      contents,
      config: {
        systemInstruction: systemPrompt,
        tools: [{ functionDeclarations: [SET_CHARACTER_MOOD_DECLARATION] }],
        temperature: 0.85,
      },
    });

    let detectedMood: CharacterMood | undefined;
    const functionCalls = firstResponse.functionCalls || [];
    const moodCall = functionCalls.find((fc) => fc.name === 'set_character_mood');

    if (moodCall && moodCall.args && typeof moodCall.args.mood === 'string') {
      const candidate = moodCall.args.mood as CharacterMood;
      if ((CHARACTER_MOODS as readonly string[]).includes(candidate)) {
        detectedMood = candidate;
      }
    }

    let replyText = firstResponse.text?.trim() || '';

    // If the model emitted only a tool call, send the tool response to get Kiki's spoken reply
    if (!replyText && moodCall) {
      const modelContent = firstResponse.candidates?.[0]?.content;
      const followUp = await ai.models.generateContent({
        model: TEXT_MODEL,
        contents: [
          ...contents,
          ...(modelContent ? [modelContent] : []),
          {
            role: 'user',
            parts: [
              {
                functionResponse: {
                  name: 'set_character_mood',
                  response: { ok: true, mood: detectedMood || 'happy' },
                },
              },
            ],
          },
        ],
        config: {
          systemInstruction: systemPrompt,
          temperature: 0.85,
        },
      });
      replyText = followUp.text?.trim() || '';
    }

    res.json({
      text: replyText || 'Arre, kuch network glitch lag raha hai, ek second phir bolna!',
      mood: detectedMood,
    });
  } catch (err) {
    console.error('Error in /api/chat:', err);
    res.status(500).json({
      error: (err as Error).message || 'Failed to generate Kiki response.',
    });
  }
});

app.listen(PORT, () => {
  console.log(`Pocket Dost server running on http://localhost:${PORT}`);
});

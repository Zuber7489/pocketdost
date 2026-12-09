import fs from 'node:fs';
import path from 'node:path';
import { Type, type FunctionDeclaration } from '@google/genai';

export type ActiveMode = 'CHITCHAT' | 'VENT' | 'STUDY_BUDDY';

export const CHARACTER_MOODS = [
  'happy',
  'excited',
  'listening',
  'thinking',
  'comforting',
  'sleepy',
  'playful',
] as const;

export type CharacterMood = (typeof CHARACTER_MOODS)[number];

export interface PromptContextInput {
  userName?: string;
  currentTime?: string;
  streakDays?: number;
  activeMode?: ActiveMode;
  memories?: string[];
  studyState?: 'FOCUS' | 'BREAK' | 'IDLE';
}

const PROMPT_MD_PATH = path.resolve(process.cwd(), 'prompts', 'kiki_system_prompt.md');

export function loadPromptTemplate(): string {
  const raw = fs.readFileSync(PROMPT_MD_PATH, 'utf-8');
  const match = raw.match(/## System Prompt\s+```markdown\r?\n([\s\S]*?)\r?\n```/);
  if (!match || !match[1]) {
    throw new Error(`Could not extract System Prompt block from ${PROMPT_MD_PATH}`);
  }
  return match[1].trim();
}

export function buildKikiSystemPrompt(ctx: PromptContextInput): string {
  const template = loadPromptTemplate();

  const userName = ctx.userName?.trim() || 'yaar';
  const currentTime =
    ctx.currentTime?.trim() ||
    new Date().toLocaleTimeString('en-IN', {
      hour: 'numeric',
      minute: '2-digit',
      hour12: true,
      timeZoneName: 'short',
    });
  const streakDays = Number.isFinite(ctx.streakDays) ? Math.max(0, Number(ctx.streakDays)) : 0;
  const activeMode: ActiveMode = ctx.activeMode || 'CHITCHAT';

  const cleanedMemories = (ctx.memories || [])
    .map((m) => m.trim())
    .filter(Boolean);

  const studyNote =
    activeMode === 'STUDY_BUDDY' && ctx.studyState && ctx.studyState !== 'IDLE'
      ? `\n- Study Block Status: Currently in ${ctx.studyState} phase`
      : '';

  const retrievedMemories =
    cleanedMemories.length > 0
      ? cleanedMemories.map((m) => `- ${m}`).join('\n')
      : '- None';

  return (
    template
      .replace('{{user_name}}', userName)
      .replace('{{current_time}}', currentTime)
      .replace('{{streak_days}}', String(streakDays))
      .replace('{{active_mode}}', activeMode)
      .replace('{{retrieved_memories}}', retrievedMemories) + studyNote
  );
}

export const SET_CHARACTER_MOOD_DECLARATION: FunctionDeclaration = {
  name: 'set_character_mood',
  description:
    'Silently updates Kiki on-screen facial expression and animation mood whenever emotional tone shifts noticeably.',
  parameters: {
    type: Type.OBJECT,
    properties: {
      mood: {
        type: Type.STRING,
        enum: [...CHARACTER_MOODS],
        description: 'The emotional mood for Kiki character animation.',
      },
    },
    required: ['mood'],
  },
};

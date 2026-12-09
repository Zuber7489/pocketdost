export type ActiveMode = 'CHITCHAT' | 'VENT' | 'STUDY_BUDDY';

export type CharacterMood =
  | 'happy'
  | 'excited'
  | 'listening'
  | 'thinking'
  | 'comforting'
  | 'sleepy'
  | 'playful';

export interface UserContext {
  userName: string;
  streakDays: number;
  activeMode: ActiveMode;
  memories: string[];
  studyState?: 'FOCUS' | 'BREAK' | 'IDLE';
}

export interface ChatMessage {
  id: string;
  role: 'user' | 'kiki';
  text: string;
  mood?: CharacterMood;
  timestamp: string;
  isTranscript?: boolean;
}

import type { CharacterMood } from '../types';

interface KikiAvatarProps {
  mood: CharacterMood;
  isListening: boolean;
  isSpeaking: boolean;
  onPoke: () => void;
}

const MOOD_COLORS: Record<CharacterMood, { body: string; cheek: string; glow: string }> = {
  happy: { body: '#FFB088', cheek: '#FF6B6B', glow: 'rgba(255, 176, 136, 0.25)' },
  excited: { body: '#FFD166', cheek: '#FF758F', glow: 'rgba(255, 209, 102, 0.32)' },
  listening: { body: '#7CE0D3', cheek: '#FF8FA3', glow: 'rgba(124, 224, 211, 0.26)' },
  thinking: { body: '#A5B4FC', cheek: '#C4B5FD', glow: 'rgba(165, 180, 252, 0.25)' },
  comforting: { body: '#C4B5FD', cheek: '#F9A8D4', glow: 'rgba(196, 181, 253, 0.28)' },
  sleepy: { body: '#94A3B8', cheek: '#CBD5E1', glow: 'rgba(148, 163, 184, 0.2)' },
  playful: { body: '#FF9E7D', cheek: '#FF5D8F', glow: 'rgba(255, 158, 125, 0.28)' },
};

export function KikiAvatar({ mood, isListening, isSpeaking, onPoke }: KikiAvatarProps) {
  const palette = MOOD_COLORS[mood];
  const floatClass =
    mood === 'excited'
      ? 'kiki-float excited'
      : mood === 'sleepy'
        ? 'kiki-float sleepy'
        : 'kiki-float';

  const ringClass = isSpeaking
    ? 'kiki-ring speaking'
    : isListening
      ? 'kiki-ring listening'
      : 'kiki-ring';

  return (
    <div
      className="kiki-aura"
      onClick={onPoke}
      role="button"
      tabIndex={0}
      aria-label={`Kiki looks ${mood}. Tap to say hi.`}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') onPoke();
      }}
    >
      <div className={ringClass} />
      <svg
        width="126"
        height="126"
        viewBox="0 0 120 120"
        className={floatClass}
        style={{ filter: `drop-shadow(0 10px 22px ${palette.glow})` }}
      >
        {/* Cute little sprout / antenna */}
        <path
          d="M60 22 C60 12, 68 8, 72 12 C75 15, 66 22, 60 22 Z"
          fill="#6EE7B7"
        />
        <line x1="60" y1="22" x2="60" y2="28" stroke="#6EE7B7" strokeWidth="3" strokeLinecap="round" />

        {/* Ears / Side puffs */}
        <circle cx="24" cy="58" r="10" fill={palette.body} opacity="0.9" />
        <circle cx="96" cy="58" r="10" fill={palette.body} opacity="0.9" />

        {/* Main pocket-buddy body */}
        <rect x="24" y="26" width="72" height="72" rx="34" fill={palette.body} />

        {/* Soft highlight */}
        <ellipse cx="45" cy="40" rx="14" ry="7" fill="white" opacity="0.22" />

        {/* Cheeks */}
        <ellipse cx="38" cy="68" rx="6" ry="3.5" fill={palette.cheek} opacity="0.55" />
        <ellipse cx="82" cy="68" rx="6" ry="3.5" fill={palette.cheek} opacity="0.55" />

        {/* Eyes */}
        {mood === 'sleepy' ? (
          <>
            <path d="M40 58 Q45 62 50 58" stroke="#1E1E2E" strokeWidth="3" fill="none" strokeLinecap="round" />
            <path d="M70 58 Q75 62 80 58" stroke="#1E1E2E" strokeWidth="3" fill="none" strokeLinecap="round" />
          </>
        ) : mood === 'playful' ? (
          <>
            <circle cx="45" cy="57" r="4.5" fill="#1E1E2E" className="kiki-eye-blink" />
            <circle cx="46.5" cy="55.5" r="1.5" fill="white" />
            <path d="M70 58 Q75 53 80 58" stroke="#1E1E2E" strokeWidth="3" fill="none" strokeLinecap="round" />
          </>
        ) : mood === 'comforting' ? (
          <>
            <path d="M40 58 Q45 53 50 58" stroke="#1E1E2E" strokeWidth="3" fill="none" strokeLinecap="round" />
            <path d="M70 58 Q75 53 80 58" stroke="#1E1E2E" strokeWidth="3" fill="none" strokeLinecap="round" />
          </>
        ) : mood === 'thinking' ? (
          <>
            <circle cx="45" cy="55" r="4.2" fill="#1E1E2E" />
            <circle cx="75" cy="55" r="4.2" fill="#1E1E2E" />
            <circle cx="46" cy="53.5" r="1.4" fill="white" />
            <circle cx="76" cy="53.5" r="1.4" fill="white" />
            <path d="M70 46 L81 44" stroke="#1E1E2E" strokeWidth="2.4" strokeLinecap="round" />
          </>
        ) : (
          <>
            <g className="kiki-eye-blink">
              <circle cx="45" cy="57" r={mood === 'excited' ? 5.2 : 4.5} fill="#1E1E2E" />
              <circle cx="75" cy="57" r={mood === 'excited' ? 5.2 : 4.5} fill="#1E1E2E" />
              <circle cx="46.6" cy="55.2" r="1.6" fill="white" />
              <circle cx="76.6" cy="55.2" r="1.6" fill="white" />
            </g>
          </>
        )}

        {/* Mouth */}
        {isSpeaking ? (
          <ellipse
            cx="60"
            cy="72"
            rx="6"
            ry="5"
            fill="#1E1E2E"
            className="kiki-mouth-speaking"
          />
        ) : mood === 'excited' || mood === 'happy' || mood === 'playful' ? (
          <path
            d="M52 69 Q60 77 68 69"
            stroke="#1E1E2E"
            strokeWidth="3"
            fill="none"
            strokeLinecap="round"
          />
        ) : mood === 'thinking' ? (
          <line x1="55" y1="72" x2="65" y2="71" stroke="#1E1E2E" strokeWidth="2.8" strokeLinecap="round" />
        ) : mood === 'sleepy' ? (
          <circle cx="60" cy="72" r="2.8" fill="#1E1E2E" />
        ) : (
          <path
            d="M54 71 Q60 74 66 71"
            stroke="#1E1E2E"
            strokeWidth="2.8"
            fill="none"
            strokeLinecap="round"
          />
        )}
      </svg>
    </div>
  );
}

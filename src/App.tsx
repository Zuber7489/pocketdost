import { useCallback, useEffect, useRef, useState } from 'react';
import { Flame, Mic, MicOff, Send, SlidersHorizontal } from 'lucide-react';
import { KikiAvatar } from './components/KikiAvatar';
import { StudyTimer } from './components/StudyTimer';
import { ContextDrawer } from './components/ContextDrawer';
import { useLiveKiki } from './hooks/useLiveKiki';
import type { ActiveMode, CharacterMood, ChatMessage, UserContext } from './types';

const STORAGE_KEY = 'pocket_dost_context_v1';

const DEFAULT_CONTEXT: UserContext = {
  userName: 'Yaar',
  streakDays: 3,
  activeMode: 'CHITCHAT',
  memories: ['Loves late-night masala chai', 'Preparing for upcoming tech interviews'],
  studyState: 'IDLE',
};

function loadInitialContext(): UserContext {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return DEFAULT_CONTEXT;
    return { ...DEFAULT_CONTEXT, ...JSON.parse(raw) };
  } catch {
    return DEFAULT_CONTEXT;
  }
}

export function App() {
  const [context, setContext] = useState<UserContext>(loadInitialContext);
  const [mood, setMood] = useState<CharacterMood>('happy');
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState('');
  const [sendingText, setSendingText] = useState(false);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [hasApiKey, setHasApiKey] = useState<boolean | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const feedRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(context));
  }, [context]);

  useEffect(() => {
    fetch('/api/health')
      .then((r) => r.json())
      .then((d) => setHasApiKey(Boolean(d.hasApiKey)))
      .catch(() => setHasApiKey(false));
  }, []);

  useEffect(() => {
    if (feedRef.current) {
      feedRef.current.scrollTop = feedRef.current.scrollHeight;
    }
  }, [messages]);

  const appendMessage = useCallback(
    (role: 'user' | 'kiki', text: string, msgMood?: CharacterMood, isTranscript = false) => {
      const cleaned = text.trim();
      if (!cleaned) return;
      setMessages((prev) => {
        const last = prev[prev.length - 1];
        // Merge streaming transcript chunks from the same speaker
        if (isTranscript && last && last.isTranscript && last.role === role) {
          return [
            ...prev.slice(0, -1),
            { ...last, text: `${last.text} ${cleaned}`.replace(/\s+/g, ' ').trim() },
          ];
        }
        return [
          ...prev,
          {
            id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
            role,
            text: cleaned,
            mood: msgMood,
            timestamp: new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
            isTranscript,
          },
        ];
      });
    },
    [],
  );

  const live = useLiveKiki({
    onMoodChange: (nextMood) => setMood(nextMood),
    onTranscript: (role, text) => appendMessage(role, text, undefined, true),
    onError: (msg) => setErrorMsg(msg),
  });

  const handleModeSwitch = (mode: ActiveMode) => {
    setContext((prev) => ({
      ...prev,
      activeMode: mode,
      studyState: mode === 'STUDY_BUDDY' ? prev.studyState : 'IDLE',
    }));
    if (mode === 'VENT') setMood('comforting');
    else if (mode === 'STUDY_BUDDY') setMood('thinking');
    else setMood('happy');
  };

  const handleStudyPhaseChange = useCallback((phase: 'FOCUS' | 'BREAK' | 'IDLE') => {
    setContext((prev) => {
      if (prev.studyState === phase) return prev;
      return { ...prev, studyState: phase };
    });
  }, []);

  const handleSendText = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = input.trim();
    if (!trimmed || sendingText) return;

    setErrorMsg(null);
    setInput('');
    appendMessage('user', trimmed);

    if (live.isConnected && live.sendLiveText(trimmed)) {
      return;
    }

    setSendingText(true);
    setMood('thinking');

    try {
      const res = await fetch('/api/chat', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          message: trimmed,
          history: messages.slice(-10).map((m) => ({ role: m.role, text: m.text })),
          context: {
            ...context,
            currentTime: new Date().toLocaleTimeString('en-IN', {
              hour: 'numeric',
              minute: '2-digit',
              hour12: true,
              timeZoneName: 'short',
            }),
          },
        }),
      });
      const data = await res.json();
      if (!res.ok) {
        throw new Error(data.error || 'Failed to reach Kiki');
      }
      const nextMood: CharacterMood = data.mood || (context.activeMode === 'VENT' ? 'comforting' : 'happy');
      setMood(nextMood);
      appendMessage('kiki', data.text, nextMood);
    } catch (err) {
      setErrorMsg((err as Error).message);
      setMood('happy');
    } finally {
      setSendingText(false);
    }
  };

  const handlePokeKiki = () => {
    const moods: CharacterMood[] = ['happy', 'playful', 'excited'];
    const next = moods[(moods.indexOf(mood) + 1) % moods.length];
    setMood(next);
  };

  return (
    <div className="phone-shell" data-mode={context.activeMode}>
      <header className="top-bar">
        <div className="brand-title">
          <span className={`status-dot ${live.isConnected ? 'connected' : ''}`} />
          <span>Pocket Dost</span>
        </div>
        <div className="top-actions">
          <span className="streak-pill" title="Current streak">
            <Flame size={13} />
            {context.streakDays}d
          </span>
          <button
            type="button"
            className="icon-btn"
            onClick={() => setDrawerOpen(true)}
            aria-label="Open context settings"
          >
            <SlidersHorizontal size={16} />
          </button>
        </div>
      </header>

      <div className="mode-bar" role="tablist" aria-label="Conversation mode">
        {(
          [
            { id: 'CHITCHAT', label: 'Chitchat' },
            { id: 'VENT', label: 'Dil Ki Baat' },
            { id: 'STUDY_BUDDY', label: 'Study Buddy' },
          ] as const
        ).map((m) => (
          <button
            key={m.id}
            type="button"
            role="tab"
            aria-selected={context.activeMode === m.id}
            className={`mode-pill ${context.activeMode === m.id ? 'active' : ''}`}
            onClick={() => handleModeSwitch(m.id)}
          >
            {m.label}
          </button>
        ))}
      </div>

      <section className="kiki-stage">
        <KikiAvatar
          mood={mood}
          isListening={live.isConnected}
          isSpeaking={live.isSpeaking}
          onPoke={handlePokeKiki}
        />
        <span className="mood-badge">Kiki is {mood}</span>
      </section>

      {context.activeMode === 'STUDY_BUDDY' && (
        <StudyTimer onPhaseChange={handleStudyPhaseChange} />
      )}

      {hasApiKey === false && (
        <div className="banner-warn">
          Add your <code>GEMINI_API_KEY</code> in <code>.env</code> (see <code>.env.example</code>) and restart the server to talk with Kiki.
        </div>
      )}

      {errorMsg && <div className="banner-warn">{errorMsg}</div>}

      <main className="chat-feed" ref={feedRef}>
        {messages.length === 0 ? (
          <div className="chat-empty">
            Tap the mic for live Hinglish voice chat with Kiki, or type below to hang out.
          </div>
        ) : (
          messages.map((msg) => (
            <div key={msg.id} className={`bubble ${msg.role}`}>
              <div>{msg.text}</div>
              <div className="bubble-meta">
                {msg.role === 'kiki' ? 'Kiki' : context.userName || 'You'} · {msg.timestamp}
              </div>
            </div>
          ))
        )}
      </main>

      <footer className="input-dock">
        <button
          type="button"
          className={`mic-btn ${live.isConnected ? 'live' : ''}`}
          onClick={() => (live.isConnected ? live.disconnect() : live.connect(context))}
          disabled={live.isConnecting}
          title={live.isConnected ? 'Stop live voice' : 'Start live voice with Kiki'}
          aria-label={live.isConnected ? 'Stop live voice' : 'Start live voice'}
        >
          {live.isConnected ? <MicOff size={19} /> : <Mic size={19} />}
        </button>

        <form className="chat-form" onSubmit={handleSendText}>
          <input
            className="chat-input"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder={
              live.isConnected
                ? 'Speaking live... or type here'
                : 'Bol yaar, kya chal raha hai?'
            }
          />
          <button
            type="submit"
            className="send-btn"
            disabled={!input.trim() || sendingText}
            aria-label="Send message"
          >
            <Send size={15} />
          </button>
        </form>
      </footer>

      <ContextDrawer
        open={drawerOpen}
        context={context}
        onChange={setContext}
        onClose={() => setDrawerOpen(false)}
      />
    </div>
  );
}

export default App;

import { useEffect, useState } from 'react';

interface StudyTimerProps {
  onPhaseChange: (phase: 'FOCUS' | 'BREAK' | 'IDLE') => void;
}

const FOCUS_SECONDS = 25 * 60;
const BREAK_SECONDS = 5 * 60;

export function StudyTimer({ onPhaseChange }: StudyTimerProps) {
  const [phase, setPhase] = useState<'FOCUS' | 'BREAK'>('FOCUS');
  const [secondsLeft, setSecondsLeft] = useState(FOCUS_SECONDS);
  const [running, setRunning] = useState(false);

  useEffect(() => {
    onPhaseChange(running ? phase : 'IDLE');
  }, [running, phase, onPhaseChange]);

  useEffect(() => {
    if (!running) return;
    const id = window.setInterval(() => {
      setSecondsLeft((prev) => {
        if (prev <= 1) {
          const nextPhase = phase === 'FOCUS' ? 'BREAK' : 'FOCUS';
          setPhase(nextPhase);
          return nextPhase === 'FOCUS' ? FOCUS_SECONDS : BREAK_SECONDS;
        }
        return prev - 1;
      });
    }, 1000);
    return () => window.clearInterval(id);
  }, [running, phase]);

  const mins = String(Math.floor(secondsLeft / 60)).padStart(2, '0');
  const secs = String(secondsLeft % 60).padStart(2, '0');

  return (
    <div className="study-bar">
      <div>
        <span>{phase === 'FOCUS' ? 'Focus Block' : 'Break Time'}: </span>
        <span className="study-timer-val">
          {mins}:{secs}
        </span>
      </div>
      <div className="study-actions">
        <button
          type="button"
          className="mini-btn"
          onClick={() => setRunning((r) => !r)}
        >
          {running ? 'Pause' : 'Start'}
        </button>
        <button
          type="button"
          className="mini-btn"
          onClick={() => {
            const next = phase === 'FOCUS' ? 'BREAK' : 'FOCUS';
            setPhase(next);
            setSecondsLeft(next === 'FOCUS' ? FOCUS_SECONDS : BREAK_SECONDS);
          }}
        >
          Switch
        </button>
      </div>
    </div>
  );
}

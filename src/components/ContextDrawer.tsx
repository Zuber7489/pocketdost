import { useEffect, useState } from 'react';
import { X, Plus, Trash2 } from 'lucide-react';
import type { UserContext } from '../types';

interface ContextDrawerProps {
  open: boolean;
  context: UserContext;
  onChange: (next: UserContext) => void;
  onClose: () => void;
}

export function ContextDrawer({ open, context, onChange, onClose }: ContextDrawerProps) {
  const [newMemory, setNewMemory] = useState('');
  const [promptPreview, setPromptPreview] = useState('');

  useEffect(() => {
    if (!open) return;
    fetch('/api/prompt-preview', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(context),
    })
      .then((r) => r.json())
      .then((d) => {
        if (d.prompt) setPromptPreview(d.prompt);
      })
      .catch(() => {});
  }, [open, context]);

  if (!open) return null;

  const addMemory = () => {
    const trimmed = newMemory.trim();
    if (!trimmed) return;
    onChange({ ...context, memories: [...context.memories, trimmed] });
    setNewMemory('');
  };

  return (
    <div className="drawer-backdrop" onClick={onClose}>
      <div className="drawer-sheet" onClick={(e) => e.stopPropagation()}>
        <div className="drawer-header">
          <h3>Dost Context & Prompt</h3>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Close">
            <X size={16} />
          </button>
        </div>

        <div className="field-group">
          <label htmlFor="user-name-input">Your Name</label>
          <input
            id="user-name-input"
            className="field-input"
            value={context.userName}
            onChange={(e) => onChange({ ...context, userName: e.target.value })}
            placeholder="e.g. Aarav"
          />
        </div>

        <div className="field-group">
          <label htmlFor="streak-input">Streak Days</label>
          <input
            id="streak-input"
            type="number"
            min={0}
            className="field-input"
            value={context.streakDays}
            onChange={(e) =>
              onChange({ ...context, streakDays: Math.max(0, Number(e.target.value) || 0) })
            }
          />
        </div>

        <div className="field-group">
          <label>Relevant Past Memories</label>
          <div className="memory-list">
            {context.memories.map((mem, idx) => (
              <div key={`${mem}-${idx}`} className="memory-item">
                <span>{mem}</span>
                <button
                  type="button"
                  className="mini-btn"
                  onClick={() =>
                    onChange({
                      ...context,
                      memories: context.memories.filter((_, i) => i !== idx),
                    })
                  }
                  aria-label="Remove memory"
                >
                  <Trash2 size={12} />
                </button>
              </div>
            ))}
          </div>
          <div style={{ display: 'flex', gap: 6 }}>
            <input
              className="field-input"
              style={{ flex: 1 }}
              value={newMemory}
              onChange={(e) => setNewMemory(e.target.value)}
              placeholder="e.g. Has a tech interview tomorrow"
              onKeyDown={(e) => {
                if (e.key === 'Enter') {
                  e.preventDefault();
                  addMemory();
                }
              }}
            />
            <button type="button" className="mini-btn" onClick={addMemory}>
              <Plus size={14} />
            </button>
          </div>
        </div>

        <div className="field-group">
          <label>Rendered System Prompt (from prompts/kiki_system_prompt.md)</label>
          <pre className="prompt-pre">{promptPreview || 'Loading preview...'}</pre>
        </div>
      </div>
    </div>
  );
}

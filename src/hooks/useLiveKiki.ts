import { useCallback, useRef, useState } from 'react';
import { GoogleGenAI, Modality, type LiveServerMessage } from '@google/genai';
import type { CharacterMood, UserContext } from '../types';

interface UseLiveKikiOptions {
  onMoodChange: (mood: CharacterMood) => void;
  onTranscript: (role: 'user' | 'kiki', text: string) => void;
  onError: (msg: string) => void;
}

const VALID_MOODS = new Set<CharacterMood>([
  'happy',
  'excited',
  'listening',
  'thinking',
  'comforting',
  'sleepy',
  'playful',
]);

function downsampleTo16k(input: Float32Array, inputSampleRate: number): Int16Array {
  if (inputSampleRate === 16000) {
    const out = new Int16Array(input.length);
    for (let i = 0; i < input.length; i++) {
      const s = Math.max(-1, Math.min(1, input[i]));
      out[i] = s < 0 ? s * 0x8000 : s * 0x7fff;
    }
    return out;
  }
  const ratio = inputSampleRate / 16000;
  const newLength = Math.round(input.length / ratio);
  const result = new Int16Array(newLength);
  for (let i = 0; i < newLength; i++) {
    const idx = Math.min(input.length - 1, Math.round(i * ratio));
    const s = Math.max(-1, Math.min(1, input[idx]));
    result[i] = s < 0 ? s * 0x8000 : s * 0x7fff;
  }
  return result;
}

function int16ToBase64(pcm: Int16Array): string {
  const bytes = new Uint8Array(pcm.buffer);
  let binary = '';
  for (let i = 0; i < bytes.byteLength; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary);
}

function base64ToFloat32(base64: string): Float32Array {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  const int16 = new Int16Array(bytes.buffer);
  const float32 = new Float32Array(int16.length);
  for (let i = 0; i < int16.length; i++) {
    float32[i] = int16[i] / 32768;
  }
  return float32;
}

export function useLiveKiki({ onMoodChange, onTranscript, onError }: UseLiveKikiOptions) {
  const [isConnected, setIsConnected] = useState(false);
  const [isConnecting, setIsConnecting] = useState(false);
  const [isSpeaking, setIsSpeaking] = useState(false);

  const sessionRef = useRef<Awaited<ReturnType<GoogleGenAI['live']['connect']>> | null>(null);
  const captureCtxRef = useRef<AudioContext | null>(null);
  const playbackCtxRef = useRef<AudioContext | null>(null);
  const mediaStreamRef = useRef<MediaStream | null>(null);
  const processorRef = useRef<ScriptProcessorNode | null>(null);
  const activeSourcesRef = useRef<Set<AudioBufferSourceNode>>(new Set());
  const nextPlayTimeRef = useRef<number>(0);

  const stopPlayback = useCallback(() => {
    activeSourcesRef.current.forEach((src) => {
      try {
        src.stop();
      } catch {
        // ignore
      }
    });
    activeSourcesRef.current.clear();
    if (playbackCtxRef.current) {
      nextPlayTimeRef.current = playbackCtxRef.current.currentTime;
    }
    setIsSpeaking(false);
  }, []);

  const scheduleAudioChunk = useCallback((base64Data: string) => {
    const ctx = playbackCtxRef.current;
    if (!ctx) return;
    if (ctx.state === 'suspended') {
      ctx.resume().catch(() => {});
    }

    const samples = base64ToFloat32(base64Data);
    const buffer = ctx.createBuffer(1, samples.length, 24000);
    buffer.getChannelData(0).set(samples);

    const source = ctx.createBufferSource();
    source.buffer = buffer;
    source.connect(ctx.destination);

    const now = ctx.currentTime;
    const startAt = Math.max(now, nextPlayTimeRef.current);
    nextPlayTimeRef.current = startAt + buffer.duration;

    activeSourcesRef.current.add(source);
    setIsSpeaking(true);

    source.onended = () => {
      activeSourcesRef.current.delete(source);
      if (activeSourcesRef.current.size === 0) {
        setIsSpeaking(false);
      }
    };

    source.start(startAt);
  }, []);

  const disconnect = useCallback(() => {
    stopPlayback();
    if (processorRef.current) {
      processorRef.current.disconnect();
      processorRef.current = null;
    }
    if (mediaStreamRef.current) {
      mediaStreamRef.current.getTracks().forEach((t) => t.stop());
      mediaStreamRef.current = null;
    }
    if (captureCtxRef.current) {
      captureCtxRef.current.close().catch(() => {});
      captureCtxRef.current = null;
    }
    if (playbackCtxRef.current) {
      playbackCtxRef.current.close().catch(() => {});
      playbackCtxRef.current = null;
    }
    if (sessionRef.current) {
      try {
        sessionRef.current.close();
      } catch {
        // ignore
      }
      sessionRef.current = null;
    }
    setIsConnected(false);
    setIsConnecting(false);
  }, [stopPlayback]);

  const connect = useCallback(
    async (context: UserContext) => {
      if (isConnected || isConnecting) return;
      setIsConnecting(true);

      try {
        const tokenRes = await fetch('/api/live-token', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            ...context,
            currentTime: new Date().toLocaleTimeString('en-IN', {
              hour: 'numeric',
              minute: '2-digit',
              hour12: true,
              timeZoneName: 'short',
            }),
          }),
        });

        const tokenData = await tokenRes.json();
        if (!tokenRes.ok || !tokenData.token) {
          throw new Error(tokenData.error || 'Failed to get live session token');
        }

        const stream = await navigator.mediaDevices.getUserMedia({
          audio: {
            channelCount: 1,
            echoCancellation: true,
            noiseSuppression: true,
            autoGainControl: true,
          },
        });
        mediaStreamRef.current = stream;

        const captureCtx = new AudioContext();
        captureCtxRef.current = captureCtx;

        const playbackCtx = new AudioContext({ sampleRate: 24000 });
        playbackCtxRef.current = playbackCtx;
        nextPlayTimeRef.current = playbackCtx.currentTime;

        const ai = new GoogleGenAI({
          apiKey: tokenData.token,
          apiVersion: 'v1alpha',
        });

        const session = await ai.live.connect({
          model: tokenData.model || 'gemini-3.8-live',
          config: {
            responseModalities: [Modality.AUDIO],
          },
          callbacks: {
            onopen: () => {
              setIsConnected(true);
              setIsConnecting(false);
              onMoodChange('listening');
            },
            onmessage: (message: LiveServerMessage) => {
              const content = message.serverContent;
              if (content?.interrupted) {
                stopPlayback();
              }

              if (content?.modelTurn?.parts) {
                for (const part of content.modelTurn.parts) {
                  if (part.inlineData?.data) {
                    scheduleAudioChunk(part.inlineData.data);
                  }
                }
              }

              if (content?.inputTranscription?.text) {
                onTranscript('user', content.inputTranscription.text);
              }
              if (content?.outputTranscription?.text) {
                onTranscript('kiki', content.outputTranscription.text);
              }

              if (message.toolCall?.functionCalls) {
                const responses = message.toolCall.functionCalls.map((fc) => {
                  if (fc.name === 'set_character_mood') {
                    const moodArg = fc.args?.mood as CharacterMood | undefined;
                    if (moodArg && VALID_MOODS.has(moodArg)) {
                      onMoodChange(moodArg);
                    }
                  }
                  return {
                    id: fc.id,
                    name: fc.name,
                    response: { result: { ok: true } },
                  };
                });

                session.sendToolResponse({ functionResponses: responses });
              }
            },
            onerror: (e: ErrorEvent) => {
              onError(e.message || 'Live voice connection error.');
              disconnect();
            },
            onclose: () => {
              disconnect();
            },
          },
        });

        sessionRef.current = session;

        const source = captureCtx.createMediaStreamSource(stream);
        const processor = captureCtx.createScriptProcessor(4096, 1, 1);
        processorRef.current = processor;

        processor.onaudioprocess = (event) => {
          if (!sessionRef.current) return;
          const inputData = event.inputBuffer.getChannelData(0);
          const pcm16 = downsampleTo16k(inputData, captureCtx.sampleRate);
          const base64 = int16ToBase64(pcm16);
          sessionRef.current.sendRealtimeInput({
            audio: {
              data: base64,
              mimeType: 'audio/pcm;rate=16000',
            },
          });
        };

        source.connect(processor);
        processor.connect(captureCtx.destination);
      } catch (err) {
        onError((err as Error).message || 'Could not start voice session.');
        disconnect();
      }
    },
    [isConnected, isConnecting, disconnect, onError, onMoodChange, onTranscript, scheduleAudioChunk, stopPlayback],
  );

  const sendLiveText = useCallback((text: string) => {
    if (!sessionRef.current) return false;
    sessionRef.current.sendRealtimeInput({ text });
    return true;
  }, []);

  return {
    isConnected,
    isConnecting,
    isSpeaking,
    connect,
    disconnect,
    sendLiveText,
  };
}

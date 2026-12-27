import React, { createContext, useState, useContext, useCallback } from 'react';

const PlayerContext = createContext(null);

const STORAGE_RATE_KEY = 'pigeon_player_playback_rate';
const STORAGE_SKIP_KEY = 'pigeon_player_skip_seconds';
const STORAGE_VOLUME_KEY = 'pigeon_player_volume';

function readStoredNumber(key, fallback, min, max) {
  try {
    const raw = localStorage.getItem(key);
    const parsed = raw !== null ? Number(raw) : NaN;
    if (Number.isFinite(parsed) && parsed >= min && parsed <= max) {
      return parsed;
    }
  } catch {
    // Ignore storage read errors
  }
  return fallback;
}

function writeStoredValue(key, value) {
  try {
    localStorage.setItem(key, String(value));
  } catch {
    // Ignore storage write errors
  }
}

export const PlayerProvider = ({ children }) => {
  const [currentEpisode, setCurrentEpisode] = useState(null);
  const [isPlaying, setIsPlaying] = useState(false);
  const [isMaximized, setIsMaximized] = useState(false);
  const [feedTitle, setFeedTitle] = useState('');
  const [feedMeta, setFeedMeta] = useState(null);

  const [playbackRate, setPlaybackRateState] = useState(() =>
    readStoredNumber(STORAGE_RATE_KEY, 1, 0.5, 2.5),
  );
  const [skipSeconds, setSkipSecondsState] = useState(() =>
    readStoredNumber(STORAGE_SKIP_KEY, 10, 5, 60),
  );
  const [volume, setVolumeState] = useState(() => readStoredNumber(STORAGE_VOLUME_KEY, 1, 0, 1));
  const [isMuted, setIsMuted] = useState(false);

  const setPlaybackRate = useCallback((nextRate) => {
    const clamped = Math.round(Math.min(2.5, Math.max(0.5, Number(nextRate) || 1)) * 100) / 100;
    setPlaybackRateState(clamped);
    writeStoredValue(STORAGE_RATE_KEY, clamped);
  }, []);

  const setSkipSeconds = useCallback((nextSeconds) => {
    const normalized = Math.min(60, Math.max(5, Math.round(Number(nextSeconds) || 10)));
    setSkipSecondsState(normalized);
    writeStoredValue(STORAGE_SKIP_KEY, normalized);
  }, []);

  const setVolume = useCallback((nextVolume) => {
    const clamped = Math.min(1, Math.max(0, Number(nextVolume) || 0));
    setVolumeState(clamped);
    if (clamped > 0) {
      setIsMuted(false);
    }
    writeStoredValue(STORAGE_VOLUME_KEY, clamped);
  }, []);

  const toggleMute = useCallback(() => {
    setIsMuted((prev) => !prev);
  }, []);

  const play = useCallback((episode, feed) => {
    setCurrentEpisode(episode);
    setFeedTitle(feed?.customTitle || feed?.title || '');
    setFeedMeta(
      feed?.id
        ? { id: feed.id, type: String(feed.type || 'channel').toLowerCase() }
        : null,
    );
    setIsPlaying(true);
    setIsMaximized(false);
  }, []);

  const pause = useCallback(() => {
    setIsPlaying(false);
  }, []);

  const setPlayingState = useCallback((playing) => {
    setIsPlaying(Boolean(playing));
  }, []);

  const close = useCallback(() => {
    setCurrentEpisode(null);
    setFeedMeta(null);
    setIsPlaying(false);
    setIsMaximized(false);
  }, []);

  const toggleMaximize = useCallback(() => {
    setIsMaximized((prev) => !prev);
  }, []);

  const minimize = useCallback(() => {
    setIsMaximized(false);
  }, []);

  return (
    <PlayerContext.Provider
      value={{
        currentEpisode,
        feedTitle,
        feedMeta,
        isPlaying,
        isMaximized,
        playbackRate,
        skipSeconds,
        volume,
        isMuted,
        play,
        pause,
        setPlayingState,
        close,
        toggleMaximize,
        minimize,
        setPlaybackRate,
        setSkipSeconds,
        setVolume,
        toggleMute,
      }}
    >
      {children}
    </PlayerContext.Provider>
  );
};

// eslint-disable-next-line react-refresh/only-export-components
export const usePlayer = () => {
  const context = useContext(PlayerContext);
  if (!context) {
    throw new Error('usePlayer must be used within a PlayerProvider');
  }
  return context;
};

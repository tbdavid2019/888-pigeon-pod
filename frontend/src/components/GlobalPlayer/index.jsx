import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { usePlayer } from '../../context/PlayerContext';
import Plyr from 'plyr-react';
import 'plyr-react/plyr.css';
import {
  ActionIcon,
  Badge,
  Box,
  Button,
  Divider,
  Group,
  Image,
  Loader,
  Modal,
  Paper,
  Popover,
  SegmentedControl,
  Slider,
  Stack,
  Text,
  Tooltip,
  useMantineColorScheme,
} from '@mantine/core';
import { useMediaQuery, useDisclosure } from '@mantine/hooks';
import {
  IconCheck,
  IconChevronUp,
  IconHeadphones,
  IconPlayerPauseFilled,
  IconPlayerPlayFilled,
  IconRewindBackward10,
  IconRewindBackward15,
  IconRewindBackward30,
  IconRewindBackward5,
  IconRewindForward10,
  IconRewindForward15,
  IconRewindForward30,
  IconRewindForward5,
  IconShare3,
  IconVolume,
  IconVolume2,
  IconVolumeOff,
  IconX,
} from '@tabler/icons-react';
import { useTranslation } from 'react-i18next';
import { copyToClipboard, showError, showSuccess } from '../../helpers/index.js';

const SPEED_SLOW_PRESETS = [0.5, 0.75, 0.9];
const SPEED_STANDARD_PRESETS = [1, 1.25, 1.5, 2];
const PROGRESS_KEY_PREFIX = 'pigeon_player_progress_';

function formatClockTime(seconds) {
  if (!Number.isFinite(seconds) || seconds < 0) {
    return '00:00';
  }
  const totalSeconds = Math.floor(seconds);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const remainingSeconds = totalSeconds % 60;
  const pad = (val) => val.toString().padStart(2, '0');
  if (hours > 0) {
    return `${hours}:${pad(minutes)}:${pad(remainingSeconds)}`;
  }
  return `${pad(minutes)}:${pad(remainingSeconds)}`;
}

function getSkipBackIcon(seconds, size = 24) {
  if (seconds === 5) return <IconRewindBackward5 size={size} stroke={1.8} />;
  if (seconds === 15) return <IconRewindBackward15 size={size} stroke={1.8} />;
  if (seconds === 30) return <IconRewindBackward30 size={size} stroke={1.8} />;
  return <IconRewindBackward10 size={size} stroke={1.8} />;
}

function getSkipForwardIcon(seconds, size = 24) {
  if (seconds === 5) return <IconRewindForward5 size={size} stroke={1.8} />;
  if (seconds === 15) return <IconRewindForward15 size={size} stroke={1.8} />;
  if (seconds === 30) return <IconRewindForward30 size={size} stroke={1.8} />;
  return <IconRewindForward10 size={size} stroke={1.8} />;
}

function readSavedEpisodeProgress(episodeId) {
  if (!episodeId) return 0;
  try {
    const raw = localStorage.getItem(`${PROGRESS_KEY_PREFIX}${episodeId}`);
    const parsed = raw !== null ? Number(raw) : 0;
    return Number.isFinite(parsed) && parsed > 0 ? parsed : 0;
  } catch {
    return 0;
  }
}

function saveEpisodeProgress(episodeId, position, duration) {
  if (!episodeId) return;
  try {
    if (duration > 0 && position >= duration - 8) {
      localStorage.removeItem(`${PROGRESS_KEY_PREFIX}${episodeId}`);
      return;
    }
    if (position > 2) {
      localStorage.setItem(`${PROGRESS_KEY_PREFIX}${episodeId}`, String(Math.floor(position)));
    }
  } catch {
    // Ignore storage errors
  }
}

const GlobalPlayer = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const {
    currentEpisode,
    feedTitle,
    feedMeta,
    isPlaying,
    playbackRate,
    skipSeconds,
    volume,
    isMuted,
    setPlayingState,
    close,
    setPlaybackRate,
    setSkipSeconds,
    setVolume,
    toggleMute,
  } = usePlayer();

  const isSmallScreen = useMediaQuery('(max-width: 36em)');
  const isSmall = useMediaQuery('(max-width: 48em)');
  const isLarge = useMediaQuery('(min-width: 75em)');
  const modalWidth = isSmall ? '95%' : isLarge ? '75%' : '85%';

  const { colorScheme } = useMantineColorScheme();
  const isDark = colorScheme === 'dark';

  const audioRef = useRef(null);
  const plyrRef = useRef(null);
  const pendingResumeRef = useRef(null);
  const lastSavedTickRef = useRef(0);

  const [videoModalOpened, { open: openVideoModal, close: closeVideoModal }] = useDisclosure(false);
  const [speedMenuOpened, setSpeedMenuOpened] = useState(false);
  const [volumeMenuOpened, setVolumeMenuOpened] = useState(false);
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [isBuffering, setIsBuffering] = useState(false);
  const [isScrubbing, setIsScrubbing] = useState(false);
  const [scrubValue, setScrubValue] = useState(0);
  const [showRemaining, setShowRemaining] = useState(false);
  const [momentCopied, setMomentCopied] = useState(false);

  const isVideo = currentEpisode?.mediaType?.startsWith('video') || false;
  const audioSrc = currentEpisode && !isVideo ? `/media/${currentEpisode.id}.m4a` : null;

  // Auto-open modal for video
  useEffect(() => {
    if (isVideo && currentEpisode) {
      openVideoModal();
    }
  }, [currentEpisode, isVideo, openVideoModal]);

  // Reset and load audio source when switching episode
  useEffect(() => {
    if (!currentEpisode || isVideo) {
      return;
    }
    const audio = audioRef.current;
    if (!audio || !audioSrc) {
      return;
    }

    const saved = readSavedEpisodeProgress(currentEpisode.id);
    pendingResumeRef.current = saved > 2 ? saved : null;
    lastSavedTickRef.current = 0;

    setCurrentTime(saved > 2 ? saved : 0);
    setDuration(0);
    setIsBuffering(true);
    setSpeedMenuOpened(false);

    audio.src = audioSrc;
    audio.playbackRate = playbackRate;
    audio.defaultPlaybackRate = playbackRate;
    audio.volume = isMuted ? 0 : volume;
    audio.muted = isMuted;

    audio
      .play()
      .then(() => {
        setPlayingState(true);
      })
      .catch(() => {
        setPlayingState(false);
        setIsBuffering(false);
      });
  }, [currentEpisode?.id, isVideo, audioSrc]);

  // Sync playbackRate to audio or Plyr video
  useEffect(() => {
    const audio = audioRef.current;
    if (audio && !isVideo) {
      try {
        audio.playbackRate = playbackRate;
        audio.defaultPlaybackRate = playbackRate;
      } catch {
        // Ignore browser constraint
      }
    }
    const player = plyrRef.current?.plyr;
    if (player && isVideo) {
      try {
        player.speed = playbackRate;
      } catch {
        // Ignore until ready
      }
    }
  }, [playbackRate, isVideo]);

  // Sync volume & mute to audio element
  useEffect(() => {
    const audio = audioRef.current;
    if (audio && !isVideo) {
      audio.volume = volume;
      audio.muted = isMuted;
    }
  }, [volume, isMuted, isVideo]);

  // Audio event listeners
  useEffect(() => {
    const audio = audioRef.current;
    if (!audio || isVideo || !currentEpisode) {
      return undefined;
    }

    const handleLoadedMetadata = () => {
      const audioDur = Number.isFinite(audio.duration) ? audio.duration : 0;
      setDuration(audioDur);
      audio.playbackRate = playbackRate;
      if (pendingResumeRef.current !== null && audioDur > pendingResumeRef.current + 5) {
        audio.currentTime = pendingResumeRef.current;
        setCurrentTime(pendingResumeRef.current);
      }
      pendingResumeRef.current = null;
      setIsBuffering(false);
    };

    const handleTimeUpdate = () => {
      const pos = audio.currentTime || 0;
      const dur = Number.isFinite(audio.duration) ? audio.duration : 0;
      if (!isScrubbing) {
        setCurrentTime(pos);
      }
      if (dur > 0 && dur !== duration) {
        setDuration(dur);
      }
      if (Math.abs(pos - lastSavedTickRef.current) >= 3) {
        lastSavedTickRef.current = pos;
        saveEpisodeProgress(currentEpisode.id, pos, dur);
      }
    };

    const handlePlay = () => {
      setPlayingState(true);
      setIsBuffering(false);
    };

    const handlePause = () => {
      setPlayingState(false);
      saveEpisodeProgress(
        currentEpisode.id,
        audio.currentTime || 0,
        Number.isFinite(audio.duration) ? audio.duration : 0,
      );
    };

    const handleWaiting = () => setIsBuffering(true);
    const handleCanPlay = () => setIsBuffering(false);

    const handleEnded = () => {
      setPlayingState(false);
      saveEpisodeProgress(currentEpisode.id, audio.duration || 0, audio.duration || 0);
    };

    audio.addEventListener('loadedmetadata', handleLoadedMetadata);
    audio.addEventListener('durationchange', handleLoadedMetadata);
    audio.addEventListener('timeupdate', handleTimeUpdate);
    audio.addEventListener('play', handlePlay);
    audio.addEventListener('pause', handlePause);
    audio.addEventListener('waiting', handleWaiting);
    audio.addEventListener('canplay', handleCanPlay);
    audio.addEventListener('ended', handleEnded);

    return () => {
      audio.removeEventListener('loadedmetadata', handleLoadedMetadata);
      audio.removeEventListener('durationchange', handleLoadedMetadata);
      audio.removeEventListener('timeupdate', handleTimeUpdate);
      audio.removeEventListener('play', handlePlay);
      audio.removeEventListener('pause', handlePause);
      audio.removeEventListener('waiting', handleWaiting);
      audio.removeEventListener('canplay', handleCanPlay);
      audio.removeEventListener('ended', handleEnded);
    };
  }, [currentEpisode, isVideo, isScrubbing, duration, playbackRate, setPlayingState]);

  const togglePlayPause = useCallback(async () => {
    if (isVideo) {
      const player = plyrRef.current?.plyr;
      if (player) {
        player.togglePlay();
      }
      return;
    }
    const audio = audioRef.current;
    if (!audio) return;
    if (audio.paused) {
      try {
        await audio.play();
      } catch {
        setPlayingState(false);
      }
    } else {
      audio.pause();
    }
  }, [isVideo, setPlayingState]);

  const seekTo = useCallback(
    (seconds) => {
      if (isVideo) {
        const player = plyrRef.current?.plyr;
        if (player) {
          player.currentTime = Math.max(0, Math.min(seconds, player.duration || Infinity));
        }
        return;
      }
      const audio = audioRef.current;
      if (!audio) return;
      const clamped = Math.max(0, Math.min(seconds, audio.duration || Infinity));
      audio.currentTime = clamped;
      setCurrentTime(clamped);
    },
    [isVideo],
  );

  const skipBy = useCallback(
    (delta) => {
      if (isVideo) {
        const player = plyrRef.current?.plyr;
        if (player) {
          const next = Math.max(0, Math.min((player.currentTime || 0) + delta, player.duration || Infinity));
          player.currentTime = next;
        }
        return;
      }
      const audio = audioRef.current;
      if (!audio) return;
      const next = Math.max(0, Math.min((audio.currentTime || 0) + delta, audio.duration || Infinity));
      audio.currentTime = next;
      setCurrentTime(next);
    },
    [isVideo],
  );

  // MediaSession integration for lockscreen / headset controls
  useEffect(() => {
    if (
      typeof navigator === 'undefined' ||
      !('mediaSession' in navigator) ||
      !currentEpisode ||
      isVideo
    ) {
      return undefined;
    }
    const cover = currentEpisode.maxCoverUrl || currentEpisode.defaultCoverUrl;
    try {
      if (typeof MediaMetadata !== 'undefined') {
        navigator.mediaSession.metadata = new MediaMetadata({
          title: currentEpisode.title || 'PigeonPod',
          artist: feedTitle || 'PigeonPod',
          artwork: cover ? [{ src: cover }] : [],
        });
      }
      navigator.mediaSession.setActionHandler('play', () => {
        audioRef.current?.play().catch(() => {});
      });
      navigator.mediaSession.setActionHandler('pause', () => {
        audioRef.current?.pause();
      });
      navigator.mediaSession.setActionHandler('seekbackward', () => skipBy(-skipSeconds));
      navigator.mediaSession.setActionHandler('seekforward', () => skipBy(skipSeconds));
      navigator.mediaSession.setActionHandler('seekto', (details) => {
        if (typeof details.seekTime === 'number') {
          seekTo(details.seekTime);
        }
      });
    } catch {
      // Ignore MediaSession errors on unsupported browsers
    }

    return () => {
      if (!('mediaSession' in navigator)) return;
      try {
        navigator.mediaSession.setActionHandler('play', null);
        navigator.mediaSession.setActionHandler('pause', null);
        navigator.mediaSession.setActionHandler('seekbackward', null);
        navigator.mediaSession.setActionHandler('seekforward', null);
        navigator.mediaSession.setActionHandler('seekto', null);
      } catch {
        // Ignore cleanup errors
      }
    };
  }, [currentEpisode, feedTitle, isVideo, skipBy, seekTo, skipSeconds]);

  useEffect(() => {
    if (typeof navigator === 'undefined' || !('mediaSession' in navigator) || isVideo || !currentEpisode) {
      return;
    }
    try {
      navigator.mediaSession.playbackState = isPlaying ? 'playing' : 'paused';
      if (Number.isFinite(duration) && duration > 0 && 'setPositionState' in navigator.mediaSession) {
        navigator.mediaSession.setPositionState({
          duration,
          playbackRate,
          position: Math.max(0, Math.min(currentTime, duration)),
        });
      }
    } catch {
      // Ignore unsupported MediaSession methods
    }
  }, [currentEpisode, isVideo, isPlaying, duration, currentTime, playbackRate]);

  // Global keyboard shortcuts when not typing
  useEffect(() => {
    if (!currentEpisode || isVideo) return undefined;
    const onKeyDown = (event) => {
      const tag = event.target?.tagName?.toLowerCase();
      if (tag === 'input' || tag === 'textarea' || event.target?.isContentEditable) {
        return;
      }
      if (event.code === 'Space') {
        event.preventDefault();
        togglePlayPause().then();
      } else if (event.code === 'ArrowLeft') {
        event.preventDefault();
        skipBy(-skipSeconds);
      } else if (event.code === 'ArrowRight') {
        event.preventDefault();
        skipBy(skipSeconds);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [currentEpisode, isVideo, togglePlayPause, skipBy, skipSeconds]);

  // Video source + options for Plyr
  const videoSource = useMemo(
    () =>
      currentEpisode && isVideo
        ? {
            type: 'video',
            sources: [
              {
                src: `/media/${currentEpisode.id}.mp4`,
                type: currentEpisode.enclosureType || 'video/mp4',
              },
            ],
            poster: currentEpisode.maxCoverUrl || currentEpisode.defaultCoverUrl,
          }
        : null,
    [currentEpisode, isVideo],
  );

  const videoOptions = useMemo(
    () => ({
      autoplay: true,
      speed: { selected: playbackRate, options: [0.5, 0.75, 0.9, 1, 1.25, 1.5, 2] },
      controls: [
        'play-large',
        'rewind',
        'play',
        'fast-forward',
        'progress',
        'current-time',
        'mute',
        'volume',
        'captions',
        'settings',
        'airplay',
        'fullscreen',
      ],
      seekTime: skipSeconds,
    }),
    [playbackRate, skipSeconds],
  );

  const handleShareMoment = async () => {
    if (!currentEpisode?.id) return;
    const pos = Math.floor(
      isVideo ? plyrRef.current?.plyr?.currentTime || 0 : audioRef.current?.currentTime || currentTime,
    );
    const shareUrl = `${window.location.origin}/share/episode/${encodeURIComponent(currentEpisode.id)}?t=${pos}`;
    await copyToClipboard(
      shareUrl,
      () => {
        setMomentCopied(true);
        showSuccess(
          t('player_moment_copied', {
            defaultValue: 'Timestamp link copied ({{time}})',
            time: formatClockTime(pos),
          }),
        );
        setTimeout(() => setMomentCopied(false), 2000);
      },
      () => showError(t('manual_copy_instruction')),
    );
  };

  const handleClosePlayer = () => {
    if (audioRef.current) {
      audioRef.current.pause();
      audioRef.current.removeAttribute('src');
    }
    closeVideoModal();
    close();
  };

  if (!currentEpisode) return null;

  const displayedTime = isScrubbing ? scrubValue : currentTime;
  const remainingTime = Math.max(0, duration - displayedTime);
  const isSlowMode = playbackRate < 1;

  const renderSpeedLabel = (rate) => {
    if (rate === 0.5) return t('player_speed_slow', { defaultValue: 'Slow' });
    if (rate === 0.75) return t('player_speed_practice', { defaultValue: 'Practice' });
    if (rate === 0.9) return t('player_speed_gentle', { defaultValue: 'Gentle' });
    if (rate === 1) return t('player_speed_normal', { defaultValue: 'Normal' });
    if (rate === 1.25) return t('player_speed_fast', { defaultValue: 'Fast' });
    if (rate === 1.5) return t('player_speed_faster', { defaultValue: 'Faster' });
    return '2x';
  };

  const speedPopoverBody = (
    <Stack gap="xs" w={236}>
      <Box
        px="xs"
        py={5}
        style={{
          borderRadius: 'var(--mantine-radius-sm)',
          backgroundColor: isDark ? 'rgba(245, 158, 11, 0.14)' : 'rgba(245, 158, 11, 0.12)',
        }}
      >
        <Group gap={6}>
          <IconHeadphones size={14} color="#d97706" />
          <Text size="xs" fw={600} c={isDark ? 'yellow.3' : 'orange.8'}>
            {t('player_listening_practice', { defaultValue: 'Listening Practice' })}
          </Text>
        </Group>
      </Box>

      <Stack gap={4}>
        {SPEED_SLOW_PRESETS.map((rate) => {
          const active = Math.abs(playbackRate - rate) < 0.01;
          return (
            <Button
              key={rate}
              size="xs"
              variant={active ? 'filled' : 'subtle'}
              color={active ? 'orange' : 'gray'}
              justify="space-between"
              rightSection={active ? <IconCheck size={14} /> : null}
              onClick={() => {
                setPlaybackRate(rate);
                setSpeedMenuOpened(false);
              }}
            >
              <Group gap="xs">
                <Text span fw={700} ff="monospace">
                  {rate}×
                </Text>
                <Text span size="xs" opacity={0.85}>
                  {renderSpeedLabel(rate)}
                </Text>
              </Group>
            </Button>
          );
        })}
      </Stack>

      <Text size="xs" fw={600} c="dimmed" px={4}>
        {t('player_standard_and_fast', { defaultValue: 'Standard & Fast' })}
      </Text>

      <Stack gap={4}>
        {SPEED_STANDARD_PRESETS.map((rate) => {
          const active = Math.abs(playbackRate - rate) < 0.01;
          return (
            <Button
              key={rate}
              size="xs"
              variant={active ? 'filled' : 'subtle'}
              color={active ? 'blue' : 'gray'}
              justify="space-between"
              rightSection={active ? <IconCheck size={14} /> : null}
              onClick={() => {
                setPlaybackRate(rate);
                setSpeedMenuOpened(false);
              }}
            >
              <Group gap="xs">
                <Text span fw={700} ff="monospace">
                  {rate}×
                </Text>
                <Text span size="xs" opacity={0.85}>
                  {renderSpeedLabel(rate)}
                </Text>
              </Group>
            </Button>
          );
        })}
      </Stack>

      <Divider />

      <Box px={4}>
        <Group justify="space-between" mb={4}>
          <Text size="xs" fw={600} c="dimmed">
            {t('player_fine_speed', { defaultValue: 'Fine-tune Speed' })}
          </Text>
          <Badge size="xs" variant="light">
            {playbackRate}×
          </Badge>
        </Group>
        <Slider
          min={0.5}
          max={2.5}
          step={0.05}
          value={playbackRate}
          onChange={setPlaybackRate}
          label={(val) => `${val}×`}
        />
      </Box>

      <Box px={4}>
        <Text size="xs" fw={600} c="dimmed" mb={4}>
          {t('player_skip_step', { defaultValue: 'Skip Interval' })}
        </Text>
        <SegmentedControl
          fullWidth
          size="xs"
          value={String(skipSeconds)}
          onChange={(val) => setSkipSeconds(Number(val))}
          data={[
            { value: '5', label: '5s' },
            { value: '10', label: '10s' },
            { value: '15', label: '15s' },
            { value: '30', label: '30s' },
          ]}
        />
      </Box>
    </Stack>
  );

  return (
    <>
      {!isVideo ? <audio ref={audioRef} preload="metadata" playsInline /> : null}

      {/* Video Modal */}
      <Modal
        opened={videoModalOpened}
        onClose={handleClosePlayer}
        size="auto"
        centered
        withCloseButton={false}
        closeOnClickOutside={false}
        padding={0}
        styles={{
          body: { backgroundColor: 'transparent' },
          content: {
            backgroundColor: 'transparent',
            boxShadow: 'none',
            width: modalWidth,
            maxWidth: 'none',
            flex: '0 0 auto',
          },
        }}
      >
        <Box
          style={{
            position: 'relative',
            border: '1px solid rgba(255,255,255,0.2)',
            borderRadius: '12px',
            overflow: 'hidden',
            backgroundColor: 'black',
          }}
        >
          <Group
            justify="space-between"
            px="sm"
            py={8}
            style={{
              backgroundColor: 'rgba(15, 23, 42, 0.9)',
              borderBottom: '1px solid rgba(255,255,255,0.1)',
            }}
          >
            <Text size="sm" fw={600} c="white" lineClamp={1} style={{ flex: 1 }}>
              {currentEpisode.title}
            </Text>
            <Group gap={6} wrap="nowrap">
              <Tooltip
                label={t('player_rewind_sec', {
                  defaultValue: 'Rewind {{sec}}s',
                  sec: skipSeconds,
                })}
              >
                <ActionIcon variant="subtle" color="gray" onClick={() => skipBy(-skipSeconds)}>
                  {getSkipBackIcon(skipSeconds, 18)}
                </ActionIcon>
              </Tooltip>
              <Tooltip
                label={t('player_forward_sec', {
                  defaultValue: 'Forward {{sec}}s',
                  sec: skipSeconds,
                })}
              >
                <ActionIcon variant="subtle" color="gray" onClick={() => skipBy(skipSeconds)}>
                  {getSkipForwardIcon(skipSeconds, 18)}
                </ActionIcon>
              </Tooltip>
              <Popover
                opened={speedMenuOpened}
                onChange={setSpeedMenuOpened}
                position="bottom-end"
                withinPortal
                shadow="xl"
              >
                <Popover.Target>
                  <Button
                    size="compact-xs"
                    radius="xl"
                    variant="light"
                    color={isSlowMode ? 'orange' : 'blue'}
                    onClick={() => setSpeedMenuOpened((o) => !o)}
                  >
                    {playbackRate}×
                  </Button>
                </Popover.Target>
                <Popover.Dropdown p="xs">{speedPopoverBody}</Popover.Dropdown>
              </Popover>
              <Tooltip label={t('player_share_moment', { defaultValue: 'Share this moment' })}>
                <ActionIcon variant="subtle" color={momentCopied ? 'green' : 'gray'} onClick={handleShareMoment}>
                  {momentCopied ? <IconCheck size={18} /> : <IconShare3 size={18} />}
                </ActionIcon>
              </Tooltip>
              <ActionIcon variant="subtle" color="gray" onClick={handleClosePlayer} aria-label="Close">
                <IconX size={20} color="white" />
              </ActionIcon>
            </Group>
          </Group>

          {isVideo && (
            <Plyr
              key={`video-modal-${currentEpisode.id}`}
              ref={plyrRef}
              source={videoSource}
              options={videoOptions}
              style={{
                '--plyr-color-main': '#228be6',
              }}
            />
          )}
        </Box>
      </Modal>

      {/* Bottom Audio Player Bar modeled after podcast.david888.com */}
      {!isVideo && (
        <Paper
          shadow="xl"
          radius={0}
          style={{
            position: 'fixed',
            bottom: 0,
            left: 0,
            right: 0,
            zIndex: 200,
            backgroundColor: isDark ? 'rgba(24, 24, 27, 0.94)' : 'rgba(255, 255, 255, 0.94)',
            backdropFilter: 'blur(20px) saturate(140%)',
            WebkitBackdropFilter: 'blur(20px) saturate(140%)',
            borderTop: `1px solid ${isDark ? 'rgba(63, 63, 70, 0.7)' : 'rgba(228, 228, 231, 0.9)'}`,
            boxShadow: '0 -10px 35px -5px rgba(0, 0, 0, 0.12)',
            padding: isSmallScreen
              ? '6px 12px max(8px, env(safe-area-inset-bottom))'
              : '8px 24px max(10px, env(safe-area-inset-bottom))',
          }}
        >
          <Box maw={1080} mx="auto">
            <Stack gap={4}>
              {/* Row 1: Progress Scrubbing Timeline */}
              <Group gap="xs" wrap="nowrap" align="center">
                <Text
                  size="xs"
                  ff="monospace"
                  c="dimmed"
                  w={48}
                  ta="right"
                  style={{ fontVariantNumeric: 'tabular-nums', userSelect: 'none' }}
                >
                  {formatClockTime(displayedTime)}
                </Text>

                <Box style={{ flex: 1 }}>
                  <Slider
                    size="sm"
                    min={0}
                    max={duration > 0 ? duration : 100}
                    step={1}
                    value={duration > 0 ? displayedTime : 0}
                    label={formatClockTime}
                    onChange={(val) => {
                      setIsScrubbing(true);
                      setScrubValue(val);
                    }}
                    onChangeEnd={(val) => {
                      setIsScrubbing(false);
                      seekTo(val);
                    }}
                    styles={{
                      track: { height: 4 },
                      thumb: { width: 12, height: 12 },
                    }}
                  />
                </Box>

                <Tooltip
                  label={t('player_toggle_remaining', {
                    defaultValue: 'Click to toggle remaining / total time',
                  })}
                >
                  <Text
                    size="xs"
                    ff="monospace"
                    c="dimmed"
                    w={54}
                    ta="left"
                    style={{
                      fontVariantNumeric: 'tabular-nums',
                      userSelect: 'none',
                      cursor: 'pointer',
                    }}
                    onClick={() => setShowRemaining((prev) => !prev)}
                  >
                    {showRemaining && duration > 0
                      ? `-${formatClockTime(remainingTime)}`
                      : formatClockTime(duration)}
                  </Text>
                </Tooltip>
              </Group>

              {/* Row 2: Episode Info | Rewind · Play/Pause · Forward | Speed · Volume · Share · Close */}
              <Group justify="space-between" align="center" wrap="nowrap" gap="xs">
                {/* Left: Cover + Title */}
                <Group
                  gap="xs"
                  wrap="nowrap"
                  style={{
                    flex: isSmallScreen ? '0 1 auto' : '1 1 0',
                    minWidth: 0,
                    maxWidth: isSmallScreen ? 46 : 320,
                    cursor: feedMeta?.id ? 'pointer' : 'default',
                  }}
                  onClick={() => {
                    if (feedMeta?.id) {
                      navigate(`/${feedMeta.type}/${feedMeta.id}`);
                    }
                  }}
                >
                  <Box pos="relative" style={{ flexShrink: 0 }}>
                    <Image
                      src={currentEpisode.maxCoverUrl || currentEpisode.defaultCoverUrl}
                      h={40}
                      w={40}
                      radius="sm"
                      fallbackSrc="/pigeonpod.svg"
                      style={{
                        border: `1px solid ${isDark ? 'rgba(255,255,255,0.12)' : 'rgba(0,0,0,0.08)'}`,
                      }}
                    />
                    {isPlaying ? (
                      <Box
                        style={{
                          position: 'absolute',
                          bottom: -2,
                          right: -2,
                          width: 10,
                          height: 10,
                          borderRadius: '50%',
                          backgroundColor: '#10b981',
                          border: `2px solid ${isDark ? '#18181b' : '#ffffff'}`,
                        }}
                      />
                    ) : null}
                  </Box>

                  {!isSmallScreen ? (
                    <Box style={{ minWidth: 0, flex: 1 }}>
                      <Text size="sm" fw={600} truncate title={currentEpisode.title}>
                        {currentEpisode.title}
                      </Text>
                      <Text size="xs" c="dimmed" truncate>
                        {feedTitle || 'PigeonPod'}
                      </Text>
                    </Box>
                  ) : null}
                </Group>

                {/* Center: Rewind · Play/Pause · Forward */}
                <Group gap={isSmallScreen ? 6 : 'sm'} wrap="nowrap" align="center">
                  <Tooltip
                    label={t('player_rewind_sec', {
                      defaultValue: 'Rewind {{sec}}s',
                      sec: skipSeconds,
                    })}
                  >
                    <ActionIcon
                      size={isSmallScreen ? 'lg' : 'xl'}
                      radius="xl"
                      variant="subtle"
                      color="gray"
                      onClick={() => skipBy(-skipSeconds)}
                      aria-label={t('player_rewind_sec', {
                        defaultValue: 'Rewind {{sec}}s',
                        sec: skipSeconds,
                      })}
                    >
                      {getSkipBackIcon(skipSeconds, isSmallScreen ? 22 : 25)}
                    </ActionIcon>
                  </Tooltip>

                  <ActionIcon
                    size={isSmallScreen ? 40 : 44}
                    radius="xl"
                    variant="filled"
                    color="blue"
                    onClick={togglePlayPause}
                    aria-label={
                      isPlaying
                        ? t('pause', { defaultValue: 'Pause' })
                        : t('play', { defaultValue: 'Play' })
                    }
                    style={{
                      boxShadow: '0 4px 14px rgba(34, 139, 230, 0.35)',
                    }}
                  >
                    {isBuffering ? (
                      <Loader size={18} color="white" />
                    ) : isPlaying ? (
                      <IconPlayerPauseFilled size={20} />
                    ) : (
                      <IconPlayerPlayFilled size={20} style={{ marginLeft: 2 }} />
                    )}
                  </ActionIcon>

                  <Tooltip
                    label={t('player_forward_sec', {
                      defaultValue: 'Forward {{sec}}s',
                      sec: skipSeconds,
                    })}
                  >
                    <ActionIcon
                      size={isSmallScreen ? 'lg' : 'xl'}
                      radius="xl"
                      variant="subtle"
                      color="gray"
                      onClick={() => skipBy(skipSeconds)}
                      aria-label={t('player_forward_sec', {
                        defaultValue: 'Forward {{sec}}s',
                        sec: skipSeconds,
                      })}
                    >
                      {getSkipForwardIcon(skipSeconds, isSmallScreen ? 22 : 25)}
                    </ActionIcon>
                  </Tooltip>
                </Group>

                {/* Right: Speed · Volume · Share Moment · Close */}
                <Group
                  gap={isSmallScreen ? 4 : 'xs'}
                  wrap="nowrap"
                  justify="flex-end"
                  style={{ flex: isSmallScreen ? '0 1 auto' : '1 1 0' }}
                >
                  <Popover
                    opened={speedMenuOpened}
                    onChange={setSpeedMenuOpened}
                    position="top-end"
                    withArrow
                    shadow="xl"
                    withinPortal
                  >
                    <Popover.Target>
                      <Button
                        size="compact-sm"
                        radius="xl"
                        variant="light"
                        color={isSlowMode ? 'orange' : 'gray'}
                        onClick={() => setSpeedMenuOpened((o) => !o)}
                        leftSection={isSlowMode ? <IconHeadphones size={13} /> : null}
                        rightSection={
                          <IconChevronUp
                            size={12}
                            style={{
                              transform: speedMenuOpened ? 'rotate(180deg)' : 'none',
                              transition: 'transform 150ms ease',
                            }}
                          />
                        }
                        styles={{
                          label: { fontVariantNumeric: 'tabular-nums', fontWeight: 700 },
                        }}
                      >
                        {playbackRate}×
                      </Button>
                    </Popover.Target>
                    <Popover.Dropdown p="xs">{speedPopoverBody}</Popover.Dropdown>
                  </Popover>

                  {!isSmallScreen ? (
                    <Popover
                      opened={volumeMenuOpened}
                      onChange={setVolumeMenuOpened}
                      position="top"
                      withArrow
                      shadow="md"
                      withinPortal
                    >
                      <Popover.Target>
                        <ActionIcon
                          size="lg"
                          radius="xl"
                          variant="subtle"
                          color="gray"
                          onClick={() => setVolumeMenuOpened((o) => !o)}
                          aria-label={t('volume', { defaultValue: 'Volume' })}
                        >
                          {isMuted || volume === 0 ? (
                            <IconVolumeOff size={18} />
                          ) : volume < 0.5 ? (
                            <IconVolume2 size={18} />
                          ) : (
                            <IconVolume size={18} />
                          )}
                        </ActionIcon>
                      </Popover.Target>
                      <Popover.Dropdown p="xs" w={170}>
                        <Group gap="xs" wrap="nowrap">
                          <ActionIcon size="sm" variant="subtle" color="gray" onClick={toggleMute}>
                            {isMuted || volume === 0 ? (
                              <IconVolumeOff size={16} />
                            ) : (
                              <IconVolume size={16} />
                            )}
                          </ActionIcon>
                          <Slider
                            style={{ flex: 1 }}
                            min={0}
                            max={100}
                            value={isMuted ? 0 : Math.round(volume * 100)}
                            onChange={(val) => setVolume(val / 100)}
                          />
                        </Group>
                      </Popover.Dropdown>
                    </Popover>
                  ) : null}

                  <Tooltip label={t('player_share_moment', { defaultValue: 'Share this moment' })}>
                    <ActionIcon
                      size="lg"
                      radius="xl"
                      variant={momentCopied ? 'light' : 'subtle'}
                      color={momentCopied ? 'green' : 'gray'}
                      onClick={handleShareMoment}
                      aria-label={t('player_share_moment', { defaultValue: 'Share this moment' })}
                    >
                      {momentCopied ? <IconCheck size={18} /> : <IconShare3 size={18} />}
                    </ActionIcon>
                  </Tooltip>

                  <ActionIcon
                    size="lg"
                    radius="xl"
                    variant="subtle"
                    color="gray"
                    onClick={handleClosePlayer}
                    aria-label={t('close', { defaultValue: 'Close' })}
                  >
                    <IconX size={18} />
                  </ActionIcon>
                </Group>
              </Group>
            </Stack>
          </Box>
        </Paper>
      )}
    </>
  );
};

export default GlobalPlayer;

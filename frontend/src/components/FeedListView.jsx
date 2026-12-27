import React from 'react';
import {
  ActionIcon,
  Avatar,
  Badge,
  Box,
  Card,
  Group,
  Paper,
  Stack,
  Table,
  Text,
  Tooltip,
} from '@mantine/core';
import {
  IconBrandApplePodcast,
  IconBrandBilibili,
  IconBrandYoutubeFilled,
  IconChevronRight,
  IconHeadphones,
  IconLock,
  IconPencil,
  IconShield,
  IconWorld,
} from '@tabler/icons-react';
import { useTranslation } from 'react-i18next';
import { formatDateWithPattern } from '../helpers/utils';
import { useDateFormat } from '../hooks/useDateFormat';

const resolveEffectiveAccess = (feed, globalPublicRssEnabled) => {
  const rawMode = String(
    feed?.accessMode || (feed?.publicLinkEnabled ? 'PUBLIC' : 'INHERIT'),
  ).toUpperCase();
  if (rawMode === 'PUBLIC') return { mode: 'PUBLIC', effectivePublic: true };
  if (rawMode === 'PRIVATE') return { mode: 'PRIVATE', effectivePublic: false };
  return { mode: 'INHERIT', effectivePublic: Boolean(globalPublicRssEnabled) };
};

const renderSourceIcon = (feed, size = 16) => {
  const type = String(feed?.type || '').toLowerCase();
  const normalizedSource = String(feed?.source || 'YOUTUBE').toUpperCase();
  if (type === 'unified' || type === 'bundle' || normalizedSource === 'PIGEON') {
    return <IconHeadphones size={size} color="#4f46e5" />;
  }
  if (normalizedSource === 'BILIBILI') {
    return <IconBrandBilibili size={size} color="#0387bd" />;
  }
  return <IconBrandYoutubeFilled size={size} color="#ff0034" />;
};

const buildFilterBadges = (feed, t) => {
  const badges = [];
  if (feed?.titleContainKeywords) {
    badges.push({
      key: 'inc',
      color: 'teal',
      label: `+${feed.titleContainKeywords}`,
    });
  }
  if (feed?.titleExcludeKeywords) {
    badges.push({
      key: 'exc',
      color: 'pink',
      label: `-${feed.titleExcludeKeywords}`,
    });
  }
  if (feed?.minimumDuration || feed?.maximumDuration) {
    badges.push({
      key: 'dur',
      color: 'grape',
      label: `${feed.minimumDuration ?? 0}–${feed.maximumDuration ?? '∞'}m`,
    });
  }
  if (feed?.onlyLiveVod) {
    badges.push({
      key: 'liveOnly',
      color: 'orange',
      label: t('param_live_only', { defaultValue: 'Live Only' }),
    });
  } else if (feed?.excludeLiveVod) {
    badges.push({
      key: 'exclLive',
      color: 'gray',
      label: t('param_excl_live', { defaultValue: 'No Live' }),
    });
  }
  if (feed?.subtitleLanguages) {
    badges.push({
      key: 'sub',
      color: 'cyan',
      label: `${feed.subtitleLanguages}${feed.subtitleFormat ? `·${feed.subtitleFormat}` : ''}`,
    });
  }
  if (feed?.language) {
    badges.push({
      key: 'lang',
      color: 'blue',
      label: feed.language,
    });
  }
  if (feed?.ytDlpArgs && feed.ytDlpArgs !== '[]') {
    badges.push({
      key: 'ytdlp',
      color: 'violet',
      label: 'yt-dlp',
    });
  }
  return badges;
};

const FeedListView = ({
  feeds = [],
  isSmallScreen = false,
  isAdmin = false,
  globalPublicRssEnabled = false,
  onOpenFeed,
  onOpenSubscribe,
  onEditBundle,
}) => {
  const { t } = useTranslation();
  const dateFormat = useDateFormat();

  const renderTypeBadge = (feed) => {
    const type = String(feed?.type || 'CHANNEL').toLowerCase();
    if (type === 'unified') {
      return (
        <Badge size="xs" variant="gradient" gradient={{ from: 'indigo', to: 'cyan', deg: 90 }}>
          {t('feed_type_unified')}
        </Badge>
      );
    }
    if (type === 'bundle') {
      return (
        <Badge size="xs" variant="gradient" gradient={{ from: 'violet', to: 'blue', deg: 90 }}>
          {t('feed_type_bundle', { defaultValue: 'Bundle' })}
        </Badge>
      );
    }
    if (type === 'playlist') {
      return (
        <Badge size="xs" variant="gradient" gradient={{ from: 'green', to: 'lime', deg: 90 }}>
          {t('feed_type_playlist')}
        </Badge>
      );
    }
    return (
      <Badge size="xs" variant="gradient" gradient={{ from: 'yellow', to: 'orange', deg: 90 }}>
        {t('feed_type_channel')}
      </Badge>
    );
  };

  const renderAccessBadge = (feed) => {
    const { mode, effectivePublic } = resolveEffectiveAccess(feed, globalPublicRssEnabled);
    if (mode === 'PUBLIC') {
      return (
        <Badge
          size="xs"
          color="green"
          variant="light"
          leftSection={<IconWorld size={11} />}
          style={{ cursor: 'pointer' }}
        >
          {t('access_mode_public_short', { defaultValue: 'Public (No Key)' })}
        </Badge>
      );
    }
    if (mode === 'PRIVATE') {
      return (
        <Badge
          size="xs"
          color="red"
          variant="light"
          leftSection={<IconLock size={11} />}
          style={{ cursor: 'pointer' }}
        >
          {t('access_mode_private_short', { defaultValue: 'API Key' })}
        </Badge>
      );
    }
    return (
      <Badge
        size="xs"
        color={effectivePublic ? 'teal' : 'gray'}
        variant="light"
        leftSection={<IconShield size={11} />}
        style={{ cursor: 'pointer' }}
      >
        {effectivePublic
          ? t('access_mode_inherit_public', { defaultValue: 'Inherit (Public)' })
          : t('access_mode_inherit_private', { defaultValue: 'Inherit (Key)' })}
      </Badge>
    );
  };

  const renderFormatCell = (feed) => {
    const type = String(feed?.type || '').toLowerCase();
    if (type === 'unified') {
      return (
        <Group gap={4} wrap="wrap">
          <Badge size="xs" variant="outline" color="indigo">
            {t('feed_all_episodes_subtitle', { defaultValue: 'All Feeds' })}
          </Badge>
          <Badge size="xs" variant="light" color="gray">
            max 300
          </Badge>
        </Group>
      );
    }
    if (type === 'bundle') {
      const modeLabel =
        feed.mode === 'MANUAL'
          ? t('bundle_mode_manual_short', { defaultValue: 'Manual' })
          : feed.mode === 'HYBRID'
            ? t('bundle_mode_hybrid_short', { defaultValue: 'Hybrid' })
            : t('bundle_mode_auto_short', { defaultValue: 'Auto' });
      return (
        <Group gap={4} wrap="wrap">
          <Badge size="xs" variant="light" color="violet">
            {modeLabel}
          </Badge>
          <Badge size="xs" variant="light" color="blue">
            {t('bundle_matched_count_short', {
              defaultValue: '{{count}} feeds',
              count: feed.matchedFeedCount ?? 0,
            })}
          </Badge>
          <Badge size="xs" variant="outline" color="gray">
            max {feed.maxEpisodes ?? 300}
          </Badge>
        </Group>
      );
    }

    const dlType = String(feed?.downloadType || 'AUDIO').toUpperCase();
    if (dlType === 'VIDEO') {
      return (
        <Group gap={4} wrap="wrap">
          <Badge size="xs" color="cyan" variant="light">
            VIDEO
          </Badge>
          {feed?.videoQuality ? (
            <Badge size="xs" variant="outline" color="gray">
              {feed.videoQuality}
            </Badge>
          ) : null}
          {feed?.videoEncoding ? (
            <Badge size="xs" variant="outline" color="gray">
              {feed.videoEncoding}
            </Badge>
          ) : null}
        </Group>
      );
    }
    return (
      <Group gap={4} wrap="wrap">
        <Badge size="xs" color="blue" variant="light">
          AUDIO
        </Badge>
        {feed?.audioQuality !== null && feed?.audioQuality !== undefined ? (
          <Badge size="xs" variant="outline" color="gray">
            Q:{feed.audioQuality}
          </Badge>
        ) : null}
      </Group>
    );
  };

  const renderAutomationCell = (feed) => {
    const type = String(feed?.type || '').toLowerCase();
    if (type === 'unified') {
      return <Text size="xs" c="dimmed">—</Text>;
    }
    if (type === 'bundle') {
      const ruleSummary = [
        feed.ruleSources,
        feed.ruleFeedTypes,
        feed.ruleDownloadTypes,
        feed.ruleTagIds ? `#${feed.ruleTagIds}` : null,
        feed.ruleTitleInclude ? `+${feed.ruleTitleInclude}` : null,
      ]
        .filter(Boolean)
        .join(' · ');
      return (
        <Text size="xs" c="dimmed" lineClamp={1} maw={200} title={ruleSummary || undefined}>
          {ruleSummary || (feed.slug ? `/${feed.slug}` : '—')}
        </Text>
      );
    }

    const autoOn = feed?.autoDownloadEnabled !== false;
    return (
      <Group gap={4} wrap="wrap">
        <Badge size="xs" color={autoOn ? 'green' : 'gray'} variant="light">
          {autoOn
            ? t('param_auto_on', { defaultValue: 'Auto ON' })
            : t('param_auto_paused', { defaultValue: 'Paused' })}
        </Badge>
        {feed?.autoDownloadLimit ? (
          <Badge size="xs" variant="outline" color="gray">
            DL:{feed.autoDownloadLimit}
          </Badge>
        ) : null}
        {feed?.autoDownloadDelayMinutes > 0 ? (
          <Badge size="xs" variant="outline" color="yellow">
            +{feed.autoDownloadDelayMinutes}m
          </Badge>
        ) : null}
        {feed?.maximumEpisodes ? (
          <Badge size="xs" variant="outline" color="gray">
            Keep:{feed.maximumEpisodes}
          </Badge>
        ) : null}
        {feed?.syncIntervalHours ? (
          <Badge size="xs" variant="outline" color="gray">
            {feed.syncIntervalHours}h
          </Badge>
        ) : null}
      </Group>
    );
  };

  if (isSmallScreen) {
    return (
      <Stack gap="xs" mt="md">
        {feeds.map((feedItem) => {
          const isBundle = String(feedItem?.type || '').toLowerCase() === 'bundle';
          const isUnified = String(feedItem?.type || '').toLowerCase() === 'unified';
          const filterBadges = buildFilterBadges(feedItem, t);
          return (
            <Card
              key={`${feedItem.type}-${feedItem.id}`}
              withBorder
              radius="md"
              p="sm"
              style={{ cursor: 'pointer' }}
              onClick={() => onOpenFeed(feedItem)}
            >
              <Group justify="space-between" wrap="nowrap" align="flex-start" mb={6}>
                <Group gap="xs" wrap="nowrap" style={{ minWidth: 0 }}>
                  <Avatar
                    src={feedItem.customCoverUrl || feedItem.coverUrl}
                    size={40}
                    radius="sm"
                  />
                  <Box style={{ minWidth: 0 }}>
                    <Group gap={6} wrap="nowrap">
                      {renderSourceIcon(feedItem, 14)}
                      <Text fw={600} size="sm" lineClamp={1}>
                        {feedItem.customTitle || feedItem.title}
                      </Text>
                    </Group>
                    <Group gap={4} mt={2}>
                      {renderTypeBadge(feedItem)}
                      <Box
                        onClick={(e) => {
                          e.stopPropagation();
                          onOpenSubscribe(feedItem);
                        }}
                      >
                        {renderAccessBadge(feedItem)}
                      </Box>
                    </Group>
                  </Box>
                </Group>
                <Group gap={4} wrap="nowrap">
                  <ActionIcon
                    variant="subtle"
                    color="blue"
                    onClick={(e) => {
                      e.stopPropagation();
                      onOpenSubscribe(feedItem);
                    }}
                  >
                    <IconBrandApplePodcast size={16} />
                  </ActionIcon>
                  {isAdmin && isBundle && onEditBundle ? (
                    <ActionIcon
                      variant="subtle"
                      color="gray"
                      onClick={(e) => {
                        e.stopPropagation();
                        onEditBundle(feedItem);
                      }}
                    >
                      <IconPencil size={16} />
                    </ActionIcon>
                  ) : null}
                </Group>
              </Group>
              <Stack gap={4}>
                {renderFormatCell(feedItem)}
                {renderAutomationCell(feedItem)}
                {filterBadges.length > 0 ? (
                  <Group gap={4} wrap="wrap">
                    {filterBadges.map((b) => (
                      <Badge key={b.key} size="xs" variant="dot" color={b.color}>
                        {b.label}
                      </Badge>
                    ))}
                  </Group>
                ) : null}
                {!isUnified && feedItem.lastPublishedAt ? (
                  <Text size="xs" c="dimmed">
                    {formatDateWithPattern(feedItem.lastPublishedAt, dateFormat)} {t('updated')}
                  </Text>
                ) : null}
              </Stack>
            </Card>
          );
        })}
      </Stack>
    );
  }

  return (
    <Paper withBorder radius="md" mt="lg">
      <Table.ScrollContainer minWidth={980}>
        <Table highlightOnHover verticalSpacing="xs" horizontalSpacing="sm">
          <Table.Thead>
            <Table.Tr>
              <Table.Th>{t('list_col_feed', { defaultValue: 'Feed' })}</Table.Th>
              <Table.Th>{t('list_col_access', { defaultValue: 'RSS / API Key' })}</Table.Th>
              <Table.Th>{t('list_col_format', { defaultValue: 'Format & Scope' })}</Table.Th>
              <Table.Th>{t('list_col_automation', { defaultValue: 'Automation / Rules' })}</Table.Th>
              <Table.Th>{t('list_col_filters', { defaultValue: 'Filters & Params' })}</Table.Th>
              <Table.Th>{t('list_col_updated', { defaultValue: 'Updated' })}</Table.Th>
              <Table.Th ta="right">{t('actions', { defaultValue: 'Actions' })}</Table.Th>
            </Table.Tr>
          </Table.Thead>
          <Table.Tbody>
            {feeds.map((feedItem) => {
              const type = String(feedItem?.type || '').toLowerCase();
              const isBundle = type === 'bundle';
              const isUnified = type === 'unified';
              const isDimmed = feedItem?.autoDownloadEnabled === false;
              const filterBadges = buildFilterBadges(feedItem, t);

              return (
                <Table.Tr
                  key={`${feedItem.type}-${feedItem.id}`}
                  style={{
                    cursor: 'pointer',
                    opacity: isDimmed ? 0.65 : 1,
                  }}
                  onClick={() => onOpenFeed(feedItem)}
                >
                  <Table.Td>
                    <Group gap="xs" wrap="nowrap">
                      <Avatar
                        src={feedItem.customCoverUrl || feedItem.coverUrl}
                        size={36}
                        radius="sm"
                      />
                      <Box style={{ minWidth: 0 }}>
                        <Group gap={6} wrap="nowrap">
                          {renderSourceIcon(feedItem, 14)}
                          <Text fw={600} size="sm" lineClamp={1} maw={220}>
                            {feedItem.customTitle || feedItem.title}
                          </Text>
                        </Group>
                        <Group gap={6} mt={2} wrap="wrap">
                          {renderTypeBadge(feedItem)}
                          {isBundle && feedItem.slug ? (
                            <Text size="xs" c="dimmed" ff="monospace">
                              /{feedItem.slug}
                            </Text>
                          ) : null}
                          {Array.isArray(feedItem.tags)
                            ? feedItem.tags.slice(0, 3).map((tag) => (
                                <Badge
                                  key={tag.id}
                                  size="xs"
                                  variant="light"
                                  color={tag.color || 'indigo'}
                                >
                                  {tag.name}
                                </Badge>
                              ))
                            : null}
                        </Group>
                      </Box>
                    </Group>
                  </Table.Td>
                  <Table.Td
                    onClick={(e) => {
                      e.stopPropagation();
                      onOpenSubscribe(feedItem);
                    }}
                  >
                    <Tooltip
                      label={t('click_to_configure_rss_access', {
                        defaultValue: 'Click to copy RSS links or change API key policy',
                      })}
                    >
                      <Box style={{ display: 'inline-block' }}>{renderAccessBadge(feedItem)}</Box>
                    </Tooltip>
                  </Table.Td>
                  <Table.Td>{renderFormatCell(feedItem)}</Table.Td>
                  <Table.Td>{renderAutomationCell(feedItem)}</Table.Td>
                  <Table.Td>
                    {filterBadges.length > 0 ? (
                      <Group gap={4} wrap="wrap" maw={220}>
                        {filterBadges.map((b) => (
                          <Badge key={b.key} size="xs" variant="dot" color={b.color}>
                            {b.label}
                          </Badge>
                        ))}
                      </Group>
                    ) : (
                      <Text size="xs" c="dimmed">
                        —
                      </Text>
                    )}
                  </Table.Td>
                  <Table.Td>
                    <Text size="xs" c="dimmed" style={{ whiteSpace: 'nowrap' }}>
                      {isUnified
                        ? t('feed_all_episodes_subtitle', { defaultValue: 'Dynamic' })
                        : feedItem.lastPublishedAt
                          ? formatDateWithPattern(feedItem.lastPublishedAt, dateFormat)
                          : '—'}
                    </Text>
                  </Table.Td>
                  <Table.Td onClick={(e) => e.stopPropagation()}>
                    <Group gap={4} justify="flex-end" wrap="nowrap">
                      <Tooltip label={t('subscribe')}>
                        <ActionIcon
                          variant="subtle"
                          color="blue"
                          size="sm"
                          onClick={() => onOpenSubscribe(feedItem)}
                        >
                          <IconBrandApplePodcast size={16} />
                        </ActionIcon>
                      </Tooltip>
                      {isAdmin && isBundle && onEditBundle ? (
                        <Tooltip label={t('edit', { defaultValue: 'Edit' })}>
                          <ActionIcon
                            variant="subtle"
                            color="gray"
                            size="sm"
                            onClick={() => onEditBundle(feedItem)}
                          >
                            <IconPencil size={16} />
                          </ActionIcon>
                        </Tooltip>
                      ) : null}
                      <Tooltip label={t('open', { defaultValue: 'Open' })}>
                        <ActionIcon
                          variant="subtle"
                          color="gray"
                          size="sm"
                          onClick={() => onOpenFeed(feedItem)}
                        >
                          <IconChevronRight size={16} />
                        </ActionIcon>
                      </Tooltip>
                    </Group>
                  </Table.Td>
                </Table.Tr>
              );
            })}
          </Table.Tbody>
        </Table>
      </Table.ScrollContainer>
    </Paper>
  );
};

export default FeedListView;

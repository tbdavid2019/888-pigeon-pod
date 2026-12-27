import React from 'react';
import {
  Grid,
  Card,
  Box,
  AspectRatio,
  Image,
  Badge,
  Group,
  Text,
  Tooltip,
  ThemeIcon,
} from '@mantine/core';
import {
  IconBrandYoutubeFilled,
  IconBrandBilibili,
  IconHeadphones,
  IconLock,
  IconWorld,
} from '@tabler/icons-react';
import { useTranslation } from 'react-i18next';
import { formatDateWithPattern } from '../../helpers/utils';
import { useDateFormat } from '../../hooks/useDateFormat';
import './FeedCard.css';

const FeedCard = ({ feed, onClick, dimmed = false, withTooltip = false, tooltipLabel = '' }) => {
  const { t } = useTranslation();
  const dateFormat = useDateFormat();
  const isUnified = feed?.type && String(feed.type).toLowerCase() === 'unified';
  const isBundle = feed?.type && String(feed.type).toLowerCase() === 'bundle';
  const isPlaylist = feed?.type && String(feed.type).toLowerCase() === 'playlist';
  const feedTypeKey = isUnified
    ? 'feed_type_unified'
    : isBundle
      ? 'feed_type_bundle'
      : isPlaylist
        ? 'feed_type_playlist'
        : 'feed_type_channel';
  const feedTypeLabel = t(feedTypeKey, {
    defaultValue: isBundle ? 'Bundle' : undefined,
  });
  const badgeGradient = isUnified
    ? { from: 'indigo', to: 'cyan', deg: 90 }
    : isBundle
      ? { from: 'violet', to: 'blue', deg: 90 }
      : isPlaylist
        ? { from: 'green', to: 'lime', deg: 90 }
        : { from: 'yellow', to: 'orange', deg: 90 };
  const normalizedSource = String(feed?.source || 'YOUTUBE').toUpperCase();
  const isBilibiliSource = normalizedSource === 'BILIBILI';
  const isPigeonSource = isUnified || isBundle || normalizedSource === 'PIGEON';
  const accessMode = String(
    feed?.accessMode || (feed?.publicLinkEnabled ? 'PUBLIC' : 'INHERIT'),
  ).toUpperCase();
  const sourceColor = isBilibiliSource ? '#0387bd' : '#ff0034';

  const coverImage = (
    <AspectRatio ratio={1}>
      <Image
        src={feed.customCoverUrl || feed.coverUrl}
        alt={feed.customTitle || feed.name || feed.title}
        referrerPolicy="no-referrer"
        w="100%"
        h="100%"
        fit={(isUnified || isBundle) && !feed.customCoverUrl ? 'contain' : 'cover'}
        p={(isUnified || isBundle) && !feed.customCoverUrl ? 'md' : 0}
        bg={
          (isUnified || isBundle) && !feed.customCoverUrl
            ? 'var(--mantine-color-default-hover)'
            : undefined
        }
      />
    </AspectRatio>
  );

  const dimStyles = dimmed
    ? {
        filter: 'grayscale(0.8)',
        opacity: 0.6,
      }
    : undefined;

  const cardContent = (
    <Card
      shadow="sm"
      padding="sm"
      radius="sm"
      onClick={onClick}
      className="feed-card-hover"
      style={{ cursor: 'pointer', ...dimStyles }}
    >
      <Card.Section>
        <Box pos="relative">
          {isPigeonSource ? (
            <IconHeadphones
              color="#4f46e5"
              stroke={2.5}
              style={{
                position: 'absolute',
                top: 8,
                left: 8,
                pointerEvents: 'none',
              }}
            />
          ) : isBilibiliSource ? (
            <IconBrandBilibili
              color={sourceColor}
              stroke={3}
              style={{
                position: 'absolute',
                top: 8,
                left: 8,
                pointerEvents: 'none',
              }}
            />
          ) : (
            <IconBrandYoutubeFilled
              color={sourceColor}
              stroke={3}
              style={{
                position: 'absolute',
                top: 8,
                left: 8,
                pointerEvents: 'none',
              }}
            />
          )}
          {coverImage}
          {accessMode === 'PUBLIC' ? (
            <Badge
              size="xs"
              color="green"
              variant="filled"
              leftSection={<IconWorld size={10} />}
              style={{ position: 'absolute', top: 6, right: 6, opacity: 0.92 }}
            >
              {t('access_badge_public', { defaultValue: 'Public' })}
            </Badge>
          ) : accessMode === 'PRIVATE' ? (
            <Badge
              size="xs"
              color="red"
              variant="filled"
              leftSection={<IconLock size={10} />}
              style={{ position: 'absolute', top: 6, right: 6, opacity: 0.92 }}
            >
              {t('access_badge_key', { defaultValue: 'Key' })}
            </Badge>
          ) : null}
          <Badge
            variant="gradient"
            gradient={badgeGradient}
            size="sm"
            radius="sm"
            style={{ position: 'absolute', bottom: 5, right: 5, opacity: 0.9 }}
          >
            {feedTypeLabel}
          </Badge>
        </Box>
      </Card.Section>
      <Text
        fw={500}
        mt="sm"
        size="sm"
        style={{
          whiteSpace: 'nowrap',
          overflow: 'hidden',
          textOverflow: 'ellipsis',
          display: 'block',
        }}
      >
        {feed.customTitle || feed.title}
      </Text>
      <Text c="dimmed" size="xs" lineClamp={1}>
        {isUnified
          ? t('feed_all_episodes_subtitle', { defaultValue: 'Unified Feed' })
          : isBundle
            ? t('bundle_card_subtitle', {
                defaultValue: '{{mode}} · {{count}} feeds',
                mode: feed.mode || 'AUTO',
                count: feed.matchedFeedCount ?? 0,
              })
            : `${formatDateWithPattern(feed.lastPublishedAt, dateFormat)} ${t('updated')}`}
      </Text>
      {Array.isArray(feed?.tags) && feed.tags.length > 0 ? (
        <Group gap={4} mt={4} wrap="nowrap" style={{ overflow: 'hidden' }}>
          {feed.tags.slice(0, 2).map((tag) => (
            <Badge key={tag.id} size="xs" variant="light" color={tag.color || 'indigo'}>
              {tag.name}
            </Badge>
          ))}
        </Group>
      ) : null}
    </Card>
  );

  return (
    <Grid.Col span={{ base: 6, xs: 4, sm: 3, md: 2, lg: 2, xl: 2 }}>
      {withTooltip ? (
        <Tooltip label={tooltipLabel} withArrow>
          {cardContent}
        </Tooltip>
      ) : (
        cardContent
      )}
    </Grid.Col>
  );
};

export default FeedCard;

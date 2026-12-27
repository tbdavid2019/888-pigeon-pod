import React, { useEffect, useState } from 'react';
import {
  ActionIcon,
  Alert,
  Badge,
  Button,
  Divider,
  Group,
  Modal,
  Stack,
  Switch,
  Text,
  TextInput,
  Tooltip,
} from '@mantine/core';
import {
  IconCheck,
  IconCopy,
  IconExternalLink,
  IconLock,
  IconBrandApplePodcast,
  IconWorld,
} from '@tabler/icons-react';
import { API, copyToClipboard, showError, showSuccess } from '../helpers/index.js';
import { useTranslation } from 'react-i18next';

const SubscribeModal = ({ opened, onClose, feedType, feedId, feedTitle, isAdmin }) => {
  const { t } = useTranslation();
  const [loading, setLoading] = useState(false);
  const [togglingPublic, setTogglingPublic] = useState(false);
  const [info, setInfo] = useState(null);
  const [copiedKey, setCopiedKey] = useState('');

  const isUnified = feedType === 'unified' || feedId === 'all';

  const loadSubscribeInfo = async () => {
    if (!feedId) return;
    setLoading(true);
    try {
      const endpoint = isUnified
        ? '/api/feed/unified/subscribe-info/all'
        : `/api/feed/${feedType}/subscribe-info/${feedId}`;
      const res = await API.get(endpoint);
      if (res.data?.code === 200) {
        setInfo(res.data.data);
      } else {
        showError(res.data?.msg || t('failed_to_generate_subscription_url'));
      }
    } catch {
      showError(t('failed_to_generate_subscription_url'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (opened) {
      setCopiedKey('');
      loadSubscribeInfo().then();
    }
  }, [opened, feedType, feedId]);

  const publicAccessible = Boolean(info?.publicEnabled || info?.globalPublicRssEnabled);

  const togglePublicLink = async (enabled) => {
    setTogglingPublic(true);
    try {
      const endpoint = isUnified
        ? '/api/feed/unified/public-link/all'
        : `/api/feed/${feedType}/public-link/${feedId}`;
      const res = await API.post(endpoint, { enabled });
      if (res.data?.code === 200) {
        setInfo(res.data.data);
        showSuccess(
          enabled
            ? t('public_link_enabled_msg', { defaultValue: 'Public RSS link enabled (no API key required).' })
            : t('public_link_disabled_msg', { defaultValue: 'Per-feed public RSS link disabled.' }),
        );
        return res.data.data;
      }
      showError(res.data?.msg || 'Failed to update public link status');
    } catch {
      showError('Failed to update public link status');
    } finally {
      setTogglingPublic(false);
    }
    return null;
  };

  const handleCopyUrl = async (key, url) => {
    if (!url) return;
    await copyToClipboard(
      url,
      () => {
        setCopiedKey(key);
        showSuccess(t('subscription_link_generated_success'));
        setTimeout(() => setCopiedKey(''), 2000);
      },
      () => {
        showError(t('manual_copy_instruction'));
      },
    );
  };

  const handleOneClickPublicCopy = async () => {
    if (!info?.publicUrl) return;
    if (!publicAccessible && isAdmin) {
      const updated = await togglePublicLink(true);
      if (updated?.publicUrl) {
        await handleCopyUrl('public', updated.publicUrl);
      }
      return;
    }
    await handleCopyUrl('public', info.publicUrl);
  };

  const pocketCastsRssUrl = publicAccessible ? info?.publicUrl : info?.privateUrl;
  const pocketCastsFollowUrl = pocketCastsRssUrl
    ? `https://pocketcasts.com/follow/${pocketCastsRssUrl}`
    : '';

  return (
    <Modal
      opened={opened}
      onClose={onClose}
      size="lg"
      title={
        <Group gap="xs">
          <IconBrandApplePodcast size={18} />
          <Text fw={600}>
            {t('subscribe')}
            {feedTitle ? ` — ${feedTitle}` : ''}
          </Text>
        </Group>
      }
    >
      <Stack>
        {loading && !info ? (
          <Text size="sm" c="dimmed">
            {t('loading')}...
          </Text>
        ) : info ? (
          <>
            <Stack gap="xs">
              <Group justify="space-between" align="center">
                <Group gap="xs">
                  <IconWorld size={16} />
                  <Text size="sm" fw={600}>
                    {t('public_rss_link_title', { defaultValue: 'Public RSS Link (No API Key)' })}
                  </Text>
                  <Badge color={publicAccessible ? 'green' : 'gray'} size="xs" variant="light">
                    {info.globalPublicRssEnabled
                      ? t('public_rss_global_on', { defaultValue: 'Global Public On' })
                      : info.publicEnabled
                        ? t('enabled', { defaultValue: 'Enabled' })
                        : t('disabled', { defaultValue: 'Disabled' })}
                  </Badge>
                </Group>
                {isAdmin && !info.globalPublicRssEnabled ? (
                  <Switch
                    size="sm"
                    checked={Boolean(info.publicEnabled)}
                    onChange={(event) => togglePublicLink(event.currentTarget.checked)}
                    disabled={togglingPublic}
                    label={t('enable', { defaultValue: 'Enable' })}
                  />
                ) : null}
              </Group>

              <TextInput
                value={info.publicUrl || ''}
                readOnly
                onClick={(e) => e.target.select()}
                styles={{ input: { fontFamily: 'monospace', fontSize: '0.82rem' } }}
                rightSection={
                  <Tooltip label={copiedKey === 'public' ? t('copied') : t('click_to_copy')}>
                    <ActionIcon
                      variant="subtle"
                      color={copiedKey === 'public' ? 'green' : 'blue'}
                      onClick={handleOneClickPublicCopy}
                      loading={togglingPublic}
                    >
                      {copiedKey === 'public' ? <IconCheck size={16} /> : <IconCopy size={16} />}
                    </ActionIcon>
                  </Tooltip>
                }
              />

              <Group justify="space-between">
                <Text size="xs" c="dimmed">
                  {publicAccessible
                    ? t('public_rss_ready_hint', {
                        defaultValue: 'Anyone with this URL can subscribe without an API key.',
                      })
                    : isAdmin
                      ? t('public_rss_one_click_hint', {
                          defaultValue: 'Clicking copy below automatically enables this public link and copies it.',
                        })
                      : t('public_rss_disabled_user_hint', {
                          defaultValue: 'Public link is currently disabled by administrator.',
                        })}
                </Text>
                {(publicAccessible || isAdmin) && (
                  <Button
                    size="xs"
                    variant={publicAccessible ? 'light' : 'filled'}
                    leftSection={<IconCopy size={14} />}
                    loading={togglingPublic}
                    onClick={handleOneClickPublicCopy}
                  >
                    {publicAccessible
                      ? t('copy_public_link', { defaultValue: 'Copy Public Link' })
                      : t('enable_and_copy_public_link', {
                          defaultValue: 'Enable & Copy Public Link',
                        })}
                  </Button>
                )}
              </Group>
            </Stack>

            <Divider />

            <Stack gap="xs">
              <Group gap="xs">
                <IconLock size={16} />
                <Text size="sm" fw={600}>
                  {t('private_rss_link_title', { defaultValue: 'Private RSS Link (With API Key)' })}
                </Text>
              </Group>
              <TextInput
                value={info.privateUrl || ''}
                readOnly
                onClick={(e) => e.target.select()}
                styles={{ input: { fontFamily: 'monospace', fontSize: '0.82rem' } }}
                rightSection={
                  <Tooltip label={copiedKey === 'private' ? t('copied') : t('click_to_copy')}>
                    <ActionIcon
                      variant="subtle"
                      color={copiedKey === 'private' ? 'green' : 'blue'}
                      onClick={() => handleCopyUrl('private', info.privateUrl)}
                    >
                      {copiedKey === 'private' ? <IconCheck size={16} /> : <IconCopy size={16} />}
                    </ActionIcon>
                  </Tooltip>
                }
              />
            </Stack>

            {pocketCastsFollowUrl ? (
              <>
                <Divider />
                <Alert variant="light" color="red" title={t('pocketcasts_quick_open', { defaultValue: 'Pocket Casts (Experimental)' })}>
                  <Group justify="space-between" align="center">
                    <Text size="xs">
                      {publicAccessible
                        ? t('pocketcasts_public_feed_hint', {
                            defaultValue: 'Opens this feed directly in Pocket Casts using the Public RSS link.',
                          })
                        : t('pocketcasts_private_feed_hint', {
                            defaultValue: 'Opens in Pocket Casts using your Private RSS link (or enable Public Link above first).',
                          })}
                    </Text>
                    <Button
                      size="xs"
                      color="red"
                      variant="light"
                      component="a"
                      href={pocketCastsFollowUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      rightSection={<IconExternalLink size={14} />}
                    >
                      {t('open_in_pocketcasts', { defaultValue: 'Open in Pocket Casts' })}
                    </Button>
                  </Group>
                </Alert>
              </>
            ) : null}
          </>
        ) : null}

        <Group justify="flex-end">
          <Button variant="default" onClick={onClose}>
            {t('close')}
          </Button>
        </Group>
      </Stack>
    </Modal>
  );
};

export default SubscribeModal;

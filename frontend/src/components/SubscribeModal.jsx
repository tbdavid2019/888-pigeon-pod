import React, { useEffect, useState } from 'react';
import {
  ActionIcon,
  Alert,
  Badge,
  Button,
  Divider,
  Group,
  Modal,
  SegmentedControl,
  Stack,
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
  IconShield,
  IconWorld,
} from '@tabler/icons-react';
import { API, copyToClipboard, showError, showSuccess } from '../helpers/index.js';
import { useTranslation } from 'react-i18next';

const SubscribeModal = ({
  opened,
  onClose,
  feedType,
  feedId,
  feedTitle,
  isAdmin,
  onAccessUpdated,
}) => {
  const { t } = useTranslation();
  const [loading, setLoading] = useState(false);
  const [updatingAccess, setUpdatingAccess] = useState(false);
  const [info, setInfo] = useState(null);
  const [copiedKey, setCopiedKey] = useState('');

  const normalizedType = String(feedType || '').toLowerCase();
  const isUnified = normalizedType === 'unified' || feedId === 'all';
  const isBundle = normalizedType === 'bundle';

  const getSubscribeInfoEndpoint = () => {
    if (isUnified) return '/api/feed/unified/subscribe-info/all';
    if (isBundle) return `/api/feed/bundle/subscribe-info/${feedId}`;
    return `/api/feed/${normalizedType}/subscribe-info/${feedId}`;
  };

  const getUpdateAccessEndpoint = () => {
    if (isUnified) return '/api/feed/unified/public-link/all';
    if (isBundle) return `/api/feed/bundle/access-mode/${feedId}`;
    return `/api/feed/${normalizedType}/public-link/${feedId}`;
  };

  const loadSubscribeInfo = async () => {
    if (!feedId) return;
    setLoading(true);
    try {
      const res = await API.get(getSubscribeInfoEndpoint());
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

  const currentAccessMode = String(
    info?.accessMode || (info?.publicEnabled ? 'PUBLIC' : 'INHERIT'),
  ).toUpperCase();
  const publicAccessible =
    info?.effectivePublic !== undefined
      ? Boolean(info.effectivePublic)
      : Boolean(info?.publicEnabled || info?.globalPublicRssEnabled);

  const updateAccessMode = async (nextMode) => {
    setUpdatingAccess(true);
    try {
      const res = await API.post(getUpdateAccessEndpoint(), {
        accessMode: nextMode,
        enabled: nextMode === 'PUBLIC',
      });
      if (res.data?.code === 200) {
        setInfo(res.data.data);
        if (onAccessUpdated) {
          onAccessUpdated(res.data.data);
        }
        const msgKey =
          nextMode === 'PUBLIC'
            ? t('public_link_enabled_msg', {
                defaultValue: 'Public RSS link enabled (no API key required).',
              })
            : nextMode === 'PRIVATE'
              ? t('private_link_enforced_msg', {
                  defaultValue: 'Private RSS enforced (API key always required).',
                })
              : t('inherit_access_mode_msg', {
                  defaultValue: 'Now following global Public RSS setting.',
                });
        showSuccess(msgKey);
        return res.data.data;
      }
      showError(res.data?.msg || 'Failed to update RSS access policy');
    } catch {
      showError('Failed to update RSS access policy');
    } finally {
      setUpdatingAccess(false);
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
      const updated = await updateAccessMode('PUBLIC');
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

  const accessBadge =
    currentAccessMode === 'PUBLIC' ? (
      <Badge color="green" size="xs" variant="light">
        {t('access_mode_public_short', { defaultValue: 'Public (No Key)' })}
      </Badge>
    ) : currentAccessMode === 'PRIVATE' ? (
      <Badge color="red" size="xs" variant="light">
        {t('access_mode_private_short', { defaultValue: 'API Key Required' })}
      </Badge>
    ) : (
      <Badge color={info?.globalPublicRssEnabled ? 'teal' : 'gray'} size="xs" variant="light">
        {info?.globalPublicRssEnabled
          ? t('access_mode_inherit_public', { defaultValue: 'Inherit (Global Public)' })
          : t('access_mode_inherit_private', { defaultValue: 'Inherit (API Key)' })}
      </Badge>
    );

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
            {isAdmin ? (
              <Stack gap={6}>
                <Group justify="space-between" align="center">
                  <Group gap="xs">
                    <IconShield size={16} />
                    <Text size="sm" fw={600}>
                      {t('rss_access_policy_title', { defaultValue: 'API Key Policy' })}
                    </Text>
                  </Group>
                  {accessBadge}
                </Group>
                <SegmentedControl
                  fullWidth
                  size="xs"
                  disabled={updatingAccess}
                  value={currentAccessMode}
                  onChange={updateAccessMode}
                  data={[
                    {
                      value: 'PUBLIC',
                      label: t('access_mode_public', { defaultValue: 'Public (No API Key)' }),
                    },
                    {
                      value: 'INHERIT',
                      label: t('access_mode_inherit', { defaultValue: 'Inherit Global' }),
                    },
                    {
                      value: 'PRIVATE',
                      label: t('access_mode_private', { defaultValue: 'Require API Key' }),
                    },
                  ]}
                />
                <Text size="xs" c="dimmed">
                  {currentAccessMode === 'PUBLIC'
                    ? t('access_mode_public_desc', {
                        defaultValue:
                          'Always accessible without an API key, even if global Public RSS is disabled.',
                      })
                    : currentAccessMode === 'PRIVATE'
                      ? t('access_mode_private_desc', {
                          defaultValue:
                            'Always requires a valid API key, even if global Public RSS is enabled.',
                        })
                      : t('access_mode_inherit_desc', {
                          defaultValue:
                            'Follows the global Public RSS setting in System Settings.',
                        })}
                </Text>
              </Stack>
            ) : null}

            <Divider />

            <Stack gap="xs">
              <Group justify="space-between" align="center">
                <Group gap="xs">
                  <IconWorld size={16} />
                  <Text size="sm" fw={600}>
                    {t('public_rss_link_title', { defaultValue: 'Public RSS Link (No API Key)' })}
                  </Text>
                  {!isAdmin && accessBadge}
                </Group>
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
                      loading={updatingAccess}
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
                          defaultValue:
                            'Clicking copy below automatically switches this feed to Public and copies it.',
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
                    loading={updatingAccess}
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
                <Alert
                  variant="light"
                  color="red"
                  title={t('pocketcasts_quick_open', { defaultValue: 'Pocket Casts (Experimental)' })}
                >
                  <Group justify="space-between" align="center">
                    <Text size="xs">
                      {publicAccessible
                        ? t('pocketcasts_public_feed_hint', {
                            defaultValue:
                              'Opens this feed directly in Pocket Casts using the Public RSS link.',
                          })
                        : t('pocketcasts_private_feed_hint', {
                            defaultValue:
                              'Opens in Pocket Casts using your Private RSS link (or switch to Public above first).',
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

import React, { useCallback, useEffect, useState } from 'react';
import {
  ActionIcon,
  Alert,
  Anchor,
  Badge,
  Button,
  Card,
  Container,
  Divider,
  Group,
  Image,
  Paper,
  PasswordInput,
  SegmentedControl,
  SimpleGrid,
  Stack,
  Tabs,
  Text,
  TextInput,
  Title,
  Tooltip,
} from '@mantine/core';
import {
  IconCheck,
  IconExternalLink,
  IconFlame,
  IconHistory,
  IconInfoCircle,
  IconLogout,
  IconPlayerPlay,
  IconPlaylistAdd,
  IconBrandApplePodcast,
  IconRefresh,
  IconSearch,
  IconStar,
  IconStarFilled,
  IconTrash,
} from '@tabler/icons-react';
import { API, showError, showSuccess } from '../../helpers/index.js';
import { useTranslation } from 'react-i18next';

const formatSeconds = (seconds) => {
  const num = Number(seconds || 0);
  if (!Number.isFinite(num) || num <= 0) return '0m';
  const hours = Math.floor(num / 3600);
  const mins = Math.floor((num % 3600) / 60);
  return hours > 0 ? `${hours}h ${mins}m` : `${mins}m`;
};

const PocketCastsPage = () => {
  const { t } = useTranslation();
  const [status, setStatus] = useState({ connected: false, email: '' });
  const [loadingStatus, setLoadingStatus] = useState(true);
  const [authMode, setAuthMode] = useState('password');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [webToken, setWebToken] = useState('');
  const [connecting, setConnecting] = useState(false);

  const [activeTab, setActiveTab] = useState('subscriptions');
  const [subscriptions, setSubscriptions] = useState([]);
  const [episodes, setEpisodes] = useState([]);
  const [episodeBucket, setEpisodeBucket] = useState('in_progress');
  const [stats, setStats] = useState(null);
  const [discoveryList, setDiscoveryList] = useState('trending');
  const [discoveryItems, setDiscoveryItems] = useState([]);
  const [searchTerm, setSearchTerm] = useState('');
  const [searchResults, setSearchResults] = useState([]);
  const [pigeonFeeds, setPigeonFeeds] = useState([]);
  const [loadingData, setLoadingData] = useState(false);

  const loadStatus = useCallback(async () => {
    setLoadingStatus(true);
    try {
      const res = await API.get('/api/pocketcasts/status');
      if (res.data?.code === 200) {
        setStatus(res.data.data || { connected: false });
      }
    } catch {
      showError('Failed to check Pocket Casts status');
    } finally {
      setLoadingStatus(false);
    }
  }, []);

  const loadPigeonFeeds = useCallback(async () => {
    try {
      const res = await API.get('/api/feed/list');
      if (res.data?.code === 200) {
        setPigeonFeeds(res.data.data || []);
      }
    } catch {
      // non-fatal
    }
  }, []);

  const loadSubscriptions = useCallback(async () => {
    setLoadingData(true);
    try {
      const res = await API.get('/api/pocketcasts/subscriptions');
      if (res.data?.code === 200) {
        setSubscriptions(res.data.data?.podcasts || []);
      } else {
        showError(res.data?.msg || 'Failed to load Pocket Casts subscriptions');
      }
    } catch {
      showError('Failed to load Pocket Casts subscriptions');
    } finally {
      setLoadingData(false);
    }
  }, []);

  const loadEpisodes = useCallback(async (bucket) => {
    setLoadingData(true);
    try {
      const res = await API.get(`/api/pocketcasts/episodes/${bucket}`);
      if (res.data?.code === 200) {
        setEpisodes(res.data.data?.episodes || []);
      } else {
        showError(res.data?.msg || 'Failed to load Pocket Casts episodes');
      }
    } catch {
      showError('Failed to load Pocket Casts episodes');
    } finally {
      setLoadingData(false);
    }
  }, []);

  const loadStats = useCallback(async () => {
    setLoadingData(true);
    try {
      const res = await API.get('/api/pocketcasts/stats');
      if (res.data?.code === 200) {
        setStats(res.data.data || null);
      } else {
        showError(res.data?.msg || 'Failed to load Pocket Casts stats');
      }
    } catch {
      showError('Failed to load Pocket Casts stats');
    } finally {
      setLoadingData(false);
    }
  }, []);

  const loadDiscovery = useCallback(async (listName) => {
    setLoadingData(true);
    try {
      const res = await API.get(`/api/pocketcasts/discovery/${listName}`);
      if (res.data?.code === 200) {
        setDiscoveryItems(res.data.data?.podcasts || []);
      } else {
        showError(res.data?.msg || 'Failed to load discovery list');
      }
    } catch {
      showError('Failed to load discovery list');
    } finally {
      setLoadingData(false);
    }
  }, []);

  useEffect(() => {
    loadStatus().then();
    loadPigeonFeeds().then();
  }, [loadStatus, loadPigeonFeeds]);

  useEffect(() => {
    if (!status.connected) {
      if (activeTab === 'discover') {
        loadDiscovery(discoveryList).then();
      }
      return;
    }
    if (activeTab === 'subscriptions') loadSubscriptions().then();
    else if (activeTab === 'episodes') loadEpisodes(episodeBucket).then();
    else if (activeTab === 'stats') loadStats().then();
    else if (activeTab === 'discover') loadDiscovery(discoveryList).then();
  }, [
    status.connected,
    activeTab,
    episodeBucket,
    discoveryList,
    loadSubscriptions,
    loadEpisodes,
    loadStats,
    loadDiscovery,
  ]);

  const handleConnect = async (e) => {
    e.preventDefault();
    if (authMode === 'token') {
      if (!webToken.trim()) {
        showError('Web Player JWT token is required');
        return;
      }
      setConnecting(true);
      try {
        const res = await API.post('/api/pocketcasts/connect-token', {
          token: webToken.trim(),
          email: email.trim() || undefined,
        });
        if (res.data?.code === 200) {
          setStatus(res.data.data);
          setWebToken('');
          showSuccess('Connected to Pocket Casts via JWT token');
        } else {
          showError(res.data?.msg || 'Pocket Casts token connection failed');
        }
      } catch {
        showError('Pocket Casts token connection failed');
      } finally {
        setConnecting(false);
      }
      return;
    }

    if (!email.trim() || !password) {
      showError('Email and password are required');
      return;
    }
    setConnecting(true);
    try {
      const res = await API.post('/api/pocketcasts/connect', {
        email: email.trim(),
        password,
      });
      if (res.data?.code === 200) {
        setStatus(res.data.data);
        setPassword('');
        showSuccess('Connected to Pocket Casts');
      } else {
        showError(res.data?.msg || 'Pocket Casts login failed');
      }
    } catch {
      showError('Pocket Casts login failed');
    } finally {
      setConnecting(false);
    }
  };

  const handleDisconnect = async () => {
    await API.post('/api/pocketcasts/disconnect');
    setStatus({ connected: false, email: '' });
    setSubscriptions([]);
    setEpisodes([]);
    setStats(null);
    showSuccess('Disconnected Pocket Casts account');
  };

  const handleSearch = async () => {
    if (!searchTerm.trim()) return;
    setLoadingData(true);
    try {
      const res = await API.get(`/api/pocketcasts/search?term=${encodeURIComponent(searchTerm.trim())}`);
      if (res.data?.code === 200) {
        setSearchResults(res.data.data?.podcasts || []);
      } else {
        showError(res.data?.msg || 'Search failed');
      }
    } catch {
      showError('Search failed');
    } finally {
      setLoadingData(false);
    }
  };

  const handleSubscribe = async (uuid) => {
    const res = await API.post('/api/pocketcasts/subscribe', { uuid });
    if (res.data?.code === 200) {
      showSuccess('Subscribed on Pocket Casts');
      if (activeTab === 'subscriptions') loadSubscriptions().then();
    } else {
      showError(res.data?.msg || 'Subscribe failed');
    }
  };

  const handleUnsubscribe = async (uuid) => {
    const res = await API.post('/api/pocketcasts/unsubscribe', { uuid });
    if (res.data?.code === 200) {
      showSuccess('Unsubscribed on Pocket Casts');
      setSubscriptions((prev) => prev.filter((p) => p.uuid !== uuid));
    } else {
      showError(res.data?.msg || 'Unsubscribe failed');
    }
  };

  const handleToggleStar = async (ep) => {
    const nextStar = !ep.starred;
    const res = await API.post('/api/pocketcasts/episode/update', {
      uuid: ep.uuid,
      podcast: ep.podcastUuid,
      star: nextStar,
    });
    if (res.data?.code === 200) {
      setEpisodes((prev) =>
        prev.map((item) => (item.uuid === ep.uuid ? { ...item, starred: nextStar } : item)),
      );
      showSuccess(nextStar ? 'Episode starred' : 'Star removed');
    } else {
      showError(res.data?.msg || 'Failed to update star');
    }
  };

  const handleMarkPlayed = async (ep) => {
    const res = await API.post('/api/pocketcasts/episode/update', {
      uuid: ep.uuid,
      podcast: ep.podcastUuid,
      status: 'played',
    });
    if (res.data?.code === 200) {
      showSuccess('Marked as played');
      loadEpisodes(episodeBucket).then();
    } else {
      showError(res.data?.msg || 'Failed to update episode status');
    }
  };

  const handleOpenPigeonFeedInPocketCasts = async (feedType, feedId) => {
    const res = await API.post('/api/pocketcasts/feed-link', {
      feedType,
      feedId,
      preferPublic: true,
    });
    if (res.data?.code === 200 && res.data.data?.followWebUrl) {
      window.open(res.data.data.followWebUrl, '_blank', 'noopener,noreferrer');
    } else {
      showError(res.data?.msg || 'Failed to generate Pocket Casts link');
    }
  };

  return (
    <Container size="lg" my="lg">
      <Stack gap="md">
        <Paper p="md" withBorder>
          <Group justify="space-between" align="center">
            <Group gap="xs">
              <IconBrandApplePodcast size={24} color="#f43e37" />
              <Title order={3}>Pocket Casts</Title>
              <Badge color="orange" variant="light">
                {t('experimental_badge', { defaultValue: 'Experimental' })}
              </Badge>
            </Group>
            {status.connected ? (
              <Group gap="sm">
                <Text size="sm" c="dimmed">
                  {status.email}
                </Text>
                <Button
                  size="xs"
                  variant="light"
                  color="red"
                  leftSection={<IconLogout size={14} />}
                  onClick={handleDisconnect}
                >
                  {t('disconnect', { defaultValue: 'Disconnect' })}
                </Button>
              </Group>
            ) : null}
          </Group>

          <Text size="xs" c="dimmed" mt="xs">
            {t('pocketcasts_experimental_desc', {
              defaultValue:
                'Powered by unofficial Pocket Casts webplayer APIs (inspired by madisonrickert/pocketcasts-api). Only the session JWT is stored; your password is never persisted.',
            })}
          </Text>

          {!loadingStatus && !status.connected ? (
            <Stack gap="sm" mt="md">
              <SegmentedControl
                value={authMode}
                onChange={setAuthMode}
                data={[
                  {
                    value: 'password',
                    label: t('pocketcasts_auth_password', { defaultValue: 'Email + Password' }),
                  },
                  {
                    value: 'token',
                    label: t('pocketcasts_auth_token', { defaultValue: 'Web JWT Token (Google / Apple SSO)' }),
                  },
                ]}
              />

              <form onSubmit={handleConnect}>
                {authMode === 'password' ? (
                  <Group align="flex-end">
                    <TextInput
                      label="Pocket Casts Email"
                      placeholder="you@gmail.com"
                      value={email}
                      onChange={(e) => setEmail(e.currentTarget.value)}
                      style={{ flex: 1 }}
                    />
                    <PasswordInput
                      label="Password"
                      placeholder="••••••••"
                      value={password}
                      onChange={(e) => setPassword(e.currentTarget.value)}
                      style={{ flex: 1 }}
                    />
                    <Button type="submit" color="red" loading={connecting}>
                      {t('connect', { defaultValue: 'Connect' })}
                    </Button>
                  </Group>
                ) : (
                  <Group align="flex-end">
                    <PasswordInput
                      label={t('pocketcasts_jwt_label', { defaultValue: 'Web Player Bearer JWT Token' })}
                      placeholder="eyJ..."
                      value={webToken}
                      onChange={(e) => setWebToken(e.currentTarget.value)}
                      style={{ flex: 2 }}
                    />
                    <TextInput
                      label={t('pocketcasts_optional_email', { defaultValue: 'Email (Optional)' })}
                      placeholder="you@gmail.com"
                      value={email}
                      onChange={(e) => setEmail(e.currentTarget.value)}
                      style={{ flex: 1 }}
                    />
                    <Button type="submit" color="red" loading={connecting}>
                      {t('connect', { defaultValue: 'Connect' })}
                    </Button>
                  </Group>
                )}
              </form>

              <Alert color="blue" variant="light" icon={<IconInfoCircle size={16} />}>
                <Text size="xs">
                  {t('pocketcasts_sso_hint_prefix', {
                    defaultValue: 'Using Google / Apple SSO without a password? Either set a password (keeps Google SSO intact) at ',
                  })}
                  <Anchor
                    href="https://pocketcasts.com/user/forgotten_password"
                    target="_blank"
                    rel="noopener noreferrer"
                    size="xs"
                  >
                    pocketcasts.com/user/forgotten_password
                  </Anchor>
                  {t('pocketcasts_sso_hint_suffix', {
                    defaultValue: ', or switch to "Web JWT Token" above and paste the Authorization Bearer token from play.pocketcasts.com DevTools.',
                  })}
                </Text>
              </Alert>
            </Stack>
          ) : null}
        </Paper>

        <Tabs value={activeTab} onChange={(val) => setActiveTab(val || 'subscriptions')}>
          <Tabs.List>
            <Tabs.Tab value="subscriptions" leftSection={<IconBrandApplePodcast size={14} />}>
              Subscriptions
            </Tabs.Tab>
            <Tabs.Tab value="episodes" leftSection={<IconPlayerPlay size={14} />}>
              Episodes
            </Tabs.Tab>
            <Tabs.Tab value="discover" leftSection={<IconFlame size={14} />}>
              Discover & Search
            </Tabs.Tab>
            <Tabs.Tab value="stats" leftSection={<IconHistory size={14} />}>
              Stats
            </Tabs.Tab>
            <Tabs.Tab value="pigeon-push" leftSection={<IconPlaylistAdd size={14} />}>
              Push PigeonPod Feeds
            </Tabs.Tab>
          </Tabs.List>

          <Tabs.Panel value="subscriptions" pt="md">
            {!status.connected ? (
              <Alert color="gray">{t('pocketcasts_connect_hint_subs', { defaultValue: 'Connect your Pocket Casts account above to view subscriptions.' })}</Alert>
            ) : (
              <Stack>
                <Group justify="space-between">
                  <Text size="sm" c="dimmed">
                    {subscriptions.length} podcasts
                  </Text>
                  <Button
                    size="xs"
                    variant="default"
                    leftSection={<IconRefresh size={14} />}
                    onClick={loadSubscriptions}
                    loading={loadingData}
                  >
                    {t('refresh')}
                  </Button>
                </Group>
                <SimpleGrid cols={{ base: 1, sm: 2, md: 3 }} spacing="md">
                  {subscriptions.map((pod) => (
                    <Card key={pod.uuid} withBorder padding="sm">
                      <Group wrap="nowrap" align="flex-start">
                        <Image
                          src={`https://static.pocketcasts.com/discover/images/webp/200/${pod.uuid}.webp`}
                          w={56}
                          h={56}
                          radius="sm"
                          fallbackSrc="/pigeonpod.svg"
                        />
                        <Stack gap={4} style={{ flex: 1, minWidth: 0 }}>
                          <Text fw={600} size="sm" lineClamp={1}>
                            {pod.title}
                          </Text>
                          <Text size="xs" c="dimmed" lineClamp={1}>
                            {pod.author}
                          </Text>
                          <Group gap="xs" mt={4}>
                            <Tooltip label="Unsubscribe">
                              <ActionIcon
                                size="sm"
                                variant="light"
                                color="red"
                                onClick={() => handleUnsubscribe(pod.uuid)}
                              >
                                <IconTrash size={14} />
                              </ActionIcon>
                            </Tooltip>
                          </Group>
                        </Stack>
                      </Group>
                    </Card>
                  ))}
                </SimpleGrid>
              </Stack>
            )}
          </Tabs.Panel>

          <Tabs.Panel value="episodes" pt="md">
            {!status.connected ? (
              <Alert color="gray">{t('pocketcasts_connect_hint_eps', { defaultValue: 'Connect your Pocket Casts account above to view episodes.' })}</Alert>
            ) : (
              <Stack>
                <Group justify="space-between">
                  <Group gap="xs">
                    {[
                      ['in_progress', 'In Progress'],
                      ['starred', 'Starred'],
                      ['new_releases', 'New Releases'],
                      ['history', 'History'],
                    ].map(([key, label]) => (
                      <Button
                        key={key}
                        size="xs"
                        variant={episodeBucket === key ? 'filled' : 'default'}
                        onClick={() => setEpisodeBucket(key)}
                      >
                        {label}
                      </Button>
                    ))}
                  </Group>
                  <Button
                    size="xs"
                    variant="default"
                    leftSection={<IconRefresh size={14} />}
                    onClick={() => loadEpisodes(episodeBucket)}
                    loading={loadingData}
                  >
                    {t('refresh')}
                  </Button>
                </Group>
                <Stack gap="xs">
                  {episodes.map((ep) => (
                    <Paper key={ep.uuid} withBorder p="sm">
                      <Group justify="space-between" wrap="nowrap">
                        <Stack gap={2} style={{ minWidth: 0, flex: 1 }}>
                          <Text fw={600} size="sm" lineClamp={1}>
                            {ep.title}
                          </Text>
                          <Text size="xs" c="dimmed" lineClamp={1}>
                            {ep.podcastTitle} · {formatSeconds(ep.duration)}
                            {ep.playedUpTo ? ` · Played ${formatSeconds(ep.playedUpTo)}` : ''}
                          </Text>
                        </Stack>
                        <Group gap="xs">
                          <Tooltip label={ep.starred ? 'Unstar' : 'Star'}>
                            <ActionIcon
                              variant="light"
                              color="yellow"
                              onClick={() => handleToggleStar(ep)}
                            >
                              {ep.starred ? <IconStarFilled size={16} /> : <IconStar size={16} />}
                            </ActionIcon>
                          </Tooltip>
                          <Tooltip label="Mark played">
                            <ActionIcon
                              variant="light"
                              color="green"
                              onClick={() => handleMarkPlayed(ep)}
                            >
                              <IconCheck size={16} />
                            </ActionIcon>
                          </Tooltip>
                        </Group>
                      </Group>
                    </Paper>
                  ))}
                  {!loadingData && episodes.length === 0 ? (
                    <Text size="sm" c="dimmed">
                      No episodes in this list.
                    </Text>
                  ) : null}
                </Stack>
              </Stack>
            )}
          </Tabs.Panel>

          <Tabs.Panel value="discover" pt="md">
            <Stack>
              {status.connected ? (
                <Group>
                  <TextInput
                    placeholder={t('pocketcasts_search_placeholder', { defaultValue: 'Search Pocket Casts directory...' })}
                    value={searchTerm}
                    onChange={(e) => setSearchTerm(e.currentTarget.value)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') handleSearch().then();
                    }}
                    style={{ flex: 1 }}
                  />
                  <Button leftSection={<IconSearch size={14} />} onClick={handleSearch} loading={loadingData}>
                    {t('search', { defaultValue: 'Search' })}
                  </Button>
                </Group>
              ) : null}

              {searchResults.length > 0 ? (
                <>
                  <Text fw={600} size="sm">
                    Search Results
                  </Text>
                  <SimpleGrid cols={{ base: 1, sm: 2, md: 3 }} spacing="md">
                    {searchResults.map((pod) => (
                      <Card key={pod.uuid} withBorder padding="sm">
                        <Group justify="space-between" wrap="nowrap">
                          <Stack gap={2} style={{ minWidth: 0, flex: 1 }}>
                            <Text fw={600} size="sm" lineClamp={1}>
                              {pod.title}
                            </Text>
                            <Text size="xs" c="dimmed" lineClamp={1}>
                              {pod.author}
                            </Text>
                          </Stack>
                          <Button size="xs" variant="light" onClick={() => handleSubscribe(pod.uuid)}>
                            Subscribe
                          </Button>
                        </Group>
                      </Card>
                    ))}
                  </SimpleGrid>
                  <Divider />
                </>
              ) : null}

              <Group gap="xs">
                {['trending', 'popular', 'featured'].map((name) => (
                  <Button
                    key={name}
                    size="xs"
                    variant={discoveryList === name ? 'filled' : 'default'}
                    onClick={() => setDiscoveryList(name)}
                  >
                    {name.charAt(0).toUpperCase() + name.slice(1)}
                  </Button>
                ))}
              </Group>

              <SimpleGrid cols={{ base: 1, sm: 2, md: 3 }} spacing="md">
                {discoveryItems.map((pod) => (
                  <Card key={pod.uuid} withBorder padding="sm">
                    <Group justify="space-between" wrap="nowrap">
                      <Stack gap={2} style={{ minWidth: 0, flex: 1 }}>
                        <Text fw={600} size="sm" lineClamp={1}>
                          {pod.title}
                        </Text>
                        <Text size="xs" c="dimmed" lineClamp={1}>
                          {pod.author}
                        </Text>
                      </Stack>
                      {status.connected ? (
                        <Button size="xs" variant="light" onClick={() => handleSubscribe(pod.uuid)}>
                          Subscribe
                        </Button>
                      ) : null}
                    </Group>
                  </Card>
                ))}
              </SimpleGrid>
            </Stack>
          </Tabs.Panel>

          <Tabs.Panel value="stats" pt="md">
            {!status.connected ? (
              <Alert color="gray">{t('pocketcasts_connect_hint_stats', { defaultValue: 'Connect your Pocket Casts account above to view listening stats.' })}</Alert>
            ) : stats ? (
              <SimpleGrid cols={{ base: 1, sm: 2, md: 4 }} spacing="md">
                <Card withBorder>
                  <Text size="xs" c="dimmed">
                    Total Listened
                  </Text>
                  <Title order={4}>{formatSeconds(stats.timeListened)}</Title>
                </Card>
                <Card withBorder>
                  <Text size="xs" c="dimmed">
                    Silence Removed
                  </Text>
                  <Title order={4}>{formatSeconds(stats.timeSilenceRemoval)}</Title>
                </Card>
                <Card withBorder>
                  <Text size="xs" c="dimmed">
                    Variable Speed Saved
                  </Text>
                  <Title order={4}>{formatSeconds(stats.timeVariableSpeed)}</Title>
                </Card>
                <Card withBorder>
                  <Text size="xs" c="dimmed">
                    Intro/Outro Skipped
                  </Text>
                  <Title order={4}>{formatSeconds((stats.timeIntroSkipping || 0) + (stats.timeSkipping || 0))}</Title>
                </Card>
              </SimpleGrid>
            ) : (
              <Text size="sm" c="dimmed">
                {loadingData ? `${t('loading')}...` : 'No stats available.'}
              </Text>
            )}
          </Tabs.Panel>

          <Tabs.Panel value="pigeon-push" pt="md">
            <Stack>
              <Alert color="blue">
                <Text size="xs">
                  Opens a PigeonPod RSS feed in Pocket Casts web player (`pocketcasts.com/follow/...`). Enable Public Link on a feed or globally in Settings to avoid exposing your API key.
                </Text>
              </Alert>
              <SimpleGrid cols={{ base: 1, sm: 2 }} spacing="sm">
                <Card withBorder padding="sm">
                  <Group justify="space-between">
                    <Stack gap={2}>
                      <Text fw={600} size="sm">
                        All Episodes (Unified Feed)
                      </Text>
                      <Text size="xs" c="dimmed">
                        Unified RSS Feed
                      </Text>
                    </Stack>
                    <Button
                      size="xs"
                      color="red"
                      variant="light"
                      rightSection={<IconExternalLink size={14} />}
                      onClick={() => handleOpenPigeonFeedInPocketCasts('unified', 'all')}
                    >
                      Open in Pocket Casts
                    </Button>
                  </Group>
                </Card>
                {pigeonFeeds.map((feed) => (
                  <Card key={`${feed.type}-${feed.id}`} withBorder padding="sm">
                    <Group justify="space-between" wrap="nowrap">
                      <Stack gap={2} style={{ minWidth: 0, flex: 1 }}>
                        <Text fw={600} size="sm" lineClamp={1}>
                          {feed.customTitle || feed.title}
                        </Text>
                        <Text size="xs" c="dimmed">
                          {feed.type} · {feed.publicLinkEnabled ? 'Public Link On' : 'Private Link'}
                        </Text>
                      </Stack>
                      <Button
                        size="xs"
                        color="red"
                        variant="light"
                        rightSection={<IconExternalLink size={14} />}
                        onClick={() =>
                          handleOpenPigeonFeedInPocketCasts(
                            (feed.type || 'CHANNEL').toLowerCase(),
                            feed.id,
                          )
                        }
                      >
                        Open
                      </Button>
                    </Group>
                  </Card>
                ))}
              </SimpleGrid>
            </Stack>
          </Tabs.Panel>
        </Tabs>
      </Stack>
    </Container>
  );
};

export default PocketCastsPage;

import React, { useContext, useEffect, useMemo, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { UserContext } from '../context/User/UserContext.jsx';
import { API, copyToClipboard, showError, showSuccess, showWarning } from '../helpers';
import { authenticateWithPasskey, isWebAuthnSupported } from '../helpers/webauthn.js';
import logo from '../assets/pigeonpod.svg';
import {
  Badge,
  Box,
  Button,
  Collapse,
  Container,
  Divider,
  Group,
  Image,
  Modal,
  Paper,
  PasswordInput,
  SimpleGrid,
  Stack,
  Text,
  Textarea,
  TextInput,
  Title,
} from '@mantine/core';
import {
  IconChevronDown,
  IconCopy,
  IconExternalLink,
  IconFingerprint,
  IconLock,
  IconRss,
  IconSearch,
  IconWorld,
} from '@tabler/icons-react';
import { useForm } from '@mantine/form';
import { useTranslation } from 'react-i18next';

const LoginForm = () => {
  const [searchParams] = useSearchParams();
  const contextValue = useContext(UserContext);
  const state = Array.isArray(contextValue) ? contextValue[0] : (contextValue?.state || contextValue);
  const dispatch = Array.isArray(contextValue) ? contextValue[1] : (contextValue?.dispatch || (() => null));
  const [loading, setLoading] = useState(false);
  const [passkeyLoading, setPasskeyLoading] = useState(false);
  const [passkeyAvailable, setPasskeyAvailable] = useState(false);
  const [passwordLoginOpen, setPasswordLoginOpen] = useState(false);
  const navigate = useNavigate();
  const { t } = useTranslation();
  const [captchaEnabled, setCaptchaEnabled] = useState(false);
  const [captchaId, setCaptchaId] = useState('');
  const [captchaImage, setCaptchaImage] = useState('');
  const [captchaLoading, setCaptchaLoading] = useState(false);
  const [statusLoading, setStatusLoading] = useState(true);

  const [publicFeeds, setPublicFeeds] = useState([]);
  const [publicFeedsLoading, setPublicFeedsLoading] = useState(true);
  const [publicSearch, setPublicSearch] = useState('');
  const [manualCopyData, setManualCopyData] = useState(null);

  useEffect(() => {
    if (searchParams.get('expired')) {
      showWarning(t('not_logged_in_or_expired'));
    }
  }, []);

  const loginForm = useForm({
    initialValues: {
      username: '',
      password: '',
      captchaCode: '',
    },
    validate: {
      username: (value) =>
        value.length >= 3 && value.length <= 20
          ? null
          : 'Username must be between 3 and 20 characters',
      password: (value) =>
        value.length >= 6 ? null : 'Password must be at least 6 characters long',
    },
  });

  const refreshCaptcha = async () => {
    setCaptchaLoading(true);
    try {
      const res = await API.get('/api/auth/captcha');
      const { code, msg, data } = res.data;
      if (code !== 200) {
        showError(msg);
        return;
      }
      setCaptchaId(data.captchaId);
      setCaptchaImage(data.imageData);
      loginForm.setFieldValue('captchaCode', '');
    } finally {
      setCaptchaLoading(false);
    }
  };

  const fetchPublicFeeds = async () => {
    setPublicFeedsLoading(true);
    try {
      const res = await API.get('/api/public/feeds');
      if (res?.data?.code === 200 && Array.isArray(res.data.data?.feeds)) {
        setPublicFeeds(res.data.data.feeds);
      } else {
        setPublicFeeds([]);
      }
    } catch {
      setPublicFeeds([]);
    } finally {
      setPublicFeedsLoading(false);
    }
  };

  const fetchAuthStatus = async () => {
    setStatusLoading(true);
    try {
      const res = await API.get('/api/auth/status');
      const { code, msg, data } = res.data;
      if (code !== 200) {
        showError(msg);
        return;
      }

      const isAuthEnabled = Boolean(data?.authEnabled);
      const authUser = data?.user || null;
      dispatch({ type: 'setAuthMode', payload: isAuthEnabled });
      if (!isAuthEnabled) {
        if (authUser) {
          dispatch({ type: 'login', payload: authUser });
          localStorage.setItem('user', JSON.stringify(authUser));
        }
        navigate('/', { replace: true });
        return;
      }

      if (authUser) {
        dispatch({ type: 'login', payload: authUser });
        localStorage.setItem('user', JSON.stringify(authUser));
        navigate('/', { replace: true });
        return;
      }

      const hasPasskey = Boolean(data?.passkeyAvailable);
      setPasskeyAvailable(hasPasskey);
      // Keep password login collapsed when Passkey is ready; expand automatically if Passkey is unavailable
      setPasswordLoginOpen(!hasPasskey || !isWebAuthnSupported());

      const enabled = Boolean(data?.loginCaptchaEnabled);
      setCaptchaEnabled(enabled);
      if (enabled) {
        refreshCaptcha().then();
        return;
      }

      setCaptchaId('');
      setCaptchaImage('');
    } finally {
      setStatusLoading(false);
    }
  };

  useEffect(() => {
    fetchAuthStatus().then();
    fetchPublicFeeds().then();
  }, []);

  const loginWithPasskey = async () => {
    setPasskeyLoading(true);
    try {
      const username = loginForm.getValues()?.username?.trim() || '';
      const userData = await authenticateWithPasskey(username);
      dispatch({ type: 'login', payload: userData });
      localStorage.setItem('user', JSON.stringify(userData));
      navigate('/');
    } catch (error) {
      showError(error?.message || 'Passkey login failed');
    } finally {
      setPasskeyLoading(false);
    }
  };

  useEffect(() => {
    if (state.authEnabled === false) {
      navigate('/', { replace: true });
    }
  }, [navigate, state.authEnabled]);

  const login = async () => {
    setLoading(true);
    try {
      const formValues = loginForm.getValues();
      if (captchaEnabled && !formValues.captchaCode) {
        showError(t('captcha_required'));
        return;
      }
      const res = await API.post('/api/auth/login', {
        username: formValues.username,
        password: formValues.password,
        captchaId,
        captchaCode: formValues.captchaCode,
      });
      const { code, msg, data } = res.data;
      if (code !== 200) {
        showError(msg);
        if (captchaEnabled) {
          refreshCaptcha().then();
        }
        return;
      }
      dispatch({ type: 'login', payload: data });
      localStorage.setItem('user', JSON.stringify(data));
      navigate('/');
    } finally {
      setLoading(false);
    }
  };

  const filteredPublicFeeds = useMemo(() => {
    const keyword = publicSearch.trim().toLowerCase();
    if (!keyword) {
      return publicFeeds;
    }
    return publicFeeds.filter((item) => {
      const title = String(item.title || '').toLowerCase();
      const desc = String(item.description || '').toLowerCase();
      const tags = Array.isArray(item.tags)
        ? item.tags.map((tag) => String(tag.name || tag.slug || '')).join(' ').toLowerCase()
        : '';
      return title.includes(keyword) || desc.includes(keyword) || tags.includes(keyword);
    });
  }, [publicFeeds, publicSearch]);

  const resolveTypeLabel = (rawType) => {
    const upper = String(rawType || '').toUpperCase();
    if (upper === 'PLAYLIST') return t('feed_type_playlist', { defaultValue: 'Playlist' });
    if (upper === 'BUNDLE') return t('feed_bundle_badge', { defaultValue: 'Bundle' });
    if (upper === 'UNIFIED') return t('feed_type_unified', { defaultValue: 'ALL' });
    return t('feed_type_channel', { defaultValue: 'Channel' });
  };

  const handleCopyRssUrl = (feed) => {
    if (!feed?.rssUrl) {
      return;
    }
    copyToClipboard(
      feed.rssUrl,
      () => showSuccess(`${t('copied')}: ${feed.title}`),
      () => setManualCopyData({ label: `${feed.title} RSS URL`, text: feed.rssUrl }),
    );
  };

  if (state.authEnabled === false) {
    return null;
  }

  if (statusLoading) {
    return (
      <Container pt={64} pb={48} size="xs">
        <Group justify="center">
          <Image src={logo} w={56} h={56} referrerPolicy="no-referrer" alt={t('header_title')} />
          <Title order={2} ta="center">{t('header_title')}</Title>
        </Group>
        <Paper p="xl" withBorder mt="md" radius="md">
          <Text size="sm" c="dimmed" ta="center">{t('loading')}...</Text>
        </Paper>
      </Container>
    );
  }

  return (
    <Container pt={48} pb={64} size="lg">
      <Stack gap="xl">
        <Box maw={460} w="100%" mx="auto">
          <Group justify="center" gap="sm">
            <Image src={logo} w={56} h={56} referrerPolicy="no-referrer" alt={t('header_title')} />
            <Title order={2} ta="center">{t('header_title')}</Title>
          </Group>

          <Paper p="xl" withBorder mt="md" radius="md">
            <Stack gap="md">
              <Button
                type="button"
                size="md"
                variant="filled"
                leftSection={<IconFingerprint size={20} />}
                loading={passkeyLoading}
                disabled={!isWebAuthnSupported()}
                onClick={loginWithPasskey}
                fullWidth
              >
                {passkeyAvailable
                  ? t('login_with_passkey', { defaultValue: 'Sign in with Passkey' })
                  : t('login_with_passkey_setup', { defaultValue: 'Sign in with Passkey' })}
              </Button>

              {!isWebAuthnSupported() ? (
                <Text size="xs" c="dimmed" ta="center">
                  {t('login_with_passkey_https_hint', {
                    defaultValue: 'Passkey requires HTTPS (e.g. https://ipod.david888.com) or localhost.',
                  })}
                </Text>
              ) : null}

              <Divider label={t('or', { defaultValue: 'OR' })} labelPosition="center" />

              <Button
                type="button"
                variant="subtle"
                size="sm"
                fullWidth
                aria-expanded={passwordLoginOpen}
                onClick={() => setPasswordLoginOpen((opened) => !opened)}
                leftSection={<IconLock size={15} />}
                rightSection={
                  <IconChevronDown
                    size={15}
                    style={{
                      transform: passwordLoginOpen ? 'rotate(180deg)' : 'rotate(0deg)',
                      transition: 'transform 160ms ease',
                    }}
                  />
                }
              >
                {passwordLoginOpen
                  ? t('hide_password_login', { defaultValue: 'Hide Password Login' })
                  : t('use_password_login', { defaultValue: 'Password Login (Fallback)' })}
              </Button>

              <Collapse in={passwordLoginOpen}>
                <form onSubmit={loginForm.onSubmit(login)}>
                  <Stack gap="sm" pt={4}>
                    <TextInput
                      id="login-username"
                      name="username"
                      label={t('username')}
                      placeholder={t('username_placeholder')}
                      autoComplete="username webauthn"
                      spellCheck={false}
                      autoCapitalize="none"
                      autoCorrect="off"
                      required
                      key={loginForm.key('username')}
                      {...loginForm.getInputProps('username')}
                    />
                    <PasswordInput
                      id="login-password"
                      name="password"
                      label={t('password')}
                      placeholder={t('password_placeholder')}
                      autoComplete="current-password"
                      required
                      key={loginForm.key('password')}
                      {...loginForm.getInputProps('password')}
                    />
                    {captchaEnabled ? (
                      <Group align="flex-end" gap="sm">
                        <TextInput
                          id="login-captcha"
                          name="captchaCode"
                          label={t('captcha')}
                          placeholder={t('captcha_placeholder')}
                          autoComplete="off"
                          required
                          key={loginForm.key('captchaCode')}
                          {...loginForm.getInputProps('captchaCode')}
                          style={{ flex: 1 }}
                        />
                        <Image
                          src={captchaImage || undefined}
                          alt={t('captcha')}
                          referrerPolicy="no-referrer"
                          w={120}
                          h={35}
                          radius="sm"
                          onClick={() => {
                            if (!captchaLoading) {
                              refreshCaptcha().then();
                            }
                          }}
                          style={{ cursor: 'pointer', opacity: captchaLoading ? 0.6 : 1 }}
                        />
                      </Group>
                    ) : null}
                    <Button type="submit" variant="light" loading={loading} mt="xs" fullWidth>
                      {t('login')}
                    </Button>
                  </Stack>
                </form>
              </Collapse>
            </Stack>
          </Paper>
        </Box>

        <Paper p="lg" withBorder radius="md">
          <Stack gap="md">
            <Group justify="space-between" align="center" wrap="wrap" gap="sm">
              <Group gap="xs">
                <IconRss size={20} color="var(--mantine-color-primary-6)" />
                <Title order={4}>
                  {t('public_rss_directory_title', { defaultValue: 'Public Podcast RSS Directory' })}
                </Title>
                <Badge variant="light" color="teal" leftSection={<IconWorld size={12} />}>
                  {t('public_rss_no_key_badge', { defaultValue: 'No API Key Needed' })} · {publicFeeds.length}
                </Badge>
              </Group>
              {publicFeeds.length > 4 ? (
                <TextInput
                  size="xs"
                  placeholder={t('public_rss_search_placeholder', {
                    defaultValue: 'Filter public feeds...',
                  })}
                  leftSection={<IconSearch size={14} />}
                  value={publicSearch}
                  onChange={(event) => setPublicSearch(event.currentTarget.value)}
                  w={{ base: '100%', sm: 240 }}
                />
              ) : null}
            </Group>

            <Text size="xs" c="dimmed">
              {t('public_rss_directory_desc', {
                defaultValue:
                  'Open channels, playlists, and bundles marked Public can be copied directly into Apple Podcasts, Pocket Casts, Overcast, or any RSS reader without signing in.',
              })}
            </Text>

            {publicFeedsLoading ? (
              <Text size="sm" c="dimmed">{t('loading')}...</Text>
            ) : filteredPublicFeeds.length === 0 ? (
              <Paper withBorder p="md" radius="sm">
                <Text size="sm" c="dimmed" ta="center">
                  {publicFeeds.length === 0
                    ? t('public_rss_directory_empty', {
                        defaultValue:
                          'No public RSS feeds are exposed yet. Sign in to enable Public (No API Key) access on individual feeds or bundles.',
                      })
                    : t('no_feeds_available')}
                </Text>
              </Paper>
            ) : (
              <SimpleGrid cols={{ base: 1, sm: 2, lg: 3 }} spacing="md">
                {filteredPublicFeeds.map((feed) => (
                  <Paper
                    key={`${feed.type}-${feed.id}`}
                    withBorder
                    p="md"
                    radius="md"
                    style={{
                      minWidth: 0,
                      display: 'flex',
                      flexDirection: 'column',
                      justifyContent: 'space-between',
                      gap: '12px',
                    }}
                  >
                    <Stack gap="xs" style={{ minWidth: 0 }}>
                      <Group align="flex-start" wrap="nowrap" gap="sm" style={{ minWidth: 0 }}>
                        <Image
                          src={feed.coverUrl || logo}
                          fallbackSrc={logo}
                          referrerPolicy="no-referrer"
                          alt={feed.title}
                          w={56}
                          h={56}
                          radius="md"
                          fit="cover"
                          style={{ flexShrink: 0 }}
                        />
                        <Stack gap={4} style={{ minWidth: 0, flex: 1 }}>
                          <Text fw={700} size="sm" lineClamp={2}>
                            {feed.title}
                          </Text>
                          <Group gap={6} wrap="wrap">
                            <Badge size="xs" variant="light">
                              {resolveTypeLabel(feed.type)}
                            </Badge>
                            {feed.source && feed.source !== 'PIGEON' ? (
                              <Badge size="xs" variant="outline" color="gray">
                                {feed.source}
                              </Badge>
                            ) : null}
                            {feed.matchedFeedCount ? (
                              <Badge size="xs" variant="light" color="indigo">
                                {feed.matchedFeedCount} feeds
                              </Badge>
                            ) : null}
                          </Group>
                        </Stack>
                      </Group>

                      {feed.description ? (
                        <Text size="xs" c="dimmed" lineClamp={2}>
                          {feed.description}
                        </Text>
                      ) : null}

                      {Array.isArray(feed.tags) && feed.tags.length > 0 ? (
                        <Group gap={4} wrap="wrap">
                          {feed.tags.slice(0, 3).map((tag) => (
                            <Badge key={tag.id || tag.slug} size="xs" variant="dot" color={tag.color || 'indigo'}>
                              {tag.name}
                            </Badge>
                          ))}
                        </Group>
                      ) : null}
                    </Stack>

                    <Group gap="xs" grow>
                      <Button
                        size="xs"
                        variant="light"
                        leftSection={<IconCopy size={14} />}
                        onClick={() => handleCopyRssUrl(feed)}
                      >
                        {t('copy_rss', { defaultValue: 'Copy RSS' })}
                      </Button>
                      <Button
                        size="xs"
                        variant="default"
                        component="a"
                        href={feed.rssUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        leftSection={<IconExternalLink size={14} />}
                      >
                        {t('open_rss', { defaultValue: 'RSS XML' })}
                      </Button>
                    </Group>
                  </Paper>
                ))}
              </SimpleGrid>
            )}
          </Stack>
        </Paper>
      </Stack>

      <Modal
        opened={Boolean(manualCopyData)}
        onClose={() => setManualCopyData(null)}
        title={manualCopyData?.label || t('copy')}
        size="md"
      >
        <Stack gap="xs">
          <Text size="xs" c="dimmed">
            {t('clipboard_unavailable_manual', {
              defaultValue: 'Clipboard access is unavailable; please copy the value below manually.',
            })}
          </Text>
          <Textarea
            value={manualCopyData?.text || ''}
            readOnly
            autosize
            minRows={2}
            maxRows={6}
            styles={{ input: { fontFamily: 'var(--pp-font-mono)', fontSize: '12px' } }}
            onFocus={(event) => event.target.select()}
          />
        </Stack>
      </Modal>
    </Container>
  );
};

export default LoginForm;

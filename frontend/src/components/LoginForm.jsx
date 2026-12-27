import React, { useContext, useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { UserContext } from '../context/User/UserContext.jsx';
import { API, showError, showWarning } from '../helpers';
import { authenticateWithPasskey, isWebAuthnSupported } from '../helpers/webauthn.js';
import logo from '../assets/pigeonpod.svg';
import {
  Button,
  Divider,
  Container,
  Group,
  Image,
  Paper,
  PasswordInput,
  Stack,
  TextInput,
  Title,
} from '@mantine/core';
import { IconFingerprint } from '@tabler/icons-react';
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
  const navigate = useNavigate();
  const { t } = useTranslation();
  const [captchaEnabled, setCaptchaEnabled] = useState(false);
  const [captchaId, setCaptchaId] = useState('');
  const [captchaImage, setCaptchaImage] = useState('');
  const [captchaLoading, setCaptchaLoading] = useState(false);
  const [statusLoading, setStatusLoading] = useState(true);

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
    const res = await API.get('/api/auth/captcha');
    const { code, msg, data } = res.data;
    if (code !== 200) {
      showError(msg);
      setCaptchaLoading(false);
      return;
    }
    setCaptchaId(data.captchaId);
    setCaptchaImage(data.imageData);
    loginForm.setFieldValue('captchaCode', '');
    setCaptchaLoading(false);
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

      setPasskeyAvailable(Boolean(data?.passkeyAvailable));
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
    const formValues = loginForm.getValues();
    if (captchaEnabled && !formValues.captchaCode) {
      showError(t('captcha_required'));
      setLoading(false);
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
      setLoading(false);
      return;
    }
    setLoading(false);
    dispatch({ type: 'login', payload: data });
    localStorage.setItem('user', JSON.stringify(data));
    navigate('/');
  };

  if (state.authEnabled === false) {
    return null;
  }

  if (statusLoading) {
    return (
      <Container pt="150px" size="xs">
        <Group justify="center">
          <Image src={logo} w={60} referrerPolicy="no-referrer"></Image>
          <Title>{t('header_title')}</Title>
        </Group>
        <Paper p="xl" withBorder mt="md">
          {t('loading')}...
        </Paper>
      </Container>
    );
  }

  return (
    <Container pt="150px" size="xs">
      <Group justify="center">
        <Image src={logo} w={60} referrerPolicy="no-referrer"></Image>
        <Title>{t('header_title')}</Title>
      </Group>
      <Paper p="xl" withBorder mt="md">
        <form onSubmit={loginForm.onSubmit(login)}>
          <Stack>
            <TextInput
              name="username"
              label={t('username')}
              placeholder={t('username_placeholder')}
              key={loginForm.key('username')}
              {...loginForm.getInputProps('username')}
            />
            <PasswordInput
              name="password"
              label={t('password')}
              placeholder={t('password_placeholder')}
              key={loginForm.key('password')}
              {...loginForm.getInputProps('password')}
            />
            {captchaEnabled ? (
              <Group align="flex-end" gap="sm">
                <TextInput
                  name="captchaCode"
                  label={t('captcha')}
                  placeholder={t('captcha_placeholder')}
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
            <Button
              type="submit"
              variant="gradient"
              loading={loading}
              gradient={{ from: '#ae2140', to: '#f28b96', deg: 1 }}
            >
              {t('login')}
            </Button>
            <Divider label={t('or', { defaultValue: 'OR' })} labelPosition="center" />
            <Button
              type="button"
              variant="default"
              leftSection={<IconFingerprint size={18} />}
              loading={passkeyLoading}
              disabled={!isWebAuthnSupported()}
              onClick={loginWithPasskey}
            >
              {passkeyAvailable
                ? t('login_with_passkey', { defaultValue: 'Sign in with Passkey' })
                : t('login_with_passkey_setup', { defaultValue: 'Sign in with Passkey' })}
            </Button>
            {!isWebAuthnSupported() ? (
              <div style={{ fontSize: '12px', color: 'var(--mantine-color-dimmed)', textAlign: 'center' }}>
                {t('login_with_passkey_https_hint', {
                  defaultValue: 'Passkey requires HTTPS (e.g. https://ipod.david888.com) or localhost.',
                })}
              </div>
            ) : null}
          </Stack>
        </form>
      </Paper>
    </Container>
  );
};

export default LoginForm;

import { API } from './api.js';

export function isWebAuthnSupported() {
  return (
    typeof window !== 'undefined' &&
    Boolean(window.PublicKeyCredential) &&
    Boolean(navigator.credentials)
  );
}

function bufferToBase64Url(buffer) {
  const bytes = new Uint8Array(buffer);
  let binary = '';
  for (let i = 0; i < bytes.byteLength; i += 1) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function base64UrlToBuffer(b64url) {
  const padded = b64url.replace(/-/g, '+').replace(/_/g, '/') + '==='.slice((b64url.length + 3) % 4);
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes.buffer;
}

export async function registerPasskey(label) {
  if (!isWebAuthnSupported()) {
    throw new Error('Passkeys are not supported in this browser or context (HTTPS required).');
  }

  const optRes = await API.post('/api/account/passkeys/register/options');
  if (optRes.data?.code !== 200) {
    throw new Error(optRes.data?.msg || 'Failed to initialize passkey registration.');
  }

  const { sessionId, publicKey } = optRes.data.data;
  const creationOptions = {
    ...publicKey,
    challenge: base64UrlToBuffer(publicKey.challenge),
    user: {
      ...publicKey.user,
      id: base64UrlToBuffer(publicKey.user.id),
    },
    excludeCredentials: (publicKey.excludeCredentials || []).map((cred) => ({
      ...cred,
      id: base64UrlToBuffer(cred.id),
    })),
  };

  const credential = await navigator.credentials.create({ publicKey: creationOptions });
  if (!credential) {
    throw new Error('Passkey creation was cancelled.');
  }

  const transports =
    typeof credential.response.getTransports === 'function'
      ? credential.response.getTransports().join(',')
      : '';

  const verifyRes = await API.post('/api/account/passkeys/register/verify', {
    sessionId,
    label: label || 'Passkey',
    transports,
    attestationObject: bufferToBase64Url(credential.response.attestationObject),
    clientDataJSON: bufferToBase64Url(credential.response.clientDataJSON),
  });

  if (verifyRes.data?.code !== 200) {
    throw new Error(verifyRes.data?.msg || 'Passkey verification failed.');
  }
  return verifyRes.data.data;
}

export async function authenticateWithPasskey(username) {
  if (!isWebAuthnSupported()) {
    throw new Error('Passkeys are not supported in this browser or context (HTTPS required).');
  }

  const optRes = await API.post('/api/auth/passkey/login/options', {
    username: username || '',
  });
  if (optRes.data?.code !== 200) {
    throw new Error(optRes.data?.msg || 'Failed to start passkey login.');
  }

  const { sessionId, publicKey } = optRes.data.data;
  const requestOptions = {
    ...publicKey,
    challenge: base64UrlToBuffer(publicKey.challenge),
    allowCredentials: publicKey.allowCredentials
      ? publicKey.allowCredentials.map((cred) => ({
          ...cred,
          id: base64UrlToBuffer(cred.id),
        }))
      : undefined,
  };

  const assertion = await navigator.credentials.get({ publicKey: requestOptions });
  if (!assertion) {
    throw new Error('Passkey sign-in was cancelled.');
  }

  const verifyRes = await API.post('/api/auth/passkey/login/verify', {
    sessionId,
    credentialId: bufferToBase64Url(assertion.rawId),
    authenticatorData: bufferToBase64Url(assertion.response.authenticatorData),
    clientDataJSON: bufferToBase64Url(assertion.response.clientDataJSON),
    signature: bufferToBase64Url(assertion.response.signature),
    userHandle: assertion.response.userHandle
      ? bufferToBase64Url(assertion.response.userHandle)
      : '',
  });

  if (verifyRes.data?.code !== 200) {
    throw new Error(verifyRes.data?.msg || 'Passkey login failed.');
  }
  return verifyRes.data.data;
}

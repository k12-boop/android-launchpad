import crypto from 'node:crypto';
import { initializeApp } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
import { FieldValue, getFirestore } from 'firebase-admin/firestore';
import { onRequest } from 'firebase-functions/v2/https';
import { defineSecret, defineString } from 'firebase-functions/params';

initializeApp();

const FIRESTORE_DATABASE_ID = 'ai-studio-android-launchpa-af5c0628-b546-4a22-9023-0c5711b7a672';
const adminDb = getFirestore(FIRESTORE_DATABASE_ID);

// Private credentials stored exclusively in Google Cloud Secret Manager via Firebase Functions
const CANVAS_CLIENT_SECRET = defineSecret('CANVAS_CLIENT_SECRET');
const CANVAS_ACCESS_TOKEN = defineSecret('CANVAS_ACCESS_TOKEN');
const BBB_SECRET = defineSecret('BBB_SECRET');

// Non-secret deployment configuration
const CANVAS_BASE_URL = defineString('CANVAS_BASE_URL', { default: '' });
const CANVAS_CLIENT_ID = defineString('CANVAS_CLIENT_ID', { default: '' });
const CANVAS_SCOPES = defineString('CANVAS_SCOPES', { default: '' });
const PUBLIC_APP_URL = defineString('PUBLIC_APP_URL', { default: '' });
const BBB_URL = defineString('BBB_URL', {
  default: 'https://livelesson.k12onlineacademy.com/bigbluebutton/',
});

const ALLOWED_FEEDBACK_CATEGORIES = new Set(['bug', 'feature', 'general', 'live_lesson']);
const RATE_LIMIT_WINDOW_MS = 10 * 60 * 1000;
const RATE_LIMIT_MAX_REQUESTS = 5;
const feedbackRateBuckets = new Map<string, number[]>();

function extractClientIp(forwardedHeader: string | undefined, fallbackIp: string | undefined): string {
  const firstForwarded = forwardedHeader
    ?.split(',')
    .map((part) => part.trim())
    .find((part) => part.length > 0);
  const raw = (firstForwarded || fallbackIp || 'unknown').trim();
  const normalized = raw.startsWith('::ffff:') ? raw.slice(7) : raw;
  return normalized.slice(0, 45) || 'unknown';
}

function isFeedbackRateLimited(ip: string): boolean {
  const now = Date.now();
  const cutoff = now - RATE_LIMIT_WINDOW_MS;
  if (feedbackRateBuckets.size > 2000) {
    for (const [key, times] of feedbackRateBuckets.entries()) {
      const fresh = times.filter((t) => t > cutoff);
      if (fresh.length === 0) feedbackRateBuckets.delete(key);
      else feedbackRateBuckets.set(key, fresh);
    }
  }
  const history = (feedbackRateBuckets.get(ip) ?? []).filter((t) => t > cutoff);
  if (history.length >= RATE_LIMIT_MAX_REQUESTS) {
    feedbackRateBuckets.set(ip, history);
    return true;
  }
  history.push(now);
  feedbackRateBuckets.set(ip, history);
  return false;
}

function normalizeCanvasBaseUrl(raw: string): string | null {
  const trimmed = raw.trim();
  if (!trimmed) return null;
  const withScheme =
    trimmed.startsWith('http://') || trimmed.startsWith('https://')
      ? trimmed
      : `https://${trimmed}`;
  try {
    const parsed = new URL(withScheme);
    if (!parsed.hostname || !parsed.hostname.includes('.')) return null;
    return `https://${parsed.hostname}`;
  } catch {
    return null;
  }
}

function normalizeBbbApiUrl(raw: string): string | null {
  const trimmed = raw.trim().replace(/\/+$/, '');
  if (!trimmed.startsWith('https://')) return null;
  if (trimmed.endsWith('/api')) return trimmed;
  if (trimmed.endsWith('/bigbluebutton')) return `${trimmed}/api`;
  return `${trimmed}/bigbluebutton/api`;
}

function bbbChecksum(method: string, query: string, secret: string): string {
  return crypto.createHash('sha1').update(`${method}${query}${secret}`).digest('hex');
}

function deriveBbbRoom(stableKey: string, secret: string) {
  const hmac = (data: string) =>
    crypto.createHmac('sha256', secret).update(data).digest('hex');
  return {
    meetingId: `lp-cc-${hmac(`lp-bbb-mid-v1:${stableKey}`).slice(0, 20)}`,
    attendeePw: hmac(`lp-bbb-att-v1:${stableKey}`).slice(0, 16),
    moderatorPw: hmac(`lp-bbb-mod-v1:${stableKey}`).slice(0, 16),
  };
}

export const api = onRequest(
  {
    region: 'us-central1',
    secrets: [CANVAS_CLIENT_SECRET, CANVAS_ACCESS_TOKEN, BBB_SECRET],
    cors: true,
  },
  async (req, res) => {
    const path = (req.path || '/').replace(/\/+$/, '') || '/';
    const baseUrl = normalizeCanvasBaseUrl(CANVAS_BASE_URL.value());
    const clientId = CANVAS_CLIENT_ID.value().trim();
    const clientSecret = CANVAS_CLIENT_SECRET.value().trim();
    const serverToken = CANVAS_ACCESS_TOKEN.value().trim();
    const scopes = CANVAS_SCOPES.value().trim();
    const bbbSecret = BBB_SECRET.value().trim();
    const bbbApiUrl = normalizeBbbApiUrl(BBB_URL.value());

    try {
      // 0. Server-verified feedback ingestion (supports both Guest without Google account & Google users, logging authoritative client IP)
      if (req.method === 'POST' && path === '/feedback/submit') {
        const ipAddress = extractClientIp(req.header('x-forwarded-for'), req.ip);
        if (isFeedbackRateLimited(ipAddress)) {
          res.status(429).json({ error: 'Too many feedback submissions from this IP. Please try again shortly.' });
          return;
        }

        const body = req.body ?? {};
        const category = typeof body.category === 'string' ? body.category.trim() : '';
        const rating = Number(body.rating);
        const message = typeof body.message === 'string' ? body.message.trim() : '';
        const appVersion = typeof body.appVersion === 'string' ? body.appVersion.trim().slice(0, 32) : '1.0.0';
        const screen = typeof body.screen === 'string' ? body.screen.trim().slice(0, 64) : '';
        const requestedLabel = typeof body.submitterLabel === 'string' ? body.submitterLabel.trim().slice(0, 80) : '';

        if (!ALLOWED_FEEDBACK_CATEGORIES.has(category)) {
          res.status(400).json({ error: 'Invalid feedback category.' });
          return;
        }
        if (!Number.isInteger(rating) || rating < 1 || rating > 5) {
          res.status(400).json({ error: 'Rating must be an integer between 1 and 5.' });
          return;
        }
        if (message.length < 5 || message.length > 1000) {
          res.status(400).json({ error: 'Message must be between 5 and 1000 characters.' });
          return;
        }

        let userId = 'guest';
        let submissionMode: 'google' | 'guest' = 'guest';
        let submitterLabel = requestedLabel || 'Guest';

        const authHeader = req.header('Authorization') || '';
        if (authHeader.startsWith('Bearer ')) {
          const idToken = authHeader.slice(7).trim();
          if (idToken) {
            try {
              const decoded = await getAuth().verifyIdToken(idToken);
              userId = decoded.uid;
              submissionMode = 'google';
              submitterLabel = (decoded.name || requestedLabel || 'Google User').slice(0, 80);
            } catch {
              res.status(401).json({ error: 'Invalid Google authentication token.' });
              return;
            }
          }
        }

        const docData: Record<string, unknown> = {
          userId,
          submissionMode,
          submitterLabel,
          ipAddress,
          category,
          rating,
          message,
          appVersion: appVersion || '1.0.0',
          createdAt: FieldValue.serverTimestamp(),
        };
        if (screen) {
          docData.screen = screen;
        }

        const ref = await adminDb.collection('feedback').add(docData);
        res.status(201).json({
          ok: true,
          id: ref.id,
          submissionMode,
        });
        return;
      }

      // 1. Non-secret configuration discovery for the Android client
      if (req.method === 'GET' && path === '/canvas/config') {
        const hasOAuth = Boolean(baseUrl && clientId && clientSecret);
        const hasPersonalToken = Boolean(baseUrl && serverToken);
        const canvasDomain = baseUrl ? new URL(baseUrl).hostname : null;
        res.json({
          configured: hasOAuth || hasPersonalToken,
          hasOAuth,
          hasPersonalToken,
          canvasBaseUrl: baseUrl,
          canvasDomain,
          clientId: hasOAuth ? clientId : null,
          scopes: hasOAuth ? scopes : '',
          bbbConfigured: Boolean(bbbSecret && bbbApiUrl),
        });
        return;
      }

      // 2. OAuth authorization_code exchange (keeps CANVAS_CLIENT_SECRET on server)
      if (req.method === 'POST' && path === '/canvas/oauth/exchange') {
        if (!baseUrl || !clientId || !clientSecret) {
          res.status(503).json({ error: 'Canvas OAuth is not configured on backend.' });
          return;
        }
        const { code, redirectUri } = req.body ?? {};
        if (typeof code !== 'string' || !code.trim()) {
          res.status(400).json({ error: 'Missing authorization code.' });
          return;
        }
        const allowedRedirectUris = new Set(['canvaslaunchpad://auth/callback']);
        const publicUrl = PUBLIC_APP_URL.value().trim().replace(/\/+$/, '');
        if (publicUrl.startsWith('https://')) {
          allowedRedirectUris.add(`${publicUrl}/auth/callback`);
        }
        const resolvedRedirectUri =
          typeof redirectUri === 'string' && redirectUri.trim()
            ? redirectUri.trim()
            : 'canvaslaunchpad://auth/callback';
        if (!allowedRedirectUris.has(resolvedRedirectUri)) {
          res.status(400).json({ error: 'Invalid OAuth 2 redirect URI.' });
          return;
        }
        const body = new URLSearchParams({
          grant_type: 'authorization_code',
          client_id: clientId,
          client_secret: clientSecret,
          redirect_uri: resolvedRedirectUri,
          code: code.trim(),
        });
        const upstream = await fetch(`${baseUrl}/login/oauth2/token`, {
          method: 'POST',
          headers: { Accept: 'application/json', 'Content-Type': 'application/x-www-form-urlencoded' },
          body: body.toString(),
        });
        const text = await upstream.text();
        res.status(upstream.status).type('application/json').send(text);
        return;
      }

      // 3. OAuth refresh_token grant (keeps CANVAS_CLIENT_SECRET on server)
      if (req.method === 'POST' && path === '/canvas/oauth/refresh') {
        if (!baseUrl || !clientId || !clientSecret) {
          res.status(503).json({ error: 'Canvas OAuth is not configured on backend.' });
          return;
        }
        const { refreshToken } = req.body ?? {};
        if (typeof refreshToken !== 'string' || !refreshToken.trim()) {
          res.status(400).json({ error: 'Missing refresh token.' });
          return;
        }
        const body = new URLSearchParams({
          grant_type: 'refresh_token',
          client_id: clientId,
          client_secret: clientSecret,
          refresh_token: refreshToken.trim(),
        });
        const upstream = await fetch(`${baseUrl}/login/oauth2/token`, {
          method: 'POST',
          headers: { Accept: 'application/json', 'Content-Type': 'application/x-www-form-urlencoded' },
          body: body.toString(),
        });
        const text = await upstream.text();
        res.status(upstream.status).type('application/json').send(text);
        return;
      }

      // 4. Canvas REST API v1 Proxy (strictly scoped to /api/v1/*)
      if (path.startsWith('/canvas/proxy/api/v1/')) {
        if (!baseUrl) {
          res.status(503).json({ error: 'CANVAS_BASE_URL is not configured on backend.' });
          return;
        }
        const callerAuth = req.header('Authorization') || '';
        const bearerToken = callerAuth.startsWith('Bearer ')
          ? callerAuth.slice(7).trim()
          : serverToken;
        if (!bearerToken) {
          res.status(401).json({ error: 'Missing Canvas authentication token.' });
          return;
        }
        const canvasSubPath = path.slice('/canvas/proxy'.length);
        const queryIdx = req.originalUrl.indexOf('?');
        const queryString = queryIdx >= 0 ? req.originalUrl.slice(queryIdx) : '';
        const targetUrl = `${baseUrl}${canvasSubPath}${queryString}`;

        const init: RequestInit = {
          method: req.method,
          headers: {
            Authorization: `Bearer ${bearerToken}`,
            Accept: 'application/json',
          },
        };
        if (req.method === 'POST' || req.method === 'PUT') {
          const ct = req.header('Content-Type') || 'application/x-www-form-urlencoded';
          (init.headers as Record<string, string>)['Content-Type'] = ct;
          init.body =
            typeof req.body === 'string'
              ? req.body
              : ct.includes('application/x-www-form-urlencoded')
                ? new URLSearchParams(req.body ?? {}).toString()
                : JSON.stringify(req.body ?? {});
        }

        const upstream = await fetch(targetUrl, init);
        const text = await upstream.text();
        res.status(upstream.status).type('application/json').send(text);
        return;
      }

      // 5. BigBlueButton server-side room creation & signed join URL generation
      if (req.method === 'POST' && path === '/bbb/create') {
        if (!bbbSecret || !bbbApiUrl) {
          res.status(503).json({ error: 'BigBlueButton is not configured on backend.' });
          return;
        }
        const { stableKey, title, record = false, guestPolicy = 'ASK_MODERATOR', hostName = 'Instructor' } =
          req.body ?? {};
        const room = deriveBbbRoom(String(stableKey || crypto.randomUUID()), bbbSecret);
        const params = new URLSearchParams({
          name: String(title || 'Live Lesson').slice(0, 120),
          meetingID: room.meetingId,
          attendeePW: room.attendeePw,
          moderatorPW: room.moderatorPw,
          record: record ? 'true' : 'false',
          allowStartStopRecording: 'true',
          autoStartRecording: 'false',
          guestPolicy: String(guestPolicy),
          welcome: `Welcome to ${String(title || 'Live Lesson')}`,
        });
        const query = params.toString().replace(/\+/g, '%20');
        const checksum = bbbChecksum('create', query, bbbSecret);
        const bbbResp = await fetch(`${bbbApiUrl}/create?${query}&checksum=${checksum}`);
        const xml = await bbbResp.text();
        if (!bbbResp.ok || !xml.includes('<returncode>SUCCESS</returncode>')) {
          res.status(502).json({ error: 'BigBlueButton room creation failed.' });
          return;
        }
        const joinParams = new URLSearchParams({
          fullName: String(hostName).slice(0, 80),
          meetingID: room.meetingId,
          password: room.moderatorPw,
          redirect: 'true',
        });
        const joinQuery = joinParams.toString().replace(/\+/g, '%20');
        const joinChecksum = bbbChecksum('join', joinQuery, bbbSecret);
        res.json({
          meetingId: room.meetingId,
          moderatorJoinUrl: `${bbbApiUrl}/join?${joinQuery}&checksum=${joinChecksum}`,
        });
        return;
      }

      if (req.method === 'POST' && path === '/bbb/join') {
        if (!bbbSecret || !bbbApiUrl) {
          res.status(503).json({ error: 'BigBlueButton is not configured on backend.' });
          return;
        }
        const { stableKey, fullName = 'Participant', isModerator = false, isGuest = false } = req.body ?? {};
        if (!stableKey) {
          res.status(400).json({ error: 'Missing meeting stableKey.' });
          return;
        }
        const room = deriveBbbRoom(String(stableKey), bbbSecret);
        const joinParams = new URLSearchParams({
          fullName: String(fullName).trim().slice(0, 80) || 'Participant',
          meetingID: room.meetingId,
          password: isModerator ? room.moderatorPw : room.attendeePw,
          redirect: 'true',
        });
        if (isGuest) joinParams.set('guest', 'true');
        const joinQuery = joinParams.toString().replace(/\+/g, '%20');
        const joinChecksum = bbbChecksum('join', joinQuery, bbbSecret);
        res.json({
          joinUrl: `${bbbApiUrl}/join?${joinQuery}&checksum=${joinChecksum}`,
        });
        return;
      }

      res.status(404).json({ error: 'Not found' });
    } catch (err) {
      console.error('Proxy error:', err);
      res.status(500).json({ error: 'Internal proxy error' });
    }
  }
);

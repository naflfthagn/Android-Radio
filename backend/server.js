'use strict';

const express = require('express');
const api = require('NeteaseCloudMusicApi');

const app = express();
const PORT = Number(process.env.PORT) || 3000;
const HOST = process.env.HOST || '0.0.0.0';

app.use(express.json({ limit: '1mb' }));

// CORS for local testing & mobile clients
app.use((req, res, next) => {
  res.setHeader('Access-Control-Allow-Origin', req.headers.origin || '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET,POST,OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type,X-Netease-Cookie,Authorization');
  res.setHeader('Access-Control-Allow-Credentials', 'true');
  if (req.method === 'OPTIONS') return res.sendStatus(204);
  next();
});

function extractCookie(req) {
  return String(
    req.headers['x-netease-cookie'] ||
    req.query.cookie ||
    (req.body && req.body.cookie) ||
    req.headers.cookie ||
    ''
  ).trim();
}

function normalizeCookie(cookie) {
  if (Array.isArray(cookie)) return cookie.join('; ');
  return String(cookie || '').trim();
}

function handle(fn) {
  return async (req, res) => {
    try {
      const data = await fn(req);
      res.status(200).json(data);
    } catch (err) {
      const status = (err && Number(err.status)) || 500;
      const body = (err && err.body) || { code: status, message: err ? String(err.message || err) : 'Unknown error' };
      console.error(`[API] ${req.method} ${req.path} -> ${status}`, body.message || body.code || '');
      res.status(status >= 100 && status < 600 ? status : 500).json(body);
    }
  };
}

function mapTrack(song) {
  if (!song) return null;
  const artists = song.ar || song.artists || [];
  const album = song.al || song.album || {};
  return {
    id: String(song.id || ''),
    name: String(song.name || ''),
    artist: artists.map((a) => a.name).filter(Boolean).join(' / '),
    album: String(album.name || ''),
    coverUrl: String(album.picUrl || '').replace(/^http:/, 'https:'),
    durationMs: Number(song.dt || song.duration || 0),
  };
}

app.get('/health', (_req, res) => {
  res.json({ ok: true, service: 'mineradio-mobile-backend', time: Date.now() });
});

// ---- Auth: QR Code ----
app.get('/login/qr/key', handle(async () => {
  const result = await api.login_qr_key({ timestamp: Date.now() });
  return result.body;
}));

app.get('/login/qr/create', handle(async (req) => {
  const key = String(req.query.key || '');
  const result = await api.login_qr_create({
    key,
    qrimg: req.query.qrimg !== '0',
    timestamp: Date.now(),
  });
  return result.body;
}));

app.get('/login/qr/check', handle(async (req) => {
  const key = String(req.query.key || '');
  const result = await api.login_qr_check({
    key,
    timestamp: Date.now(),
    noCookie: false,
  });
  const body = Object.assign({}, result.body);
  if (body.cookie) {
    body.cookie = normalizeCookie(body.cookie);
  } else if (result.cookie && result.cookie.length) {
    body.cookie = normalizeCookie(result.cookie);
  }
  return body;
}));

// ---- Auth: Cellphone ----
app.post('/login/cellphone', handle(async (req) => {
  const { phone, password, md5_password, captcha, countrycode } = req.body || {};
  const result = await api.login_cellphone({
    phone: String(phone || '').trim(),
    password: password ? String(password) : undefined,
    md5_password: md5_password ? String(md5_password) : undefined,
    captcha: captcha ? String(captcha) : undefined,
    countrycode: countrycode ? String(countrycode) : '86',
  });
  const body = Object.assign({}, result.body);
  if (body.cookie) {
    body.cookie = normalizeCookie(body.cookie);
  } else if (result.cookie && result.cookie.length) {
    body.cookie = normalizeCookie(result.cookie);
  }
  return body;
}));

// ---- Auth: Email ----
app.post('/login/email', handle(async (req) => {
  const { email, password, md5_password } = req.body || {};
  const result = await api.login({
    email: String(email || '').trim(),
    password: password ? String(password) : undefined,
    md5_password: md5_password ? String(md5_password) : undefined,
  });
  const body = Object.assign({}, result.body);
  if (body.cookie) {
    body.cookie = normalizeCookie(body.cookie);
  } else if (result.cookie && result.cookie.length) {
    body.cookie = normalizeCookie(result.cookie);
  }
  return body;
}));

app.get('/login/status', handle(async (req) => {
  const cookie = extractCookie(req);
  const result = await api.login_status({ cookie, timestamp: Date.now() });
  const profile = result.body && result.body.data && result.body.data.profile;
  return {
    code: 200,
    loggedIn: Boolean(profile && profile.userId),
    profile: profile
      ? {
          userId: String(profile.userId),
          nickname: String(profile.nickname || ''),
          avatarUrl: String(profile.avatarUrl || '').replace(/^http:/, 'https:'),
          vipType: Number(profile.vipType || 0),
        }
      : null,
  };
}));

app.post('/logout', handle(async (req) => {
  const cookie = extractCookie(req);
  const result = await api.logout({ cookie });
  return result.body;
}));

// ---- Library & Discovery ----
app.get('/user/playlists', handle(async (req) => {
  const uid = String(req.query.uid || '');
  const cookie = extractCookie(req);
  const limit = Math.min(200, Math.max(1, Number(req.query.limit) || 60));
  const offset = Math.max(0, Number(req.query.offset) || 0);
  const result = await api.user_playlist({ uid, limit, offset, cookie });
  const list = (result.body && result.body.playlist) || [];
  return {
    code: 200,
    playlists: list.map((p) => ({
      id: String(p.id),
      name: String(p.name || ''),
      coverUrl: String(p.coverImgUrl || '').replace(/^http:/, 'https:'),
      trackCount: Number(p.trackCount || 0),
    })),
  };
}));

app.get('/playlist/tracks', handle(async (req) => {
  const id = String(req.query.id || '');
  const cookie = extractCookie(req);
  const limit = Math.min(200, Math.max(1, Number(req.query.limit) || 60));
  const offset = Math.max(0, Number(req.query.offset) || 0);
  const result = await api.playlist_track_all({ id, limit, offset, cookie });
  const songs = (result.body && result.body.songs) || [];
  return {
    code: 200,
    tracks: songs.map(mapTrack).filter(Boolean),
  };
}));

app.get('/recommend/songs', handle(async (req) => {
  const cookie = extractCookie(req);
  const result = await api.recommend_songs({ cookie });
  const dailySongs = (result.body && result.body.data && result.body.data.dailySongs) || [];
  return {
    code: 200,
    tracks: dailySongs.map(mapTrack).filter(Boolean),
  };
}));

app.get('/search', handle(async (req) => {
  const keywords = String(req.query.keywords || '').trim();
  if (!keywords) return { code: 200, tracks: [] };
  const cookie = extractCookie(req);
  const limit = Math.min(100, Math.max(1, Number(req.query.limit) || 30));
  const offset = Math.max(0, Number(req.query.offset) || 0);
  const result = await api.cloudsearch({ keywords, type: 1, limit, offset, cookie });
  const songs = (result.body && result.body.result && result.body.result.songs) || [];
  return {
    code: 200,
    tracks: songs.map(mapTrack).filter(Boolean),
  };
}));

// ---- Playback & Lyrics ----
app.get('/song/url', handle(async (req) => {
  const id = String(req.query.id || '');
  const level = String(req.query.level || 'standard'); // standard | higher | exhigh | lossless
  const cookie = extractCookie(req);
  const result = await api.song_url_v1({ id, level, cookie });
  const item = (result.body && result.body.data && result.body.data[0]) || {};
  return {
    code: 200,
    id,
    url: item.url ? String(item.url).replace(/^http:/, 'https:') : '',
    br: Number(item.br || 0),
    level: String(item.level || level),
    time: Number(item.time || 0),
  };
}));

app.get('/lyric', handle(async (req) => {
  const id = String(req.query.id || '');
  const cookie = extractCookie(req);
  const result = await api.lyric({ id, cookie });
  const body = result.body || {};
  return {
    code: 200,
    lrc: String((body.lrc && body.lrc.lyric) || ''),
    tlyric: String((body.tlyric && body.tlyric.lyric) || ''),
  };
}));

app.listen(PORT, HOST, () => {
  console.log(`[Mineradio Mobile Backend] listening on http://${HOST}:${PORT}`);
  console.log(`[Tip] Android Emulator uses http://10.0.2.2:${PORT}`);
  console.log(`[Tip] Physical device uses http://<YOUR_PC_LAN_IP>:${PORT}`);
});

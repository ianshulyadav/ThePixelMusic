// PixelMusic relay — runs on the user's own free Cloudflare account.
//
// Two kinds of rooms, both Durable Objects using the WebSocket Hibernation API (a quiet room
// costs nothing while it sleeps):
//
//  * Account  (one per relay) — the owner's own devices (phone, laptop…). Authenticated with
//    OWNER_KEY, which only the owner's devices hold. Keeps the device list (presence) and the
//    last personal playback state, and forwards messages between the devices (device switching).
//
//  * JamRoom  (one per 6–8 char code) — a Jam. Only an owner device may host (OWNER_KEY).
//    Guests need no key: they join by the code from the invite. The relay enforces the roles:
//      host  -> {t:"state", n, p}  stored (latest per name) and broadcast to guests
//      guest -> {t:"ctl",   n, p}  forwarded to the host with the guest's verified uid
//    A guest's uid is derived from a secret only that install knows, so nobody can speak as
//    someone else. Kicked uids are banned for the life of the room.
//
// All payloads `p` are opaque strings (the app's JSON); the relay never parses them.

const VERSION = 1;
const CODE_RE = /^[2-9A-HJ-NP-Z]{6,8}$/;
const MAX_MSG = 96 * 1024;
const MAX_GUESTS = 50;
const ROOM_IDLE_MS = 6 * 60 * 60 * 1000; // delete a Jam 6 h after the host was last connected

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;

    if (path === "/" || path === "/health") {
      return json({ ok: true, app: "pixelmusic-relay", version: VERSION, time: Date.now() });
    }

    if (path === "/account") {
      if (!isOwner(request, env)) return new Response("forbidden", { status: 403 });
      if (!isWebSocket(request)) return new Response("expected websocket", { status: 426 });
      const stub = env.ACCOUNT.get(env.ACCOUNT.idFromName("owner"));
      return stub.fetch(request);
    }

    const m = path.match(/^\/jam\/([^/]+)$/);
    if (m) {
      const code = m[1].toUpperCase();
      if (!CODE_RE.test(code)) return new Response("bad code", { status: 400 });
      if (!isWebSocket(request)) return new Response("expected websocket", { status: 426 });
      const role = url.searchParams.get("role") === "host" ? "host" : "guest";
      if (role === "host" && !isOwner(request, env)) return new Response("forbidden", { status: 403 });
      const stub = env.ROOMS.get(env.ROOMS.idFromName(code));
      // Pass the verified role on; the room never trusts the query string for it.
      const headers = new Headers(request.headers);
      headers.set("x-pm-role", role);
      headers.delete("authorization");
      return stub.fetch(new Request(request.url, { headers }));
    }

    return new Response("not found", { status: 404 });
  },
};

function isWebSocket(request) {
  return (request.headers.get("upgrade") || "").toLowerCase() === "websocket";
}

function isOwner(request, env) {
  const auth = request.headers.get("authorization") || "";
  const key = auth.startsWith("Bearer ") ? auth.slice(7) : "";
  return !!env.OWNER_KEY && key.length > 0 && timingSafeEqual(key, env.OWNER_KEY);
}

function timingSafeEqual(a, b) {
  if (a.length !== b.length) return false;
  let r = 0;
  for (let i = 0; i < a.length; i++) r |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return r === 0;
}

function json(obj, status = 200) {
  return new Response(JSON.stringify(obj), { status, headers: { "content-type": "application/json" } });
}

async function sha256Hex(text) {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function send(ws, obj) {
  try {
    ws.send(JSON.stringify(obj));
  } catch (_) {
    // socket already closing
  }
}

function parse(message) {
  if (typeof message !== "string" || message.length > MAX_MSG) return null;
  try {
    const m = JSON.parse(message);
    return m && typeof m === "object" ? m : null;
  } catch (_) {
    return null;
  }
}

// ------------------------------------------------------------------------------------------------
// Jam room
// ------------------------------------------------------------------------------------------------

export class JamRoom {
  constructor(ctx, env) {
    this.ctx = ctx;
    this.env = env;
  }

  async fetch(request) {
    const url = new URL(request.url);
    const role = request.headers.get("x-pm-role") === "host" ? "host" : "guest";
    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);

    if (role === "host") {
      // A new host connection replaces the old one (reconnect, or the owner's other device).
      for (const old of this.ctx.getWebSockets("host")) {
        try { old.close(4001, "replaced"); } catch (_) {}
      }
      await this.ctx.storage.put("live", true);
      await this.ctx.storage.put("hostSeen", Date.now());
      await this.ctx.storage.setAlarm(Date.now() + ROOM_IDLE_MS);
      this.ctx.acceptWebSocket(server, ["host"]);
      server.serializeAttachment({ role: "host", uid: "host" });
      send(server, { t: "hello", role: "host", now: Date.now(), v: VERSION });
      for (const g of this.ctx.getWebSockets("guest")) send(g, { t: "host", online: true });
      return new Response(null, { status: 101, webSocket: client });
    }

    // Guest
    const clientSecret = url.searchParams.get("cid") || "";
    const name = (url.searchParams.get("name") || "Guest").slice(0, 60);
    this.ctx.acceptWebSocket(server, ["guest"]);
    if (clientSecret.length < 16 || clientSecret.length > 128) {
      server.close(4400, "bad client id");
      return new Response(null, { status: 101, webSocket: client });
    }
    if (!(await this.ctx.storage.get("live"))) {
      server.close(4404, "no such jam");
      return new Response(null, { status: 101, webSocket: client });
    }
    const uid = "g-" + (await sha256Hex("pm-guest:" + clientSecret)).slice(0, 24);
    const banned = (await this.ctx.storage.get("banned")) || {};
    if (banned[uid]) {
      server.close(4403, "removed by host");
      return new Response(null, { status: 101, webSocket: client });
    }
    if (this.ctx.getWebSockets("guest").length > MAX_GUESTS) {
      server.close(4429, "jam is full");
      return new Response(null, { status: 101, webSocket: client });
    }
    server.serializeAttachment({ role: "guest", uid, name });

    const hostOnline = this.ctx.getWebSockets("host").length > 0;
    send(server, { t: "hello", role: "guest", uid, now: Date.now(), hostOnline, v: VERSION });
    // Catch the guest up with the host's latest state.
    const states = await this.ctx.storage.list({ prefix: "s:" });
    for (const [key, value] of states) send(server, { t: "state", n: key.slice(2), p: value });
    return new Response(null, { status: 101, webSocket: client });
  }

  async webSocketMessage(ws, message) {
    const meta = ws.deserializeAttachment() || {};
    const m = parse(message);
    if (!m) return;

    if (m.t === "time") {
      send(ws, { t: "time", c: m.c, s: Date.now() });
      return;
    }

    if (meta.role === "host") {
      if (m.t !== "state" || typeof m.n !== "string" || typeof m.p !== "string") return;
      const n = m.n.toLowerCase().replace(/[^a-z]/g, "").slice(0, 16);
      if (!n) return;
      await this.ctx.storage.put("hostSeen", Date.now());

      if (n === "kick") {
        let target = "";
        try { target = JSON.parse(m.p).userId || ""; } catch (_) {}
        if (target) {
          const banned = (await this.ctx.storage.get("banned")) || {};
          banned[target] = true;
          await this.ctx.storage.put("banned", banned);
          for (const g of this.ctx.getWebSockets("guest")) {
            const a = g.deserializeAttachment() || {};
            if (a.uid === target) {
              send(g, { t: "state", n, p: m.p });
              try { g.close(4403, "removed by host"); } catch (_) {}
            }
          }
        }
        return;
      }

      if (n === "end") {
        for (const g of this.ctx.getWebSockets("guest")) {
          send(g, { t: "state", n, p: m.p });
          try { g.close(4000, "jam ended"); } catch (_) {}
        }
        await this.ctx.storage.deleteAll();
        try { ws.close(4000, "jam ended"); } catch (_) {}
        return;
      }

      await this.ctx.storage.put("s:" + n, m.p);
      const out = JSON.stringify({ t: "state", n, p: m.p });
      for (const g of this.ctx.getWebSockets("guest")) {
        try { g.send(out); } catch (_) {}
      }
      return;
    }

    // Guest -> host
    if (m.t !== "ctl" || typeof m.n !== "string" || typeof m.p !== "string") return;
    const n = m.n.toLowerCase().replace(/[^a-z]/g, "").slice(0, 16);
    if (!n) return;
    const hosts = this.ctx.getWebSockets("host");
    if (hosts.length === 0) {
      send(ws, { t: "host", online: false });
      return;
    }
    const out = JSON.stringify({ t: "ctl", n, p: m.p, uid: meta.uid });
    for (const h of hosts) {
      try { h.send(out); } catch (_) {}
    }
  }

  async webSocketClose(ws, code, reason) {
    const meta = ws.deserializeAttachment() || {};
    try { ws.close(code, reason); } catch (_) {}
    if (meta.role === "host") {
      if (this.ctx.getWebSockets("host").filter((s) => s !== ws).length === 0) {
        for (const g of this.ctx.getWebSockets("guest")) send(g, { t: "host", online: false });
      }
    } else if (meta.uid) {
      // Tell the host right away instead of waiting for the ping timeout.
      const out = JSON.stringify({ t: "ctl", n: "leave", p: JSON.stringify({ userId: meta.uid }), uid: meta.uid });
      for (const h of this.ctx.getWebSockets("host")) {
        try { h.send(out); } catch (_) {}
      }
    }
  }

  async webSocketError(ws) {
    await this.webSocketClose(ws, 1011, "error");
  }

  async alarm() {
    const seen = (await this.ctx.storage.get("hostSeen")) || 0;
    if (this.ctx.getWebSockets("host").length === 0 && Date.now() - seen >= ROOM_IDLE_MS - 1000) {
      for (const ws of this.ctx.getWebSockets()) {
        try { ws.close(4000, "jam ended"); } catch (_) {}
      }
      await this.ctx.storage.deleteAll();
    } else {
      await this.ctx.storage.setAlarm(Date.now() + ROOM_IDLE_MS);
    }
  }
}

// ------------------------------------------------------------------------------------------------
// Account: the owner's devices
// ------------------------------------------------------------------------------------------------

export class Account {
  constructor(ctx, env) {
    this.ctx = ctx;
    this.env = env;
  }

  async fetch(request) {
    const url = new URL(request.url);
    const deviceId = (url.searchParams.get("device") || "").slice(0, 64);
    const name = (url.searchParams.get("name") || "Device").slice(0, 60);
    const platform = (url.searchParams.get("platform") || "android").slice(0, 16);
    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    this.ctx.acceptWebSocket(server, ["device"]);
    if (!/^[A-Za-z0-9_-]{8,64}$/.test(deviceId)) {
      server.close(4400, "bad device id");
      return new Response(null, { status: 101, webSocket: client });
    }
    // One socket per device: a reconnect replaces the old one.
    for (const old of this.ctx.getWebSockets("device")) {
      const a = old.deserializeAttachment() || {};
      if (a.deviceId === deviceId && old !== server) {
        try { old.close(4001, "replaced"); } catch (_) {}
      }
    }
    server.serializeAttachment({ deviceId, name, platform });
    const devices = (await this.ctx.storage.get("devices")) || {};
    devices[deviceId] = { name, platform, lastSeen: Date.now() };
    await this.ctx.storage.put("devices", devices);

    send(server, { t: "hello", now: Date.now(), v: VERSION });
    const playback = await this.ctx.storage.get("playback");
    if (playback) send(server, { t: "playback", p: playback });
    await this.broadcastDevices();
    return new Response(null, { status: 101, webSocket: client });
  }

  async broadcastDevices() {
    const devices = (await this.ctx.storage.get("devices")) || {};
    const online = new Set(this.ctx.getWebSockets("device").map((s) => (s.deserializeAttachment() || {}).deviceId));
    const list = Object.entries(devices).map(([id, d]) => ({ id, ...d, online: online.has(id) }));
    const out = JSON.stringify({ t: "devices", list });
    for (const s of this.ctx.getWebSockets("device")) {
      try { s.send(out); } catch (_) {}
    }
  }

  async webSocketMessage(ws, message) {
    const me = ws.deserializeAttachment() || {};
    const m = parse(message);
    if (!m) return;
    switch (m.t) {
      case "time":
        send(ws, { t: "time", c: m.c, s: Date.now() });
        return;
      case "playback":
        // The active device's playback snapshot; kept so a device that comes online can resume it.
        if (typeof m.p !== "string") return;
        await this.ctx.storage.put("playback", m.p);
        this.relay(ws, { t: "playback", p: m.p, from: me.deviceId });
        return;
      case "msg":
        // Device-to-device command (e.g. "play here", "pause"); `to` empty = all other devices.
        if (typeof m.p !== "string") return;
        this.relay(ws, { t: "msg", p: m.p, from: me.deviceId }, typeof m.to === "string" ? m.to : "");
        return;
      case "forget": {
        // Remove a device from the list (it can come back by connecting with the key again).
        if (typeof m.id !== "string") return;
        const devices = (await this.ctx.storage.get("devices")) || {};
        delete devices[m.id];
        await this.ctx.storage.put("devices", devices);
        await this.broadcastDevices();
        return;
      }
    }
  }

  relay(from, obj, to = "") {
    const out = JSON.stringify(obj);
    for (const s of this.ctx.getWebSockets("device")) {
      if (s === from) continue;
      const a = s.deserializeAttachment() || {};
      if (to && a.deviceId !== to) continue;
      try { s.send(out); } catch (_) {}
    }
  }

  async webSocketClose(ws, code, reason) {
    const me = ws.deserializeAttachment() || {};
    try { ws.close(code, reason); } catch (_) {}
    if (me.deviceId) {
      const devices = (await this.ctx.storage.get("devices")) || {};
      if (devices[me.deviceId]) {
        devices[me.deviceId].lastSeen = Date.now();
        await this.ctx.storage.put("devices", devices);
      }
    }
    await this.broadcastDevices();
  }

  async webSocketError(ws) {
    await this.webSocketClose(ws, 1011, "error");
  }
}

/* PhoneBrowser Built-In WebExtension Background Script
 * - Race-free startup: polls sendNativeMessage("GET_CONFIG") + keeps connectNative() port alive
 * - Enforces HTTP User-Agent, Accept-Language, DNT, and Sec-CH-UA* Client Hints headers
 * - Blocks local/LAN port scanning attempts at the network layer
 * - Dynamically registers synchronous document_start MAIN-world fingerprint hooks (+ CSP fallback)
 * - Provides real Cookie export/import directly against the isolated Gecko profile store
 */
(function () {
  "use strict";

  const NATIVE_APP = "phonebrowser";
  let currentPayload = null;
  let lastAppliedConfigJson = "";
  let applyQueue = Promise.resolve();
  let pageHookTemplate = "";
  let registeredScript = null;
  let nativePort = null;
  let bootstrapTimer = null;
  let resolveConfigReady = null;
  const configReadyPromise = new Promise((resolve) => {
    resolveConfigReady = resolve;
  });

  function waitForPayload(maxMs) {
    if (currentPayload && currentPayload.fingerprint) {
      return Promise.resolve(currentPayload);
    }
    return new Promise((resolve) => {
      let done = false;
      const timer = setTimeout(() => {
        if (!done) {
          done = true;
          resolve(currentPayload);
        }
      }, maxMs);
      configReadyPromise.then(() => {
        if (!done) {
          done = true;
          clearTimeout(timer);
          resolve(currentPayload);
        }
      });
    });
  }

  async function loadTemplate() {
    if (pageHookTemplate) return pageHookTemplate;
    try {
      const url = browser.runtime.getURL("page_hook_template.js");
      const resp = await fetch(url);
      pageHookTemplate = await resp.text();
    } catch (e) {
      console.error("[PB-EXT] Failed to load page_hook_template.js", e);
      pageHookTemplate = "";
    }
    return pageHookTemplate;
  }

  function isLocalOrLanHost(hostname) {
    if (!hostname) return false;
    const h = hostname.toLowerCase().replace(/^\[|\]$/g, "");
    if (h === "localhost" || h.endsWith(".localhost") || h === "::1" || h === "0.0.0.0") {
      return true;
    }
    const m = /^(\d+)\.(\d+)\.(\d+)\.(\d+)$/.exec(h);
    if (!m) return false;
    const a = Number(m[1]);
    const b = Number(m[2]);
    return (
      a === 127 ||
      a === 10 ||
      a === 0 ||
      (a === 169 && b === 254) ||
      (a === 172 && b >= 16 && b <= 31) ||
      (a === 192 && b === 168)
    );
  }

  const CHALLENGE_EXCLUDE_MATCHES = [
    "*://challenges.cloudflare.com/*",
    "*://*.challenges.cloudflare.com/*",
    "*://hcaptcha.com/*",
    "*://*.hcaptcha.com/*",
    "*://newassets.hcaptcha.com/*",
    "*://www.recaptcha.net/*",
    "*://recaptcha.net/*"
  ];

  function buildAcceptLanguageHeader(langs, isFirefoxUa) {
    if (!Array.isArray(langs) || langs.length === 0) {
      return isFirefoxUa ? "en-US,en;q=0.5" : "en-US,en;q=0.9";
    }
    const n = langs.length;
    return langs
      .map((lang, idx) => {
        if (idx === 0) return lang;
        const q = isFirefoxUa
          ? Math.max(0.1, Math.round((10 * (n - idx)) / n) / 10).toFixed(1)
          : Math.max(0.1, 1.0 - idx * 0.1).toFixed(1);
        return `${lang};q=${q}`;
      })
      .join(",");
  }

  function parsePortWhiteList(raw) {
    if (!raw || typeof raw !== "string") return new Set();
    const set = new Set();
    raw.split(/[,;\s]+/).forEach((part) => {
      const p = parseInt(part.trim(), 10);
      if (!isNaN(p) && p >= 1 && p <= 65535) set.add(p);
    });
    return set;
  }

  // 1. Port Scan Protection + Media/Image Blocking Preferences (awaits payload if first request races startup!)
  function evaluateBeforeRequest(details, payload) {
    if (!payload || !payload.fingerprint) {
      return {};
    }
    const fp = payload.fingerprint;
    const prefs = payload.preferences || {};

    if (fp.portScanProtection) {
      try {
        const u = new URL(details.url);
        if (isLocalOrLanHost(u.hostname)) {
          const port = u.port ? parseInt(u.port, 10) : (u.protocol === "https:" ? 443 : 80);
          const allowSet = parsePortWhiteList(fp.portScanWhiteList);
          if (!allowSet.has(port)) {
            return { cancel: true };
          }
        }
      } catch (_) {}
    }

    if (prefs.forbidVideo && details.type === "media") {
      return { cancel: true };
    }
    if (prefs.imageBlockMode === "BLOCK_ALL" && details.type === "image") {
      return { cancel: true };
    }

    return {};
  }

  browser.webRequest.onBeforeRequest.addListener(
    function (details) {
      if (currentPayload && currentPayload.fingerprint) {
        return evaluateBeforeRequest(details, currentPayload);
      }
      return waitForPayload(4000).then((p) => evaluateBeforeRequest(details, p));
    },
    { urls: ["<all_urls>"] },
    ["blocking"]
  );

  // 1b. Image Size Threshold Blocking (when imageBlockMode === "BY_SIZE")
  if (browser.webRequest && browser.webRequest.onHeadersReceived) {
    browser.webRequest.onHeadersReceived.addListener(
      function (details) {
        if (!currentPayload || !currentPayload.preferences) return {};
        const prefs = currentPayload.preferences;
        if (prefs.imageBlockMode !== "BY_SIZE") return {};
        const maxBytes = Math.max(1, Number(prefs.imageBlockThresholdKb || 200)) * 1024;
        const headers = details.responseHeaders || [];
        for (const h of headers) {
          if (h.name && h.name.toLowerCase() === "content-length") {
            const len = parseInt(String(h.value || ""), 10);
            if (!isNaN(len) && len > maxBytes) {
              return { cancel: true };
            }
          }
        }
        return {};
      },
      { urls: ["<all_urls>"], types: ["image"] },
      ["blocking", "responseHeaders"]
    );
  }

  // 2. HTTP Header Alignment (UA + Accept-Language + DNT + Chrome Sec-CH-UA Client Hints)
  function evaluateBeforeSendHeaders(details, payload) {
    if (!payload || !payload.fingerprint) return {};
    const fp = payload.fingerprint;
    const headers = details.requestHeaders || [];

    const setHeader = (name, value) => {
      const lower = name.toLowerCase();
      const existing = headers.find((h) => h.name.toLowerCase() === lower);
      if (existing) {
        existing.value = value;
      } else {
        headers.push({ name, value });
      }
    };
    const removeHeader = (name) => {
      const lower = name.toLowerCase();
      for (let i = headers.length - 1; i >= 0; i--) {
        if (headers[i].name.toLowerCase() === lower) {
          headers.splice(i, 1);
        }
      }
    };

    const isFirefoxUa = typeof fp.userAgent === "string" && fp.userAgent.indexOf("Firefox/") >= 0;

    if (fp.userAgent) {
      setHeader("User-Agent", fp.userAgent);
    }
    if (payload.effectiveLanguages && payload.effectiveLanguages.length > 0) {
      setHeader("Accept-Language", buildAcceptLanguageHeader(payload.effectiveLanguages, isFirefoxUa));
    }
    if (fp.doNotTrack) {
      setHeader("DNT", "1");
    } else {
      removeHeader("DNT");
    }

    if (fp.clientHintsEnabled && fp.chUaBrands) {
      setHeader("Sec-CH-UA", fp.chUaBrands);
      setHeader("Sec-CH-UA-Mobile", fp.chUaMobile ? "?1" : "?0");
      setHeader("Sec-CH-UA-Platform", `"${fp.chUaPlatform || "Android"}"`);
      if (fp.chUaPlatformVersion) {
        setHeader("Sec-CH-UA-Platform-Version", `"${fp.chUaPlatformVersion}"`);
      }
      if (fp.chUaModel) {
        setHeader("Sec-CH-UA-Model", `"${fp.chUaModel}"`);
      }
    } else {
      removeHeader("Sec-CH-UA");
      removeHeader("Sec-CH-UA-Mobile");
      removeHeader("Sec-CH-UA-Platform");
      removeHeader("Sec-CH-UA-Platform-Version");
      removeHeader("Sec-CH-UA-Model");
    }

    return { requestHeaders: headers };
  }

  browser.webRequest.onBeforeSendHeaders.addListener(
    function (details) {
      if (currentPayload && currentPayload.fingerprint) {
        return evaluateBeforeSendHeaders(details, currentPayload);
      }
      return waitForPayload(4000).then((p) => evaluateBeforeSendHeaders(details, p));
    },
    { urls: ["<all_urls>"] },
    ["blocking", "requestHeaders"]
  );

  // 3. Dynamically register synchronous document_start content script with baked-in config (serialized & deduplicated)
  function applyPayload(payload) {
    applyQueue = applyQueue.then(() => applyPayloadInternal(payload)).catch((e) => {
      console.error("[PB-EXT] applyPayload error", e);
    });
    return applyQueue;
  }

  async function notifyConfigApplied(payload) {
    const msg = {
      type: "CONFIG_APPLIED",
      profileId: payload.profileId,
      effectivePublicIp: payload.effectivePublicIp
    };
    sendToNative(msg);
    try {
      await browser.runtime.sendNativeMessage(NATIVE_APP, msg);
    } catch (_) {}
  }

  async function applyPayloadInternal(payload) {
    currentPayload = payload;
    const fp = payload.fingerprint || {};
    const isFirefoxUa = typeof fp.userAgent === "string" && fp.userAgent.indexOf("Firefox/") >= 0;
    const zeroJsHookMode = fp.zeroJsHookMode === true;
    const serializedConfig = JSON.stringify(payload);
    if (serializedConfig === lastAppliedConfigJson && (zeroJsHookMode || registeredScript)) {
      return;
    }

    if (zeroJsHookMode) {
      if (registeredScript) {
        try {
          await registeredScript.unregister();
        } catch (_) {}
        registeredScript = null;
      }
      lastAppliedConfigJson = serializedConfig;
      if (resolveConfigReady) {
        resolveConfigReady(true);
        resolveConfigReady = null;
      }
      console.log(
        "[PB-EXT] Zero-JS-Hook Pure Mode active (no content script registered) for",
        payload.profileName,
        "firefoxUa=",
        isFirefoxUa,
        "TZ=",
        payload.effectiveTimezone,
        "IP=",
        payload.effectivePublicIp
      );
      await notifyConfigApplied(payload);
      return;
    }

    const template = await loadTemplate();
    if (!template) {
      console.error("[PB-EXT] Empty page hook template");
      return;
    }

    if (registeredScript) {
      try {
        await registeredScript.unregister();
      } catch (_) {}
      registeredScript = null;
    }

    lastAppliedConfigJson = serializedConfig;
    // Uses JSON.stringify(template) to avoid any template literal escaping pitfalls
    const serializedTemplate = JSON.stringify(template);
    const ephemeralMarker = "m" + Math.random().toString(36).slice(2, 10);
    let handshakeToken = "";
    try {
      const rndBytes = new Uint8Array(16);
      crypto.getRandomValues(rndBytes);
      handshakeToken = Array.from(rndBytes, (b) => b.toString(16).padStart(2, "0")).join("");
    } catch (_) {
      handshakeToken =
        Math.random().toString(36).slice(2) +
        Math.random().toString(36).slice(2) +
        Date.now().toString(36);
    }
    const serializedHandshake = JSON.stringify(handshakeToken);
    const wrapperCode = `
(function() {
  "use strict";
  if (window.__pbContentInjected__) return;
  window.__pbContentInjected__ = true;
  const CFG = ${serializedConfig};
  const FN_SRC = ${serializedTemplate};
  const HANDSHAKE = ${serializedHandshake};
  const INVOKE = "(" + FN_SRC + ")(" + JSON.stringify(CFG) + "," + JSON.stringify(HANDSHAKE) + ");";

  // Stage 1: Synchronous inline <script> injection (zero static DOM attributes or page globals!)
  let injected = false;
  try {
    const s = document.createElement("script");
    s.textContent = "if(document.currentScript)document.currentScript.setAttribute('data-${ephemeralMarker}','1');" + INVOKE;
    const parent = document.head || document.documentElement;
    if (parent) {
      parent.prepend(s);
      injected = s.getAttribute("data-${ephemeralMarker}") === "1";
      s.remove();
    }
  } catch (_) {}

  // Stage 2: CSP fallback using Gecko's wrappedJSObject.eval; if blocked by strict CSP, fail silently
  // so Gecko's native C++ engine prefs handle identity cleanly without own-property pollution
  if (!injected) {
    try {
      const w = window.wrappedJSObject;
      if (w) {
        w.eval(INVOKE);
        injected = true;
      }
    } catch (_) {}
  }
})();
`;

    try {
      registeredScript = await browser.contentScripts.register({
        matches: ["<all_urls>"],
        excludeMatches: CHALLENGE_EXCLUDE_MATCHES,
        allFrames: true,
        // Keep false so about:blank / srcdoc iframes are patched synchronously ONCE by the parent realm's
        // patchSubtreeIframes (shared hookedRealms WeakSet) instead of double-perturbing Canvas!
        matchAboutBlank: false,
        runAt: "document_start",
        js: [{ code: wrapperCode }]
      });
      if (resolveConfigReady) {
        resolveConfigReady(true);
        resolveConfigReady = null;
      }
      console.log("[PB-EXT] Registered document_start fingerprint script for", payload.profileName, "TZ=", payload.effectiveTimezone, "IP=", payload.effectivePublicIp);
    } catch (e) {
      console.error("[PB-EXT] contentScripts.register error", e);
    }

    await notifyConfigApplied(payload);
  }

  async function handleExportCookies(requestId, silent) {
    try {
      const list = await browser.cookies.getAll({});
      const normalized = list.map((c) => ({
        domain: c.domain,
        name: c.name,
        value: c.value,
        path: c.path || "/",
        secure: !!c.secure,
        httpOnly: !!c.httpOnly,
        sameSite: c.sameSite || "no_restriction",
        expirationDate: c.expirationDate || null
      }));
      sendToNative({
        type: "COOKIES_EXPORTED",
        requestId,
        silent: !!silent,
        ok: true,
        count: normalized.length,
        cookiesJson: JSON.stringify(normalized, null, 2)
      });
    } catch (e) {
      sendToNative({
        type: "COOKIES_EXPORTED",
        requestId,
        silent: !!silent,
        ok: false,
        error: String(e)
      });
    }
  }

  function normalizeSameSite(raw) {
    const s = String(raw || "").toLowerCase();
    if (s === "lax" || s === "strict" || s === "no_restriction") return s;
    if (s === "none") return "no_restriction";
    return null;
  }

  async function handleImportCookies(requestId, rawJson, silent) {
    try {
      const items = JSON.parse(rawJson);
      if (!Array.isArray(items)) throw new Error("Cookie JSON 必须是数组格式");
      let imported = 0;
      for (const c of items) {
        if (!c || !c.domain || !c.name) continue;
        const cleanDomain = String(c.domain).replace(/^\./, "");
        const scheme = c.secure ? "https" : "http";
        const path = c.path || "/";
        const cookieObj = {
          url: `${scheme}://${cleanDomain}${path}`,
          name: String(c.name),
          value: String(c.value ?? ""),
          path,
          secure: !!c.secure,
          httpOnly: !!c.httpOnly
        };
        if (String(c.domain).startsWith(".")) {
          cookieObj.domain = c.domain;
        }
        const ss = normalizeSameSite(c.sameSite);
        if (ss && (ss !== "no_restriction" || cookieObj.secure)) {
          cookieObj.sameSite = ss;
        }
        if (c.expirationDate && Number(c.expirationDate) > 0) {
          cookieObj.expirationDate = Number(c.expirationDate);
        }
        try {
          await browser.cookies.set(cookieObj);
          imported++;
        } catch (_) {
          if (cookieObj.sameSite) {
            try {
              delete cookieObj.sameSite;
              await browser.cookies.set(cookieObj);
              imported++;
            } catch (_) {}
          }
        }
      }
      sendToNative({
        type: "COOKIES_IMPORTED",
        requestId,
        silent: !!silent,
        ok: true,
        count: imported
      });
    } catch (e) {
      sendToNative({
        type: "COOKIES_IMPORTED",
        requestId,
        silent: !!silent,
        ok: false,
        error: String(e)
      });
    }
  }

  async function handleGetCookieSummary(requestId) {
    try {
      const list = await browser.cookies.getAll({});
      const summary = list.map((c) => ({
        domain: c.domain || "",
        name: c.name || "",
        expirationDate: c.expirationDate || 0,
        hasValue: Boolean(c.value && String(c.value).length > 0)
      }));
      sendToNative({
        type: "COOKIE_SUMMARY",
        requestId,
        ok: true,
        cookies: summary
      });
    } catch (e) {
      sendToNative({
        type: "COOKIE_SUMMARY",
        requestId,
        ok: false,
        error: String(e)
      });
    }
  }

  async function fetchWithTimeout(url, timeoutMs) {
    const controller = typeof AbortController === "function" ? new AbortController() : null;
    const timer = controller ? setTimeout(() => controller.abort(), timeoutMs) : null;
    try {
      const opts = {
        method: "GET",
        credentials: "omit",
        redirect: "follow",
        cache: "force-cache"
      };
      if (controller) opts.signal = controller.signal;
      return await fetch(url, opts);
    } finally {
      if (timer) clearTimeout(timer);
    }
  }

  function rasterizeBlobToPngDataUrl(blob, minDimension) {
    return new Promise((resolve) => {
      if (!blob || blob.size < 16 || blob.size > 512 * 1024) {
        resolve(null);
        return;
      }
      let objUrl = "";
      let finished = false;
      const done = (val) => {
        if (finished) return;
        finished = true;
        if (objUrl) {
          try { URL.revokeObjectURL(objUrl); } catch (_) {}
        }
        resolve(val);
      };
      const timer = setTimeout(() => done(null), 3500);
      try {
        objUrl = URL.createObjectURL(blob);
        const img = new Image();
        img.onload = () => {
          clearTimeout(timer);
          try {
            const nw = img.naturalWidth || img.width || 0;
            const nh = img.naturalHeight || img.height || 0;
            if (nw < minDimension || nh < minDimension) {
              done(null);
              return;
            }
            const size = 64;
            const canvas = document.createElement("canvas");
            canvas.width = size;
            canvas.height = size;
            const ctx = canvas.getContext("2d");
            if (!ctx) {
              done(null);
              return;
            }
            ctx.clearRect(0, 0, size, size);
            const scale = Math.min(size / nw, size / nh);
            const dw = Math.max(1, Math.round(nw * scale));
            const dh = Math.max(1, Math.round(nh * scale));
            const dx = Math.floor((size - dw) / 2);
            const dy = Math.floor((size - dh) / 2);
            ctx.drawImage(img, dx, dy, dw, dh);
            const dataUrl = canvas.toDataURL("image/png");
            done(dataUrl && dataUrl.startsWith("data:image/png;base64,") ? dataUrl : null);
          } catch (_) {
            done(null);
          }
        };
        img.onerror = () => {
          clearTimeout(timer);
          done(null);
        };
        img.src = objUrl;
      } catch (_) {
        clearTimeout(timer);
        done(null);
      }
    });
  }

  async function tryFetchAndRasterizeIcon(iconUrl, minDimension) {
    try {
      const parsed = new URL(iconUrl);
      if ((parsed.protocol !== "http:" && parsed.protocol !== "https:") || isLocalOrLanHost(parsed.hostname)) {
        return null;
      }
      const resp = await fetchWithTimeout(parsed.href, 5500);
      if (!resp || !resp.ok) return null;
      const contentType = (resp.headers.get("content-type") || "").toLowerCase();
      if (contentType.includes("text/html") || contentType.includes("application/json") || contentType.includes("text/plain")) {
        return null;
      }
      const contentLen = parseInt(resp.headers.get("content-length") || "0", 10);
      if (!isNaN(contentLen) && contentLen > 512 * 1024) return null;
      const blob = await resp.blob();
      return await rasterizeBlobToPngDataUrl(blob, minDimension);
    } catch (_) {
      return null;
    }
  }

  function extractIconCandidatesFromHtml(htmlText, baseUrl) {
    const slice = String(htmlText || "").slice(0, 65536);
    const linkRegex = /<link\b[^>]*>/gi;
    const found = [];
    let match;
    while ((match = linkRegex.exec(slice)) !== null) {
      const tag = match[0];
      const relMatch = /\brel\s*=\s*["']([^"']+)["']/i.exec(tag);
      const hrefMatch = /\bhref\s*=\s*["']([^"']+)["']/i.exec(tag);
      if (!relMatch || !hrefMatch) continue;
      const rel = relMatch[1].toLowerCase();
      if (!rel.includes("icon")) continue;
      const rawHref = hrefMatch[1].replace(/&amp;/g, "&").trim();
      if (!rawHref || rawHref.startsWith("data:")) continue;
      try {
        const resolved = new URL(rawHref, baseUrl).href;
        let priority = 1;
        if (rel.includes("apple-touch-icon")) priority = 3;
        else if (rawHref.toLowerCase().includes(".png") || rawHref.toLowerCase().includes(".svg")) priority = 2;
        found.push({ url: resolved, priority });
      } catch (_) {}
    }
    found.sort((a, b) => b.priority - a.priority);
    const dedup = [];
    const seen = new Set();
    for (const item of found) {
      if (!seen.has(item.url)) {
        seen.add(item.url);
        dedup.push(item.url);
      }
    }
    return dedup.slice(0, 3);
  }

  async function handleFetchFavicon(requestId, host, rawUrl) {
    try {
      const target = new URL(rawUrl);
      if ((target.protocol !== "http:" && target.protocol !== "https:") || isLocalOrLanHost(target.hostname)) {
        sendToNative({ type: "FAVICON_FETCHED", requestId, host, url: rawUrl, ok: false });
        return;
      }
      const origin = target.origin;

      // 1. High-resolution apple-touch-icon.png (fast single request via profile's Gecko SOCKS5 proxy)
      let dataUrl = await tryFetchAndRasterizeIcon(`${origin}/apple-touch-icon.png`, 24);

      // 2. Standard /favicon.ico (Gecko natively decodes multi-size ICO/PNG/SVG)
      if (!dataUrl) {
        dataUrl = await tryFetchAndRasterizeIcon(`${origin}/favicon.ico`, 12);
      }

      // 3. Fallback: inspect page <link rel="...icon..."> declarations
      if (!dataUrl) {
        try {
          const pageResp = await fetchWithTimeout(target.href, 6000);
          if (pageResp && pageResp.ok) {
            const ct = (pageResp.headers.get("content-type") || "").toLowerCase();
            if (ct.includes("text/html") || ct.includes("xhtml")) {
              const html = await pageResp.text();
              const candidates = extractIconCandidatesFromHtml(html, pageResp.url || target.href);
              for (const cand of candidates) {
                dataUrl = await tryFetchAndRasterizeIcon(cand, 12);
                if (dataUrl) break;
              }
            }
          }
        } catch (_) {}
      }

      if (dataUrl) {
        sendToNative({
          type: "FAVICON_FETCHED",
          requestId,
          host,
          url: rawUrl,
          ok: true,
          dataUrl
        });
      } else {
        sendToNative({ type: "FAVICON_FETCHED", requestId, host, url: rawUrl, ok: false });
      }
    } catch (e) {
      sendToNative({
        type: "FAVICON_FETCHED",
        requestId,
        host,
        url: rawUrl,
        ok: false,
        error: String(e)
      });
    }
  }

  function sendToNative(msg) {
    try {
      if (nativePort) {
        nativePort.postMessage(msg);
      }
    } catch (e) {
      console.error("[PB-EXT] postMessage failed", e);
    }
  }

  function connectNativePort() {
    if (nativePort) return;
    try {
      const port = browser.runtime.connectNative(NATIVE_APP);
      nativePort = port;
      port.onMessage.addListener(async (msg) => {
        if (!msg || !msg.type) return;
        if (msg.type === "SET_CONFIG" && msg.payload) {
          await applyPayload(msg.payload);
        } else if (msg.type === "EXPORT_COOKIES") {
          await handleExportCookies(msg.requestId || "", !!msg.silent);
        } else if (msg.type === "IMPORT_COOKIES") {
          await handleImportCookies(msg.requestId || "", msg.cookiesJson || "[]", !!msg.silent);
        } else if (msg.type === "GET_COOKIE_SUMMARY") {
          await handleGetCookieSummary(msg.requestId || "");
        } else if (msg.type === "FETCH_FAVICON") {
          handleFetchFavicon(msg.requestId || "", msg.host || "", msg.url || "");
        }
      });
      port.onDisconnect.addListener(() => {
        if (nativePort === port) nativePort = null;
        setTimeout(connectNativePort, 300);
      });
      sendToNative({ type: "EXT_READY" });
    } catch (e) {
      nativePort = null;
      setTimeout(connectNativePort, 250);
    }
  }

  // Race-free bootstrap: pull initial config via sendNativeMessage until Kotlin delegate is ready
  async function pullInitialConfig() {
    if (currentPayload) return;
    try {
      const resp = await browser.runtime.sendNativeMessage(NATIVE_APP, { type: "GET_CONFIG" });
      if (resp && resp.payload) {
        await applyPayload(resp.payload);
        if (bootstrapTimer) {
          clearInterval(bootstrapTimer);
          bootstrapTimer = null;
        }
      }
    } catch (_) {
      // Kotlin MessageDelegate not yet attached; retry on next tick
    }
  }

  connectNativePort();
  pullInitialConfig();
  bootstrapTimer = setInterval(() => {
    if (currentPayload) {
      clearInterval(bootstrapTimer);
      bootstrapTimer = null;
      return;
    }
    connectNativePort();
    pullInitialConfig();
  }, 150);
})();

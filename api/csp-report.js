const MAX_BODY_BYTES = 8192;
const ALLOWED_CONTENT_TYPES = [
  'application/csp-report',
  'application/reports+json',
  'application/json',
];

function sanitizeUrl(raw) {
  if (typeof raw !== 'string' || !raw.trim()) return undefined;
  const trimmed = raw.trim();
  if (/^(inline|eval|self|data|blob|about|wasm-eval)$/i.test(trimmed)) {
    return trimmed.toLowerCase();
  }
  try {
    const parsed = new URL(trimmed);
    return `${parsed.origin}${parsed.pathname}`.slice(0, 200);
  } catch {
    return trimmed.split(/[?#]/)[0].slice(0, 200);
  }
}

function readBoundedBody(req, maxBytes) {
  return new Promise((resolve, reject) => {
    if (req.body !== undefined && req.body !== null) {
      const raw = typeof req.body === 'string' ? req.body : JSON.stringify(req.body);
      if (Buffer.byteLength(raw, 'utf8') > maxBytes) {
        reject(Object.assign(new Error('Payload too large'), { statusCode: 413 }));
        return;
      }
      resolve(raw);
      return;
    }

    const chunks = [];
    let total = 0;
    let settled = false;

    req.on('data', (chunk) => {
      if (settled) return;
      total += chunk.length;
      if (total > maxBytes) {
        settled = true;
        reject(Object.assign(new Error('Payload too large'), { statusCode: 413 }));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });

    req.on('end', () => {
      if (settled) return;
      settled = true;
      resolve(Buffer.concat(chunks).toString('utf8'));
    });

    req.on('error', (err) => {
      if (settled) return;
      settled = true;
      reject(err);
    });
  });
}

function extractSanitizedReports(payload) {
  // Reporting API v1 array: [{ type: 'csp-violation', body: { ... } }]
  if (Array.isArray(payload)) {
    if (payload.length === 0 || payload.length > 20) return null;
    const reports = [];
    for (const item of payload) {
      if (!item || typeof item !== 'object' || item.type !== 'csp-violation' || !item.body || typeof item.body !== 'object') {
        return null;
      }
      const b = item.body;
      if (!b.effectiveDirective && !b.blockedURL) return null;
      reports.push({
        directive: String(b.effectiveDirective || b['violated-directive'] || 'unknown').slice(0, 64),
        disposition: String(b.disposition || 'enforce').slice(0, 16),
        documentUrl: sanitizeUrl(b.documentURL),
        blockedUrl: sanitizeUrl(b.blockedURL),
      });
    }
    return reports;
  }

  // Legacy report-uri format: { "csp-report": { ... } }
  if (payload && typeof payload === 'object') {
    const r = payload['csp-report'] && typeof payload['csp-report'] === 'object' ? payload['csp-report'] : payload;
    if (!r['violated-directive'] && !r['effective-directive'] && !r['blocked-uri']) {
      return null;
    }
    return [
      {
        directive: String(r['effective-directive'] || r['violated-directive'] || 'unknown').slice(0, 64),
        disposition: String(r.disposition || 'enforce').slice(0, 16),
        documentUrl: sanitizeUrl(r['document-uri']),
        blockedUrl: sanitizeUrl(r['blocked-uri']),
      },
    ];
  }

  return null;
}

module.exports = async function handler(req, res) {
  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('X-Content-Type-Options', 'nosniff');

  if (req.method !== 'POST') {
    res.setHeader('Allow', 'POST');
    res.status(405).json({ error: 'Method Not Allowed' });
    return;
  }

  const contentType = String(req.headers['content-type'] || '').split(';')[0].trim().toLowerCase();
  if (!ALLOWED_CONTENT_TYPES.includes(contentType)) {
    res.status(415).json({ error: 'Unsupported Media Type' });
    return;
  }

  const contentLength = Number(req.headers['content-length']);
  if (Number.isFinite(contentLength) && contentLength > MAX_BODY_BYTES) {
    res.status(413).json({ error: 'Payload Too Large' });
    return;
  }

  let rawBody;
  try {
    rawBody = await readBoundedBody(req, MAX_BODY_BYTES);
  } catch (err) {
    if (err?.statusCode === 413) {
      res.status(413).json({ error: 'Payload Too Large' });
      return;
    }
    res.status(400).json({ error: 'Invalid Request Body' });
    return;
  }

  if (!rawBody || !rawBody.trim()) {
    res.status(400).json({ error: 'Empty Request Body' });
    return;
  }

  let parsed;
  try {
    parsed = JSON.parse(rawBody);
  } catch {
    res.status(400).json({ error: 'Malformed JSON' });
    return;
  }

  const sanitized = extractSanitizedReports(parsed);
  if (!sanitized) {
    res.status(400).json({ error: 'Invalid CSP Report Payload' });
    return;
  }

  // Log only sanitized, PII-free directive/path metadata (never query strings, fragments, or script samples)
  console.info('[CSP-REPORT]', JSON.stringify(sanitized));
  res.status(204).end();
}

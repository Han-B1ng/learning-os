const PRIORITY_ALIASES = new Map([
  ['p0', 'urgent'],
  ['urgent', 'urgent'],
  ['p1', 'high'],
  ['high', 'high'],
  ['p2', 'medium'],
  ['medium', 'medium'],
  ['p3', 'low'],
  ['low', 'low'],
]);

const TRAILING_PUNCTUATION = /^[,.;:，。]+|[,.;:，。]+$/g;

/**
 * Pure mirror of the Rust quick-capture parser (`src-tauri/src/parser.rs`).
 * Extracts `!p0/!urgent/!p1/!high/!p2/!medium/!p3/!low` priority tokens and `#section` tags.
 */
export function parseQuickCapture(rawInput) {
  const tokens = String(rawInput ?? '')
    .trim()
    .split(/\s+/)
    .filter(Boolean);

  const titleParts = [];
  let priority = null;
  const tags = [];
  const seenTags = new Set();

  for (const token of tokens) {
    if (token.startsWith('!')) {
      const mapped = PRIORITY_ALIASES.get(token.slice(1).toLowerCase());
      if (mapped) {
        priority = mapped;
        continue;
      }
    }

    if (token.startsWith('#')) {
      const cleaned = token.slice(1).replace(TRAILING_PUNCTUATION, '');
      if (cleaned.length > 0) {
        const key = cleaned.toLowerCase();
        if (!seenTags.has(key)) {
          seenTags.add(key);
          tags.push(cleaned);
        }
        continue;
      }
    }

    titleParts.push(token);
  }

  return {
    title: titleParts.join(' '),
    priority,
    tags,
  };
}

/**
 * Matches parsed `#tags` against workspace knowledge nodes (exact -> prefix -> substring).
 */
export function matchKnowledgeNode(tags, nodes) {
  if (!Array.isArray(tags) || !Array.isArray(nodes) || tags.length === 0 || nodes.length === 0) {
    return null;
  }

  for (const tag of tags) {
    const needle = String(tag).toLowerCase();
    const exact = nodes.find((n) => String(n.name ?? '').toLowerCase() === needle);
    if (exact) return exact;

    const prefix = nodes.find((n) => String(n.name ?? '').toLowerCase().startsWith(needle));
    if (prefix) return prefix;

    const contains = nodes.find((n) => String(n.name ?? '').toLowerCase().includes(needle));
    if (contains) return contains;
  }

  return null;
}

/**
 * Validates that a server URL uses only http:// or https:// without credentials, query, or fragment.
 */
export function normalizeServerUrl(rawUrl) {
  const trimmed = String(rawUrl ?? '').trim();
  if (!trimmed) {
    throw new Error('Server URL must not be empty');
  }

  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    throw new Error(`Invalid server URL: ${trimmed}`);
  }

  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    throw new Error(`Unsupported URL scheme '${parsed.protocol}': only http:// and https:// are allowed`);
  }
  if (parsed.username || parsed.password) {
    throw new Error('Server URL must not embed credentials');
  }
  if (parsed.search || parsed.hash) {
    throw new Error('Server URL must not contain query parameters or fragments');
  }

  return parsed.toString().replace(/\/+$/, '');
}

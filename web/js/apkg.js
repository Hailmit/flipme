import { hasCloze } from './cloze.js';
import { parseCsvOrTxt } from './csv.js';

const JSZIP_URL = 'https://cdn.jsdelivr.net/npm/jszip@3.10.1/dist/jszip.min.js';
const SQLJS_CDN = 'https://cdn.jsdelivr.net/npm/sql.js@1.11.0/dist/';

let sqlPromise = null;
let jszipPromise = null;

function loadScript(src) {
  return new Promise((resolve, reject) => {
    const existing = document.querySelector(`script[src="${src}"]`);
    if (existing) return resolve();
    const s = document.createElement('script');
    s.src = src;
    s.onload = () => resolve();
    s.onerror = () => reject(new Error(`Không tải được thư viện: ${src}`));
    document.head.appendChild(s);
  });
}

async function getJSZip() {
  if (window.JSZip) return window.JSZip;
  if (!jszipPromise) jszipPromise = loadScript(JSZIP_URL);
  await jszipPromise;
  return window.JSZip;
}

async function getSqlJs() {
  if (!sqlPromise) {
    sqlPromise = loadScript(`${SQLJS_CDN}sql-wasm.js`).then(() =>
      window.initSqlJs({ locateFile: file => `${SQLJS_CDN}${file}` })
    );
  }
  return sqlPromise;
}

const IMG_RE = /<img[^>]+src\s*=\s*["']([^"']+)["'][^>]*>/i;
const SOUND_RE = /\[sound:[^\]]+\]/gi;
const BR_RE = /<\s*(br\s*\/?|\/p|\/div|\/li)\s*>/gi;
const TAG_RE = /<[^>]+>/g;

function extractImgName(html) {
  const m = IMG_RE.exec(html || '');
  return m ? m[1].trim() : '';
}

function cleanHtml(html) {
  return (html || '')
    .replace(SOUND_RE, '')
    .replace(IMG_RE, '')
    .replace(BR_RE, '\n')
    .replace(TAG_RE, '')
    .replace(/&nbsp;/g, ' ')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'")
    .replace(/\n{3,}/g, '\n\n')
    .trim();
}

function guessMime(name) {
  const ext = (name.split('.').pop() || '').toLowerCase();
  if (ext === 'png') return 'image/png';
  if (ext === 'webp') return 'image/webp';
  if (ext === 'gif') return 'image/gif';
  return 'image/jpeg';
}

function isImageName(name) {
  const ext = (name.split('.').pop() || '').toLowerCase();
  return ['jpg', 'jpeg', 'png', 'webp', 'gif', 'bmp'].includes(ext);
}

/**
 * Parses an Anki .apkg ArrayBuffer 100% client-side in the browser.
 * Returns { deckGroups: Map<deckName, rows[]>, mediaCount }.
 */
export async function parseApkgArrayBuffer(arrayBuffer, fallbackDeckName = 'Anki Import') {
  const [JSZip, SQL] = await Promise.all([getJSZip(), getSqlJs()]);
  const zip = await JSZip.loadAsync(arrayBuffer);

  // 1. Locate Anki SQLite DB
  const dbEntry = zip.file('collection.anki21') || zip.file('collection.anki2');
  if (!dbEntry) {
    throw new Error('File .apkg không chứa collection.anki21/anki2 (chưa hỗ trợ .anki21b nén Zstd)');
  }

  // 2. Read media map (originalName -> zip numeric key)
  const nameToZipKey = new Map();
  const mediaEntry = zip.file('media');
  if (mediaEntry) {
    try {
      const mediaJson = JSON.parse(await mediaEntry.async('string'));
      for (const [key, origName] of Object.entries(mediaJson)) {
        if (typeof origName === 'string' && isImageName(origName)) {
          nameToZipKey.set(origName, key);
        }
      }
    } catch (_) { /* ignore malformed media map */ }
  }

  const dbBytes = await dbEntry.async('uint8array');
  const db = new SQL.Database(dbBytes);
  const deckGroups = new Map();
  const imageCache = new Map();
  let mediaCount = 0;

  async function resolveImageDataUrl(imgName) {
    if (!imgName) return '';
    if (imgName.startsWith('http://') || imgName.startsWith('https://')) return imgName;
    if (imageCache.has(imgName)) return imageCache.get(imgName);
    const key = nameToZipKey.get(imgName);
    if (!key) return '';
    const entry = zip.file(key);
    if (!entry) return '';
    const b64 = await entry.async('base64');
    const dataUrl = `data:${guessMime(imgName)};base64,${b64}`;
    imageCache.set(imgName, dataUrl);
    mediaCount++;
    return dataUrl;
  }

  try {
    // Deck names
    const deckIdToName = new Map();
    const colRes = db.exec('SELECT decks FROM col LIMIT 1');
    if (colRes.length && colRes[0].values.length) {
      try {
        const decksObj = JSON.parse(colRes[0].values[0][0]);
        for (const [idStr, d] of Object.entries(decksObj)) {
          if (d && d.name) deckIdToName.set(String(idStr), d.name);
        }
      } catch (_) {}
    }

    // noteId -> deckId
    const noteToDeck = new Map();
    const cardsRes = db.exec('SELECT nid, did FROM cards');
    if (cardsRes.length) {
      for (const [nid, did] of cardsRes[0].values) {
        const k = String(nid);
        if (!noteToDeck.has(k)) noteToDeck.set(k, String(did));
      }
    }

    // Notes
    const notesRes = db.exec('SELECT id, flds, tags FROM notes');
    if (notesRes.length) {
      for (const [nid, flds, rawTags] of notesRes[0].values) {
        const fields = String(flds || '').split('\u001F');
        const rawFront = fields[0] || '';
        const rawBack = fields.slice(1).filter(s => s && s.trim()).join('\n\n');

        const frontImgName = extractImgName(rawFront);
        const backImgName = extractImgName(rawBack);

        const frontText = cleanHtml(rawFront);
        const backText = cleanHtml(rawBack);
        const isCloze = hasCloze(frontText);

        const frontImage = await resolveImageDataUrl(frontImgName);
        const backImage = await resolveImageDataUrl(backImgName);

        if (!frontText && !frontImage) continue;
        if (!isCloze && !backText && !backImage) continue;

        const did = noteToDeck.get(String(nid));
        const rawDeck = did ? deckIdToName.get(did) : null;
        const deckName = (!rawDeck || rawDeck === 'Default') ? fallbackDeckName : rawDeck;

        const tags = String(rawTags || '').trim().split(/\s+/).filter(Boolean);

        if (!deckGroups.has(deckName)) deckGroups.set(deckName, []);
        deckGroups.get(deckName).push({
          front: frontText || '(Xem hình ảnh)',
          back: isCloze ? backText : (backText || '(Xem hình ảnh)'),
          frontImage,
          backImage,
          tags,
          isCloze
        });
      }
    }
  } finally {
    db.close();
  }

  return { deckGroups, mediaCount };
}

/**
 * Unzips a .zip pack containing multiple .csv/.tsv/.txt files into parent::subdeck groups.
 */
export async function parseZipPackArrayBuffer(arrayBuffer, rootDeckName = 'Gói bộ thẻ') {
  const JSZip = await getJSZip();
  const zip = await JSZip.loadAsync(arrayBuffer);
  const cleanRoot = (rootDeckName || 'Gói bộ thẻ').trim();
  const deckGroups = new Map();

  const fileEntries = Object.values(zip.files)
    .filter(f => !f.dir && !f.name.startsWith('__MACOSX/'))
    .filter(f => {
      const base = f.name.split('/').pop();
      const ext = base.split('.').pop().toLowerCase();
      return ['csv', 'tsv', 'txt'].includes(ext) && base.toLowerCase() !== 'readme.txt';
    })
    .sort((a, b) => a.name.localeCompare(b.name));

  for (const entry of fileEntries) {
    const text = await entry.async('string');
    const rows = parseCsvOrTxt(text);
    if (!rows.length) continue;

    const base = entry.name.split('/').pop();
    const subName = base.replace(/\.[^.]+$/, '').replace(/[_-]+/g, ' ').trim();
    const prettySub = subName ? (subName.charAt(0).toUpperCase() + subName.slice(1)) : base;
    const defaultPath = `${cleanRoot}::${prettySub}`;

    for (const row of rows) {
      const targetPath = row.deck ? row.deck : defaultPath;
      if (!deckGroups.has(targetPath)) deckGroups.set(targetPath, []);
      deckGroups.get(targetPath).push(row);
    }
  }

  return { deckGroups, subdeckCount: deckGroups.size };
}

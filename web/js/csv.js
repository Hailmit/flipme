import { hasCloze } from './cloze.js';

const HEADER_FIRST = new Set([
  'front', 'question', 'term', 'word', 'text', 'cloze',
  'mặt trước', 'mat truoc', 'câu hỏi', 'từ vựng', 'nội dung'
]);

export function parseCsvOrTxt(rawContent) {
  const content = (rawContent || '').replace(/^\uFEFF/, '');
  if (!content.trim()) return [];

  const lines = content.split(/\r?\n/);
  let explicitDelim = null;
  const filtered = [];
  let readingHeader = true;

  for (const line of lines) {
    const trimmed = line.trim();
    if (readingHeader && trimmed.startsWith('#')) {
      if (trimmed.toLowerCase().startsWith('#separator:')) {
        const spec = trimmed.split(':').slice(1).join(':').trim().toLowerCase();
        if (spec === 'tab' || spec === '\\t') explicitDelim = '\t';
        else if (spec === 'semicolon' || spec === ';') explicitDelim = ';';
        else if (spec === 'comma' || spec === ',') explicitDelim = ',';
      }
      continue;
    }
    readingHeader = false;
    filtered.push(line);
  }

  const cleaned = filtered.join('\n');
  if (!cleaned.trim()) return [];

  const delim = explicitDelim || detectDelimiter(cleaned);
  const records = parseRecords(cleaned, delim);
  if (!records.length) return [];

  const startIdx = HEADER_FIRST.has((records[0][0] || '').trim().toLowerCase()) ? 1 : 0;
  const out = [];

  for (let i = startIdx; i < records.length; i++) {
    const row = records[i];
    const front = (row[0] || '').trim();
    const back = (row[1] || '').trim();
    const isCloze = hasCloze(front);
    if (!front) continue;
    if (!isCloze && !back) continue;

    const tags = (row[2] || '')
      .split(/[;|,\s]+/)
      .map(t => t.trim())
      .filter(Boolean);
    const frontImage = (row[3] || '').trim();
    const backImage = (row[4] || '').trim();

    out.push({ front, back, tags: [...new Set(tags)], frontImage, backImage, isCloze });
  }
  return out;
}

function detectDelimiter(text) {
  const sample = text.split('\n').filter(l => l.trim()).slice(0, 5);
  const tabs = sample.reduce((s, l) => s + (l.match(/\t/g) || []).length, 0);
  const commas = sample.reduce((s, l) => s + (l.match(/,/g) || []).length, 0);
  const semis = sample.reduce((s, l) => s + (l.match(/;/g) || []).length, 0);
  if (tabs >= sample.length && tabs >= commas) return '\t';
  if (semis >= sample.length && semis > commas) return ';';
  return ',';
}

function parseRecords(text, delim) {
  const records = [];
  let row = [];
  let field = '';
  let inQuotes = false;

  for (let i = 0; i < text.length; i++) {
    const ch = text[i];
    if (inQuotes) {
      if (ch === '"') {
        if (text[i + 1] === '"') { field += '"'; i++; }
        else inQuotes = false;
      } else {
        field += ch;
      }
    } else if (ch === '"') {
      inQuotes = true;
    } else if (ch === delim) {
      row.push(field); field = '';
    } else if (ch === '\r' || ch === '\n') {
      if (ch === '\r' && text[i + 1] === '\n') i++;
      row.push(field); field = '';
      if (row.some(c => c.trim())) records.push(row);
      row = [];
    } else {
      field += ch;
    }
  }
  if (field.length || row.length) {
    row.push(field);
    if (row.some(c => c.trim())) records.push(row);
  }
  return records;
}

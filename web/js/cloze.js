const CLOZE_RE = /\{\{c(\d+)::([\s\S]+?)(?:::([\s\S]+?))?\}\}/g;

export function hasCloze(text) {
  CLOZE_RE.lastIndex = 0;
  return CLOZE_RE.test(text || '');
}

export function extractClozeNumbers(text) {
  CLOZE_RE.lastIndex = 0;
  const nums = new Set();
  let m;
  while ((m = CLOZE_RE.exec(text || '')) !== null) {
    const n = parseInt(m[1], 10);
    if (n > 0) nums.add(n);
  }
  return Array.from(nums).sort((a, b) => a - b);
}

export function nextClozeNumber(text) {
  const nums = extractClozeNumbers(text);
  return nums.length ? nums[nums.length - 1] + 1 : 1;
}

function escapeHtml(str) {
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/\n/g, '<br>');
}

export function renderClozeHtml(rawText, activeNumber, isFront) {
  CLOZE_RE.lastIndex = 0;
  let result = '';
  let lastIndex = 0;
  let m;
  while ((m = CLOZE_RE.exec(rawText || '')) !== null) {
    if (m.index > lastIndex) {
      result += escapeHtml(rawText.slice(lastIndex, m.index));
    }
    const num = parseInt(m[1], 10);
    const answer = m[2];
    const hint = m[3] || '';
    if (num === activeNumber) {
      if (isFront) {
        const placeholder = hint.trim() ? `[${hint.trim()}]` : '[...]';
        result += `<span class="cloze-blank">${escapeHtml(placeholder)}</span>`;
      } else {
        result += `<span class="cloze-reveal">${escapeHtml(answer)}</span>`;
      }
    } else {
      result += escapeHtml(answer);
    }
    lastIndex = m.index + m[0].length;
  }
  if (lastIndex < (rawText || '').length) {
    result += escapeHtml(rawText.slice(lastIndex));
  }
  return result;
}

export { escapeHtml };

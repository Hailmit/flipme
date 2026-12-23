import { Rating, CardState, CardQueue, previewAll, scheduleCard } from './fsrs.js';
import { nextClozeNumber, renderClozeHtml, escapeHtml } from './cloze.js';
import { parseCsvOrTxt } from './csv.js';
import { parseApkgArrayBuffer, parseZipPackArrayBuffer } from './apkg.js';
import { Icons } from './icons.js';
import {
  seedIfEmpty, getAll, createDeck, ensureDeckPath, deleteDeck, saveNote,
  importRowsIntoDeck, updateCardAndLog, undoReview, updateCard,
  deleteNote, exportFullBackup, restoreFullBackup
} from './db.js';
import { fetchGitHubDecks, downloadTextFile, downloadBinaryFile } from './github.js';

const DEFAULT_REPO = 'Hailmit/flipme';
const APP_VERSION = 'v0.7.4';

const state = {
  tab: 'decks',
  overlay: null,
  theme: localStorage.getItem('flipme_theme') || 'system',
  dailyGoal: Math.min(100, Math.max(5, Number(localStorage.getItem('flipme_daily_goal')) || 20)),
  githubRepo: localStorage.getItem('flipme_repo') || DEFAULT_REPO,
  githubBranch: localStorage.getItem('flipme_branch') || 'main',
  githubToken: localStorage.getItem('flipme_token') || '',
  decks: [],
  notes: [],
  cards: [],
  logs: [],
  reviewDeckId: null,
  currentCard: null,
  isFlipped: false,
  hasRevealed: false,
  reviewedInSession: 0,
  sessionCardHistory: [],
  cardShownAt: 0,
  undoStack: [],
  editNoteId: null,
  editDeckId: null,
  browseQuery: '',
  browseFilter: 'all',
  browseDeckId: 'all',
  statsRange: 'week', // week | month | year
  remoteDecks: [],
  libraryCategory: 'Tất cả',
  libraryQuery: '',
  libraryLoading: false,
  libraryError: null,
  downloadingId: null,
  downloadedIds: new Set(JSON.parse(localStorage.getItem('flipme_downloaded_ids') || '[]')),
  expandedDeckIds: new Set(),
  sheet: null,
  sheetDeckId: null,
  csvTargetDeckId: null,
  quizDeckId: null,
  quizDeckName: '',
  quizQuestions: [],
  quizWrongQuestions: [],
  quizIndex: 0,
  quizSelected: null,
  quizCorrect: 0,
  quizFinished: false
};

const appEl = document.getElementById('app');
const toastEl = document.getElementById('toast');
const csvInput = document.getElementById('csvFileInput');
const apkgInput = document.getElementById('apkgFileInput');
const zipInput = document.getElementById('zipFileInput');
const jsonInput = document.getElementById('jsonFileInput');

let toastTimer = null;
function showToast(msg) {
  toastEl.textContent = msg;
  toastEl.classList.remove('hidden');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => toastEl.classList.add('hidden'), 2600);
}

function detectSpeechLang(text) {
  const s = text || '';
  if (/[\u3040-\u30FF\u4E00-\u9FFF]/.test(s)) return 'ja-JP';
  if (/[ăâđêôơưàáảãạằắẳẵặầấẩẫậèéẻẽẹềếểễệìíỉĩịòóỏõọồốổỗộờớởỡợùúủũụừứửữựỳýỷỹỵ]/i.test(s)) return 'vi-VN';
  return 'en-US';
}

function stripClozeForSpeech(text) {
  return String(text || '')
    .replace(/\{\{c\d+::([\s\S]+?)(?:::[\s\S]+?)?\}\}/g, '$1')
    .replace(/\[[^\]]*\]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

function stopSpeech() {
  if ('speechSynthesis' in window) {
    try { window.speechSynthesis.cancel(); } catch {}
  }
}

let cachedVoices = [];
if ('speechSynthesis' in window) {
  const loadVoices = () => {
    try { cachedVoices = window.speechSynthesis.getVoices() || []; } catch {}
  };
  loadVoices();
  window.speechSynthesis.onvoiceschanged = loadVoices;
}

function pickBestVoice(lang) {
  const voices = (window.speechSynthesis?.getVoices?.() || []).length
    ? window.speechSynthesis.getVoices()
    : cachedVoices;
  if (!voices.length) return { voice: null, hasVoiceList: false };
  const prefix = lang.slice(0, 2).toLowerCase();
  const candidates = voices.filter(v => (v.lang || '').toLowerCase().replace('_', '-').startsWith(prefix));
  if (!candidates.length) return { voice: null, hasVoiceList: true };
  const score = (v) => {
    const n = (v.name || '').toLowerCase();
    let s = 0;
    if (n.includes('natural') || n.includes('online')) s += 40;
    if (n.includes('google')) s += 30;
    if (n.includes('enhanced') || n.includes('premium') || n.includes('linh') || n.includes('hoaimy') || n.includes('namminh')) s += 25;
    if ((v.lang || '').toLowerCase().replace('_', '-') === lang.toLowerCase()) s += 10;
    return s;
  };
  candidates.sort((a, b) => score(b) - score(a));
  return { voice: candidates[0], hasVoiceList: true };
}

function speakText(text) {
  if (!('speechSynthesis' in window)) {
    showToast('Trình duyệt không hỗ trợ đọc văn bản');
    return;
  }
  const clean = stripClozeForSpeech(text);
  if (!clean) return;
  try {
    window.speechSynthesis.cancel();
    const lang = detectSpeechLang(clean);
    const { voice, hasVoiceList } = pickBestVoice(lang);
    if (lang === 'vi-VN' && hasVoiceList && !voice) {
      showToast('Trình duyệt này chưa có giọng Tiếng Việt — dùng Edge / Android / iOS sẽ đọc tự nhiên hơn');
      return;
    }
    const u = new SpeechSynthesisUtterance(clean);
    u.lang = lang;
    if (voice) u.voice = voice;
    u.rate = lang === 'vi-VN' ? 1.0 : 0.95;
    window.speechSynthesis.speak(u);
  } catch {
    showToast('Không thể phát âm trên thiết bị này');
  }
}

function shuffleArray(arr) {
  const copy = [...arr];
  for (let i = copy.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [copy[i], copy[j]] = [copy[j], copy[i]];
  }
  return copy;
}

function extractCardQA(card, note) {
  if (note.noteType === 'cloze') {
    const activeNum = card.templateOrdinal + 1;
    const re = /\{\{c(\d+)::([\s\S]+?)(?:::([\s\S]+?))?\}\}/g;
    let answer = '';
    const prompt = (note.front || '').replace(re, (_, n, ans, hint) => {
      if (Number(n) === activeNum) {
        if (!answer) answer = ans.trim();
        return hint && hint.trim() ? `[${hint.trim()}]` : '[...]';
      }
      return ans;
    });
    return { prompt: prompt.trim(), answer: (answer || note.back || '').trim(), speakText: stripClozeForSpeech(note.front) };
  }
  const isReversed = card.templateOrdinal === 1;
  const prompt = (isReversed ? note.back : note.front || '').trim();
  const answer = (isReversed ? note.front : note.back || '').trim();
  return { prompt, answer, speakText: prompt };
}

function startQuiz(deckId) {
  stopSpeech();
  const now = Date.now();
  const deck = state.decks.find(d => d.id === deckId);
  const ids = collectSubtreeDeckIds(deckId);
  const noteMap = new Map(state.notes.map(n => [n.id, n]));
  const deckCards = state.cards.filter(c => ids.has(c.deckId) && c.queue !== CardQueue.SUSPENDED && noteMap.has(c.noteId));
  const qaPool = deckCards
    .map(c => ({ card: c, ...extractCardQA(c, noteMap.get(c.noteId)) }))
    .filter(q => q.prompt && q.answer);

  if (qaPool.length < 2) {
    showToast('Cần ít nhất 2 thẻ có đáp án để làm Trắc nghiệm nhanh');
    return;
  }

  const sameDeckAnswers = Array.from(new Set(qaPool.map(q => q.answer)));
  const globalAnswers = Array.from(new Set(
    state.cards
      .filter(c => noteMap.has(c.noteId))
      .map(c => extractCardQA(c, noteMap.get(c.noteId)).answer)
      .filter(Boolean)
  ));

  // Smart weighted sampling without replacement (Efraimidis-Spirakis):
  // Prioritize lapsed/struggling, learning/due, and new cards; strongly reduce mature cards (>= 21d).
  const picked = qaPool
    .map(q => {
      const c = q.card;
      let weight = 2.0;
      if (c.state === CardState.RELEARNING || (c.lapses || 0) > 0) weight = 6.0 + Math.min(c.lapses || 0, 4);
      else if (c.state === CardState.LEARNING) weight = 4.8;
      else if (c.state === CardState.REVIEW && c.dueAt <= now) weight = 4.5;
      else if (c.state === CardState.NEW) weight = 3.5;
      else if ((c.scheduledDays || 0) >= 21) weight = 0.6;
      const u = Math.max(0.0001, Math.random());
      return { q, key: Math.pow(u, 1 / weight) };
    })
    .sort((a, b) => b.key - a.key)
    .slice(0, 20)
    .map(x => x.q);

  const questions = picked.map(q => {
    const distractors = [];
    for (const cand of shuffleArray(sameDeckAnswers)) {
      if (cand !== q.answer && !distractors.includes(cand)) distractors.push(cand);
      if (distractors.length === 3) break;
    }
    if (distractors.length < 3) {
      for (const cand of shuffleArray(globalAnswers)) {
        if (cand !== q.answer && !distractors.includes(cand)) distractors.push(cand);
        if (distractors.length === 3) break;
      }
    }
    const options = shuffleArray([q.answer, ...distractors]);
    return {
      prompt: q.prompt,
      answer: q.answer,
      speakText: q.speakText,
      options,
      correctIndex: options.indexOf(q.answer)
    };
  });

  state.quizDeckId = deckId;
  state.quizDeckName = deck?.name || 'Trắc nghiệm';
  state.quizQuestions = questions;
  state.quizWrongQuestions = [];
  state.quizIndex = 0;
  state.quizSelected = null;
  state.quizCorrect = 0;
  state.quizFinished = false;
  state.overlay = 'quiz';
  render();
}

function retryWrongQuiz() {
  stopSpeech();
  const missed = state.quizWrongQuestions;
  if (!missed.length) {
    startQuiz(state.quizDeckId);
    return;
  }
  const reshuffled = shuffleArray(missed).map(q => {
    const opts = shuffleArray(q.options);
    return { ...q, options: opts, correctIndex: opts.indexOf(q.answer) };
  });
  state.quizQuestions = reshuffled;
  state.quizWrongQuestions = [];
  state.quizIndex = 0;
  state.quizSelected = null;
  state.quizCorrect = 0;
  state.quizFinished = false;
  render();
}

function compressImageFile(file, maxDim = 900) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error('Không đọc được ảnh'));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error('File ảnh không hợp lệ'));
      img.onload = () => {
        const scale = Math.min(1, maxDim / Math.max(img.width, img.height));
        const w = Math.max(1, Math.round(img.width * scale));
        const h = Math.max(1, Math.round(img.height * scale));
        const canvas = document.createElement('canvas');
        canvas.width = w;
        canvas.height = h;
        canvas.getContext('2d').drawImage(img, 0, 0, w, h);
        const webp = canvas.toDataURL('image/webp', 0.78);
        resolve(webp.startsWith('data:image/webp') ? webp : canvas.toDataURL('image/jpeg', 0.8));
      };
      img.src = reader.result;
    };
    reader.readAsDataURL(file);
  });
}

function csvEscapeCell(val) {
  const s = String(val ?? '');
  return /[",\r\n]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
}

function exportDeckCsv(deckId) {
  const deck = state.decks.find(d => d.id === deckId);
  if (!deck) return;
  const ids = collectSubtreeDeckIds(deckId);
  const deckMap = new Map(state.decks.map(d => [d.id, d]));
  const noteMap = new Map(state.notes.map(n => [n.id, n]));
  const seenNotes = new Set();
  const lines = ['Front,Back,Tags,Deck'];

  for (const c of state.cards) {
    if (!ids.has(c.deckId) || seenNotes.has(c.noteId)) continue;
    const n = noteMap.get(c.noteId);
    if (!n) continue;
    seenNotes.add(c.noteId);
    const dName = deckMap.get(c.deckId)?.fullName || deckMap.get(c.deckId)?.name || deck.name;
    lines.push([
      csvEscapeCell(n.front),
      csvEscapeCell(n.back),
      csvEscapeCell((n.tags || []).join(' ')),
      csvEscapeCell(dName)
    ].join(','));
  }

  const blob = new Blob(['\uFEFF' + lines.join('\r\n')], { type: 'text/csv;charset=utf-8' });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  const safeName = (deck.name || 'flipme').replace(/[^\p{L}\p{N}_-]+/gu, '_');
  a.download = `${safeName}.csv`;
  a.click();
  showToast(`Đã xuất ${seenNotes.size} thẻ ra ${safeName}.csv!`);
}

function applyTheme() {
  const effective = state.theme === 'system'
    ? (window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light')
    : state.theme;
  document.documentElement.setAttribute('data-theme', effective);
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.content = effective === 'light' ? '#F6F8FB' : (effective === 'amoled' ? '#000000' : '#0B1120');
}

async function refreshData() {
  const [decks, notes, cards, logs] = await Promise.all([
    getAll('decks'), getAll('notes'), getAll('cards'), getAll('reviewLogs')
  ]);
  state.decks = decks;
  state.notes = notes;
  state.cards = cards;
  state.logs = logs;
}

function collectSubtreeDeckIds(rootId) {
  const ids = new Set([rootId]);
  let added = true;
  while (added) {
    added = false;
    for (const d of state.decks) {
      if (d.parentId && ids.has(d.parentId) && !ids.has(d.id)) {
        ids.add(d.id);
        added = true;
      }
    }
  }
  return ids;
}

function getDeckCounts(deckId) {
  const now = Date.now();
  const ids = collectSubtreeDeckIds(deckId);
  const list = state.cards.filter(c => ids.has(c.deckId));
  const active = list.filter(c => c.queue === CardQueue.NORMAL);
  return {
    total: list.length,
    newCount: active.filter(c => c.state === CardState.NEW).length,
    learningCount: active.filter(c => c.state === CardState.LEARNING || c.state === CardState.RELEARNING).length,
    reviewCount: active.filter(c => c.state === CardState.REVIEW && c.dueAt <= now).length
  };
}

function pickNextCard(deckId) {
  const now = Date.now();
  const ids = collectSubtreeDeckIds(deckId);
  const active = state.cards.filter(c => ids.has(c.deckId) && c.queue === CardQueue.NORMAL);
  const dueLearning = active.filter(c => (c.state === CardState.LEARNING || c.state === CardState.RELEARNING) && c.dueAt <= now).sort((a, b) => a.dueAt - b.dueAt);
  if (dueLearning.length) return dueLearning[0];
  const dueReview = active.filter(c => c.state === CardState.REVIEW && c.dueAt <= now).sort((a, b) => a.dueAt - b.dueAt);
  if (dueReview.length) return dueReview[0];
  const newCards = active.filter(c => c.state === CardState.NEW).sort((a, b) => a.id - b.id);
  if (newCards.length) return newCards[0];
  const soonLearning = active.filter(c => (c.state === CardState.LEARNING || c.state === CardState.RELEARNING) && c.dueAt <= now + 20 * 60_000).sort((a, b) => a.dueAt - b.dueAt);
  return soonLearning[0] || null;
}

function startStudy(deckId) {
  state.reviewDeckId = deckId;
  state.overlay = 'reviewer';
  state.reviewedInSession = 0;
  state.sessionCardHistory = [];
  state.undoStack = [];
  loadNextStudyCard();
}

function loadNextStudyCard() {
  state.currentCard = pickNextCard(state.reviewDeckId);
  state.isFlipped = false;
  state.hasRevealed = false;
  state.cardShownAt = Date.now();
  render();
}

async function submitRating(rating) {
  const card = state.currentCard;
  if (!card) return;
  const now = Date.now();
  const prev = { ...card };
  const p = scheduleCard(card, rating, now);
  const updated = {
    ...card,
    state: p.nextState,
    dueAt: p.nextDueAt,
    stability: p.nextStability,
    difficulty: p.nextDifficulty,
    elapsedDays: p.elapsedDays,
    scheduledDays: p.scheduledDays,
    reps: p.nextReps,
    lapses: p.nextLapses,
    learningStepIndex: p.nextLearningStepIndex,
    lastReviewAt: now
  };
  const logId = await updateCardAndLog(updated, {
    cardId: card.id,
    rating,
    stateBefore: card.state,
    stateAfter: p.nextState,
    durationMs: Math.min(600_000, Math.max(0, now - state.cardShownAt)),
    reviewedAt: now
  });
  state.undoStack.push({ prev, logId });
  if (state.undoStack.length > 20) state.undoStack.shift();
  state.sessionCardHistory.push(card.id);
  state.reviewedInSession = new Set(state.sessionCardHistory).size;
  await refreshData();
  loadNextStudyCard();
}

async function handleUndo() {
  if (!state.undoStack.length) return;
  const { prev, logId } = state.undoStack.pop();
  if (state.sessionCardHistory.length) state.sessionCardHistory.pop();
  await undoReview(prev, logId);
  state.reviewedInSession = new Set(state.sessionCardHistory).size;
  await refreshData();
  loadNextStudyCard();
}

async function loadGitHubLibrary() {
  state.libraryLoading = true;
  state.libraryError = null;
  render();
  try {
    state.remoteDecks = await fetchGitHubDecks(state.githubRepo, state.githubBranch, state.githubToken);
  } catch (e) {
    state.libraryError = e.message;
  } finally {
    state.libraryLoading = false;
    render();
  }
}

async function importApkgData(arrayBuffer, fallbackName) {
  showToast('Đang giải nén file .apkg...');
  const { deckGroups, mediaCount } = await parseApkgArrayBuffer(arrayBuffer, fallbackName);
  let totalCards = 0;
  for (const [deckName, rows] of deckGroups.entries()) {
    const deckId = await ensureDeckPath(deckName);
    totalCards += await importRowsIntoDeck(deckId, rows);
  }
  await refreshData();
  return { totalCards, mediaCount };
}

async function importZipPackData(arrayBuffer, rootName) {
  showToast('Đang giải nén gói .zip...');
  const { deckGroups, subdeckCount } = await parseZipPackArrayBuffer(arrayBuffer, rootName);
  let totalCards = 0;
  for (const [deckPath, rows] of deckGroups.entries()) {
    const deckId = await ensureDeckPath(deckPath);
    totalCards += await importRowsIntoDeck(deckId, rows);
  }
  await refreshData();
  return { totalCards, subdeckCount };
}

function isRemoteDeckDownloaded(item) {
  const existingNames = new Set(state.decks.map(d => d.name.trim().toLowerCase()));
  if (existingNames.has(item.name.trim().toLowerCase())) return true;
  return state.downloadedIds.has(item.id) && existingNames.size > 0;
}

function markRemoteDeckDownloaded(id) {
  state.downloadedIds.add(id);
  localStorage.setItem('flipme_downloaded_ids', JSON.stringify(Array.from(state.downloadedIds)));
}

async function downloadRemoteDeck(item) {
  state.downloadingId = item.id;
  render();
  try {
    if (item.format === 'apkg') {
      const buf = await downloadBinaryFile(item.downloadUrl);
      const { totalCards, mediaCount } = await importApkgData(buf, item.name);
      markRemoteDeckDownloaded(item.id);
      showToast(`Đã tải "${item.name}": ${totalCards} thẻ${mediaCount ? ` (${mediaCount} ảnh)` : ''}!`);
    } else if (item.format === 'zip') {
      const buf = await downloadBinaryFile(item.downloadUrl);
      const { totalCards, subdeckCount } = await importZipPackData(buf, item.name);
      markRemoteDeckDownloaded(item.id);
      showToast(`Đã tải gói "${item.name}": ${totalCards} thẻ (${subdeckCount} nhóm)!`);
    } else {
      const text = await downloadTextFile(item.downloadUrl);
      const rows = parseCsvOrTxt(text);
      if (!rows.length) throw new Error('Không tìm thấy thẻ hợp lệ trong file');
      const hasDeckPaths = rows.some(r => r.deck);
      let count = 0;
      if (hasDeckPaths) {
        const groups = new Map();
        for (const r of rows) {
          const p = r.deck || item.name;
          if (!groups.has(p)) groups.set(p, []);
          groups.get(p).push(r);
        }
        for (const [p, gRows] of groups.entries()) {
          const dId = await ensureDeckPath(p);
          count += await importRowsIntoDeck(dId, gRows);
        }
      } else {
        const deckId = await ensureDeckPath(item.name);
        count = await importRowsIntoDeck(deckId, rows);
      }
      await refreshData();
      markRemoteDeckDownloaded(item.id);
      showToast(`Đã tải offline "${item.name}": ${count} thẻ!`);
    }
  } catch (e) {
    showToast(`Lỗi tải: ${e.message}`);
  } finally {
    state.downloadingId = null;
    render();
  }
}

function render() {
  if (state.overlay === 'reviewer') return renderReviewer();
  if (state.overlay === 'quiz') return renderQuiz();
  if (state.overlay === 'editor') return renderEditor();
  if (state.overlay === 'library') return renderLibrary();
  if (state.overlay === 'guide') return renderGuide();

  let bodyHtml = '';
  let title = 'FlipMe';
  let topActions = '';

  if (state.tab === 'decks') {
    topActions = `
      <button class="icon-btn" id="btnOpenLib" title="Kho GitHub">${Icons.cloudDownload(22)}</button>
      <button class="icon-btn" id="btnOpenGuide" title="Hướng dẫn & Prompt">${Icons.help(22)}</button>
    `;
    bodyHtml = buildDecksHtml();
  } else if (state.tab === 'browse') {
    title = `Duyệt thẻ (${getFilteredBrowserCards().length})`;
    bodyHtml = buildBrowseHtml();
  } else if (state.tab === 'stats') {
    title = 'Thống kê học tập';
    bodyHtml = buildStatsHtml();
  } else {
    title = 'Cài đặt';
    bodyHtml = buildSettingsHtml();
  }

  appEl.innerHTML = `
    <div class="screen">
      <header class="topbar">
        <div class="topbar-left" style="gap:10px;">
          ${Icons.brandLogo(28)}
          <h1>${title}</h1>
        </div>
        <div class="topbar-actions">${topActions}</div>
      </header>
      <main class="content">${bodyHtml}</main>
      ${state.tab === 'decks' ? `<button class="fab" id="btnFab" aria-label="Thêm mới">${Icons.add(26)}</button>` : ''}
      <nav class="bottom-nav">
        <button class="nav-item ${state.tab === 'decks' ? 'active' : ''}" data-tab="decks">
          <div class="nav-pill">${Icons.decks(20)}</div><span>Bộ thẻ</span>
        </button>
        <button class="nav-item ${state.tab === 'browse' ? 'active' : ''}" data-tab="browse">
          <div class="nav-pill">${Icons.search(20)}</div><span>Duyệt thẻ</span>
        </button>
        <button class="nav-item ${state.tab === 'stats' ? 'active' : ''}" data-tab="stats">
          <div class="nav-pill">${Icons.stats(20)}</div><span>Thống kê</span>
        </button>
        <button class="nav-item ${state.tab === 'settings' ? 'active' : ''}" data-tab="settings">
          <div class="nav-pill">${Icons.settings(20)}</div><span>Cài đặt</span>
        </button>
      </nav>
    </div>
    ${buildSheetHtml()}
  `;
  bindMainEvents();
}

function buildDecksHtml() {
  if (!state.decks.length) {
    return `<div style="text-align:center;color:var(--muted);margin-top:80px;">Chưa có bộ thẻ nào.<br/>Nhấn nút + để tạo hoặc tải bộ thẻ!</div>`;
  }
  const sortedDecks = [...state.decks].sort((a, b) => (a.fullName || a.name).localeCompare(b.fullName || b.name));
  const byId = new Map(sortedDecks.map(d => [d.id, d]));
  const parentIdsWithChildren = new Set(sortedDecks.filter(d => d.parentId).map(d => d.parentId));

  const visibleDecks = sortedDecks.filter(d => {
    let pid = d.parentId;
    while (pid) {
      if (!state.expandedDeckIds.has(pid)) return false;
      pid = byId.get(pid)?.parentId;
    }
    return true;
  });

  const rootDecks = sortedDecks.filter(d => !d.parentId);
  const rootStats = rootDecks.map(d => ({ deck: d, counts: getDeckCounts(d.id) }));
  const nextDeck = rootStats.find(x => x.counts.newCount + x.counts.learningCount + x.counts.reviewCount > 0);

  const startOfDay = new Date(); startOfDay.setHours(0, 0, 0, 0);
  const reviewedToday = new Set(
    state.logs.filter(l => l.reviewedAt >= startOfDay.getTime()).map(l => l.cardId)
  ).size;
  const goalReached = reviewedToday >= state.dailyGoal;
  const goalPct = Math.min(100, Math.round((reviewedToday / Math.max(1, state.dailyGoal)) * 100));

  const banner = `
    <div class="banner ${goalReached ? 'reached' : ''}">
      <div class="banner-top">
        <div style="min-width:0;flex:1;cursor:pointer;" id="btnEditGoal" title="Chỉnh mục tiêu hôm nay">
          <div class="banner-title">
            <span>${goalReached ? `Đạt mục tiêu! (${reviewedToday} / ${state.dailyGoal} thẻ)` : `Mục tiêu hôm nay: ${reviewedToday} / ${state.dailyGoal} thẻ`}</span>
            <span style="opacity:0.75;display:inline-flex;">${Icons.settings(15)}</span>
          </div>
          <div class="banner-sub">${nextDeck ? `Tiếp tục với ${escapeHtml(nextDeck.deck.name)}` : 'Đã hoàn thành hết thẻ đến hạn hôm nay'}</div>
        </div>
        ${nextDeck ? `<button class="btn tonal" data-study="${nextDeck.deck.id}">${Icons.play(16)} Học ngay</button>` : ''}
      </div>
      <div class="goal-track"><div class="goal-fill" style="width:${goalPct}%;"></div></div>
    </div>
  `;

  const rows = visibleDecks.map(deck => {
    const counts = getDeckCounts(deck.id);
    const depth = ((deck.fullName || deck.name).split('::').length - 1);
    const hasChildren = parentIdsWithChildren.has(deck.id);
    const isExpanded = state.expandedDeckIds.has(deck.id);
    const rowCls = `card deck-row ${hasChildren ? 'deck-parent' : ''} ${hasChildren && isExpanded ? 'expanded' : ''}`.trim();
    return `
    <div class="${rowCls}" style="margin-left:${depth * 14}px;${hasChildren ? 'padding-left:6px;' : ''}" ${hasChildren ? `data-toggle-collapse="${deck.id}"` : `data-study="${deck.id}"`}>
      ${hasChildren ? `<button class="icon-btn muted deck-chevron" data-toggle-collapse="${deck.id}" style="width:32px;height:32px;transform:rotate(${isExpanded ? '90deg' : '0deg'});transition:transform 0.15s;">${Icons.chevronRight(20)}</button>` : ''}
      <div style="flex:1;min-width:0;">
        <div class="deck-name">${escapeHtml(deck.name)}</div>
        <div class="deck-sub">${counts.total} thẻ</div>
      </div>
      <div class="pills">
        <span class="pill ${counts.newCount ? 'blue' : 'zero'}">${counts.newCount}</span>
        <span class="pill ${counts.learningCount ? 'orange' : 'zero'}">${counts.learningCount}</span>
        <span class="pill ${counts.reviewCount ? 'green' : 'zero'}">${counts.reviewCount}</span>
        <button class="icon-btn muted" data-deck-menu="${deck.id}">${Icons.moreVert(20)}</button>
      </div>
    </div>`;
  }).join('');

  return banner + rows;
}

function getFilteredBrowserCards() {
  const q = state.browseQuery.trim().toLowerCase();
  const now = Date.now();
  const noteMap = new Map(state.notes.map(n => [n.id, n]));
  const deckMap = new Map(state.decks.map(d => [d.id, d]));

  const allowedDeckIds = state.browseDeckId === 'all'
    ? null
    : collectSubtreeDeckIds(Number(state.browseDeckId));

  return state.cards.map(c => ({
    card: c,
    note: noteMap.get(c.noteId),
    deck: deckMap.get(c.deckId)
  })).filter(x => {
    if (!x.note || !x.deck) return false;
    if (allowedDeckIds && !allowedDeckIds.has(x.deck.id)) return false;
    const matchQ = !q || x.note.front.toLowerCase().includes(q) || x.note.back.toLowerCase().includes(q) || x.deck.name.toLowerCase().includes(q);
    if (!matchQ) return false;
    if (state.browseFilter === 'new') return x.card.state === CardState.NEW && x.card.queue === CardQueue.NORMAL;
    if (state.browseFilter === 'learning') return (x.card.state === CardState.LEARNING || x.card.state === CardState.RELEARNING) && x.card.queue === CardQueue.NORMAL;
    if (state.browseFilter === 'due') return x.card.state === CardState.REVIEW && x.card.dueAt <= now && x.card.queue === CardQueue.NORMAL;
    if (state.browseFilter === 'suspended') return x.card.queue === CardQueue.SUSPENDED;
    return true;
  });
}

function buildBrowseHtml() {
  const filters = [
    ['all', 'Tất cả'], ['new', 'Mới'], ['learning', 'Đang học'], ['due', 'Đến hạn'], ['suspended', 'Tạm ngưng']
  ];
  const list = getFilteredBrowserCards();

  // Group cards by deck/topic
  const grouped = new Map();
  for (const item of list.slice(0, 300)) {
    const key = item.deck.name;
    if (!grouped.has(key)) grouped.set(key, []);
    grouped.get(key).push(item);
  }

  const groupedHtml = Array.from(grouped.entries()).map(([topicName, items]) => `
    <div class="topic-header">
      <span class="topic-title">${escapeHtml(topicName)}</span>
      <span class="topic-count">${items.length} thẻ</span>
    </div>
    ${items.map(({ card, note, deck }) => `
      <div class="card" style="display:flex;align-items:center;gap:8px;${card.queue === CardQueue.SUSPENDED ? 'opacity:0.55;' : ''}">
        <div style="flex:1;min-width:0;cursor:pointer;" data-edit-note="${note.id}" data-edit-deck="${deck.id}">
          <div style="font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${escapeHtml(note.front)}</div>
          <div class="deck-sub" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${escapeHtml(note.back || '(Cloze)')}</div>
          ${card.queue === CardQueue.SUSPENDED ? `<div style="font-size:11px;color:var(--orange);margin-top:3px;">Đang tạm ngưng</div>` : ''}
        </div>
        <button class="icon-btn muted" data-toggle-suspend="${card.id}" title="Tạm ngưng">${card.queue === CardQueue.SUSPENDED ? Icons.play(18) : Icons.pause(18)}</button>
        <button class="icon-btn muted" data-del-note="${note.id}" title="Xóa">${Icons.delete(18)}</button>
      </div>
    `).join('')}
  `).join('');

  return `
    <div class="search-wrap">
      <span class="search-ico">${Icons.search(18)}</span>
      <input id="browseSearch" class="input" placeholder="Tìm từ vựng, nghĩa hoặc chủ đề..." value="${escapeHtml(state.browseQuery)}" />
    </div>
    <div class="chips" style="padding-bottom:4px;">
      <button class="chip ${state.browseDeckId === 'all' ? 'active' : ''}" data-browse-deck="all">Tất cả chủ đề</button>
      ${state.decks.map(d => `<button class="chip ${String(state.browseDeckId) === String(d.id) ? 'active' : ''}" data-browse-deck="${d.id}">${escapeHtml(d.name)}</button>`).join('')}
    </div>
    <div class="chips">
      ${filters.map(([k, l]) => `<button class="chip ${state.browseFilter === k ? 'active' : ''}" data-filter="${k}">${l}</button>`).join('')}
    </div>
    ${list.length ? groupedHtml : `<div style="text-align:center;color:var(--muted);margin-top:40px;">Không tìm thấy thẻ nào.</div>`}
  `;
}

function formatMinutesLabel(mins) {
  if (mins < 60) return `${mins} phút`;
  return `${Math.floor(mins / 60)}g ${mins % 60}p`;
}

function buildStatsHtml() {
  const startOfDay = new Date(); startOfDay.setHours(0, 0, 0, 0);
  const startMs = startOfDay.getTime();
  const todayLogs = state.logs.filter(l => l.reviewedAt >= startMs);
  const todayUniqueCards = new Set(todayLogs.map(l => l.cardId)).size;
  const countUniqueCards = (arr) => new Set(arr.map(l => l.cardId)).size;
  const countUniqueCardDays = (arr) => new Set(arr.map(l => `${new Date(l.reviewedAt).toDateString()}_${l.cardId}`)).size;

  const daySet = new Set(state.logs.map(l => new Date(l.reviewedAt).toDateString()));
  let streak = 0;
  const cursor = new Date();
  if (!daySet.has(cursor.toDateString())) cursor.setDate(cursor.getDate() - 1);
  while (daySet.has(cursor.toDateString())) {
    streak++;
    cursor.setDate(cursor.getDate() - 1);
  }

  const retention = state.logs.length
    ? Math.round((state.logs.filter(l => l.rating !== Rating.AGAIN).length * 100) / state.logs.length)
    : 100;

  let series = [];
  let periodTitle = '7 ngày qua';
  let chartTitle = 'Nhịp độ học 7 ngày';
  let labelStep = 1;
  let showVals = true;

  if (state.statsRange === 'week') {
    for (let i = 6; i >= 0; i--) {
      const d = new Date(); d.setHours(0, 0, 0, 0); d.setDate(d.getDate() - i);
      const s = d.getTime(), e = s + 86_400_000;
      const dl = state.logs.filter(l => l.reviewedAt >= s && l.reviewedAt < e);
      series.push({
        label: ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'][d.getDay()],
        count: countUniqueCards(dl),
        mins: Math.round(dl.reduce((sum, x) => sum + (x.durationMs || 0), 0) / 60_000)
      });
    }
  } else if (state.statsRange === 'month') {
    periodTitle = '30 ngày qua';
    chartTitle = 'Lịch nhiệt & nhịp độ 30 ngày';
    labelStep = 5;
    showVals = false;
    for (let i = 29; i >= 0; i--) {
      const d = new Date(); d.setHours(0, 0, 0, 0); d.setDate(d.getDate() - i);
      const s = d.getTime(), e = s + 86_400_000;
      const dl = state.logs.filter(l => l.reviewedAt >= s && l.reviewedAt < e);
      series.push({
        label: `${d.getDate()}`,
        count: countUniqueCards(dl),
        mins: Math.round(dl.reduce((sum, x) => sum + (x.durationMs || 0), 0) / 60_000)
      });
    }
  } else {
    periodTitle = '12 tháng qua';
    chartTitle = 'Tổng quan 12 tháng';
    const now = new Date();
    for (let i = 11; i >= 0; i--) {
      const ms = new Date(now.getFullYear(), now.getMonth() - i, 1);
      const me = new Date(now.getFullYear(), now.getMonth() - i + 1, 1);
      const ml = state.logs.filter(l => l.reviewedAt >= ms.getTime() && l.reviewedAt < me.getTime());
      series.push({
        label: `T${ms.getMonth() + 1}`,
        count: countUniqueCardDays(ml),
        mins: Math.round(ml.reduce((sum, x) => sum + (x.durationMs || 0), 0) / 60_000)
      });
    }
  }

  const periodReviews = series.reduce((s, x) => s + x.count, 0);
  const periodMins = series.reduce((s, x) => s + x.mins, 0);
  const maxVal = Math.max(1, ...series.map(x => x.count));

  // Forest-style Topic / Deck Distribution
  const cardToDeck = new Map(state.cards.map(c => [c.id, c.deckId]));
  const deckMap = new Map(state.decks.map(d => [d.id, d.name]));
  const deckCounts = new Map();
  for (const l of state.logs) {
    const name = deckMap.get(cardToDeck.get(l.cardId)) || 'Khác';
    deckCounts.set(name, (deckCounts.get(name) || 0) + 1);
  }
  const topicColors = ['var(--green)', 'var(--blue)', 'var(--orange)', 'var(--cyan)', '#a855f7'];
  const totalLogs = Math.max(1, state.logs.length);
  const topTopics = Array.from(deckCounts.entries())
    .sort((a, b) => b[1] - a[1])
    .slice(0, 5)
    .map(([name, count], idx) => ({
      name,
      count,
      pct: Math.max(1, Math.round((count * 100) / totalLogs)),
      color: topicColors[idx % topicColors.length]
    }));

  const newC = state.cards.filter(c => c.state === CardState.NEW).length;
  const learnC = state.cards.filter(c => c.state === CardState.LEARNING || c.state === CardState.RELEARNING).length;
  const youngC = state.cards.filter(c => c.state === CardState.REVIEW && c.scheduledDays < 21).length;
  const matureC = state.cards.filter(c => c.state === CardState.REVIEW && c.scheduledDays >= 21).length;
  const total = Math.max(1, newC + learnC + youngC + matureC);

  const heatmapHtml = state.statsRange === 'month' ? `
    <div class="heatmap-grid">
      ${series.map(d => {
        const alpha = d.count ? Math.max(0.22, Math.min(1, d.count / maxVal)) : 0;
        const bg = d.count ? `rgba(34, 197, 94, ${alpha.toFixed(2)})` : 'var(--surface-2)';
        const col = alpha > 0.55 ? '#fff' : 'var(--muted)';
        return `<div class="heat-cell" style="background:${bg};color:${col};" title="${d.count} thẻ">${d.label}</div>`;
      }).join('')}
    </div>
  ` : '';

  return `
    <div class="segmented three" style="margin-bottom:12px;">
      <button class="${state.statsRange === 'week' ? 'active' : ''}" data-stats-range="week">7 ngày</button>
      <button class="${state.statsRange === 'month' ? 'active' : ''}" data-stats-range="month">1 tháng</button>
      <button class="${state.statsRange === 'year' ? 'active' : ''}" data-stats-range="year">1 năm</button>
    </div>

    <div class="stat-grid">
      <div class="card" style="margin:0;">
        <div class="deck-sub">${periodTitle}</div>
        <div class="stat-val" style="color:var(--green);">${periodReviews} thẻ</div>
        <div class="deck-sub">Tập trung: ${formatMinutesLabel(periodMins)}</div>
      </div>
      <div class="card" style="margin:0;">
        <div class="deck-sub">Chuỗi & Trí nhớ</div>
        <div class="stat-val" style="color:var(--orange);">${streak} ngày</div>
        <div class="deck-sub">Tỷ lệ nhớ: ${retention}%</div>
      </div>
    </div>

    <div class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;">
        <div style="font-weight:600;">${chartTitle}</div>
        <span class="deck-sub">Hôm nay: ${todayUniqueCards} thẻ</span>
      </div>
      ${heatmapHtml}
      <div class="bar-chart" style="gap:${series.length > 15 ? '2px' : '6px'};">
        ${series.map((d, idx) => {
          const isLast = idx === series.length - 1;
          const barBg = !d.count ? 'var(--surface-2)' : (isLast ? 'var(--green)' : 'var(--primary)');
          return `
          <div class="bar-col">
            ${showVals ? `<span style="font-size:10px;color:var(--muted);">${d.count || ''}</span>` : ''}
            <div class="bar-fill" style="width:${series.length > 15 ? '85%' : '56%'};height:${Math.max(5, Math.round((d.count / maxVal) * 78))}px;background:${barBg};"></div>
            <span style="font-size:10px;color:var(--muted);">${(idx % labelStep === 0 || isLast) ? d.label : ''}</span>
          </div>`;
        }).join('')}
      </div>
    </div>

    ${topTopics.length ? `
    <div class="card">
      <div style="font-weight:600;margin-bottom:10px;">Phân bố theo chủ đề</div>
      ${topTopics.map(t => `
        <div style="margin-bottom:10px;">
          <div style="display:flex;justify-content:space-between;font-size:13px;">
            <span style="font-weight:500;">${escapeHtml(t.name)}</span>
            <b style="color:${t.color};">${t.count} lượt (${t.pct}%)</b>
          </div>
          <div class="topic-bar-track">
            <div class="topic-bar-fill" style="width:${t.pct}%;background:${t.color};"></div>
          </div>
        </div>
      `).join('')}
    </div>` : ''}

    <div class="card">
      <div style="font-weight:600;">Phân bố trạng thái thẻ</div>
      <div class="stacked-bar">
        <div style="width:${(newC / total) * 100}%;background:var(--blue);"></div>
        <div style="width:${(learnC / total) * 100}%;background:var(--orange);"></div>
        <div style="width:${(youngC / total) * 100}%;background:var(--cyan);"></div>
        <div style="width:${(matureC / total) * 100}%;background:var(--green);"></div>
      </div>
      <div class="dist-row"><span><span class="dot" style="background:var(--blue);"></span>Thẻ mới (New)</span><b style="color:var(--blue);">${newC} thẻ</b></div>
      <div class="dist-row"><span><span class="dot" style="background:var(--orange);"></span>Đang học (Learning)</span><b style="color:var(--orange);">${learnC} thẻ</b></div>
      <div class="dist-row"><span><span class="dot" style="background:var(--cyan);"></span>Thẻ non (&lt;21d)</span><b style="color:var(--cyan);">${youngC} thẻ</b></div>
      <div class="dist-row"><span><span class="dot" style="background:var(--green);"></span>Thẻ vững (≥21d)</span><b style="color:var(--green);">${matureC} thẻ</b></div>
    </div>
  `;
}

function buildSettingsHtml() {
  return `
    <div class="group-title">GIAO DIỆN</div>
    <div class="segmented">
      <button class="${state.theme === 'system' ? 'active' : ''}" data-theme-set="system">Hệ thống</button>
      <button class="${state.theme === 'light' ? 'active' : ''}" data-theme-set="light">Sáng</button>
      <button class="${state.theme === 'dark' ? 'active' : ''}" data-theme-set="dark">Tối</button>
      <button class="${state.theme === 'amoled' ? 'active' : ''}" data-theme-set="amoled">Đen</button>
    </div>

    <div class="group-title">GITHUB & KHO BỘ THẺ</div>
    <div class="list-group">
      <div class="list-row" id="rowOpenLib">
        <span class="list-row-ico">${Icons.cloudDownload(22)}</span>
        <div class="list-row-body">
          <div class="list-row-title">Kho bộ thẻ GitHub</div>
          <div class="list-row-sub">Đang kết nối: ${escapeHtml(state.githubRepo)}</div>
        </div>
        <span class="list-row-trail">${Icons.chevronRight(20)}</span>
      </div>
      <div class="list-row" id="rowConfigRepo">
        <span class="list-row-ico">${Icons.link(22)}</span>
        <div class="list-row-body">
          <div class="list-row-title">Cấu hình GitHub Repo</div>
          <div class="list-row-sub">${escapeHtml(state.githubRepo)} (${escapeHtml(state.githubBranch)})</div>
        </div>
        <span class="list-row-trail">${Icons.chevronRight(20)}</span>
      </div>
    </div>

    <div class="group-title">DỮ LIỆU & HƯỚNG DẪN</div>
    <div class="list-group">
      <div class="list-row" id="rowExportBackup">
        <span class="list-row-ico">${Icons.backup(22)}</span>
        <div class="list-row-body">
          <div class="list-row-title">Sao lưu JSON (kèm tiến trình FSRS)</div>
          <div class="list-row-sub">Xuất toàn bộ bộ thẻ, lịch ôn và chuỗi Streak</div>
        </div>
        <span class="list-row-trail">${Icons.chevronRight(20)}</span>
      </div>
      <div class="list-row" id="rowRestoreBackup">
        <span class="list-row-ico">${Icons.fileOpen(22)}</span>
        <div class="list-row-body">
          <div class="list-row-title">Khôi phục từ file Backup JSON</div>
          <div class="list-row-sub">Phục hồi tiến trình từ thiết bị khác</div>
        </div>
        <span class="list-row-trail">${Icons.chevronRight(20)}</span>
      </div>
      <div class="list-row" id="rowOpenGuide">
        <span class="list-row-ico">${Icons.help(22)}</span>
        <div class="list-row-body">
          <div class="list-row-title">Hướng dẫn & Prompt AI</div>
          <div class="list-row-sub">Quy trình tạo thẻ từ PDF + Copy Prompt NotebookLM</div>
        </div>
        <span class="list-row-trail">${Icons.chevronRight(20)}</span>
      </div>
    </div>

    <div style="text-align:center;color:var(--muted);font-size:12px;margin-top:20px;opacity:0.75;">
      FlipMe - HaiLM - FSRS • ${APP_VERSION}
    </div>
  `;
}

function buildSheetHtml() {
  if (!state.sheet) return '';
  if (state.sheet === 'add') {
    return `
      <div class="sheet-backdrop" id="sheetBackdrop">
        <div class="sheet">
          <div class="sheet-handle"></div>
          <h3>Thêm nội dung</h3>
          <div class="list-group">
            <div class="list-row" id="shAddCard">
              <span class="list-row-ico">${Icons.noteAdd(22)}</span>
              <div class="list-row-body"><div class="list-row-title">Thêm thẻ mới</div><div class="list-row-sub">Tạo thẻ Basic, 2 chiều hoặc Cloze đục lỗ</div></div>
            </div>
            <div class="list-row" id="shNewDeck">
              <span class="list-row-ico">${Icons.newFolder(22)}</span>
              <div class="list-row-body"><div class="list-row-title">Tạo bộ thẻ mới</div><div class="list-row-sub">Nhóm thẻ theo môn học hoặc chủ đề</div></div>
            </div>
            <div class="list-row" id="shImportZip">
              <span class="list-row-ico">${Icons.newFolder(22)}</span>
              <div class="list-row-body"><div class="list-row-title">Nhập gói phân nhóm (.zip)</div><div class="list-row-sub">Tự tạo bộ thẻ cha & các nhóm con từ nhiều file CSV</div></div>
            </div>
            <div class="list-row" id="shImportApkg">
              <span class="list-row-ico">${Icons.fileOpen(22)}</span>
              <div class="list-row-body"><div class="list-row-title">Nhập bộ thẻ Anki (.apkg)</div><div class="list-row-sub">Tự động giải nén thẻ, Cloze và ảnh media</div></div>
            </div>
            <div class="list-row" id="shOpenLib">
              <span class="list-row-ico">${Icons.cloudDownload(22)}</span>
              <div class="list-row-body"><div class="list-row-title">Tải từ Kho GitHub</div><div class="list-row-sub">Chọn file .csv, .txt, .apkg về học offline</div></div>
            </div>
          </div>
        </div>
      </div>`;
  }
  if (state.sheet === 'newDeck') {
    return `
      <div class="sheet-backdrop" id="sheetBackdrop">
        <div class="sheet">
          <div class="sheet-handle"></div>
          <h3>Tạo bộ thẻ mới</h3>
          <input id="newDeckName" class="input" placeholder="VD: IELTS Collocations" autofocus />
          <div style="display:flex;gap:8px;margin-top:14px;">
            <button class="btn outline" style="flex:1;" id="btnCloseSheet">Hủy</button>
            <button class="btn" style="flex:1;" id="btnConfirmNewDeck">Tạo</button>
          </div>
        </div>
      </div>`;
  }
  if (state.sheet === 'deckMenu') {
    const deck = state.decks.find(d => d.id === state.sheetDeckId);
    if (!deck) return '';
    const hasChildren = state.decks.some(d => d.parentId === deck.id);
    return `
      <div class="sheet-backdrop" id="sheetBackdrop">
        <div class="sheet">
          <div class="sheet-handle"></div>
          <h3>${escapeHtml(deck.name)}</h3>
          <div class="list-group">
            ${hasChildren ? `
            <div class="list-row" id="dmStudyAll">
              <span class="list-row-ico">${Icons.play(20)}</span>
              <div class="list-row-body"><div class="list-row-title">Học trộn tất cả nhóm con</div></div>
            </div>` : ''}
            <div class="list-row" id="dmStartQuiz">
              <span class="list-row-ico">${Icons.quiz(20)}</span>
              <div class="list-row-body"><div class="list-row-title">Trắc nghiệm nhanh (A/B/C/D)</div></div>
            </div>
            <div class="list-row" id="dmAddCard">
              <span class="list-row-ico">${Icons.noteAdd(20)}</span>
              <div class="list-row-body"><div class="list-row-title">Thêm thẻ vào bộ này</div></div>
            </div>
            <div class="list-row" id="dmImportCsv">
              <span class="list-row-ico">${Icons.fileOpen(20)}</span>
              <div class="list-row-body"><div class="list-row-title">Nhập từ file CSV / TXT</div></div>
            </div>
            <div class="list-row" id="dmExportCsv">
              <span class="list-row-ico">${Icons.download(20)}</span>
              <div class="list-row-body"><div class="list-row-title">Xuất file CSV</div></div>
            </div>
            <div class="list-row" id="dmDeleteDeck">
              <span class="list-row-ico" style="color:var(--red);">${Icons.delete(20)}</span>
              <div class="list-row-body"><div class="list-row-title" style="color:var(--red);">Xóa bộ thẻ</div></div>
            </div>
          </div>
        </div>
      </div>`;
  }
  if (state.sheet === 'goal') {
    return `
      <div class="sheet-backdrop" id="sheetBackdrop">
        <div class="sheet">
          <div class="sheet-handle"></div>
          <h3>Mục tiêu học mỗi ngày</h3>
          <div style="text-align:center;font-size:26px;font-weight:800;color:var(--primary);margin:6px 0;" id="goalValLabel">${state.dailyGoal} thẻ / ngày</div>
          <input type="range" min="5" max="100" step="5" value="${state.dailyGoal}" id="goalSliderInput" class="goal-slider" />
          <div class="chips" style="justify-content:center;">
            ${[10, 20, 30, 50].map(v => `<button class="chip ${state.dailyGoal === v ? 'active' : ''}" data-goal-preset="${v}">${v} thẻ</button>`).join('')}
          </div>
          <div style="display:flex;gap:8px;margin-top:12px;">
            <button class="btn outline" style="flex:1;" id="btnCloseSheet">Hủy</button>
            <button class="btn" style="flex:1;" id="btnSaveGoal">Lưu mục tiêu</button>
          </div>
        </div>
      </div>`;
  }
  if (state.sheet === 'repoConfig') {
    return `
      <div class="sheet-backdrop" id="sheetBackdrop">
        <div class="sheet">
          <div class="sheet-handle"></div>
          <h3>Cấu hình GitHub Repo</h3>
          <label class="label">Repo (username/ten-repo)</label>
          <input id="cfgRepo" class="input" value="${escapeHtml(state.githubRepo)}" placeholder="Hailmit/flipme" />
          <label class="label">Nhánh (Branch)</label>
          <input id="cfgBranch" class="input" value="${escapeHtml(state.githubBranch)}" placeholder="main" />
          <label class="label">GitHub Token (để trống nếu Repo Public)</label>
          <input id="cfgToken" class="input" value="${escapeHtml(state.githubToken)}" placeholder="Để trống nếu Repo Public" />
          <div style="display:flex;gap:8px;margin-top:16px;">
            <button class="btn outline" style="flex:1;" id="btnCloseSheet">Hủy</button>
            <button class="btn" style="flex:1;" id="btnSaveRepo">Lưu</button>
          </div>
        </div>
      </div>`;
  }
  return '';
}

function renderReviewer() {
  const counts = getDeckCounts(state.reviewDeckId);
  const deck = state.decks.find(d => d.id === state.reviewDeckId);
  const card = state.currentCard;
  const totalRem = Math.max(1, counts.newCount + counts.learningCount + counts.reviewCount);
  const pct = Math.min(100, Math.round((state.reviewedInSession / (state.reviewedInSession + totalRem)) * 100));

  if (!card) {
    appEl.innerHTML = `
      <div class="screen">
        <header class="topbar">
          <div class="topbar-left">
            <button class="icon-btn" id="btnBack">${Icons.back(22)}</button>
            <h1>${escapeHtml(deck?.name || 'Học thẻ')}</h1>
          </div>
        </header>
        <div style="flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;padding:32px;text-align:center;">
          <div style="color:var(--green);">${Icons.checkCircle(64)}</div>
          <h2 style="margin:14px 0 8px;">Hoàn thành phiên học!</h2>
          <p style="color:var(--muted);margin:0 0 24px;font-size:14px;">Bạn đã ôn ${state.reviewedInSession} thẻ. Toàn bộ tiến trình FSRS-5 đã được lưu offline trên máy.</p>
          <button class="btn" id="btnDoneBack">Quay về danh sách bộ thẻ</button>
        </div>
      </div>`;
    document.getElementById('btnBack').onclick = () => { state.overlay = null; render(); };
    document.getElementById('btnDoneBack').onclick = () => { state.overlay = null; render(); };
    return;
  }

  const note = state.notes.find(n => n.id === card.noteId);
  const isCloze = note.noteType === 'cloze';
  const isReversed = !isCloze && card.templateOrdinal === 1;
  const clozeNum = card.templateOrdinal + 1;

  const frontHtml = isCloze
    ? renderClozeHtml(note.front, clozeNum, true)
    : escapeHtml(isReversed ? note.back : note.front);

  const backHtml = isCloze
    ? renderClozeHtml(note.front, clozeNum, false) + (note.back ? `<div style="margin-top:16px;font-size:15px;color:var(--muted);">${escapeHtml(note.back)}</div>` : '')
    : escapeHtml(isReversed ? note.front : note.back);

  const frontImg = isReversed ? note.backImage : note.frontImage;
  const backImg = isReversed ? note.frontImage : note.backImage;
  const previews = previewAll(card);

  appEl.innerHTML = `
    <div class="screen">
      <header class="topbar">
        <div class="topbar-left">
          <button class="icon-btn" id="btnBack">${Icons.back(22)}</button>
          <div class="pills">
            <span class="pill blue">${counts.newCount}</span>
            <span class="pill orange">${counts.learningCount}</span>
            <span class="pill green">${counts.reviewCount}</span>
          </div>
        </div>
        <div class="topbar-actions">
          <button class="icon-btn" id="btnSpeak" title="Đọc phát âm (TTS)">${Icons.volumeUp(20)}</button>
          <button class="icon-btn" id="btnUndo" ${state.undoStack.length ? '' : 'disabled'} title="Hoàn tác">${Icons.undo(20)}</button>
          <button class="icon-btn" id="btnSuspend" title="Tạm ngưng">${Icons.pause(20)}</button>
        </div>
      </header>
      <div class="progress-track"><div class="progress-fill" style="width:${pct}%;"></div></div>
      <div class="reviewer-body">
        <div class="deck-sub">${escapeHtml(deck?.name || '')}</div>
        <div class="flip-scene" id="flipScene">
          <div class="flip-card ${state.isFlipped ? 'flipped' : ''}">
            <div class="flip-face front">
              <span class="face-badge">${isCloze ? `CLOZE • C${clozeNum}` : 'MẶT TRƯỚC'}</span>
              <div class="face-scroll">
                ${frontImg ? `<img src="${escapeHtml(frontImg)}" alt="front" />` : ''}
                <div>${frontHtml}</div>
              </div>
              <div class="face-hint">${state.reviewedInSession === 0 ? 'Chạm thẻ để lật' : ''}</div>
            </div>
            <div class="flip-face back">
              <span class="face-badge green">ĐÁP ÁN</span>
              <div class="face-scroll">
                ${backImg ? `<img src="${escapeHtml(backImg)}" alt="back" />` : ''}
                <div>${backHtml}</div>
                ${note.tags?.length ? `<div style="margin-top:14px;font-size:12px;color:var(--muted);">${note.tags.map(t => `#${escapeHtml(t)}`).join(' • ')}</div>` : ''}
              </div>
            </div>
          </div>
        </div>
        ${!state.hasRevealed ? `
          <button class="btn full" id="btnFlip">Lật thẻ</button>
        ` : `
          <div class="rating-grid">
            <button class="rate-btn again" data-rate="1"><small>${previews[1].displayInterval}</small><span>Lại</span></button>
            <button class="rate-btn hard"  data-rate="2"><small>${previews[2].displayInterval}</small><span>Khó</span></button>
            <button class="rate-btn good"  data-rate="3"><small>${previews[3].displayInterval}</small><span>Tốt</span></button>
            <button class="rate-btn easy"  data-rate="4"><small>${previews[4].displayInterval}</small><span>Dễ</span></button>
          </div>
        `}
      </div>
    </div>`;

  document.getElementById('btnBack').onclick = () => { stopSpeech(); state.overlay = null; render(); };
  document.getElementById('btnSpeak').onclick = () => {
    const rawText = state.isFlipped
      ? (isCloze ? note.front : (isReversed ? note.front : note.back))
      : (isCloze ? note.front : (isReversed ? note.back : note.front));
    speakText(rawText);
  };
  document.getElementById('btnUndo').onclick = () => { stopSpeech(); handleUndo(); };
  document.getElementById('btnSuspend').onclick = async () => {
    stopSpeech();
    await updateCard({ ...card, queue: CardQueue.SUSPENDED });
    await refreshData();
    showToast('Đã tạm ngưng thẻ');
    loadNextStudyCard();
  };
  const flip = () => { stopSpeech(); state.isFlipped = !state.isFlipped; state.hasRevealed = true; render(); };
  document.getElementById('flipScene').onclick = flip;
  document.getElementById('btnFlip')?.addEventListener('click', flip);
  document.querySelectorAll('[data-rate]').forEach(btn => {
    btn.onclick = () => { stopSpeech(); submitRating(Number(btn.dataset.rate)); };
  });
}

function renderQuiz() {
  const total = state.quizQuestions.length;
  if (state.quizFinished || !total) {
    const pct = total ? Math.round((state.quizCorrect / total) * 100) : 0;
    appEl.innerHTML = `
      <div class="screen">
        <header class="topbar">
          <div class="topbar-left">
            <button class="icon-btn" id="btnBack">${Icons.back(22)}</button>
            <h1>${escapeHtml(state.quizDeckName)}</h1>
          </div>
        </header>
        <div style="flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;padding:32px;text-align:center;">
          <div style="color:${pct >= 70 ? 'var(--green)' : 'var(--orange)'};">${Icons.checkCircle(64)}</div>
          <h2 style="margin:14px 0 6px;">Kết quả Trắc nghiệm</h2>
          <div style="font-size:34px;font-weight:800;color:var(--primary);margin:6px 0;">${state.quizCorrect} / ${total} (${pct}%)</div>
          <p style="color:var(--muted);margin:0 0 24px;font-size:14px;">Smart Quiz ưu tiên thẻ hay quên / mới học và giảm tần suất thẻ đã thuộc vững.</p>
          <div style="display:flex;flex-direction:column;gap:10px;width:100%;max-width:320px;">
            ${state.quizWrongQuestions.length ? `<button class="btn full" style="height:48px;font-size:15px;" id="btnQuizRetryWrong">Ôn lại ${state.quizWrongQuestions.length} câu vừa sai</button>` : ''}
            <div style="display:flex;gap:10px;width:100%;">
              <button class="btn outline" style="flex:1;" id="btnQuizBack">Quay về</button>
              <button class="btn ${state.quizWrongQuestions.length ? 'outline' : ''}" style="flex:1;" id="btnQuizRetry">${state.quizWrongQuestions.length ? 'Làm đề mới' : 'Làm lại'}</button>
            </div>
          </div>
        </div>
      </div>`;
    document.getElementById('btnBack').onclick = () => { stopSpeech(); state.overlay = null; render(); };
    document.getElementById('btnQuizBack').onclick = () => { stopSpeech(); state.overlay = null; render(); };
    document.getElementById('btnQuizRetry').onclick = () => startQuiz(state.quizDeckId);
    document.getElementById('btnQuizRetryWrong')?.addEventListener('click', retryWrongQuiz);
    return;
  }

  const q = state.quizQuestions[state.quizIndex];
  const pct = Math.round(((state.quizIndex + (state.quizSelected !== null ? 1 : 0)) / total) * 100);
  const letters = ['A', 'B', 'C', 'D'];
  const answered = state.quizSelected !== null;

  appEl.innerHTML = `
    <div class="screen">
      <header class="topbar">
        <div class="topbar-left">
          <button class="icon-btn" id="btnBack">${Icons.back(22)}</button>
          <h1>${escapeHtml(state.quizDeckName)}</h1>
        </div>
        <div class="topbar-actions">
          <span class="pill green" style="margin-right:4px;">${state.quizCorrect}/${total}</span>
          <button class="icon-btn" id="btnQuizSpeak" title="Đọc phát âm (TTS)">${Icons.volumeUp(20)}</button>
        </div>
      </header>
      <div class="progress-track"><div class="progress-fill" style="width:${pct}%;"></div></div>
      <main class="content" style="display:flex;flex-direction:column;gap:14px;padding-bottom:28px;">
        <div class="deck-sub">Câu ${state.quizIndex + 1} / ${total}</div>
        <div class="quiz-question-card">
          <span class="face-badge">CÂU HỎI</span>
          <div class="quiz-question-text">${escapeHtml(q.prompt)}</div>
        </div>
        <div class="quiz-options">
          ${q.options.map((opt, idx) => {
            let cls = 'quiz-option';
            if (answered) {
              if (idx === q.correctIndex) cls += ' correct';
              else if (idx === state.quizSelected) cls += ' wrong';
            }
            return `
              <button class="${cls}" data-quiz-opt="${idx}" ${answered ? 'disabled' : ''}>
                <span class="quiz-letter">${letters[idx] || idx + 1}</span>
                <span style="flex:1;line-height:1.4;">${escapeHtml(opt)}</span>
              </button>`;
          }).join('')}
        </div>
        ${answered ? `
          <button class="btn full" id="btnQuizNext" style="margin-top:auto;">
            ${state.quizIndex + 1 < total ? 'Câu tiếp theo' : 'Xem kết quả'}
          </button>
        ` : ''}
      </main>
    </div>`;

  document.getElementById('btnBack').onclick = () => { stopSpeech(); state.overlay = null; render(); };
  document.getElementById('btnQuizSpeak').onclick = () => speakText(q.speakText || q.prompt);
  document.querySelectorAll('[data-quiz-opt]').forEach(btn => {
    btn.onclick = () => {
      if (state.quizSelected !== null) return;
      const idx = Number(btn.dataset.quizOpt);
      state.quizSelected = idx;
      if (idx === q.correctIndex) state.quizCorrect++;
      else state.quizWrongQuestions.push(q);
      render();
    };
  });
  document.getElementById('btnQuizNext')?.addEventListener('click', () => {
    stopSpeech();
    if (state.quizIndex + 1 < total) {
      state.quizIndex++;
      state.quizSelected = null;
    } else {
      state.quizFinished = true;
    }
    render();
  });
}

function renderEditor() {
  const existing = state.editNoteId ? state.notes.find(n => n.id === state.editNoteId) : null;
  const noteType = existing?.noteType || 'basic';
  const deckId = state.editDeckId || state.decks[0]?.id;

  appEl.innerHTML = `
    <div class="screen">
      <header class="topbar">
        <div class="topbar-left">
          <button class="icon-btn" id="btnBack">${Icons.back(22)}</button>
          <h1>${existing ? 'Sửa thẻ' : 'Thêm thẻ mới'}</h1>
        </div>
        <button class="btn" id="btnSaveNote" style="padding:8px 16px;">Lưu</button>
      </header>
      <main class="content">
        <label class="label">Bộ thẻ (Deck)</label>
        <select id="edDeck" class="select">
          ${state.decks.map(d => `<option value="${d.id}" ${d.id === deckId ? 'selected' : ''}>${escapeHtml(d.name)}</option>`).join('')}
        </select>

        <label class="label">Loại thẻ (Note Type)</label>
        <select id="edType" class="select" ${existing ? 'disabled' : ''}>
          <option value="basic" ${noteType === 'basic' ? 'selected' : ''}>Basic</option>
          <option value="reversed" ${noteType === 'reversed' ? 'selected' : ''}>Basic (2 chiều)</option>
          <option value="cloze" ${noteType === 'cloze' ? 'selected' : ''}>Cloze (Điền khuyết)</option>
        </select>

        <div style="display:flex;justify-content:space-between;align-items:center;margin-top:12px;">
          <label class="label" style="margin:0;">Mặt trước</label>
          <button class="btn tonal ${noteType === 'cloze' ? '' : 'hidden'}" id="btnClozeWrap" style="padding:6px 12px;font-size:12px;">[...] Đục lỗ</button>
        </div>
        <textarea id="edFront" class="textarea" placeholder="Nhập câu hỏi hoặc câu Cloze...">${escapeHtml(existing?.front || '')}</textarea>
        <div style="display:flex;gap:8px;align-items:center;margin-top:6px;">
          <button class="btn outline" id="btnPickFrontImg" style="padding:7px 12px;font-size:12px;">${Icons.image(16)} Ảnh mặt trước</button>
          <button class="btn outline ${existing?.frontImage ? '' : 'hidden'}" id="btnClearFrontImg" style="padding:7px 12px;font-size:12px;color:var(--red);">Xóa ảnh</button>
          <input type="file" id="edFrontImgInput" accept="image/*" class="hidden" />
        </div>
        <img id="edFrontImgPreview" src="${escapeHtml(existing?.frontImage || '')}" class="${existing?.frontImage ? '' : 'hidden'}" style="max-width:100%;max-height:160px;border-radius:12px;margin-top:8px;object-fit:contain;border:1px solid var(--border);" alt="front preview" />

        <label class="label">Mặt sau / Ghi chú thêm</label>
        <textarea id="edBack" class="textarea" placeholder="Nhập đáp án hoặc giải thích...">${escapeHtml(existing?.back || '')}</textarea>
        <div style="display:flex;gap:8px;align-items:center;margin-top:6px;">
          <button class="btn outline" id="btnPickBackImg" style="padding:7px 12px;font-size:12px;">${Icons.image(16)} Ảnh mặt sau</button>
          <button class="btn outline ${existing?.backImage ? '' : 'hidden'}" id="btnClearBackImg" style="padding:7px 12px;font-size:12px;color:var(--red);">Xóa ảnh</button>
          <input type="file" id="edBackImgInput" accept="image/*" class="hidden" />
        </div>
        <img id="edBackImgPreview" src="${escapeHtml(existing?.backImage || '')}" class="${existing?.backImage ? '' : 'hidden'}" style="max-width:100%;max-height:160px;border-radius:12px;margin-top:8px;object-fit:contain;border:1px solid var(--border);" alt="back preview" />

        <label class="label">Nhãn (Tags, cách nhau bởi dấu phẩy)</label>
        <input id="edTags" class="input" value="${escapeHtml((existing?.tags || []).join(', '))}" placeholder="ielts, vocab" />
      </main>
    </div>`;

  const edType = document.getElementById('edType');
  const edFront = document.getElementById('edFront');
  const btnCloze = document.getElementById('btnClozeWrap');
  let frontImgData = existing?.frontImage || '';
  let backImgData = existing?.backImage || '';

  const bindImgPicker = (btnId, clearId, inputId, previewId, onUpdate) => {
    const inp = document.getElementById(inputId);
    const prev = document.getElementById(previewId);
    const clr = document.getElementById(clearId);
    document.getElementById(btnId).onclick = () => inp.click();
    clr.onclick = () => {
      onUpdate('');
      prev.src = '';
      prev.classList.add('hidden');
      clr.classList.add('hidden');
    };
    inp.onchange = async (e) => {
      const f = e.target.files?.[0];
      e.target.value = '';
      if (!f) return;
      try {
        const dataUrl = await compressImageFile(f);
        onUpdate(dataUrl);
        prev.src = dataUrl;
        prev.classList.remove('hidden');
        clr.classList.remove('hidden');
      } catch (err) {
        showToast(err.message);
      }
    };
  };
  bindImgPicker('btnPickFrontImg', 'btnClearFrontImg', 'edFrontImgInput', 'edFrontImgPreview', v => { frontImgData = v; });
  bindImgPicker('btnPickBackImg', 'btnClearBackImg', 'edBackImgInput', 'edBackImgPreview', v => { backImgData = v; });

  edType.onchange = () => btnCloze.classList.toggle('hidden', edType.value !== 'cloze');
  btnCloze.onclick = () => {
    const start = edFront.selectionStart;
    const end = edFront.selectionEnd;
    const text = edFront.value;
    const num = nextClozeNumber(text);
    const sel = text.slice(start, end);
    const wrapped = `{{c${num}::${sel}}}`;
    edFront.value = text.slice(0, start) + wrapped + text.slice(end);
    edFront.focus();
  };

  document.getElementById('btnBack').onclick = () => { state.overlay = null; render(); };
  document.getElementById('btnSaveNote').onclick = async () => {
    const front = edFront.value.trim();
    const back = document.getElementById('edBack').value.trim();
    const type = edType.value;
    if (!front || (type !== 'cloze' && !back)) {
      showToast('Vui lòng nhập đủ nội dung thẻ');
      return;
    }
    const tags = document.getElementById('edTags').value.split(/[,\s]+/).map(s => s.trim()).filter(Boolean);
    await saveNote({
      id: state.editNoteId,
      deckId: Number(document.getElementById('edDeck').value),
      noteType: type,
      front,
      back,
      frontImage: frontImgData,
      backImage: backImgData,
      tags
    });
    await refreshData();
    state.overlay = null;
    showToast('Đã lưu thẻ!');
    render();
  };
}

function renderLibrary() {
  const categories = ['Tất cả', ...Array.from(new Set(state.remoteDecks.map(d => d.category || 'Chung'))).sort()];
  const q = state.libraryQuery.trim().toLowerCase();
  const filtered = state.remoteDecks.filter(item => {
    const matchCat = state.libraryCategory === 'Tất cả' || item.category === state.libraryCategory;
    const matchQ = !q || item.name.toLowerCase().includes(q) || item.description.toLowerCase().includes(q) || (item.category || '').toLowerCase().includes(q);
    return matchCat && matchQ;
  });

  appEl.innerHTML = `
    <div class="screen">
      <header class="topbar">
        <div class="topbar-left">
          <button class="icon-btn" id="btnBack">${Icons.back(22)}</button>
          <h1>Kho bộ thẻ GitHub</h1>
        </div>
        <div class="topbar-actions">
          <button class="icon-btn" id="btnRefreshLib" title="Làm mới">${Icons.refresh(22)}</button>
          <button class="icon-btn" id="btnEditRepo" title="Cấu hình">${Icons.settings(20)}</button>
        </div>
      </header>
      <main class="content">
        <div class="banner">
          <div style="min-width:0;flex:1;">
            <div class="banner-title">Repo: ${escapeHtml(state.githubRepo)}</div>
            <div class="banner-sub">Tự phân loại theo thư mục con trong decks/</div>
          </div>
        </div>
        ${!state.libraryLoading && !state.libraryError && state.remoteDecks.length ? `
          <div class="search-wrap">
            <span class="search-ico">${Icons.search(18)}</span>
            <input id="libSearch" class="input" placeholder="Tìm bộ thẻ theo tên hoặc lĩnh vực..." value="${escapeHtml(state.libraryQuery)}" />
          </div>
          <div class="chips">
            ${categories.map(cat => `<button class="chip ${state.libraryCategory === cat ? 'active' : ''}" data-lib-cat="${escapeHtml(cat)}">${escapeHtml(cat)}</button>`).join('')}
          </div>
        ` : ''}
        ${state.libraryLoading ? `<div style="text-align:center;color:var(--muted);margin-top:40px;">Đang quét thư mục decks/ từ GitHub...</div>` : ''}
        ${state.libraryError ? `<div class="card" style="color:var(--red);">${escapeHtml(state.libraryError)}</div>` : ''}
        ${!state.libraryLoading && !state.libraryError ? filtered.map(item => {
          const downloaded = isRemoteDeckDownloaded(item);
          const busy = state.downloadingId === item.id;
          return `
          <div class="card">
            <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;">
              <div style="font-weight:700;">${escapeHtml(item.name)}</div>
              <span class="pill blue">${escapeHtml(item.category)} • ${item.format.toUpperCase()}</span>
            </div>
            <div class="deck-sub" style="margin:6px 0 10px;">${escapeHtml(item.description)}</div>
            <button class="btn ${downloaded ? 'downloaded' : 'tonal'}" data-dl-deck="${escapeHtml(item.id)}" ${busy ? 'disabled' : ''}>
              ${busy ? 'Đang tải...' : (downloaded ? `${Icons.checkCircle(16)} Đã tải` : `${Icons.cloudDownload(17)} Tải về học`)}
            </button>
          </div>`;
        }).join('') : ''}
      </main>
    </div>
    ${buildSheetHtml()}`;

  document.getElementById('btnBack').onclick = () => { state.overlay = null; render(); };
  document.getElementById('btnRefreshLib').onclick = loadGitHubLibrary;
  document.getElementById('btnEditRepo').onclick = () => { state.sheet = 'repoConfig'; render(); };
  const libSearch = document.getElementById('libSearch');
  if (libSearch) {
    libSearch.oninput = (e) => {
      const pos = e.target.selectionStart ?? e.target.value.length;
      state.libraryQuery = e.target.value;
      render();
      const next = document.getElementById('libSearch');
      if (next) { next.focus(); next.setSelectionRange(pos, pos); }
    };
  }
  document.querySelectorAll('[data-lib-cat]').forEach(btn => {
    btn.onclick = () => { state.libraryCategory = btn.dataset.libCat; render(); };
  });
  document.querySelectorAll('[data-dl-deck]').forEach(btn => {
    btn.onclick = () => {
      const item = state.remoteDecks.find(x => x.id === btn.dataset.dlDeck);
      if (!item) return;
      if (isRemoteDeckDownloaded(item) && !confirm(`Bộ "${item.name}" đã có trên máy. Bạn có muốn tải thêm bản mới không?`)) {
        return;
      }
      downloadRemoteDeck(item);
    };
  });
  bindSheetEvents();
}

function renderGuide() {
  const promptBasic = `Chỉ dựa trên tài liệu đã chọn, hãy tạo bộ Flashcard ôn tập Active Recall dạng BẢNG (Table) gồm 3 cột: Front | Back | Tags.\n- Front: 1 câu hỏi ngắn gọn, đúng 1 ý.\n- Back: Câu trả lời súc tích kèm [Tr.X].\n- Tags: 1-2 nhãn không dấu viết thường.`;
  const promptCloze = `Chỉ dựa trên tài liệu đã chọn, hãy tạo bộ Flashcard Cloze (điền khuyết) dạng BẢNG (Table) 3 cột: Front | Back | Tags.\n- Front: 1 câu hoàn chỉnh (<30 từ), bọc 1-2 từ khóa bằng {{c1::từ khóa}} hoặc {{c1::từ khóa::gợi ý}}.\n- Back: Ghi chú ngắn + [Tr.X].\n- Tags: 1-2 nhãn không dấu viết thường.`;

  appEl.innerHTML = `
    <div class="screen">
      <header class="topbar">
        <div class="topbar-left">
          <button class="icon-btn" id="btnBack">${Icons.back(22)}</button>
          <h1>Hướng dẫn & Prompt AI</h1>
        </div>
      </header>
      <main class="content">
        <div class="card">
          <div style="font-weight:700;margin-bottom:6px;">Cài ra màn hình chính iPhone / Android</div>
          <div class="deck-sub"><b>iPhone (Safari):</b> Bấm nút Chia sẻ → Thêm vào MH chính.<br/><b>Android (Chrome):</b> Bấm ⋮ → Cài đặt ứng dụng.</div>
        </div>
        <div class="card">
          <div style="font-weight:700;margin-bottom:6px;">Prompt 1: Tạo thẻ Basic (NotebookLM)</div>
          <div class="code-box">${escapeHtml(promptBasic)}</div>
          <button class="btn tonal" id="copyP1">${Icons.copy(15)} Copy Prompt Basic</button>
        </div>
        <div class="card">
          <div style="font-weight:700;margin-bottom:6px;">Prompt 2: Tạo thẻ Cloze điền khuyết (NotebookLM)</div>
          <div class="code-box">${escapeHtml(promptCloze)}</div>
          <button class="btn tonal" id="copyP2">${Icons.copy(15)} Copy Prompt Cloze</button>
        </div>
      </main>
    </div>`;

  document.getElementById('btnBack').onclick = () => { state.overlay = null; render(); };
  document.getElementById('copyP1').onclick = () => { navigator.clipboard?.writeText(promptBasic); showToast('Đã copy Prompt Basic!'); };
  document.getElementById('copyP2').onclick = () => { navigator.clipboard?.writeText(promptCloze); showToast('Đã copy Prompt Cloze!'); };
}

function bindMainEvents() {
  document.querySelectorAll('[data-tab]').forEach(btn => {
    btn.onclick = () => { state.tab = btn.dataset.tab; render(); };
  });
  document.getElementById('btnFab')?.addEventListener('click', () => { state.sheet = 'add'; render(); });
  document.getElementById('btnEditGoal')?.addEventListener('click', () => { state.sheet = 'goal'; render(); });
  document.getElementById('btnOpenLib')?.addEventListener('click', () => { state.overlay = 'library'; loadGitHubLibrary(); });
  document.getElementById('btnOpenGuide')?.addEventListener('click', () => { state.overlay = 'guide'; render(); });

  document.querySelectorAll('[data-toggle-collapse]').forEach(btn => {
    btn.onclick = (e) => {
      if (e.target.closest('[data-deck-menu]')) return;
      e.stopPropagation();
      const id = Number(btn.dataset.toggleCollapse);
      const byId = new Map(state.decks.map(d => [d.id, d]));
      if (state.expandedDeckIds.has(id)) {
        // Collapse this deck and any expanded descendants
        for (const eid of Array.from(state.expandedDeckIds)) {
          let cur = eid;
          while (cur) {
            if (cur === id) { state.expandedDeckIds.delete(eid); break; }
            cur = byId.get(cur)?.parentId;
          }
        }
      } else {
        // Accordion: keep only this deck and its ancestors, auto-collapsing all other parent topics
        const next = new Set();
        let cur = id;
        while (cur) {
          next.add(cur);
          cur = byId.get(cur)?.parentId;
        }
        state.expandedDeckIds = next;
      }
      render();
    };
  });
  document.querySelectorAll('[data-study]').forEach(el => {
    el.onclick = (e) => {
      if (e.target.closest('[data-deck-menu]') || e.target.closest('[data-toggle-collapse]')) return;
      startStudy(Number(el.dataset.study));
    };
  });
  document.querySelectorAll('[data-deck-menu]').forEach(btn => {
    btn.onclick = (e) => {
      e.stopPropagation();
      state.sheetDeckId = Number(btn.dataset.deckMenu);
      state.sheet = 'deckMenu';
      render();
    };
  });

  const search = document.getElementById('browseSearch');
  if (search) {
    search.oninput = (e) => {
      const pos = e.target.selectionStart ?? e.target.value.length;
      state.browseQuery = e.target.value;
      render();
      const next = document.getElementById('browseSearch');
      if (next) { next.focus(); next.setSelectionRange(pos, pos); }
    };
  }
  document.querySelectorAll('[data-browse-deck]').forEach(btn => {
    btn.onclick = () => { state.browseDeckId = btn.dataset.browseDeck; render(); };
  });
  document.querySelectorAll('[data-filter]').forEach(btn => {
    btn.onclick = () => { state.browseFilter = btn.dataset.filter; render(); };
  });
  document.querySelectorAll('[data-edit-note]').forEach(el => {
    el.onclick = () => {
      state.editNoteId = Number(el.dataset.editNote);
      state.editDeckId = Number(el.dataset.editDeck);
      state.overlay = 'editor';
      render();
    };
  });
  document.querySelectorAll('[data-toggle-suspend]').forEach(btn => {
    btn.onclick = async () => {
      const card = state.cards.find(c => c.id === Number(btn.dataset.toggleSuspend));
      if (!card) return;
      await updateCard({ ...card, queue: card.queue === CardQueue.SUSPENDED ? CardQueue.NORMAL : CardQueue.SUSPENDED });
      await refreshData();
      render();
    };
  });
  document.querySelectorAll('[data-del-note]').forEach(btn => {
    btn.onclick = async () => {
      await deleteNote(Number(btn.dataset.delNote));
      await refreshData();
      showToast('Đã xóa thẻ');
      render();
    };
  });

  document.querySelectorAll('[data-stats-range]').forEach(btn => {
    btn.onclick = () => { state.statsRange = btn.dataset.statsRange; render(); };
  });

  document.querySelectorAll('[data-theme-set]').forEach(btn => {
    btn.onclick = () => {
      state.theme = btn.dataset.themeSet;
      localStorage.setItem('flipme_theme', state.theme);
      applyTheme();
      render();
    };
  });
  document.getElementById('rowOpenLib')?.addEventListener('click', () => { state.overlay = 'library'; loadGitHubLibrary(); });
  document.getElementById('rowConfigRepo')?.addEventListener('click', () => { state.sheet = 'repoConfig'; render(); });
  document.getElementById('rowOpenGuide')?.addEventListener('click', () => { state.overlay = 'guide'; render(); });
  document.getElementById('rowExportBackup')?.addEventListener('click', async () => {
    const json = await exportFullBackup();
    const blob = new Blob([json], { type: 'application/json' });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = `flipme-backup-${new Date().toISOString().slice(0, 10)}.json`;
    a.click();
    showToast('Đã xuất file Backup JSON!');
  });
  document.getElementById('rowRestoreBackup')?.addEventListener('click', () => jsonInput.click());

  bindSheetEvents();
}

function bindSheetEvents() {
  document.getElementById('sheetBackdrop')?.addEventListener('click', (e) => {
    if (e.target.id === 'sheetBackdrop') { state.sheet = null; render(); }
  });
  document.getElementById('btnCloseSheet')?.addEventListener('click', () => { state.sheet = null; render(); });
  document.getElementById('shAddCard')?.addEventListener('click', () => {
    state.sheet = null; state.editNoteId = null; state.editDeckId = state.decks[0]?.id || null; state.overlay = 'editor'; render();
  });
  document.getElementById('shNewDeck')?.addEventListener('click', () => { state.sheet = 'newDeck'; render(); });
  document.getElementById('shImportZip')?.addEventListener('click', () => { state.sheet = null; render(); zipInput.click(); });
  document.getElementById('shImportApkg')?.addEventListener('click', () => { state.sheet = null; render(); apkgInput.click(); });
  document.getElementById('shOpenLib')?.addEventListener('click', () => { state.sheet = null; state.overlay = 'library'; loadGitHubLibrary(); });

  document.getElementById('btnConfirmNewDeck')?.addEventListener('click', async () => {
    const name = document.getElementById('newDeckName').value.trim();
    if (!name) return;
    await createDeck(name);
    await refreshData();
    state.sheet = null;
    showToast(`Đã tạo bộ thẻ "${name}"`);
    render();
  });

  document.getElementById('dmStudyAll')?.addEventListener('click', () => {
    const id = state.sheetDeckId;
    state.sheet = null;
    startStudy(id);
  });
  document.getElementById('dmStartQuiz')?.addEventListener('click', () => {
    const id = state.sheetDeckId;
    state.sheet = null;
    startQuiz(id);
  });
  document.getElementById('dmAddCard')?.addEventListener('click', () => {
    state.editNoteId = null; state.editDeckId = state.sheetDeckId; state.sheet = null; state.overlay = 'editor'; render();
  });
  document.getElementById('dmImportCsv')?.addEventListener('click', () => {
    state.csvTargetDeckId = state.sheetDeckId; state.sheet = null; render(); csvInput.click();
  });
  document.getElementById('dmExportCsv')?.addEventListener('click', () => {
    const id = state.sheetDeckId;
    state.sheet = null;
    render();
    exportDeckCsv(id);
  });
  document.getElementById('dmDeleteDeck')?.addEventListener('click', async () => {
    await deleteDeck(state.sheetDeckId);
    await refreshData();
    state.sheet = null;
    showToast('Đã xóa bộ thẻ');
    render();
  });

  const goalSlider = document.getElementById('goalSliderInput');
  const goalLabel = document.getElementById('goalValLabel');
  if (goalSlider && goalLabel) {
    goalSlider.oninput = (e) => { goalLabel.textContent = `${e.target.value} thẻ / ngày`; };
  }
  document.querySelectorAll('[data-goal-preset]').forEach(btn => {
    btn.onclick = () => {
      const v = Number(btn.dataset.goalPreset);
      if (goalSlider) goalSlider.value = String(v);
      if (goalLabel) goalLabel.textContent = `${v} thẻ / ngày`;
    };
  });
  document.getElementById('btnSaveGoal')?.addEventListener('click', () => {
    const val = Math.min(100, Math.max(5, Number(goalSlider?.value) || 20));
    state.dailyGoal = val;
    localStorage.setItem('flipme_daily_goal', String(val));
    state.sheet = null;
    showToast(`Đã đặt mục tiêu ${val} thẻ / ngày!`);
    render();
  });

  document.getElementById('btnSaveRepo')?.addEventListener('click', () => {
    state.githubRepo = document.getElementById('cfgRepo').value.trim();
    state.githubBranch = document.getElementById('cfgBranch').value.trim() || 'main';
    state.githubToken = document.getElementById('cfgToken').value.trim();
    localStorage.setItem('flipme_repo', state.githubRepo);
    localStorage.setItem('flipme_branch', state.githubBranch);
    localStorage.setItem('flipme_token', state.githubToken);
    state.sheet = null;
    showToast('Đã lưu cấu hình GitHub!');
    if (state.overlay === 'library') loadGitHubLibrary(); else render();
  });
}

csvInput.onchange = async (e) => {
  const file = e.target.files?.[0];
  e.target.value = '';
  if (!file || !state.csvTargetDeckId) return;
  const text = await file.text();
  const rows = parseCsvOrTxt(text);
  const count = await importRowsIntoDeck(state.csvTargetDeckId, rows);
  await refreshData();
  showToast(`Đã nhập ${count} thẻ từ ${file.name}!`);
  render();
};

apkgInput.onchange = async (e) => {
  const file = e.target.files?.[0];
  e.target.value = '';
  if (!file) return;
  try {
    const buf = await file.arrayBuffer();
    const fallbackName = file.name.replace(/\.apkg$/i, '') || 'Anki Import';
    const { totalCards, mediaCount } = await importApkgData(buf, fallbackName);
    showToast(`Đã nhập ${totalCards} thẻ Anki${mediaCount ? ` (${mediaCount} ảnh)` : ''}!`);
    render();
  } catch (err) {
    showToast(`Lỗi nhập .apkg: ${err.message}`);
  }
};

zipInput.onchange = async (e) => {
  const file = e.target.files?.[0];
  e.target.value = '';
  if (!file) return;
  try {
    const buf = await file.arrayBuffer();
    const rootName = file.name.replace(/\.zip$/i, '').replace(/[_-]+/g, ' ').trim() || 'Gói bộ thẻ';
    const { totalCards, subdeckCount } = await importZipPackData(buf, rootName);
    showToast(`Đã nhập gói "${rootName}": ${totalCards} thẻ (${subdeckCount} nhóm)!`);
    render();
  } catch (err) {
    showToast(`Lỗi nhập .zip: ${err.message}`);
  }
};

jsonInput.onchange = async (e) => {
  const file = e.target.files?.[0];
  e.target.value = '';
  if (!file) return;
  try {
    const count = await restoreFullBackup(await file.text());
    await refreshData();
    showToast(`Đã khôi phục ${count} thẻ & toàn bộ tiến trình!`);
    render();
  } catch (err) {
    showToast(`Lỗi khôi phục: ${err.message}`);
  }
};

// Desktop keyboard shortcuts in Reviewer (Space = flip, 1-4 = rate, Ctrl+Z = undo)
window.addEventListener('keydown', (e) => {
  if (state.overlay !== 'reviewer' || !state.currentCard) return;
  if (e.target.tagName === 'INPUT' || e.target.tagName === 'TEXTAREA') return;
  if (e.code === 'Space') {
    e.preventDefault();
    state.isFlipped = !state.isFlipped;
    state.hasRevealed = true;
    render();
  } else if (state.hasRevealed && ['1', '2', '3', '4'].includes(e.key)) {
    e.preventDefault();
    submitRating(Number(e.key));
  } else if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'z') {
    e.preventDefault();
    handleUndo();
  }
});

(async function init() {
  applyTheme();
  if (navigator.storage?.persist) {
    navigator.storage.persist().catch(() => {});
  }
  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('./sw.js').catch(() => {});
  }
  await seedIfEmpty();
  await refreshData();
  render();
})();

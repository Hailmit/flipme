import { CardState, CardQueue } from './fsrs.js';
import { extractClozeNumbers, hasCloze } from './cloze.js';

const DB_NAME = 'flipme_pwa_db';
const DB_VERSION = 1;

let dbPromise = null;

export function openDb() {
  if (dbPromise) return dbPromise;
  dbPromise = new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = (e) => {
      const db = e.target.result;
      if (!db.objectStoreNames.contains('decks')) {
        db.createObjectStore('decks', { keyPath: 'id', autoIncrement: true });
      }
      if (!db.objectStoreNames.contains('notes')) {
        db.createObjectStore('notes', { keyPath: 'id', autoIncrement: true });
      }
      if (!db.objectStoreNames.contains('cards')) {
        const cards = db.createObjectStore('cards', { keyPath: 'id', autoIncrement: true });
        cards.createIndex('deckId', 'deckId', { unique: false });
        cards.createIndex('noteId', 'noteId', { unique: false });
      }
      if (!db.objectStoreNames.contains('reviewLogs')) {
        const logs = db.createObjectStore('reviewLogs', { keyPath: 'id', autoIncrement: true });
        logs.createIndex('reviewedAt', 'reviewedAt', { unique: false });
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
  return dbPromise;
}

async function tx(stores, mode, fn) {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const transaction = db.transaction(stores, mode);
    let result;
    Promise.resolve(fn(transaction))
      .then(r => { result = r; })
      .catch(reject);
    transaction.oncomplete = () => resolve(result);
    transaction.onerror = () => reject(transaction.error);
  });
}

function reqPromise(req) {
  return new Promise((resolve, reject) => {
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

export async function seedIfEmpty() {
  const decks = await getAll('decks');
  if (decks.length > 0) return;

  const now = Date.now();
  const deckId = await createDeck('Tiếng Anh • Từ vựng cốt lõi');
  const samples = [
    { front: 'Ubiquitous', back: 'Có mặt ở khắp mọi nơi\n\nVí dụ: Smartphones have become ubiquitous.', tags: ['starter', 'english'], noteType: 'basic' },
    { front: 'Resilient', back: 'Kiên cường, phục hồi nhanh sau khó khăn', tags: ['starter', 'english'], noteType: 'basic' },
    { front: 'Thuật toán {{c1::FSRS}} tối ưu lịch ôn dựa trên {{c2::Stability}} và {{c2::Difficulty}}.', back: 'Hiệu quả hơn SM-2 truyền thống.', tags: ['cloze', 'srs'], noteType: 'cloze' }
  ];
  for (const s of samples) {
    await saveNote({ deckId, ...s });
  }
}

export async function getAll(storeName) {
  return tx([storeName], 'readonly', t => reqPromise(t.objectStore(storeName).getAll()));
}

export async function createDeck(name, parentId = null, fullNameOverride = null) {
  const trimmed = name.trim();
  if (!trimmed) throw new Error('Tên bộ thẻ trống');
  return tx(['decks'], 'readwrite', t =>
    reqPromise(t.objectStore('decks').add({
      name: trimmed,
      parentId,
      fullName: fullNameOverride || trimmed,
      createdAt: Date.now()
    }))
  );
}

export async function ensureDeckPath(fullPath) {
  const parts = fullPath.split('::').map(p => p.trim()).filter(Boolean);
  if (!parts.length) return (await getAll('decks'))[0]?.id;
  const all = await getAll('decks');
  const byFull = new Map(all.map(d => [d.fullName || d.name, d]));

  let parentId = null;
  let current = '';
  let lastId = null;

  for (const part of parts) {
    current = current ? `${current}::${part}` : part;
    const existing = byFull.get(current);
    if (existing) {
      parentId = existing.id;
      lastId = existing.id;
    } else {
      const id = await createDeck(part, parentId, current);
      byFull.set(current, { id, name: part, parentId, fullName: current });
      parentId = id;
      lastId = id;
    }
  }
  return lastId;
}

export async function deleteDeck(deckId) {
  const allDecks = await getAll('decks');
  const idsToDelete = new Set([deckId]);
  let added = true;
  while (added) {
    added = false;
    for (const d of allDecks) {
      if (d.parentId && idsToDelete.has(d.parentId) && !idsToDelete.has(d.id)) {
        idsToDelete.add(d.id);
        added = true;
      }
    }
  }
  const cards = (await getAll('cards')).filter(c => idsToDelete.has(c.deckId));
  const cardIds = new Set(cards.map(c => c.id));
  const noteIds = new Set(cards.map(c => c.noteId));
  const logs = (await getAll('reviewLogs')).filter(l => cardIds.has(l.cardId));
  return tx(['decks', 'cards', 'notes', 'reviewLogs'], 'readwrite', async t => {
    for (const did of idsToDelete) t.objectStore('decks').delete(did);
    for (const c of cards) t.objectStore('cards').delete(c.id);
    for (const nid of noteIds) t.objectStore('notes').delete(nid);
    for (const l of logs) t.objectStore('reviewLogs').delete(l.id);
  });
}

export async function saveNote({ id = null, deckId, noteType = 'basic', front, back = '', frontImage = '', backImage = '', tags = [] }) {
  const now = Date.now();
  const isCloze = noteType === 'cloze' || hasCloze(front);
  const actualType = isCloze ? 'cloze' : noteType;

  return tx(['notes', 'cards'], 'readwrite', async t => {
    const noteStore = t.objectStore('notes');
    const cardStore = t.objectStore('cards');

    if (id) {
      const existing = await reqPromise(noteStore.get(id));
      await reqPromise(noteStore.put({
        ...existing,
        noteType: actualType,
        front: front.trim(),
        back: back.trim(),
        frontImage,
        backImage,
        tags,
        updatedAt: now
      }));
      const allCards = await reqPromise(cardStore.getAll());
      const noteCards = allCards.filter(c => c.noteId === id);
      for (const c of noteCards) {
        if (deckId && c.deckId !== deckId) {
          await reqPromise(cardStore.put({ ...c, deckId }));
        }
      }
      if (isCloze) {
        const existingOrds = new Set(noteCards.map(c => c.templateOrdinal));
        const clozeNums = extractClozeNumbers(front);
        for (const num of clozeNums) {
          const ord = num - 1;
          if (!existingOrds.has(ord)) {
            await reqPromise(cardStore.add({
              noteId: id,
              deckId: deckId || noteCards[0]?.deckId,
              templateOrdinal: ord,
              state: CardState.NEW,
              queue: CardQueue.NORMAL,
              dueAt: now,
              stability: 0,
              difficulty: 0,
              elapsedDays: 0,
              scheduledDays: 0,
              reps: 0,
              lapses: 0,
              learningStepIndex: 0,
              lastReviewAt: null,
              flag: 0
            }));
          }
        }
      }
      return id;
    }

    const noteId = await reqPromise(noteStore.add({
      noteType: actualType,
      front: front.trim(),
      back: back.trim(),
      frontImage,
      backImage,
      tags,
      createdAt: now,
      updatedAt: now
    }));

    const ordinals = isCloze
      ? (extractClozeNumbers(front).map(n => n - 1).length ? extractClozeNumbers(front).map(n => n - 1) : [0])
      : (actualType === 'reversed' ? [0, 1] : [0]);

    for (const ord of ordinals) {
      await reqPromise(cardStore.add({
        noteId,
        deckId,
        templateOrdinal: ord,
        state: CardState.NEW,
        queue: CardQueue.NORMAL,
        dueAt: now,
        stability: 0,
        difficulty: 0,
        elapsedDays: 0,
        scheduledDays: 0,
        reps: 0,
        lapses: 0,
        learningStepIndex: 0,
        lastReviewAt: null,
        flag: 0
      }));
    }
    return noteId;
  });
}

export async function importRowsIntoDeck(deckId, rows) {
  const now = Date.now();
  let cardCount = 0;
  await tx(['notes', 'cards'], 'readwrite', async t => {
    const noteStore = t.objectStore('notes');
    const cardStore = t.objectStore('cards');
    for (const r of rows) {
      const isCloze = r.isCloze || hasCloze(r.front);
      const noteId = await reqPromise(noteStore.add({
        noteType: isCloze ? 'cloze' : 'basic',
        front: r.front,
        back: r.back || '',
        frontImage: r.frontImage || '',
        backImage: r.backImage || '',
        tags: r.tags || [],
        createdAt: now,
        updatedAt: now
      }));
      const ordinals = isCloze
        ? (extractClozeNumbers(r.front).map(n => n - 1).length ? extractClozeNumbers(r.front).map(n => n - 1) : [0])
        : [0];
      for (const ord of ordinals) {
        await reqPromise(cardStore.add({
          noteId, deckId, templateOrdinal: ord,
          state: CardState.NEW, queue: CardQueue.NORMAL, dueAt: now,
          stability: 0, difficulty: 0, elapsedDays: 0, scheduledDays: 0,
          reps: 0, lapses: 0, learningStepIndex: 0, lastReviewAt: null, flag: 0
        }));
        cardCount++;
      }
    }
  });
  return cardCount;
}

export async function updateCardAndLog(updatedCard, logEntry) {
  return tx(['cards', 'reviewLogs'], 'readwrite', async t => {
    await reqPromise(t.objectStore('cards').put(updatedCard));
    const logId = await reqPromise(t.objectStore('reviewLogs').add(logEntry));
    return logId;
  });
}

export async function undoReview(previousCard, logId) {
  return tx(['cards', 'reviewLogs'], 'readwrite', async t => {
    await reqPromise(t.objectStore('cards').put(previousCard));
    if (logId) await reqPromise(t.objectStore('reviewLogs').delete(logId));
  });
}

export async function updateCard(card) {
  return tx(['cards'], 'readwrite', t => reqPromise(t.objectStore('cards').put(card)));
}

export async function deleteNote(noteId) {
  const cards = (await getAll('cards')).filter(c => c.noteId === noteId);
  const cardIds = new Set(cards.map(c => c.id));
  const logs = (await getAll('reviewLogs')).filter(l => cardIds.has(l.cardId));
  return tx(['notes', 'cards', 'reviewLogs'], 'readwrite', t => {
    t.objectStore('notes').delete(noteId);
    for (const c of cards) t.objectStore('cards').delete(c.id);
    for (const l of logs) t.objectStore('reviewLogs').delete(l.id);
  });
}

export async function exportFullBackup() {
  const [decks, notes, cards, reviewLogs] = await Promise.all([
    getAll('decks'), getAll('notes'), getAll('cards'), getAll('reviewLogs')
  ]);
  return JSON.stringify({ version: 2, exportedAt: Date.now(), decks, notes, cards, reviewLogs }, null, 2);
}

export async function restoreFullBackup(jsonText) {
  const data = JSON.parse(jsonText);
  if (!Array.isArray(data.decks) || !Array.isArray(data.notes) || !Array.isArray(data.cards)) {
    throw new Error('File backup không đúng định dạng FlipMe');
  }
  await tx(['decks', 'notes', 'cards', 'reviewLogs'], 'readwrite', async t => {
    for (const s of ['decks', 'notes', 'cards', 'reviewLogs']) {
      t.objectStore(s).clear();
    }
    for (const d of data.decks) t.objectStore('decks').put(d);
    for (const n of data.notes) t.objectStore('notes').put(n);
    for (const c of data.cards) t.objectStore('cards').put(c);
    for (const l of (data.reviewLogs || [])) t.objectStore('reviewLogs').put(l);
  });
  return data.cards.length;
}

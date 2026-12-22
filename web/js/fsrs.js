// Pure JS FSRS-5 Scheduler matching FlipMe Android
export const Rating = { AGAIN: 1, HARD: 2, GOOD: 3, EASY: 4 };
export const CardState = { NEW: 0, LEARNING: 1, REVIEW: 2, RELEARNING: 3 };
export const CardQueue = { NORMAL: 0, BURIED: -1, SUSPENDED: -2 };

const MINUTE_MS = 60_000;
const HOUR_MS = 60 * MINUTE_MS;
const DAY_MS = 24 * HOUR_MS;
const DECAY = -0.5;
const FACTOR = 19 / 81;

const DEFAULT_WEIGHTS = [
  0.40255, 1.18385, 3.173, 15.69105,
  7.1949, 0.5345, 1.4604, 0.0046,
  1.54575, 0.1192, 1.01925, 1.9395,
  0.11, 0.29605, 2.2698, 0.2315,
  2.9898, 0.51655, 0.6621
];

export function formatDurationMs(ms) {
  if (ms < MINUTE_MS) return '<1m';
  if (ms < HOUR_MS) return `${Math.max(1, Math.round(ms / MINUTE_MS))}m`;
  if (ms < DAY_MS) return `${Math.max(1, Math.round(ms / HOUR_MS))}h`;
  return formatDays(Math.max(1, Math.round(ms / DAY_MS)));
}

export function formatDays(days) {
  if (days < 30) return `${days}d`;
  if (days < 365) {
    const m = days / 30;
    return m >= 10 ? `${Math.round(m)}mo` : `${m.toFixed(1).replace('.0', '')}mo`;
  }
  const y = days / 365;
  return `${y.toFixed(1).replace('.0', '')}y`;
}

function initS(rating, w) { return Math.max(w[rating - 1], 0.1); }
function constrainD(d) { return Math.min(10, Math.max(1, d)); }
function initD(rating, w) { return constrainD(w[4] - Math.exp(w[5] * (rating - 1)) + 1); }
function nextD(d, rating, w) {
  const delta = -w[6] * (rating - 3);
  const damped = d + delta * (10 - d) / 9;
  return constrainD(w[7] * initD(Rating.EASY, w) + (1 - w[7]) * damped);
}
function forgettingCurve(elapsedDays, s) {
  return Math.pow(1 + FACTOR * elapsedDays / Math.max(s, 0.1), DECAY);
}
function nextRecallS(d, s, r, rating, w) {
  const hardPen = rating === Rating.HARD ? w[15] : 1;
  const easyBon = rating === Rating.EASY ? w[16] : 1;
  const f = Math.exp(w[8]) * (11 - d) * Math.pow(s, -w[9]) * (Math.exp((1 - r) * w[10]) - 1) * hardPen * easyBon;
  return Math.max(0.1, s * (f + 1));
}
function nextForgetS(d, s, r, w) {
  const sMin = s / Math.exp(w[17] * w[18]);
  const ns = w[11] * Math.pow(d, -w[12]) * (Math.pow(s + 1, w[13]) - 1) * Math.exp((1 - r) * w[14]);
  return Math.max(0.1, Math.min(ns, sMin));
}
function shortTermS(s, rating, w) {
  return Math.max(0.1, s * Math.exp(w[17] * (rating - 3 + w[18])));
}
function nextInterval(s, desiredRetention = 0.9, maxDays = 36500) {
  const raw = s / FACTOR * (Math.pow(desiredRetention, 1 / DECAY) - 1);
  return Math.min(maxDays, Math.max(1, Math.round(raw)));
}

export function previewAll(card, now = Date.now(), opts = {}) {
  return {
    [Rating.AGAIN]: scheduleCard(card, Rating.AGAIN, now, opts),
    [Rating.HARD]: scheduleCard(card, Rating.HARD, now, opts),
    [Rating.GOOD]: scheduleCard(card, Rating.GOOD, now, opts),
    [Rating.EASY]: scheduleCard(card, Rating.EASY, now, opts)
  };
}

export function scheduleCard(card, rating, now = Date.now(), opts = {}) {
  const w = DEFAULT_WEIGHTS;
  const retention = opts.desiredRetention ?? 0.9;
  const learningSteps = opts.learningSteps ?? [1, 10];
  const relearningSteps = opts.relearningSteps ?? [10];

  const elapsedDays = card.lastReviewAt && card.state !== CardState.NEW
    ? Math.max(0, Math.floor((now - card.lastReviewAt) / DAY_MS))
    : 0;

  if (card.state === CardState.NEW) {
    const s0 = initS(rating, w);
    const d0 = initD(rating, w);
    if (rating === Rating.AGAIN) {
      const delay = (learningSteps[0] ?? 1) * MINUTE_MS;
      return { rating, nextState: CardState.LEARNING, nextDueAt: now + delay, nextStability: s0, nextDifficulty: d0, elapsedDays: 0, scheduledDays: 0, nextLearningStepIndex: 0, nextReps: card.reps + 1, nextLapses: card.lapses, displayInterval: formatDurationMs(delay) };
    }
    if (rating === Rating.HARD) {
      const mins = learningSteps.length >= 2 ? Math.round((learningSteps[0] + learningSteps[1]) / 2) : 5;
      const delay = mins * MINUTE_MS;
      return { rating, nextState: CardState.LEARNING, nextDueAt: now + delay, nextStability: s0, nextDifficulty: d0, elapsedDays: 0, scheduledDays: 0, nextLearningStepIndex: 0, nextReps: card.reps + 1, nextLapses: card.lapses, displayInterval: formatDurationMs(delay) };
    }
    if (rating === Rating.GOOD && learningSteps.length >= 2) {
      const delay = learningSteps[1] * MINUTE_MS;
      return { rating, nextState: CardState.LEARNING, nextDueAt: now + delay, nextStability: s0, nextDifficulty: d0, elapsedDays: 0, scheduledDays: 0, nextLearningStepIndex: 1, nextReps: card.reps + 1, nextLapses: card.lapses, displayInterval: formatDurationMs(delay) };
    }
    const days = nextInterval(s0, retention);
    return { rating, nextState: CardState.REVIEW, nextDueAt: now + days * DAY_MS, nextStability: s0, nextDifficulty: d0, elapsedDays: 0, scheduledDays: days, nextLearningStepIndex: 0, nextReps: card.reps + 1, nextLapses: card.lapses, displayInterval: formatDays(days) };
  }

  if (card.state === CardState.LEARNING || card.state === CardState.RELEARNING) {
    const isRelearn = card.state === CardState.RELEARNING;
    const steps = isRelearn ? relearningSteps : learningSteps;
    const curS = card.stability > 0 ? card.stability : initS(rating, w);
    const curD = card.difficulty > 0 ? card.difficulty : initD(rating, w);
    const nd = nextD(curD, rating, w);
    const ns = elapsedDays === 0
      ? shortTermS(curS, rating, w)
      : (rating === Rating.AGAIN ? nextForgetS(nd, curS, forgettingCurve(elapsedDays, curS), w) : nextRecallS(nd, curS, forgettingCurve(elapsedDays, curS), rating, w));

    if (rating === Rating.AGAIN) {
      const delay = (steps[0] ?? 1) * MINUTE_MS;
      return { rating, nextState: card.state, nextDueAt: now + delay, nextStability: ns, nextDifficulty: nd, elapsedDays, scheduledDays: 0, nextLearningStepIndex: 0, nextReps: card.reps + 1, nextLapses: card.lapses, displayInterval: formatDurationMs(delay) };
    }
    if (rating === Rating.HARD) {
      const idx = Math.min(card.learningStepIndex || 0, Math.max(0, steps.length - 1));
      const delay = (steps[idx] ?? 5) * MINUTE_MS;
      return { rating, nextState: card.state, nextDueAt: now + delay, nextStability: ns, nextDifficulty: nd, elapsedDays, scheduledDays: 0, nextLearningStepIndex: idx, nextReps: card.reps + 1, nextLapses: card.lapses, displayInterval: formatDurationMs(delay) };
    }
    if (rating === Rating.GOOD) {
      const nextIdx = (card.learningStepIndex || 0) + 1;
      if (nextIdx < steps.length) {
        const delay = steps[nextIdx] * MINUTE_MS;
        return { rating, nextState: card.state, nextDueAt: now + delay, nextStability: ns, nextDifficulty: nd, elapsedDays, scheduledDays: 0, nextLearningStepIndex: nextIdx, nextReps: card.reps + 1, nextLapses: card.lapses, displayInterval: formatDurationMs(delay) };
      }
      const days = nextInterval(ns, retention);
      return { rating, nextState: CardState.REVIEW, nextDueAt: now + days * DAY_MS, nextStability: ns, nextDifficulty: nd, elapsedDays, scheduledDays: days, nextLearningStepIndex: 0, nextReps: card.reps + 1, nextLapses: card.lapses, displayInterval: formatDays(days) };
    }
    const easyDays = nextInterval(ns, retention) + 1;
    return { rating, nextState: CardState.REVIEW, nextDueAt: now + easyDays * DAY_MS, nextStability: ns, nextDifficulty: nd, elapsedDays, scheduledDays: easyDays, nextLearningStepIndex: 0, nextReps: card.reps + 1, nextLapses: card.lapses, displayInterval: formatDays(easyDays) };
  }

  // REVIEW
  const s = Math.max(0.1, card.stability);
  const d = constrainD(card.difficulty);
  const r = forgettingCurve(elapsedDays, s);
  const nd = nextD(d, rating, w);

  if (rating === Rating.AGAIN) {
    const ns = nextForgetS(nd, s, r, w);
    const delay = (relearningSteps[0] ?? 10) * MINUTE_MS;
    return { rating, nextState: CardState.RELEARNING, nextDueAt: now + delay, nextStability: ns, nextDifficulty: nd, elapsedDays, scheduledDays: 0, nextLearningStepIndex: 0, nextReps: card.reps + 1, nextLapses: card.lapses + 1, displayInterval: formatDurationMs(delay) };
  }

  const hardS = nextRecallS(nd, s, r, Rating.HARD, w);
  const goodS = nextRecallS(nd, s, r, Rating.GOOD, w);
  const easyS = nextRecallS(nd, s, r, Rating.EASY, w);

  let hardDays = nextInterval(hardS, retention);
  let goodDays = nextInterval(goodS, retention);
  hardDays = Math.min(hardDays, goodDays);
  goodDays = Math.max(goodDays, hardDays + 1);
  const easyDays = Math.max(nextInterval(easyS, retention), goodDays + 1);

  const [finalS, finalDays] = rating === Rating.HARD ? [hardS, hardDays] : rating === Rating.GOOD ? [goodS, goodDays] : [easyS, easyDays];
  return { rating, nextState: CardState.REVIEW, nextDueAt: now + finalDays * DAY_MS, nextStability: finalS, nextDifficulty: nd, elapsedDays, scheduledDays: finalDays, nextLearningStepIndex: 0, nextReps: card.reps + 1, nextLapses: card.lapses, displayInterval: formatDays(finalDays) };
}

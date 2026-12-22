const CATEGORY_LABELS = {
  'ngoai-ngu': 'Ngoại ngữ',
  'languages': 'Ngoại ngữ',
  'english': 'Tiếng Anh',
  'y-khoa': 'Y khoa',
  'medicine': 'Y khoa',
  'luat': 'Luật',
  'law': 'Luật',
  'it': 'Công nghệ IT',
  'tech': 'Công nghệ IT',
  'kinh-te': 'Kinh tế',
  'tai-chinh': 'Tài chính',
  'lich-su': 'Lịch sử',
  'ky-nang-hoc': 'Kỹ năng học',
  'khoa-hoc': 'Khoa học',
  'vo-thuat': 'Võ thuật'
};

function prettifyCategory(folder) {
  const key = folder.trim().toLowerCase().replace(/_/g, '-');
  if (CATEGORY_LABELS[key]) return CATEGORY_LABELS[key];
  const clean = folder.replace(/[_-]+/g, ' ').trim();
  return clean.charAt(0).toUpperCase() + clean.slice(1);
}

function encodeRawUrl(cleanRepo, branch, path) {
  const encodedPath = path.replace(/^\//, '').split('/').map(encodeURIComponent).join('/');
  return `https://raw.githubusercontent.com/${cleanRepo}/${encodeURIComponent(branch)}/${encodedPath}`;
}

// Recursively scans decks/** via GitHub Trees API (1 single call, auto-categorized by subfolder!)
export async function fetchGitHubDecks(repo, branch = 'main', token = '') {
  const cleanRepo = repo.trim().replace(/^https:\/\/github\.com\//, '').replace(/\/$/, '');
  if (!cleanRepo.includes('/')) throw new Error('Repo phải có dạng username/ten-repo');

  const headers = { Accept: 'application/vnd.github+json' };
  if (token.trim()) headers.Authorization = `Bearer ${token.trim()}`;

  const res = await fetch(`https://api.github.com/repos/${cleanRepo}/git/trees/${encodeURIComponent(branch)}?recursive=1`, { headers });
  if (!res.ok) throw new Error(`HTTP ${res.status}: Không quét được thư mục decks/`);
  const data = await res.json();
  const blobs = (data.tree || []).filter(item => item.type === 'blob' && item.path.startsWith('decks/'));

  const catalogMap = new Map();
  if (blobs.some(b => b.path.toLowerCase() === 'decks/catalog.json')) {
    try {
      const catRes = await fetch(encodeRawUrl(cleanRepo, branch, 'decks/catalog.json'));
      if (catRes.ok) {
        const cat = await catRes.json();
        for (const item of (cat.decks || [])) {
          catalogMap.set(item.file.replace(/^\//, ''), item);
        }
      }
    } catch (_) { /* optional */ }
  }

  const supported = new Set(['csv', 'tsv', 'txt', 'apkg', 'zip']);
  return blobs
    .filter(b => {
      const fileName = b.path.split('/').pop();
      const ext = fileName.split('.').pop().toLowerCase();
      return supported.has(ext) && fileName.toLowerCase() !== 'readme.txt';
    })
    .map(b => {
      const rel = b.path.replace(/^decks\//, '');
      const parts = rel.split('/');
      const fileName = parts[parts.length - 1];
      const folderCategory = parts.length >= 2 ? prettifyCategory(parts[0]) : 'Chung';
      const ext = fileName.split('.').pop().toLowerCase();
      const meta = catalogMap.get(b.path.replace(/^\//, ''));
      const prettyName = fileName.replace(/\.[^.]+$/, '').replace(/[_-]+/g, ' ').trim();
      return {
        id: b.path,
        name: meta?.name || (prettyName.charAt(0).toUpperCase() + prettyName.slice(1)),
        description: meta?.description || `Tự động quét từ GitHub • ${formatBytes(b.size || 0)}`,
        downloadUrl: encodeRawUrl(cleanRepo, branch, b.path),
        format: meta?.format || ext,
        category: (meta?.category && meta.category !== 'Chung') ? meta.category : folderCategory,
        cardCount: meta?.cardCount || 0,
        tags: meta?.tags || [ext]
      };
    })
    .sort((a, b) => a.category.localeCompare(b.category) || a.name.localeCompare(b.name));
}

export async function downloadTextFile(url) {
  const res = await fetch(url);
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res.text();
}

export async function downloadBinaryFile(url) {
  const res = await fetch(url);
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return res.arrayBuffer();
}

function formatBytes(b) {
  if (b < 1024) return `${b} B`;
  if (b < 1024 * 1024) return `${Math.round(b / 1024)} KB`;
  return `${(b / (1024 * 1024)).toFixed(1)} MB`;
}

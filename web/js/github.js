// Auto-scans decks/ on GitHub via Contents API (supports .csv, .tsv, .txt)
export async function fetchGitHubDecks(repo, branch = 'main', token = '') {
  const cleanRepo = repo.trim().replace(/^https:\/\/github\.com\//, '').replace(/\/$/, '');
  if (!cleanRepo.includes('/')) throw new Error('Repo phải có dạng username/ten-repo');

  const headers = { Accept: 'application/vnd.github+json' };
  if (token.trim()) headers.Authorization = `Bearer ${token.trim()}`;

  const res = await fetch(`https://api.github.com/repos/${cleanRepo}/contents/decks?ref=${encodeURIComponent(branch)}`, { headers });
  if (!res.ok) throw new Error(`HTTP ${res.status}: Không tìm thấy thư mục decks/`);
  const files = (await res.json()).filter(f => f.type === 'file');

  const catalogMap = new Map();
  const catFile = files.find(f => f.name.toLowerCase() === 'catalog.json');
  if (catFile && catFile.download_url) {
    try {
      const catRes = await fetch(catFile.download_url);
      if (catRes.ok) {
        const cat = await catRes.json();
        for (const item of (cat.decks || [])) {
          catalogMap.set(item.file.replace(/^\//, ''), item);
        }
      }
    } catch (_) { /* optional */ }
  }

  const supported = new Set(['csv', 'tsv', 'txt', 'apkg']);
  return files
    .filter(f => {
      const ext = f.name.split('.').pop().toLowerCase();
      return supported.has(ext) && f.name.toLowerCase() !== 'readme.txt';
    })
    .map(f => {
      const ext = f.name.split('.').pop().toLowerCase();
      const meta = catalogMap.get(f.path.replace(/^\//, ''));
      const prettyName = f.name.replace(/\.[^.]+$/, '').replace(/[_-]+/g, ' ').trim();
      return {
        id: f.path,
        name: meta?.name || (prettyName.charAt(0).toUpperCase() + prettyName.slice(1)),
        description: meta?.description || `Tự động quét từ GitHub • ${formatBytes(f.size)}`,
        downloadUrl: f.download_url,
        format: ext,
        cardCount: meta?.cardCount || 0,
        tags: meta?.tags || [ext]
      };
    });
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

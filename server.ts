import express from 'express';
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import crypto from 'node:crypto';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import type { Request, Response } from 'express';

const execFileAsync = promisify(execFile);

const PORT = Number(process.env.PORT || 3000);
const ROOT_DIR = process.cwd();
const DATA_DIR = path.resolve(ROOT_DIR, 'data');
const MODELS_ROOT = path.resolve(DATA_DIR, 'models');
const CATALOG_PATH = path.resolve(DATA_DIR, 'models-catalog.json');
const IS_PROD = process.env.NODE_ENV === 'production';

fs.mkdirSync(MODELS_ROOT, { recursive: true });

// ---------------------------------------------------------------------------
// Types (plain interfaces only so Node 22 native TS stripping runs cleanly)
// ---------------------------------------------------------------------------

interface HfSibling {
  rfilename: string;
  size?: number;
  lfs?: { oid?: string; size?: number };
}

interface HfModelDetails {
  id: string;
  author?: string;
  pipeline_tag?: string;
  lastModified?: string;
  tags?: string[];
  siblings?: HfSibling[];
  gated?: boolean | string;
}

interface BundleFileRecord {
  rfilename: string;
  format: string;
  sizeBytes: number;
  downloadedBytes: number;
  status: 'queued' | 'downloading' | 'completed' | 'failed';
  localPath: string;
  sha256?: string;
  error?: string;
}

interface ModelBundleRecord {
  id: string; // safe repo slug
  repoId: string;
  pipelineTag: string;
  lastModified: string;
  bundleMode: 'complete' | 'all' | 'custom';
  primaryFormat: string;
  runtimeEngine: 'transformers' | 'gguf' | 'weights' | 'metadata';
  status: 'queued' | 'downloading' | 'completed' | 'paused' | 'failed';
  totalBytes: number;
  downloadedBytes: number;
  fileCount: number;
  completedFiles: number;
  directory: string;
  files: BundleFileRecord[];
  runtimeNote: string;
  errorMessage?: string;
  autoUpdate: boolean;
  createdAt: number;
  updatedAt: number;
}

// ---------------------------------------------------------------------------
// Catalog Persistence & Safe Path Resolution
// ---------------------------------------------------------------------------

function safeRepoSlug(repoId: string): string {
  const cleaned = repoId
    .trim()
    .replace(/[^a-zA-Z0-9._/-]/g, '')
    .replace(/\.\.+/g, '.')
    .replace(/^\/+|\/+$/g, '')
    .replace(/\//g, '__');
  if (!cleaned || cleaned.length > 180) {
    throw new Error('Invalid repository identifier.');
  }
  return cleaned;
}

function resolveInside(baseDir: string, relPath: string): string {
  const cleaned = relPath.replace(/^\/+/, '').replace(/\\/g, '/');
  if (!cleaned || cleaned.includes('\0')) {
    throw new Error('Invalid file path.');
  }
  const resolvedBase = path.resolve(baseDir);
  const resolvedTarget = path.resolve(resolvedBase, cleaned);
  if (resolvedTarget !== resolvedBase && !resolvedTarget.startsWith(resolvedBase + path.sep)) {
    throw new Error('Blocked unsafe path outside storage directory.');
  }
  return resolvedTarget;
}

function loadCatalog(): ModelBundleRecord[] {
  try {
    if (!fs.existsSync(CATALOG_PATH)) return [];
    const raw = fs.readFileSync(CATALOG_PATH, 'utf8');
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

let catalog: ModelBundleRecord[] = loadCatalog().map((item) => {
  // Recover interrupted downloads gracefully on restart
  if (item.status === 'downloading') {
    return {
      ...item,
      status: 'paused',
      files: item.files.map((f) =>
        f.status === 'downloading' ? { ...f, status: 'queued' } : f
      ),
    };
  }
  return item;
});

function saveCatalog(): void {
  try {
    fs.mkdirSync(DATA_DIR, { recursive: true });
    fs.writeFileSync(CATALOG_PATH, JSON.stringify(catalog, null, 2), 'utf8');
  } catch {
    // ignore write failures gracefully
  }
}

function upsertBundle(bundle: ModelBundleRecord): void {
  const idx = catalog.findIndex((b) => b.id === bundle.id);
  if (idx >= 0) {
    catalog[idx] = bundle;
  } else {
    catalog.unshift(bundle);
  }
  saveCatalog();
}

const activeDownloads = new Map<string, AbortController>();

// ---------------------------------------------------------------------------
// Complete Model Bundle Planning
// ---------------------------------------------------------------------------

function formatOfFile(rfilename: string): string {
  const l = rfilename.toLowerCase();
  if (l.endsWith('.gguf')) return 'GGUF';
  if (l.endsWith('.onnx') || l.endsWith('.onnx_data')) return 'ONNX';
  if (l.endsWith('.safetensors')) return 'Safetensors';
  if (l.endsWith('.litertlm')) return 'LiteRT';
  if (l.endsWith('.task')) return 'MediaPipe';
  if (l.endsWith('.tflite')) return 'TFLite';
  if (l.endsWith('.bin') || l.endsWith('.pt') || l.endsWith('.pth')) return 'Weights';
  if (l.endsWith('.json') || l.endsWith('.model') || l.endsWith('.txt')) return 'Config';
  return 'File';
}

function isSetupConfigFile(rfilename: string): boolean {
  const lower = rfilename.toLowerCase();
  const base = path.posix.basename(lower);
  if (
    base === 'config.json' ||
    base === 'generation_config.json' ||
    base === 'tokenizer.json' ||
    base === 'tokenizer_config.json' ||
    base === 'tokenizer.model' ||
    base === 'vocab.json' ||
    base === 'vocab.txt' ||
    base === 'merges.txt' ||
    base === 'added_tokens.json' ||
    base === 'special_tokens_map.json' ||
    base === 'chat_template.json' ||
    base === 'preprocessor_config.json' ||
    base === 'processor_config.json' ||
    base === 'model.safetensors.index.json' ||
    base === 'pytorch_model.bin.index.json' ||
    base === 'quantize_config.json' ||
    base === 'sentencepiece.bpe.model' ||
    base === 'spiece.model' ||
    base === 'readme.md' ||
    base === 'modules.json' ||
    base === 'config_sentence_transformers.json' ||
    base.endsWith('.index.json') ||
    base.endsWith('tokenizer.json')
  ) {
    return true;
  }
  return false;
}

function selectShardGroup(candidates: HfSibling[], preferred?: HfSibling): HfSibling[] {
  if (!preferred) return candidates;
  const match = preferred.rfilename.match(/^(.*)-(\d{5})-of-(\d{5})(\.[^.]+)$/i);
  if (!match) return [preferred];
  const prefix = match[1].toLowerCase();
  const ext = match[4].toLowerCase();
  return candidates.filter((s) => {
    const m = s.rfilename.match(/^(.*)-(\d{5})-of-(\d{5})(\.[^.]+)$/i);
    return m && m[1].toLowerCase() === prefix && m[4].toLowerCase() === ext;
  });
}

function buildCompleteBundleFiles(
  siblings: HfSibling[],
  mode: 'complete' | 'all' | 'custom',
  selectedFiles?: string[],
  preferredQuantFile?: string
): {
  files: HfSibling[];
  primaryFormat: string;
  runtimeEngine: ModelBundleRecord['runtimeEngine'];
} {
  if (mode === 'all') {
    const nonGit = siblings.filter((s) => !s.rfilename.startsWith('.git'));
    const hasOnnx = nonGit.some((s) => s.rfilename.toLowerCase().endsWith('.onnx'));
    const hasGguf = nonGit.some((s) => s.rfilename.toLowerCase().endsWith('.gguf'));
    return {
      files: nonGit,
      primaryFormat: hasGguf ? 'GGUF' : hasOnnx ? 'ONNX' : 'Complete Repo',
      runtimeEngine: hasOnnx ? 'transformers' : hasGguf ? 'gguf' : 'weights',
    };
  }

  if (mode === 'custom' && selectedFiles && selectedFiles.length > 0) {
    const pickedSet = new Set(selectedFiles);
    const chosen = new Map<string, HfSibling>();
    for (const s of siblings) {
      if (pickedSet.has(s.rfilename) || isSetupConfigFile(s.rfilename)) {
        chosen.set(s.rfilename, s);
      }
    }
    const list = Array.from(chosen.values());
    const hasOnnx = list.some((s) => s.rfilename.toLowerCase().endsWith('.onnx'));
    const hasGguf = list.some((s) => s.rfilename.toLowerCase().endsWith('.gguf'));
    return {
      files: list,
      primaryFormat: hasGguf ? 'GGUF' : hasOnnx ? 'ONNX' : 'Custom Bundle',
      runtimeEngine: hasOnnx ? 'transformers' : hasGguf ? 'gguf' : 'weights',
    };
  }

  // "complete" mode: download ALL config/tokenizer/setup files + complete runnable weight set
  const chosen = new Map<string, HfSibling>();
  for (const s of siblings) {
    if (isSetupConfigFile(s.rfilename)) {
      chosen.set(s.rfilename, s);
    }
  }

  // Check ONNX / Transformers.js first (runs natively inside Kelvin's built-in backend!)
  const onnxFiles = siblings.filter((s) => {
    const l = s.rfilename.toLowerCase();
    return l.endsWith('.onnx') || l.endsWith('.onnx_data');
  });

  // Check GGUF files
  const allGgufs = siblings.filter((s) => s.rfilename.toLowerCase().endsWith('.gguf'));
  const mainGgufs = allGgufs.filter((s) => !s.rfilename.toLowerCase().includes('mmproj'));
  const mmprojs = allGgufs.filter((s) => s.rfilename.toLowerCase().includes('mmproj'));

  // Check Safetensors / bin weights
  const safetensors = siblings.filter((s) => s.rfilename.toLowerCase().endsWith('.safetensors'));
  const binWeights = siblings.filter((s) => {
    const l = s.rfilename.toLowerCase();
    return l.endsWith('.bin') || l.endsWith('.pt') || l.endsWith('.pth');
  });

  if (preferredQuantFile && mainGgufs.some((g) => g.rfilename === preferredQuantFile)) {
    const pref = mainGgufs.find((g) => g.rfilename === preferredQuantFile)!;
    for (const f of selectShardGroup(mainGgufs, pref)) chosen.set(f.rfilename, f);
    for (const mp of mmprojs) chosen.set(mp.rfilename, mp);
    return {
      files: Array.from(chosen.values()),
      primaryFormat: 'GGUF',
      runtimeEngine: 'gguf',
    };
  }

  if (onnxFiles.length > 0) {
    // Prefer quantized q4/q8/int8 ONNX files when multiple variants exist, plus matching .onnx_data
    const q4 = onnxFiles.filter((s) => /(^|[_.-])(q4|q4f16|int4)([_.-]|$)/i.test(s.rfilename));
    const q8 = onnxFiles.filter((s) => /(^|[_.-])(quantized|q8|int8|uint8)([_.-]|$)/i.test(s.rfilename));
    const pickOnnx =
      onnxFiles.length <= 6
        ? onnxFiles
        : q4.length > 0
        ? q4
        : q8.length > 0
        ? q8
        : onnxFiles.filter((s) => !/fp16|bnb4/i.test(s.rfilename));

    for (const f of pickOnnx) chosen.set(f.rfilename, f);
    // Include any config json under onnx/ subfolder too
    for (const s of siblings) {
      if (s.rfilename.toLowerCase().startsWith('onnx/') && s.rfilename.toLowerCase().endsWith('.json')) {
        chosen.set(s.rfilename, s);
      }
    }
    return {
      files: Array.from(chosen.values()),
      primaryFormat: 'ONNX',
      runtimeEngine: 'transformers',
    };
  }

  if (mainGgufs.length > 0) {
    const preferred =
      mainGgufs.find((g) => g.rfilename.toLowerCase().includes('q4_k_m')) ||
      mainGgufs.find((g) => g.rfilename.toLowerCase().includes('q4_k_s')) ||
      mainGgufs.find((g) => g.rfilename.toLowerCase().includes('q4_0')) ||
      [...mainGgufs].sort((a, b) => {
        const sa = a.size ?? a.lfs?.size ?? Number.MAX_SAFE_INTEGER;
        const sb = b.size ?? b.lfs?.size ?? Number.MAX_SAFE_INTEGER;
        return sa - sb;
      })[0];

    for (const f of selectShardGroup(mainGgufs, preferred)) chosen.set(f.rfilename, f);
    // Always grab mmproj vision projector if present so multimodal GGUF works completely
    for (const mp of mmprojs) chosen.set(mp.rfilename, mp);
    return {
      files: Array.from(chosen.values()),
      primaryFormat: 'GGUF',
      runtimeEngine: 'gguf',
    };
  }

  if (safetensors.length > 0) {
    for (const f of safetensors) chosen.set(f.rfilename, f);
    return {
      files: Array.from(chosen.values()),
      primaryFormat: 'Safetensors',
      runtimeEngine: 'weights',
    };
  }

  if (binWeights.length > 0) {
    for (const f of binWeights) chosen.set(f.rfilename, f);
    return {
      files: Array.from(chosen.values()),
      primaryFormat: 'Weights',
      runtimeEngine: 'weights',
    };
  }

  // Fallback: take all non-dot files if repo has no standard weight extension
  for (const s of siblings) {
    if (!s.rfilename.startsWith('.git')) chosen.set(s.rfilename, s);
  }
  return {
    files: Array.from(chosen.values()),
    primaryFormat: 'Model',
    runtimeEngine: 'metadata',
  };
}

function buildRuntimeNote(engine: ModelBundleRecord['runtimeEngine'], format: string): string {
  if (engine === 'transformers') {
    return 'Complete ONNX/Transformers bundle ready. Click "Load in Kelvin" to run directly on Kelvin\'s built-in backend.';
  }
  if (engine === 'gguf') {
    return 'Complete GGUF bundle (weights + shards + projector/config). Loads via Kelvin\'s built-in llama.cpp runner when node-llama-cpp or llama-server is available.';
  }
  if (format === 'Safetensors' || engine === 'weights') {
    return 'Complete weights + tokenizer/config bundle saved on disk. Requires a Python transformers / llama.cpp conversion or compatible runtime to execute.';
  }
  return 'Complete repository files saved on Kelvin backend disk.';
}

async function computeFileSha256(filePath: string): Promise<string> {
  return new Promise((resolve, reject) => {
    const hash = crypto.createHash('sha256');
    const stream = fs.createReadStream(filePath);
    stream.on('data', (chunk) => hash.update(chunk));
    stream.on('end', () => resolve(hash.digest('hex')));
    stream.on('error', reject);
  });
}

async function runBundleDownload(
  bundle: ModelBundleRecord,
  hfToken: string | undefined,
  controller: AbortController
): Promise<void> {
  const headers: Record<string, string> = {};
  if (hfToken) headers['Authorization'] = `Bearer ${hfToken}`;

  bundle.status = 'downloading';
  bundle.errorMessage = undefined;
  bundle.updatedAt = Date.now();
  upsertBundle(bundle);

  let completedCount = 0;
  let totalDownloaded = 0;

  try {
    for (const fileRec of bundle.files) {
      if (controller.signal.aborted) {
        throw new DOMException('Paused by user', 'AbortError');
      }

      const targetPath = resolveInside(bundle.directory, fileRec.rfilename);
      const partPath = `${targetPath}.part`;
      fs.mkdirSync(path.dirname(targetPath), { recursive: true });

      // Skip already-completed files on resume
      if (fs.existsSync(targetPath) && fileRec.status === 'completed') {
        const stat = fs.statSync(targetPath);
        fileRec.downloadedBytes = stat.size;
        fileRec.sizeBytes = stat.size || fileRec.sizeBytes;
        totalDownloaded += stat.size;
        completedCount++;
        continue;
      }

      fileRec.status = 'downloading';
      fileRec.error = undefined;
      bundle.updatedAt = Date.now();
      upsertBundle(bundle);

      const url = `https://huggingface.co/${bundle.repoId}/resolve/main/${fileRec.rfilename
        .split('/')
        .map(encodeURIComponent)
        .join('/')}?download=true`;

      const resp = await fetch(url, {
        headers,
        redirect: 'follow',
        signal: controller.signal,
      });

      if (!resp.ok || !resp.body) {
        const hint =
          resp.status === 401 || resp.status === 403
            ? 'Gated or private repo. Save a Hugging Face token in Settings.'
            : `HTTP ${resp.status}`;
        fileRec.status = 'failed';
        fileRec.error = hint;
        throw new Error(`Failed downloading ${fileRec.rfilename}: ${hint}`);
      }

      const contentLen = Number(resp.headers.get('content-length') || 0);
      if (contentLen > 0 && fileRec.sizeBytes === 0) {
        fileRec.sizeBytes = contentLen;
        bundle.totalBytes = bundle.files.reduce((s, f) => s + f.sizeBytes, 0);
      }

      const writeStream = fs.createWriteStream(partPath);
      const reader = resp.body.getReader();
      let fileBytes = 0;
      let lastSave = 0;

      try {
        while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          if (value) {
            writeStream.write(Buffer.from(value));
            fileBytes += value.byteLength;
            fileRec.downloadedBytes = fileBytes;
            const now = Date.now();
            if (now - lastSave > 350) {
              lastSave = now;
              bundle.downloadedBytes = bundle.files.reduce((s, f) => s + f.downloadedBytes, 0);
              bundle.updatedAt = now;
              upsertBundle(bundle);
            }
          }
        }
        await new Promise<void>((resolve, reject) => {
          writeStream.end(() => resolve());
          writeStream.on('error', reject);
        });
      } catch (err) {
        writeStream.destroy();
        if (fs.existsSync(partPath)) fs.unlinkSync(partPath);
        throw err;
      }

      fs.renameSync(partPath, targetPath);
      fileRec.localPath = targetPath;
      fileRec.downloadedBytes = fileBytes;
      if (fileBytes > 0) fileRec.sizeBytes = fileBytes;
      if (fileBytes <= 200 * 1024 * 1024) {
        try {
          fileRec.sha256 = await computeFileSha256(targetPath);
        } catch {
          // hash optional
        }
      }
      fileRec.status = 'completed';
      completedCount++;
      totalDownloaded += fileBytes;
      bundle.completedFiles = completedCount;
      bundle.downloadedBytes = bundle.files.reduce((s, f) => s + f.downloadedBytes, 0);
      bundle.totalBytes = bundle.files.reduce((s, f) => s + f.sizeBytes, 0);
      bundle.updatedAt = Date.now();
      upsertBundle(bundle);
    }

    bundle.status = 'completed';
    bundle.completedFiles = bundle.files.length;
    bundle.downloadedBytes = totalDownloaded;
    bundle.totalBytes = totalDownloaded;
    bundle.updatedAt = Date.now();
    upsertBundle(bundle);
  } catch (err) {
    if (err instanceof Error && err.name === 'AbortError') {
      bundle.status = 'paused';
      bundle.errorMessage = undefined;
    } else {
      bundle.status = 'failed';
      bundle.errorMessage = err instanceof Error ? err.message : 'Download error.';
    }
    bundle.updatedAt = Date.now();
    upsertBundle(bundle);
  } finally {
    activeDownloads.delete(bundle.id);
  }
}

// ---------------------------------------------------------------------------
// Built-in Local Inference Runtime (NO external Ollama server required!)
// ---------------------------------------------------------------------------

interface LoadedRuntimeState {
  bundleId: string;
  repoId: string;
  engine: 'transformers' | 'node-llama-cpp' | 'llama-server';
  task: string;
  loadedAt: number;
  runner: unknown;
  llamaProc?: ReturnType<typeof import('node:child_process').spawn>;
  llamaPort?: number;
}

let loadedRuntime: LoadedRuntimeState | null = null;
let cachedCapabilities: {
  transformersAvailable: boolean;
  nodeLlamaCppAvailable: boolean;
  llamaServerPath: string | null;
  llamaCliPath: string | null;
  python3Path: string | null;
} | null = null;

async function findBinary(name: string): Promise<string | null> {
  try {
    const { stdout } = await execFileAsync('which', [name], { timeout: 2000 });
    const p = stdout.trim().split('\n')[0];
    return p || null;
  } catch {
    return null;
  }
}

async function detectCapabilities() {
  if (cachedCapabilities) return cachedCapabilities;

  let transformersAvailable = false;
  try {
    await import('@huggingface/transformers');
    transformersAvailable = true;
  } catch {
    transformersAvailable = false;
  }

  let nodeLlamaCppAvailable = false;
  try {
    await import('node-llama-cpp' as string);
    nodeLlamaCppAvailable = true;
  } catch {
    nodeLlamaCppAvailable = false;
  }

  const [llamaServerPath, llamaCliPath, python3Path] = await Promise.all([
    findBinary('llama-server'),
    findBinary('llama-cli'),
    findBinary('python3'),
  ]);

  cachedCapabilities = {
    transformersAvailable,
    nodeLlamaCppAvailable,
    llamaServerPath,
    llamaCliPath,
    python3Path,
  };
  return cachedCapabilities;
}

async function unloadCurrentRuntime(): Promise<void> {
  if (!loadedRuntime) return;
  try {
    if (loadedRuntime.llamaProc) {
      loadedRuntime.llamaProc.kill('SIGTERM');
    }
    const runnerObj = loadedRuntime.runner as { dispose?: () => Promise<void> } | null;
    if (runnerObj && typeof runnerObj.dispose === 'function') {
      await runnerObj.dispose();
    }
  } catch {
    // ignore cleanup errors
  } finally {
    loadedRuntime = null;
  }
}

function getHostTelemetry() {
  const totalRamBytes = os.totalmem();
  const availableRamBytes = os.freemem();
  const cpuCores = os.cpus()?.length || 1;
  let diskTotalBytes = 0;
  let diskFreeBytes = 0;
  try {
    const stat = fs.statfsSync(MODELS_ROOT);
    diskTotalBytes = stat.blocks * stat.bsize;
    diskFreeBytes = stat.bfree * stat.bsize;
  } catch {
    // fallback if unavailable
  }
  const diskUsedFraction =
    diskTotalBytes > 0 ? Math.min(1, Math.max(0, (diskTotalBytes - diskFreeBytes) / diskTotalBytes)) : 0;
  const ramUsedFraction =
    totalRamBytes > 0 ? Math.min(1, Math.max(0, (totalRamBytes - availableRamBytes) / totalRamBytes)) : 0;

  return {
    platform: `${os.type()} ${os.arch()}`,
    cpuCores,
    totalRamBytes,
    availableRamBytes,
    ramUsedFraction,
    diskTotalBytes,
    diskFreeBytes,
    diskUsedFraction,
    diskUsedPercent: Math.round(diskUsedFraction * 100),
    modelsRoot: MODELS_ROOT,
  };
}

// ---------------------------------------------------------------------------
// Safe URL check for Server-Side API Proxy
// ---------------------------------------------------------------------------

function isBlockedMetadataHost(hostname: string): boolean {
  const lower = hostname.toLowerCase();
  return (
    lower === '169.254.169.254' ||
    lower === 'metadata.google.internal' ||
    lower === 'metadata.goog' ||
    lower.endsWith('.internal') && lower.startsWith('metadata.')
  );
}

function validateProxyUrl(rawUrl: string): URL {
  const parsed = new URL(rawUrl.trim());
  if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
    throw new Error('Only http:// and https:// endpoints are allowed.');
  }
  if (isBlockedMetadataHost(parsed.hostname)) {
    throw new Error('Blocked metadata host address.');
  }
  return parsed;
}

function extractApiError(bodyStr: string): string {
  try {
    const json = JSON.parse(bodyStr);
    if (json?.error) {
      if (typeof json.error === 'object' && json.error.message) {
        return String(json.error.message).slice(0, 260);
      }
      return String(json.error).slice(0, 260);
    }
    if (json?.message) return String(json.message).slice(0, 260);
  } catch {
    // plain text fallback
  }
  return bodyStr.slice(0, 260) || 'Unexpected response';
}

function parseCustomHeaders(raw: unknown): Record<string, string> {
  const out: Record<string, string> = {};
  if (!raw || typeof raw !== 'object') return out;
  for (const [k, v] of Object.entries(raw as Record<string, unknown>)) {
    const key = k.trim();
    if (!key || typeof v !== 'string') continue;
    // Block hop-by-hop / dangerous header overrides
    const lower = key.toLowerCase();
    if (lower === 'host' || lower === 'content-length' || lower === 'cookie') continue;
    out[key] = v.trim();
  }
  return out;
}

// ---------------------------------------------------------------------------
// Express App
// ---------------------------------------------------------------------------

async function startServer() {
  const app = express();
  app.use(express.json({ limit: '4mb' }));

  // Host telemetry
  app.get('/api/telemetry', (_req: Request, res: Response) => {
    res.json(getHostTelemetry());
  });

  // Runtime status & capabilities
  app.get('/api/runtime/status', async (_req: Request, res: Response) => {
    const caps = await detectCapabilities();
    res.json({
      capabilities: caps,
      loadedModel: loadedRuntime
        ? {
            bundleId: loadedRuntime.bundleId,
            repoId: loadedRuntime.repoId,
            engine: loadedRuntime.engine,
            task: loadedRuntime.task,
            loadedAt: loadedRuntime.loadedAt,
          }
        : null,
      telemetry: getHostTelemetry(),
    });
  });

  // List downloaded/downloading model bundles
  app.get('/api/models', (_req: Request, res: Response) => {
    res.json({ models: catalog });
  });

  // Preview what a complete bundle will download before starting
  app.post('/api/models/plan', async (req: Request, res: Response) => {
    try {
      const { repoId, mode = 'complete', selectedFiles, preferredQuantFile } = req.body ?? {};
      if (!repoId || typeof repoId !== 'string') {
        res.status(400).json({ error: 'repoId is required.' });
        return;
      }
      safeRepoSlug(repoId);
      const token = req.header('x-hf-token')?.trim() || undefined;
      const headers: Record<string, string> = {};
      if (token) headers['Authorization'] = `Bearer ${token}`;

      const hfRes = await fetch(`https://huggingface.co/api/models/${repoId}?blobs=true`, {
        headers,
      });
      if (!hfRes.ok) {
        res.status(hfRes.status).json({ error: `Hugging Face API returned HTTP ${hfRes.status}.` });
        return;
      }
      const details = (await hfRes.json()) as HfModelDetails;
      const plan = buildCompleteBundleFiles(
        details.siblings ?? [],
        mode,
        Array.isArray(selectedFiles) ? selectedFiles : undefined,
        typeof preferredQuantFile === 'string' ? preferredQuantFile : undefined
      );
      const totalBytes = plan.files.reduce((s, f) => s + (f.size ?? f.lfs?.size ?? 0), 0);
      res.json({
        repoId,
        primaryFormat: plan.primaryFormat,
        runtimeEngine: plan.runtimeEngine,
        fileCount: plan.files.length,
        totalBytes,
        files: plan.files.map((f) => ({
          rfilename: f.rfilename,
          sizeBytes: f.size ?? f.lfs?.size ?? 0,
          format: formatOfFile(f.rfilename),
        })),
      });
    } catch (err) {
      res.status(500).json({ error: err instanceof Error ? err.message : 'Failed to plan bundle.' });
    }
  });

  // Start or resume a complete model bundle download
  app.post('/api/models/download', async (req: Request, res: Response) => {
    try {
      const {
        repoId,
        pipelineTag = '',
        lastModified = '',
        mode = 'complete',
        selectedFiles,
        preferredQuantFile,
      } = req.body ?? {};
      if (!repoId || typeof repoId !== 'string') {
        res.status(400).json({ error: 'repoId is required.' });
        return;
      }
      const slug = safeRepoSlug(repoId);
      const token = req.header('x-hf-token')?.trim() || undefined;

      if (activeDownloads.has(slug)) {
        const existing = catalog.find((b) => b.id === slug);
        res.json({ bundle: existing, alreadyRunning: true });
        return;
      }

      const existing = catalog.find((b) => b.id === slug);
      let bundle: ModelBundleRecord;

      if (existing && existing.status === 'paused' && existing.files.length > 0 && mode === existing.bundleMode) {
        bundle = existing;
      } else {
        const headers: Record<string, string> = {};
        if (token) headers['Authorization'] = `Bearer ${token}`;
        const hfRes = await fetch(`https://huggingface.co/api/models/${repoId}?blobs=true`, {
          headers,
        });
        if (!hfRes.ok) {
          res.status(hfRes.status).json({
            error:
              hfRes.status === 401 || hfRes.status === 403
                ? 'Gated or private repository. Save your Hugging Face token in Settings first.'
                : `Hugging Face API returned HTTP ${hfRes.status}.`,
          });
          return;
        }
        const details = (await hfRes.json()) as HfModelDetails;
        const plan = buildCompleteBundleFiles(
          details.siblings ?? [],
          mode,
          Array.isArray(selectedFiles) ? selectedFiles : undefined,
          typeof preferredQuantFile === 'string' ? preferredQuantFile : undefined
        );
        if (plan.files.length === 0) {
          res.status(400).json({ error: 'No downloadable files found in this repository.' });
          return;
        }

        const dir = resolveInside(MODELS_ROOT, slug);
        fs.mkdirSync(dir, { recursive: true });

        const fileRecords: BundleFileRecord[] = plan.files.map((f) => ({
          rfilename: f.rfilename,
          format: formatOfFile(f.rfilename),
          sizeBytes: f.size ?? f.lfs?.size ?? 0,
          downloadedBytes: 0,
          status: 'queued',
          localPath: resolveInside(dir, f.rfilename),
        }));

        const now = Date.now();
        bundle = {
          id: slug,
          repoId,
          pipelineTag: pipelineTag || details.pipeline_tag || 'general',
          lastModified: lastModified || details.lastModified || '',
          bundleMode: mode,
          primaryFormat: plan.primaryFormat,
          runtimeEngine: plan.runtimeEngine,
          status: 'queued',
          totalBytes: fileRecords.reduce((s, f) => s + f.sizeBytes, 0),
          downloadedBytes: 0,
          fileCount: fileRecords.length,
          completedFiles: 0,
          directory: dir,
          files: fileRecords,
          runtimeNote: buildRuntimeNote(plan.runtimeEngine, plan.primaryFormat),
          autoUpdate: false,
          createdAt: now,
          updatedAt: now,
        };
        upsertBundle(bundle);
      }

      const controller = new AbortController();
      activeDownloads.set(slug, controller);
      void runBundleDownload(bundle, token, controller);

      res.status(202).json({ bundle });
    } catch (err) {
      res.status(500).json({ error: err instanceof Error ? err.message : 'Download failed.' });
    }
  });

  // Pause an active bundle download
  app.post('/api/models/:id/pause', (req: Request, res: Response) => {
    const id = String(req.params.id);
    const ctrl = activeDownloads.get(id);
    if (ctrl) {
      ctrl.abort();
      activeDownloads.delete(id);
    }
    const found = catalog.find((b) => b.id === id);
    if (found && found.status === 'downloading') {
      found.status = 'paused';
      found.updatedAt = Date.now();
      upsertBundle(found);
    }
    res.json({ ok: true, bundle: found ?? null });
  });

  // Toggle auto-update
  app.patch('/api/models/:id', (req: Request, res: Response) => {
    const id = String(req.params.id);
    const found = catalog.find((b) => b.id === id);
    if (!found) {
      res.status(404).json({ error: 'Model bundle not found.' });
      return;
    }
    if (typeof req.body?.autoUpdate === 'boolean') {
      found.autoUpdate = req.body.autoUpdate;
      found.updatedAt = Date.now();
      upsertBundle(found);
    }
    res.json({ bundle: found });
  });

  // Delete a downloaded model bundle and all its files
  app.delete('/api/models/:id', async (req: Request, res: Response) => {
    const id = String(req.params.id);
    const ctrl = activeDownloads.get(id);
    if (ctrl) {
      ctrl.abort();
      activeDownloads.delete(id);
    }
    if (loadedRuntime?.bundleId === id) {
      await unloadCurrentRuntime();
    }
    const idx = catalog.findIndex((b) => b.id === id);
    if (idx >= 0) {
      const removed = catalog[idx];
      catalog.splice(idx, 1);
      saveCatalog();
      try {
        const dir = resolveInside(MODELS_ROOT, safeRepoSlug(removed.repoId));
        if (fs.existsSync(dir)) {
          fs.rmSync(dir, { recursive: true, force: true });
        }
      } catch {
        // ignore cleanup error
      }
    }
    res.json({ ok: true });
  });

  // Load a downloaded model into Kelvin's built-in backend runtime
  app.post('/api/runtime/load', async (req: Request, res: Response) => {
    try {
      const { bundleId } = req.body ?? {};
      if (!bundleId || typeof bundleId !== 'string') {
        res.status(400).json({ error: 'bundleId is required.' });
        return;
      }
      const bundle = catalog.find((b) => b.id === bundleId);
      if (!bundle) {
        res.status(404).json({ error: 'Model bundle not found.' });
        return;
      }
      if (bundle.status !== 'completed') {
        res.status(400).json({ error: 'Wait for the full model bundle to finish downloading first.' });
        return;
      }

      const caps = await detectCapabilities();
      await unloadCurrentRuntime();

      // 1) ONNX / Transformers.js — runs directly inside Kelvin's Node backend!
      if (bundle.runtimeEngine === 'transformers' && caps.transformersAvailable) {
        const tf = await import('@huggingface/transformers');
        tf.env.localModelPath = MODELS_ROOT + path.sep;
        tf.env.allowRemoteModels = false;

        const isEmbedding = bundle.pipelineTag.includes('feature-extraction');
        const task = isEmbedding ? 'feature-extraction' : 'text-generation';
        const modelSubdir = path.relative(MODELS_ROOT, bundle.directory);
        const runner = await tf.pipeline(task as 'text-generation', modelSubdir, {
          local_files_only: true,
        });

        loadedRuntime = {
          bundleId: bundle.id,
          repoId: bundle.repoId,
          engine: 'transformers',
          task,
          loadedAt: Date.now(),
          runner,
        };
        res.json({
          ok: true,
          loadedModel: {
            bundleId: bundle.id,
            repoId: bundle.repoId,
            engine: 'transformers',
            task,
            loadedAt: loadedRuntime.loadedAt,
          },
        });
        return;
      }

      // 2) GGUF — run via node-llama-cpp if installed, otherwise local llama-server binary
      if (bundle.runtimeEngine === 'gguf') {
        const ggufFile = bundle.files.find(
          (f) => f.rfilename.toLowerCase().endsWith('.gguf') && !f.rfilename.toLowerCase().includes('mmproj')
        );
        if (!ggufFile || !fs.existsSync(ggufFile.localPath)) {
          res.status(400).json({ error: 'No GGUF weight file found in this bundle.' });
          return;
        }

        if (caps.nodeLlamaCppAvailable) {
          const llamaMod = (await import('node-llama-cpp' as string)) as {
            getLlama: () => Promise<{
              loadModel: (opts: { modelPath: string }) => Promise<{
                createContext: () => Promise<{
                  getSequence: () => unknown;
                }>;
              }>;
            }>;
            LlamaChatSession: new (opts: { contextSequence: unknown }) => {
              prompt: (text: string) => Promise<string>;
            };
          };
          const llama = await llamaMod.getLlama();
          const model = await llama.loadModel({ modelPath: ggufFile.localPath });
          const context = await model.createContext();
          const session = new llamaMod.LlamaChatSession({
            contextSequence: context.getSequence(),
          });
          loadedRuntime = {
            bundleId: bundle.id,
            repoId: bundle.repoId,
            engine: 'node-llama-cpp',
            task: 'text-generation',
            loadedAt: Date.now(),
            runner: { session, model, context },
          };
          res.json({
            ok: true,
            loadedModel: {
              bundleId: bundle.id,
              repoId: bundle.repoId,
              engine: 'node-llama-cpp',
              task: 'text-generation',
              loadedAt: loadedRuntime.loadedAt,
            },
          });
          return;
        }

        if (caps.llamaServerPath) {
          const { spawn } = await import('node:child_process');
          const llamaPort = 18080 + Math.floor(Math.random() * 500);
          const args = ['-m', ggufFile.localPath, '--host', '127.0.0.1', '--port', String(llamaPort)];
          const mmproj = bundle.files.find((f) => f.rfilename.toLowerCase().includes('mmproj'));
          if (mmproj && fs.existsSync(mmproj.localPath)) {
            args.push('--mmproj', mmproj.localPath);
          }
          const proc = spawn(caps.llamaServerPath, args, { stdio: 'ignore' });
          // Wait briefly for server boot
          await new Promise((r) => setTimeout(r, 1800));
          loadedRuntime = {
            bundleId: bundle.id,
            repoId: bundle.repoId,
            engine: 'llama-server',
            task: 'text-generation',
            loadedAt: Date.now(),
            runner: null,
            llamaProc: proc,
            llamaPort,
          };
          res.json({
            ok: true,
            loadedModel: {
              bundleId: bundle.id,
              repoId: bundle.repoId,
              engine: 'llama-server',
              task: 'text-generation',
              loadedAt: loadedRuntime.loadedAt,
            },
          });
          return;
        }

        res.status(400).json({
          error:
            'This GGUF bundle is completely downloaded, but the host does not have `llama-server` or `node-llama-cpp` installed yet. ONNX / Transformers.js bundles run directly inside Kelvin\'s built-in engine out of the box.',
        });
        return;
      }

      res.status(400).json({
        error: `Bundle format "${bundle.primaryFormat}" is downloaded completely on disk, but cannot be executed directly by Kelvin's Node runtime. Download an ONNX/Transformers.js model (e.g. onnx-community/Qwen2.5-0.5B-Instruct) to run directly inside Kelvin.`,
      });
    } catch (err) {
      res.status(500).json({
        error: err instanceof Error ? err.message : 'Failed to load model into Kelvin runtime.',
      });
    }
  });

  app.post('/api/runtime/unload', async (_req: Request, res: Response) => {
    await unloadCurrentRuntime();
    res.json({ ok: true });
  });

  // Run inference directly on Kelvin's built-in backend runtime
  app.post('/api/runtime/chat', async (req: Request, res: Response) => {
    try {
      const { messages = [], systemPrompt = '', maxTokens = 256, temperature = 0.7 } = req.body ?? {};
      if (!loadedRuntime) {
        res.status(400).json({
          error:
            'No local model is loaded inside Kelvin yet. Open Models → Downloaded and click "Load in Kelvin" on a completed ONNX or GGUF bundle.',
        });
        return;
      }

      const start = Date.now();
      if (loadedRuntime.engine === 'transformers') {
        const chatMessages = [
          ...(systemPrompt ? [{ role: 'system', content: String(systemPrompt) }] : []),
          ...(Array.isArray(messages) ? messages : []).map((m: { role: string; content: string }) => ({
            role: m.role === 'user' ? 'user' : m.role === 'system' ? 'system' : 'assistant',
            content: String(m.content || ''),
          })),
        ];

        const runnerFn = loadedRuntime.runner as (
          input: unknown,
          opts?: Record<string, unknown>
        ) => Promise<Array<{ generated_text?: unknown }>>;

        const out = await runnerFn(chatMessages, {
          max_new_tokens: Math.min(1024, Math.max(16, Number(maxTokens) || 256)),
          temperature: Math.min(2, Math.max(0, Number(temperature) || 0.7)),
          do_sample: (Number(temperature) || 0.7) > 0,
        });

        const raw = out?.[0]?.generated_text;
        let text = '';
        if (Array.isArray(raw)) {
          const last = raw[raw.length - 1] as { content?: string } | undefined;
          text = last?.content ?? String(raw);
        } else {
          text = String(raw ?? '');
        }

        res.json({
          text: text.trim(),
          modelLabel: loadedRuntime.repoId,
          engine: loadedRuntime.engine,
          latencyMs: Date.now() - start,
        });
        return;
      }

      if (loadedRuntime.engine === 'node-llama-cpp') {
        const runnerObj = loadedRuntime.runner as {
          session: { prompt: (text: string) => Promise<string> };
        };
        const lastUser = [...(Array.isArray(messages) ? messages : [])]
          .reverse()
          .find((m: { role: string; content: string }) => m.role === 'user');
        const promptText = systemPrompt
          ? `${systemPrompt}\n\nUser: ${lastUser?.content ?? ''}`
          : String(lastUser?.content ?? '');
        const text = await runnerObj.session.prompt(promptText);
        res.json({
          text: text.trim(),
          modelLabel: loadedRuntime.repoId,
          engine: loadedRuntime.engine,
          latencyMs: Date.now() - start,
        });
        return;
      }

      if (loadedRuntime.engine === 'llama-server' && loadedRuntime.llamaPort) {
        const llamaRes = await fetch(`http://127.0.0.1:${loadedRuntime.llamaPort}/v1/chat/completions`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            messages: [
              ...(systemPrompt ? [{ role: 'system', content: systemPrompt }] : []),
              ...(Array.isArray(messages) ? messages : []),
            ],
            max_tokens: Number(maxTokens) || 512,
            temperature: Number(temperature) || 0.7,
          }),
        });
        const bodyStr = await llamaRes.text();
        if (!llamaRes.ok) {
          res.status(llamaRes.status).json({ error: extractApiError(bodyStr) });
          return;
        }
        const json = JSON.parse(bodyStr);
        res.json({
          text: String(json.choices?.[0]?.message?.content ?? '').trim(),
          modelLabel: loadedRuntime.repoId,
          engine: loadedRuntime.engine,
          latencyMs: Date.now() - start,
        });
        return;
      }

      res.status(500).json({ error: 'Unknown runtime engine state.' });
    } catch (err) {
      res.status(500).json({
        error: err instanceof Error ? err.message : 'Local inference failed.',
      });
    }
  });

  // -------------------------------------------------------------------------
  // Server-Side API Proxy for Custom & Built-in Providers (bypasses CORS!)
  // -------------------------------------------------------------------------

  app.post('/api/proxy/chat', async (req: Request, res: Response) => {
    try {
      const {
        providerType = 'OPENAI',
        baseUrl,
        apiKey,
        modelName,
        messages = [],
        systemPrompt = '',
        customHeaders,
        temperature = 0.7,
        maxTokens = 1024,
      } = req.body ?? {};

      if (!baseUrl || typeof baseUrl !== 'string') {
        res.status(400).json({ error: 'Provider baseUrl is required.' });
        return;
      }

      const parsedUrl = validateProxyUrl(baseUrl);
      const extraHeaders = parseCustomHeaders(customHeaders);
      const key = typeof apiKey === 'string' && apiKey.trim() ? apiKey.trim() : undefined;
      const model = String(modelName || '').trim();
      const start = Date.now();
      const ctrl = new AbortController();
      const timeout = setTimeout(() => ctrl.abort(), 120_000);

      try {
        if (providerType === 'GEMINI') {
          const cleanModel = (model || 'gemini-2.5-flash').replace(/^models\//, '');
          const base = parsedUrl.toString().replace(/\/+$/, '');
          const url = `${base}/v1beta/models/${encodeURIComponent(cleanModel)}:generateContent${
            key ? `?key=${encodeURIComponent(key)}` : ''
          }`;
          const contents = (Array.isArray(messages) ? messages : []).map(
            (m: { role: string; content: string }) => ({
              role: m.role === 'user' ? 'user' : 'model',
              parts: [{ text: String(m.content || '') }],
            })
          );
          const apiRes = await fetch(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json', ...extraHeaders },
            body: JSON.stringify({
              ...(systemPrompt
                ? { system_instruction: { parts: [{ text: systemPrompt }] } }
                : {}),
              contents,
            }),
            signal: ctrl.signal,
          });
          const bodyStr = await apiRes.text();
          if (!apiRes.ok) {
            res.status(apiRes.status).json({ error: `HTTP ${apiRes.status}: ${extractApiError(bodyStr)}` });
            return;
          }
          const json = JSON.parse(bodyStr);
          const text = String(json.candidates?.[0]?.content?.parts?.[0]?.text ?? '').trim();
          res.json({ text, modelLabel: cleanModel, latencyMs: Date.now() - start });
          return;
        }

        if (providerType === 'ANTHROPIC') {
          const base = parsedUrl.toString().replace(/\/+$/, '');
          const url = base.endsWith('/v1/messages')
            ? base
            : base.endsWith('/v1')
            ? `${base}/messages`
            : `${base}/v1/messages`;
          const apiRes = await fetch(url, {
            method: 'POST',
            headers: {
              'Content-Type': 'application/json',
              'anthropic-version': '2023-06-01',
              ...(key ? { 'x-api-key': key } : {}),
              ...extraHeaders,
            },
            body: JSON.stringify({
              model: model || 'claude-3-5-sonnet-latest',
              max_tokens: Number(maxTokens) || 1024,
              ...(systemPrompt ? { system: systemPrompt } : {}),
              messages: (Array.isArray(messages) ? messages : []).map(
                (m: { role: string; content: string }) => ({
                  role: m.role === 'user' ? 'user' : 'assistant',
                  content: String(m.content || ''),
                })
              ),
            }),
            signal: ctrl.signal,
          });
          const bodyStr = await apiRes.text();
          if (!apiRes.ok) {
            res.status(apiRes.status).json({ error: `HTTP ${apiRes.status}: ${extractApiError(bodyStr)}` });
            return;
          }
          const json = JSON.parse(bodyStr);
          const text = String(json.content?.[0]?.text ?? '').trim();
          res.json({ text, modelLabel: model, latencyMs: Date.now() - start });
          return;
        }

        // Default: OpenAI-compatible (OpenAI, OpenRouter, HF Router, Ollama, Custom)
        const base = parsedUrl.toString().replace(/\/+$/, '');
        const url = base.endsWith('/chat/completions') ? base : `${base}/chat/completions`;
        const outMessages = [
          ...(systemPrompt ? [{ role: 'system', content: systemPrompt }] : []),
          ...(Array.isArray(messages) ? messages : []).map(
            (m: { role: string; content: string }) => ({
              role: m.role === 'user' ? 'user' : m.role === 'system' ? 'system' : 'assistant',
              content: String(m.content || ''),
            })
          ),
        ];

        const apiRes = await fetch(url, {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            ...(key ? { Authorization: `Bearer ${key}` } : {}),
            ...extraHeaders,
          },
          body: JSON.stringify({
            model,
            messages: outMessages,
            temperature: Number(temperature) || 0.7,
            ...(Number(maxTokens) > 0 ? { max_tokens: Number(maxTokens) } : {}),
          }),
          signal: ctrl.signal,
        });
        const bodyStr = await apiRes.text();
        if (!apiRes.ok) {
          res.status(apiRes.status).json({ error: `HTTP ${apiRes.status}: ${extractApiError(bodyStr)}` });
          return;
        }
        const json = JSON.parse(bodyStr);
        const text = String(
          json.choices?.[0]?.message?.content ??
            json.choices?.[0]?.text ??
            json.message?.content ??
            json.response ??
            ''
        ).trim();
        res.json({ text, modelLabel: model, latencyMs: Date.now() - start });
      } finally {
        clearTimeout(timeout);
      }
    } catch (err) {
      const msg =
        err instanceof Error && err.name === 'AbortError'
          ? 'Request timed out after 120s.'
          : err instanceof Error
          ? err.message
          : 'Proxy request failed.';
      res.status(502).json({ error: msg });
    }
  });

  app.post('/api/proxy/test', async (req: Request, res: Response) => {
    try {
      const { providerType = 'OPENAI', baseUrl, apiKey, modelName, customHeaders } = req.body ?? {};
      if (!baseUrl || typeof baseUrl !== 'string') {
        res.status(400).json({ ok: false, error: 'Base URL is required.' });
        return;
      }
      const parsedUrl = validateProxyUrl(baseUrl);
      const extraHeaders = parseCustomHeaders(customHeaders);
      const key = typeof apiKey === 'string' && apiKey.trim() ? apiKey.trim() : undefined;
      const start = Date.now();
      const ctrl = new AbortController();
      const timeout = setTimeout(() => ctrl.abort(), 15_000);

      try {
        if (providerType === 'GEMINI') {
          const base = parsedUrl.toString().replace(/\/+$/, '');
          const url = `${base}/v1beta/models${key ? `?key=${encodeURIComponent(key)}` : ''}`;
          const r = await fetch(url, { headers: extraHeaders, signal: ctrl.signal });
          const body = await r.text();
          if (!r.ok) {
            res.json({ ok: false, status: r.status, error: extractApiError(body), latencyMs: Date.now() - start });
            return;
          }
          res.json({ ok: true, status: r.status, message: 'Connected to Gemini endpoint.', latencyMs: Date.now() - start });
          return;
        }
        if (providerType === 'ANTHROPIC') {
          const base = parsedUrl.toString().replace(/\/+$/, '');
          const url = base.endsWith('/v1/messages')
            ? base
            : base.endsWith('/v1')
            ? `${base}/messages`
            : `${base}/v1/messages`;
          const r = await fetch(url, {
            method: 'POST',
            headers: {
              'Content-Type': 'application/json',
              'anthropic-version': '2023-06-01',
              ...(key ? { 'x-api-key': key } : {}),
              ...extraHeaders,
            },
            body: JSON.stringify({
              model: modelName || 'claude-3-5-sonnet-latest',
              max_tokens: 1,
              messages: [{ role: 'user', content: 'ping' }],
            }),
            signal: ctrl.signal,
          });
          const body = await r.text();
          if (!r.ok) {
            res.json({ ok: false, status: r.status, error: extractApiError(body), latencyMs: Date.now() - start });
            return;
          }
          res.json({ ok: true, status: r.status, message: 'Connected to Anthropic endpoint.', latencyMs: Date.now() - start });
          return;
        }

        // OpenAI-compatible: probe /models first, fallback to lightweight message
        const base = parsedUrl.toString().replace(/\/+$/, '');
        const modelsUrl = base.replace(/\/chat\/completions$/, '') + '/models';
        const r = await fetch(modelsUrl, {
          headers: {
            ...(key ? { Authorization: `Bearer ${key}` } : {}),
            ...extraHeaders,
          },
          signal: ctrl.signal,
        });
        if (r.ok) {
          res.json({ ok: true, status: r.status, message: 'Connected and verified /models.', latencyMs: Date.now() - start });
          return;
        }
        const body = await r.text();
        res.json({ ok: false, status: r.status, error: extractApiError(body), latencyMs: Date.now() - start });
      } finally {
        clearTimeout(timeout);
      }
    } catch (err) {
      res.json({
        ok: false,
        error: err instanceof Error ? err.message : 'Connection failed.',
      });
    }
  });

  // -------------------------------------------------------------------------
  // Vite Middleware (dev) or Static Dist (prod)
  // -------------------------------------------------------------------------

  if (!IS_PROD) {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: { middlewareMode: true, host: '0.0.0.0', port: PORT },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distDir = path.resolve(ROOT_DIR, 'dist');
    app.use(express.static(distDir));
    app.get(/.*/, (_req: Request, res: Response) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  }

  app.listen(PORT, '0.0.0.0', () => {
    console.log(`Kelvin server listening on http://0.0.0.0:${PORT}`);
  });
}

void startServer();

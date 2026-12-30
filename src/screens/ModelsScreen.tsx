import React, { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Cpu,
  Download,
  FolderOpen,
  Layers,
  Loader2,
  Lock,
  Pause,
  Play,
  RefreshCw,
  Search,
  Square,
  Trash2,
  X,
} from 'lucide-react';
import {
  BundlePlan,
  HF_CATEGORIES,
  HF_SORT_OPTIONS,
  HfModelCategory,
  HfSortOption,
  ModelBundleRecord,
} from '../data/models';
import {
  getHfModelDetails,
  HfModelSummary,
  isGatedRepo,
  isModelWeight,
  listHfModels,
  modelDisplayAuthor,
  modelDisplayName,
  paramLabel,
  primaryFormat,
  siblingFormatLabel,
  siblingSizeBytes,
} from '../data/huggingface';
import {
  assessModelCompatibility,
  formatBytes,
  formatCount,
} from '../data/telemetry';
import { storage } from '../data/storage';
import { useKelvin } from '../state/useKelvinStore';
import {
  FilterChip,
  KelvinSwitch,
  Modal,
  OutlinedButton,
  PrimaryButton,
  TagBadge,
} from '../components/ui';

export function ModelsScreen({ onOpenSettings }: { onOpenSettings: () => void }) {
  const k = useKelvin();
  const [selectedTab, setSelectedTab] = useState<0 | 1>(0);
  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState<HfModelCategory>(HfModelCategory.ALL);
  const [selectedSort, setSelectedSort] = useState<HfSortOption>(HfSortOption.LATEST);
  const [models, setModels] = useState<HfModelSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [resolvingId, setResolvingId] = useState<string | null>(null);

  const [detailModel, setDetailModel] = useState<HfModelSummary | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState<string | null>(null);
  const [bundlePlan, setBundlePlan] = useState<BundlePlan | null>(null);
  const [planLoading, setPlanLoading] = useState(false);

  const [pendingWarning, setPendingWarning] = useState<{
    repoId: string;
    pipelineTag?: string;
    lastModified?: string;
    mode: 'complete' | 'all' | 'custom';
    preferredQuantFile?: string;
    fileCount: number;
    totalBytes: number;
    badgeLabel: string;
    explanation: string;
  } | null>(null);

  useEffect(() => {
    void k.refreshServerModels();
    void k.refreshRuntimeStatus();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const fetchModels = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const cat = HF_CATEGORIES.find((c) => c.id === selectedCategory)!;
      const sort = HF_SORT_OPTIONS.find((s) => s.id === selectedSort)!;
      const rawQuery = searchQuery.trim();
      const effectiveSearch =
        rawQuery && cat.searchBoost
          ? `${rawQuery} ${cat.searchBoost}`
          : rawQuery || cat.searchBoost || undefined;
      const token = storage.readSecret(storage.HF_TOKEN_KEY);
      const list = await listHfModels({
        search: effectiveSearch,
        pipelineTag: cat.pipelineTag,
        sort: sort.apiValue,
        limit: 24,
        authToken: token,
      });
      setModels(list);
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : 'Could not reach Hugging Face Hub. Check your connection and retry.'
      );
    } finally {
      setLoading(false);
    }
  }, [searchQuery, selectedCategory, selectedSort]);

  useEffect(() => {
    const id = window.setTimeout(() => {
      void fetchModels();
    }, 300);
    return () => window.clearTimeout(id);
  }, [fetchModels]);

  const fetchBundlePlan = useCallback(
    async (
      repoId: string,
      mode: 'complete' | 'all' | 'custom' = 'complete',
      preferredQuantFile?: string
    ): Promise<BundlePlan | null> => {
      try {
        const token = storage.readSecret(storage.HF_TOKEN_KEY);
        const headers: Record<string, string> = { 'Content-Type': 'application/json' };
        if (token) headers['x-hf-token'] = token;
        const r = await fetch('/api/models/plan', {
          method: 'POST',
          headers,
          body: JSON.stringify({ repoId, mode, preferredQuantFile }),
        });
        if (!r.ok) return null;
        return (await r.json()) as BundlePlan;
      } catch {
        return null;
      }
    },
    []
  );

  const openDetail = async (model: HfModelSummary) => {
    setDetailModel(model);
    setDetailLoading(true);
    setDetailError(null);
    setBundlePlan(null);
    setPlanLoading(true);
    const token = storage.readSecret(storage.HF_TOKEN_KEY);
    const [detailResult, planResult] = await Promise.allSettled([
      getHfModelDetails(model.id, token),
      fetchBundlePlan(model.id, 'complete'),
    ]);
    if (detailResult.status === 'fulfilled') {
      setDetailModel(detailResult.value);
    } else {
      setDetailError(
        detailResult.reason instanceof Error
          ? detailResult.reason.message
          : 'Could not load exact file list.'
      );
    }
    setDetailLoading(false);
    if (planResult.status === 'fulfilled') {
      setBundlePlan(planResult.value);
    }
    setPlanLoading(false);
  };

  const triggerBundleDownload = async (
    model: { id: string; pipeline_tag?: string; lastModified?: string },
    opts?: { mode?: 'complete' | 'all' | 'custom'; preferredQuantFile?: string }
  ) => {
    const mode = opts?.mode || 'complete';
    setResolvingId(model.id);
    try {
      const plan = await fetchBundlePlan(model.id, mode, opts?.preferredQuantFile);
      if (plan && k.telemetry && plan.totalBytes > 0) {
        const assessment = assessModelCompatibility(
          plan.totalBytes,
          k.prefs.storageThresholdPercent,
          k.telemetry
        );
        if (assessment.isWarning) {
          setPendingWarning({
            repoId: model.id,
            pipelineTag: model.pipeline_tag,
            lastModified: model.lastModified,
            mode,
            preferredQuantFile: opts?.preferredQuantFile,
            fileCount: plan.fileCount,
            totalBytes: plan.totalBytes,
            badgeLabel: assessment.badgeLabel,
            explanation: assessment.explanation,
          });
          return;
        }
      }
      const ok = await k.startBundleDownload(model.id, {
        pipelineTag: model.pipeline_tag,
        lastModified: model.lastModified,
        mode,
        preferredQuantFile: opts?.preferredQuantFile,
      });
      if (ok) {
        setDetailModel(null);
        setSelectedTab(1);
      }
    } finally {
      setResolvingId(null);
    }
  };

  const rt = k.runtimeStatus;
  const hostTel = rt?.telemetry;
  const ramFree = hostTel?.availableRamBytes ?? k.telemetry?.availableRamBytes ?? 0;
  const diskFree = hostTel?.diskFreeBytes ?? k.telemetry?.internalFreeBytes ?? 0;
  const diskUsedPercent = hostTel?.diskUsedPercent ?? k.telemetry?.internalUsedPercent ?? 0;
  const overThreshold = diskUsedPercent >= k.prefs.storageThresholdPercent;

  const caps = rt?.capabilities;
  const loadedModel = rt?.loadedModel;

  return (
    <div className="flex h-full min-h-0">
      <div className="flex-1 flex flex-col min-w-0 min-h-0">
        {/* Tabs */}
        <div
          className="shrink-0 flex border-b"
          style={{ borderColor: 'var(--hairline)', backgroundColor: 'var(--bg)' }}
        >
          <TabButton active={selectedTab === 0} onClick={() => setSelectedTab(0)}>
            Discover · Live HF
          </TabButton>
          <TabButton active={selectedTab === 1} onClick={() => setSelectedTab(1)}>
            Downloaded ({k.serverBundles.length})
          </TabButton>
        </div>

        {/* Built-in backend runtime capability & headroom strip */}
        <div
          className="shrink-0 flex flex-wrap items-center justify-between gap-2 px-4 py-2 text-[11px] border-b"
          style={{
            backgroundColor: overThreshold ? 'var(--warning-container)' : 'var(--surface-soft)',
            borderColor: 'var(--hairline)',
            color: overThreshold ? 'var(--warning)' : 'var(--ink-muted)',
          }}
        >
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex items-center gap-1 font-medium" style={{ color: 'var(--ink)' }}>
              <Cpu className="w-3.5 h-3.5" style={{ color: 'var(--primary)' }} />
              Kelvin Backend:
            </span>
            <TagBadge emphasized={Boolean(caps?.transformersAvailable)}>
              ONNX/Transformers {caps?.transformersAvailable ? 'Ready' : 'Off'}
            </TagBadge>
            <TagBadge emphasized={Boolean(caps?.nodeLlamaCppAvailable || caps?.llamaServerPath)}>
              GGUF {caps?.nodeLlamaCppAvailable || caps?.llamaServerPath ? 'Ready' : 'No engine'}
            </TagBadge>
            {loadedModel && (
              <span className="inline-flex items-center gap-1.5 font-mono" style={{ color: 'var(--sage)' }}>
                Loaded: {loadedModel.repoId.split('/').pop()}
                <button
                  type="button"
                  onClick={() => void k.unloadKelvinRuntime()}
                  className="underline cursor-pointer hover:opacity-80"
                  style={{ color: 'var(--ink)' }}
                >
                  Unload
                </button>
              </span>
            )}
          </div>
          <div className="font-mono tabular-nums">
            RAM {formatBytes(ramFree)} free · Disk {diskUsedPercent}% ({formatBytes(diskFree)} free)
          </div>
        </div>

        {/* Body */}
        <div className="flex-1 overflow-y-auto p-4">
          {selectedTab === 0 ? (
            <div className="space-y-3 max-w-[1100px] mx-auto">
              {/* Search bar */}
              <div
                className="flex items-center gap-2 px-3.5 py-2 rounded-[24px] border"
                style={{
                  backgroundColor: 'var(--elevated-card)',
                  borderColor: 'var(--hairline)',
                }}
              >
                <Search className="w-4 h-4 shrink-0" style={{ color: 'var(--ink-muted)' }} />
                <input
                  type="text"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder="Search Hugging Face (try onnx-community/Qwen2.5-0.5B-Instruct)…"
                  className="flex-1 bg-transparent text-sm focus:outline-none min-w-0"
                  style={{ color: 'var(--ink)' }}
                />
                {searchQuery && (
                  <button
                    type="button"
                    onClick={() => setSearchQuery('')}
                    aria-label="Clear search"
                    className="p-1 cursor-pointer hover:opacity-75"
                    style={{ color: 'var(--ink-muted)' }}
                  >
                    <X className="w-4 h-4" />
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => void fetchModels()}
                  aria-label="Refresh live Hugging Face feed"
                  className="p-1 cursor-pointer hover:opacity-75"
                  style={{ color: 'var(--ink-muted)' }}
                >
                  <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
                </button>
              </div>

              {/* Quick filter hint for built-in runtime + sort chips */}
              <div className="flex items-center gap-2 overflow-x-auto pb-1">
                <FilterChip
                  selected={searchQuery.toLowerCase() === 'onnx-community'}
                  onClick={() => {
                    setSelectedCategory(HfModelCategory.ALL);
                    setSearchQuery(
                      searchQuery.toLowerCase() === 'onnx-community' ? '' : 'onnx-community'
                    );
                  }}
                >
                  Runs in Kelvin (ONNX)
                </FilterChip>
                {HF_SORT_OPTIONS.map((opt) => (
                  <FilterChip
                    key={opt.id}
                    selected={selectedSort === opt.id}
                    onClick={() => setSelectedSort(opt.id)}
                  >
                    {opt.label}
                  </FilterChip>
                ))}
              </div>

              {/* Category chips */}
              <div className="flex items-center gap-2 overflow-x-auto pb-1">
                {HF_CATEGORIES.map((cat) => (
                  <FilterChip
                    key={cat.id}
                    selected={selectedCategory === cat.id}
                    onClick={() => setSelectedCategory(cat.id)}
                  >
                    {cat.label}
                  </FilterChip>
                ))}
              </div>

              {loading ? (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-3 pt-2">
                  {[0, 1, 2, 3].map((i) => (
                    <div
                      key={i}
                      className="h-[132px] rounded-[22px] flex items-center justify-center"
                      style={{ backgroundColor: 'var(--surface-soft)' }}
                    >
                      <Loader2
                        className="w-5 h-5 animate-spin"
                        style={{ color: 'var(--ink-muted)' }}
                      />
                    </div>
                  ))}
                </div>
              ) : error ? (
                <div
                  className="rounded-[22px] p-5 space-y-3"
                  style={{
                    backgroundColor: 'var(--danger-container)',
                    color: 'var(--danger)',
                  }}
                >
                  <div className="text-sm font-semibold">
                    Couldn&apos;t load live Hugging Face catalog
                  </div>
                  <div className="text-xs">{error}</div>
                  <PrimaryButton onClick={() => void fetchModels()}>Retry</PrimaryButton>
                </div>
              ) : models.length === 0 ? (
                <EmptyModelsCard
                  title={`No models matched "${searchQuery || selectedCategory}"`}
                  subtitle="Try clearing the category chip or searching onnx-community, Qwen, Gemma, Whisper, or Flux."
                  actionLabel="Show Latest"
                  onAction={() => {
                    setSelectedCategory(HfModelCategory.ALL);
                    setSearchQuery('');
                  }}
                />
              ) : (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                  {models.map((model) => {
                    const existing = k.serverBundles.find((b) => b.repoId === model.id);
                    const pct =
                      existing && existing.totalBytes > 0
                        ? Math.min(100, Math.round((existing.downloadedBytes / existing.totalBytes) * 100))
                        : 0;
                    return (
                      <div
                        key={model.id}
                        onClick={() => void openDetail(model)}
                        className="rounded-[22px] border p-4 cursor-pointer transition-opacity hover:opacity-95 flex flex-col justify-between gap-3"
                        style={{
                          backgroundColor: 'var(--elevated-card)',
                          borderColor: 'var(--hairline)',
                        }}
                      >
                        <div className="flex items-start justify-between gap-3">
                          <div className="min-w-0">
                            <div
                              className="text-[11px] truncate"
                              style={{ color: 'var(--ink-muted)' }}
                            >
                              {modelDisplayAuthor(model)}
                            </div>
                            <div className="text-base font-semibold leading-snug line-clamp-2 break-words">
                              {modelDisplayName(model)}
                            </div>
                          </div>

                          {existing?.status === 'completed' ? (
                            <span
                              className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-[14px] text-xs font-medium shrink-0"
                              style={{
                                backgroundColor: 'var(--sage-container)',
                                color: 'var(--on-sage-container)',
                              }}
                            >
                              <CheckCircle2 className="w-3.5 h-3.5" />
                              Saved ({existing.fileCount})
                            </span>
                          ) : existing?.status === 'downloading' || existing?.status === 'queued' ? (
                            <span
                              className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-[14px] text-xs font-medium shrink-0"
                              style={{
                                backgroundColor: 'var(--primary-container)',
                                color: 'var(--on-primary-container)',
                              }}
                            >
                              <Loader2 className="w-3.5 h-3.5 animate-spin" />
                              {pct}%
                            </span>
                          ) : (
                            <button
                              type="button"
                              disabled={resolvingId === model.id}
                              onClick={(e) => {
                                e.stopPropagation();
                                void triggerBundleDownload(model, { mode: 'complete' });
                              }}
                              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-[14px] text-xs font-semibold shrink-0 cursor-pointer disabled:opacity-60 hover:opacity-90"
                              style={{
                                backgroundColor: 'var(--primary)',
                                color: 'var(--on-primary)',
                              }}
                            >
                              {resolvingId === model.id ? (
                                <Loader2 className="w-3.5 h-3.5 animate-spin" />
                              ) : (
                                <Download className="w-3.5 h-3.5" />
                              )}
                              Bundle
                            </button>
                          )}
                        </div>

                        <div className="flex flex-wrap gap-1.5">
                          <TagBadge emphasized>{primaryFormat(model)}</TagBadge>
                          {model.pipeline_tag && (
                            <TagBadge>{model.pipeline_tag.replace(/-/g, ' ')}</TagBadge>
                          )}
                          {paramLabel(model) && <TagBadge>{paramLabel(model)}</TagBadge>}
                          {isGatedRepo(model) && <TagBadge warning>Gated</TagBadge>}
                        </div>

                        <div className="flex items-center justify-between gap-2 text-[11px] font-mono tabular-nums">
                          <span style={{ color: 'var(--ink-muted)' }}>
                            ↓ {formatCount(model.downloads)} · ♥ {formatCount(model.likes)} ·{' '}
                            {model.lastModified?.slice(0, 10) || 'Recent'}
                          </span>
                          <span
                            className="font-semibold shrink-0"
                            style={{ color: 'var(--primary)' }}
                          >
                            Plan &amp; Files →
                          </span>
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          ) : (
            <div className="max-w-[1100px] mx-auto space-y-3">
              {k.serverBundles.length === 0 ? (
                <EmptyModelsCard
                  title="No model bundles downloaded yet"
                  subtitle="Download any Hugging Face model once — Kelvin fetches all required setup files (configs, tokenizers, shards, and vision projectors) directly to its own backend storage."
                  actionLabel="Browse Hugging Face"
                  onAction={() => setSelectedTab(0)}
                />
              ) : (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                  {k.serverBundles.map((bundle) => (
                    <BundleCard
                      key={bundle.id}
                      bundle={bundle}
                      isLoaded={loadedModel?.bundleId === bundle.id}
                      isLoadingRuntime={k.runtimeBusyId === bundle.id}
                      onLoad={() => void k.loadBundleInKelvin(bundle.id)}
                      onUnload={() => void k.unloadKelvinRuntime()}
                      onPause={() => void k.pauseBundleDownload(bundle.id)}
                      onResume={() =>
                        void k.startBundleDownload(bundle.repoId, {
                          pipelineTag: bundle.pipelineTag,
                          lastModified: bundle.lastModified,
                          mode: bundle.bundleMode,
                        })
                      }
                      onDelete={() => void k.deleteBundle(bundle.id)}
                      onToggleAutoUpdate={() => void k.toggleBundleAutoUpdate(bundle.id)}
                    />
                  ))}
                </div>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Right detail pane on desktop */}
      {detailModel && (
        <aside
          className="hidden xl:flex flex-col w-[380px] shrink-0 border-l overflow-y-auto p-5"
          style={{ backgroundColor: 'var(--bg)', borderColor: 'var(--hairline)' }}
        >
          <ModelDetailContent
            model={detailModel}
            loading={detailLoading}
            error={detailError}
            bundlePlan={bundlePlan}
            planLoading={planLoading}
            hasToken={k.hasHuggingFaceToken()}
            busy={resolvingId === detailModel.id}
            onOpenSettings={() => {
              setDetailModel(null);
              onOpenSettings();
            }}
            onDownloadComplete={() =>
              void triggerBundleDownload(detailModel, { mode: 'complete' })
            }
            onDownloadAll={() => void triggerBundleDownload(detailModel, { mode: 'all' })}
            onDownloadQuantBundle={(filename) =>
              void triggerBundleDownload(detailModel, {
                mode: 'complete',
                preferredQuantFile: filename,
              })
            }
            onClose={() => setDetailModel(null)}
          />
        </aside>
      )}

      {/* Detail modal on smaller screens */}
      <div className="xl:hidden">
        <Modal
          open={Boolean(detailModel)}
          onClose={() => setDetailModel(null)}
          title={detailModel ? modelDisplayName(detailModel) : ''}
          subtitle={detailModel?.id}
        >
          {detailModel && (
            <ModelDetailContent
              model={detailModel}
              loading={detailLoading}
              error={detailError}
              bundlePlan={bundlePlan}
              planLoading={planLoading}
              hasToken={k.hasHuggingFaceToken()}
              busy={resolvingId === detailModel.id}
              hideHeader
              onOpenSettings={() => {
                setDetailModel(null);
                onOpenSettings();
              }}
              onDownloadComplete={() =>
                void triggerBundleDownload(detailModel, { mode: 'complete' })
              }
              onDownloadAll={() => void triggerBundleDownload(detailModel, { mode: 'all' })}
              onDownloadQuantBundle={(filename) =>
                void triggerBundleDownload(detailModel, {
                  mode: 'complete',
                  preferredQuantFile: filename,
                })
              }
              onClose={() => setDetailModel(null)}
            />
          )}
        </Modal>
      </div>

      {/* Non-blocking storage compatibility warning */}
      <Modal
        open={Boolean(pendingWarning)}
        onClose={() => setPendingWarning(null)}
        title={
          <span className="inline-flex items-center gap-2">
            <AlertTriangle className="w-5 h-5" style={{ color: 'var(--warning)' }} />
            {pendingWarning?.badgeLabel}
          </span>
        }
      >
        {pendingWarning && (
          <div className="space-y-3">
            <p className="text-sm leading-relaxed">{pendingWarning.explanation}</p>
            <div className="font-mono text-xs" style={{ color: 'var(--ink-muted)' }}>
              Bundle: {pendingWarning.repoId} ({pendingWarning.fileCount} files ·{' '}
              {formatBytes(pendingWarning.totalBytes)})
            </div>
            <div className="flex flex-wrap justify-end gap-2 pt-2">
              <OutlinedButton onClick={() => setPendingWarning(null)}>Cancel</OutlinedButton>
              <PrimaryButton
                onClick={async () => {
                  const w = pendingWarning;
                  setPendingWarning(null);
                  const ok = await k.startBundleDownload(w.repoId, {
                    pipelineTag: w.pipelineTag,
                    lastModified: w.lastModified,
                    mode: w.mode,
                    preferredQuantFile: w.preferredQuantFile,
                  });
                  if (ok) {
                    setDetailModel(null);
                    setSelectedTab(1);
                  }
                }}
              >
                Download Bundle Anyway
              </PrimaryButton>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}

function TabButton({
  active,
  onClick,
  children,
}: {
  active: boolean;
  onClick: () => void;
  children: React.ReactNode;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="flex-1 py-3 px-4 text-sm font-semibold border-b-2 transition-colors cursor-pointer whitespace-nowrap"
      style={{
        borderColor: active ? 'var(--primary)' : 'transparent',
        color: active ? 'var(--primary)' : 'var(--ink-muted)',
      }}
    >
      {children}
    </button>
  );
}

function ModelDetailContent({
  model,
  loading,
  error,
  bundlePlan,
  planLoading,
  hasToken,
  busy,
  hideHeader,
  onOpenSettings,
  onDownloadComplete,
  onDownloadAll,
  onDownloadQuantBundle,
  onClose,
}: {
  model: HfModelSummary;
  loading: boolean;
  error: string | null;
  bundlePlan: BundlePlan | null;
  planLoading: boolean;
  hasToken: boolean;
  busy: boolean;
  hideHeader?: boolean;
  onOpenSettings: () => void;
  onDownloadComplete: () => void;
  onDownloadAll: () => void;
  onDownloadQuantBundle: (ggufFilename: string) => void;
  onClose: () => void;
}) {
  const sorted = [...model.siblings]
    .sort((a, b) => Number(isModelWeight(b.rfilename)) - Number(isModelWeight(a.rfilename)))
    .slice(0, 40);

  return (
    <div className="space-y-3">
      {!hideHeader && (
        <div className="flex items-start justify-between gap-2">
          <div className="min-w-0">
            <h2 className="font-display text-xl font-medium leading-tight">
              {modelDisplayName(model)}
            </h2>
            <div className="font-mono text-xs truncate mt-0.5" style={{ color: 'var(--ink-muted)' }}>
              {model.id}
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close model details"
            className="p-1.5 rounded-xl hover:opacity-75 cursor-pointer shrink-0"
            style={{ color: 'var(--ink-muted)' }}
          >
            <X className="w-5 h-5" />
          </button>
        </div>
      )}

      <div className="flex flex-wrap gap-1.5">
        <TagBadge emphasized>{primaryFormat(model)}</TagBadge>
        {model.pipeline_tag && <TagBadge>{model.pipeline_tag.replace(/-/g, ' ')}</TagBadge>}
        {paramLabel(model) && <TagBadge>{paramLabel(model)}</TagBadge>}
        {isGatedRepo(model) && <TagBadge warning>Gated · Token</TagBadge>}
      </div>

      {/* Complete bundle summary & actions */}
      <div
        className="rounded-[18px] border p-3.5 space-y-2.5"
        style={{ backgroundColor: 'var(--surface-soft)', borderColor: 'var(--hairline)' }}
      >
        <div className="flex items-center gap-2 text-xs font-semibold">
          <Layers className="w-4 h-4" style={{ color: 'var(--primary)' }} />
          <span>Complete Setup Bundle</span>
        </div>
        {planLoading ? (
          <div className="flex items-center gap-2 text-xs" style={{ color: 'var(--ink-muted)' }}>
            <Loader2 className="w-3.5 h-3.5 animate-spin" />
            Calculating required weights, configs, tokenizers &amp; shards…
          </div>
        ) : bundlePlan ? (
          <div className="text-xs space-y-1" style={{ color: 'var(--ink-muted)' }}>
            <div>
              Includes <strong style={{ color: 'var(--ink)' }}>{bundlePlan.fileCount} files</strong> (
              {formatBytes(bundlePlan.totalBytes)}) · {bundlePlan.primaryFormat}
            </div>
            <div className="text-[11px]">
              Automatically bundles config JSON, tokenizer, index files, split shards, and mmproj
              vision projectors where present.
            </div>
          </div>
        ) : (
          <div className="text-xs" style={{ color: 'var(--ink-muted)' }}>
            Downloads weights together with all required config &amp; tokenizer files to Kelvin&apos;s
            backend disk.
          </div>
        )}
        <div className="flex flex-col gap-2 pt-1">
          <PrimaryButton className="w-full" disabled={busy} onClick={onDownloadComplete}>
            {busy ? <Loader2 className="w-4 h-4 animate-spin" /> : <Download className="w-4 h-4" />}
            Download Complete Bundle
          </PrimaryButton>
          <OutlinedButton className="w-full" disabled={busy} onClick={onDownloadAll}>
            Download Entire Repo (All Files)
          </OutlinedButton>
        </div>
      </div>

      {isGatedRepo(model) && !hasToken && (
        <div
          className="rounded-[16px] p-3 flex items-center gap-2.5 text-xs"
          style={{ backgroundColor: 'var(--warning-container)' }}
        >
          <Lock className="w-4 h-4 shrink-0" style={{ color: 'var(--warning)' }} />
          <span className="flex-1">
            This repository is gated. Add your Hugging Face token in Settings to download.
          </span>
          <button
            type="button"
            onClick={onOpenSettings}
            className="font-semibold underline cursor-pointer shrink-0"
          >
            Add
          </button>
        </div>
      )}

      {loading ? (
        <div className="py-6 flex items-center justify-center gap-2 text-xs" style={{ color: 'var(--ink-muted)' }}>
          <Loader2 className="w-4 h-4 animate-spin" />
          Loading repository files from Hugging Face…
        </div>
      ) : (
        <>
          {error && (
            <div className="text-xs" style={{ color: 'var(--danger)' }}>
              {error}
            </div>
          )}
          <div className="text-sm font-semibold">
            Repository files ({model.siblings.length})
          </div>
          <div className="space-y-2 max-h-[340px] overflow-y-auto pr-1">
            {sorted.map((file) => {
              const size = siblingSizeBytes(file);
              const isGgufQuant =
                file.rfilename.toLowerCase().endsWith('.gguf') &&
                !file.rfilename.toLowerCase().includes('mmproj');
              const inPlan = bundlePlan?.files.some((f) => f.rfilename === file.rfilename);
              return (
                <div
                  key={file.rfilename}
                  className="rounded-[14px] border p-2.5 flex items-center gap-2"
                  style={{
                    backgroundColor: inPlan ? 'var(--elevated-card)' : 'var(--bg)',
                    borderColor: 'var(--hairline)',
                  }}
                >
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center gap-1.5 flex-wrap">
                      <span className="font-mono text-[11px] break-all">{file.rfilename}</span>
                      {inPlan && <TagBadge emphasized>In bundle</TagBadge>}
                    </div>
                    <div
                      className="text-[11px] font-mono tabular-nums mt-0.5"
                      style={{ color: 'var(--ink-muted)' }}
                    >
                      {siblingFormatLabel(file.rfilename)} ·{' '}
                      {size > 0 ? formatBytes(size) : 'Size unknown'}
                    </div>
                  </div>
                  {isGgufQuant && (
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => onDownloadQuantBundle(file.rfilename)}
                      title="Download this GGUF quant together with shards, projector & setup files"
                      className="px-2.5 py-1.5 rounded-xl text-[11px] font-semibold cursor-pointer shrink-0 hover:opacity-80"
                      style={{
                        backgroundColor: 'var(--primary-container)',
                        color: 'var(--on-primary-container)',
                      }}
                    >
                      Use quant
                    </button>
                  )}
                </div>
              );
            })}
          </div>
        </>
      )}
    </div>
  );
}

function BundleCard({
  bundle,
  isLoaded,
  isLoadingRuntime,
  onLoad,
  onUnload,
  onPause,
  onResume,
  onDelete,
  onToggleAutoUpdate,
}: {
  bundle: ModelBundleRecord;
  isLoaded: boolean;
  isLoadingRuntime: boolean;
  onLoad: () => void;
  onUnload: () => void;
  onPause: () => void;
  onResume: () => void;
  onDelete: () => void;
  onToggleAutoUpdate: () => void;
}) {
  const [expanded, setExpanded] = useState(false);
  const shortName = bundle.repoId.includes('/')
    ? bundle.repoId.slice(bundle.repoId.indexOf('/') + 1)
    : bundle.repoId;
  const pct =
    bundle.totalBytes > 0
      ? Math.min(100, Math.round((bundle.downloadedBytes / bundle.totalBytes) * 100))
      : bundle.fileCount > 0
      ? Math.round((bundle.completedFiles / bundle.fileCount) * 100)
      : 0;
  const isDownloading = bundle.status === 'downloading' || bundle.status === 'queued';

  return (
    <div
      className="rounded-[22px] border p-4 space-y-3"
      style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
    >
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          <div className="text-base font-semibold truncate">{shortName}</div>
          <div className="font-mono text-[11px] truncate" style={{ color: 'var(--ink-muted)' }}>
            {bundle.repoId}
          </div>
        </div>
        <div className="flex items-center gap-1.5 shrink-0">
          {isLoaded && <TagBadge emphasized>Active</TagBadge>}
          <TagBadge
            warning={bundle.status === 'failed' || bundle.status === 'paused'}
            emphasized={bundle.status === 'completed'}
          >
            {bundle.primaryFormat}
          </TagBadge>
        </div>
      </div>

      {/* Progress & counts */}
      <div className="space-y-1.5">
        <div className="flex items-center justify-between font-mono text-[11px] tabular-nums" style={{ color: 'var(--ink-muted)' }}>
          <span className="capitalize">
            {bundle.status} · {bundle.completedFiles}/{bundle.fileCount} files
          </span>
          <span>
            {formatBytes(bundle.downloadedBytes)} / {formatBytes(bundle.totalBytes)} ({pct}%)
          </span>
        </div>
        <div
          className="w-full h-2 rounded-full overflow-hidden"
          style={{ backgroundColor: 'var(--surface-soft)' }}
        >
          <div
            className="h-full transition-all duration-300"
            style={{
              width: `${pct}%`,
              backgroundColor:
                bundle.status === 'failed'
                  ? 'var(--danger)'
                  : bundle.status === 'completed'
                  ? 'var(--sage)'
                  : 'var(--primary)',
            }}
          />
        </div>
      </div>

      {bundle.errorMessage && (
        <div
          className="rounded-[12px] p-2.5 text-xs"
          style={{ backgroundColor: 'var(--danger-container)', color: 'var(--danger)' }}
        >
          {bundle.errorMessage}
        </div>
      )}

      {bundle.runtimeNote && (
        <div
          className="rounded-[12px] p-2.5 text-xs leading-relaxed"
          style={{ backgroundColor: 'var(--surface-soft)', color: 'var(--ink-muted)' }}
        >
          {bundle.runtimeNote}
        </div>
      )}

      {/* Action buttons */}
      <div className="flex flex-wrap items-center gap-2">
        {bundle.status === 'completed' &&
          (isLoaded ? (
            <OutlinedButton onClick={onUnload}>
              <Square className="w-3.5 h-3.5" />
              Unload
            </OutlinedButton>
          ) : (
            <PrimaryButton disabled={isLoadingRuntime} onClick={onLoad}>
              {isLoadingRuntime ? (
                <Loader2 className="w-3.5 h-3.5 animate-spin" />
              ) : (
                <Play className="w-3.5 h-3.5" />
              )}
              Load in Kelvin
            </PrimaryButton>
          ))}
        {isDownloading && (
          <OutlinedButton onClick={onPause}>
            <Pause className="w-3.5 h-3.5" />
            Pause
          </OutlinedButton>
        )}
        {(bundle.status === 'paused' || bundle.status === 'failed') && (
          <PrimaryButton onClick={onResume}>
            <Download className="w-3.5 h-3.5" />
            {bundle.status === 'paused' ? 'Resume' : 'Retry'}
          </PrimaryButton>
        )}
        <button
          type="button"
          onClick={() => setExpanded((v) => !v)}
          className="inline-flex items-center gap-1 px-2.5 py-2 rounded-[12px] text-xs font-medium cursor-pointer hover:opacity-80"
          style={{ color: 'var(--ink-muted)' }}
        >
          {expanded ? <ChevronUp className="w-3.5 h-3.5" /> : <ChevronDown className="w-3.5 h-3.5" />}
          Files ({bundle.fileCount})
        </button>
      </div>

      {expanded && (
        <div
          className="rounded-[12px] border p-2.5 max-h-[180px] overflow-y-auto space-y-1.5"
          style={{ backgroundColor: 'var(--bg)', borderColor: 'var(--hairline)' }}
        >
          {bundle.files.map((f) => (
            <div key={f.rfilename} className="text-[11px] font-mono flex items-center justify-between gap-2">
              <div className="min-w-0 truncate">
                <span style={{ color: 'var(--ink)' }}>{f.rfilename}</span>
                {f.sha256 && (
                  <span className="ml-1.5 opacity-60">#{f.sha256.slice(0, 8)}</span>
                )}
              </div>
              <span
                className="shrink-0 tabular-nums"
                style={{
                  color:
                    f.status === 'completed'
                      ? 'var(--sage)'
                      : f.status === 'failed'
                      ? 'var(--danger)'
                      : 'var(--ink-muted)',
                }}
              >
                {f.status === 'completed' ? 'OK' : f.status} · {formatBytes(f.sizeBytes)}
              </span>
            </div>
          ))}
        </div>
      )}

      <div
        className="border-t pt-2.5 flex items-center justify-between"
        style={{ borderColor: 'var(--hairline)' }}
      >
        <div className="flex items-center gap-2 text-xs">
          <KelvinSwitch
            checked={bundle.autoUpdate}
            onChange={onToggleAutoUpdate}
            label="Auto-update"
          />
          <span>Auto-update</span>
        </div>
        <button
          type="button"
          onClick={onDelete}
          aria-label="Delete model bundle"
          className="p-2 rounded-xl hover:opacity-75 cursor-pointer"
          style={{ color: 'var(--danger)' }}
        >
          <Trash2 className="w-4 h-4" />
        </button>
      </div>
    </div>
  );
}

function EmptyModelsCard({
  title,
  subtitle,
  actionLabel,
  onAction,
}: {
  title: string;
  subtitle: string;
  actionLabel: string;
  onAction: () => void;
}) {
  return (
    <div
      className="rounded-[24px] border p-6 flex flex-col items-center text-center max-w-[560px] mx-auto mt-4"
      style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
    >
      <div className="w-full max-w-[260px] aspect-[4/3] rounded-[18px] overflow-hidden mb-4">
        <img
          src="/images/img_empty_models.jpg"
          alt="Curated local model library illustration"
          referrerPolicy="no-referrer"
          className="w-full h-full object-cover"
        />
      </div>
      <div className="text-base font-semibold">{title}</div>
      <p className="text-xs mt-1.5 max-w-[400px] leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
        {subtitle}
      </p>
      <PrimaryButton className="mt-4" onClick={onAction}>
        <FolderOpen className="w-4 h-4" />
        {actionLabel}
      </PrimaryButton>
    </div>
  );
}

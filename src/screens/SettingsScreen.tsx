import React, { useState } from 'react';
import {
  CheckCircle2,
  Cpu,
  Key,
  Loader2,
  Plus,
  Shield,
  Sliders,
  Square,
  Trash2,
  Wifi,
  XCircle,
} from 'lucide-react';
import {
  CustomApiFormat,
  ProviderConfigEntity,
  ProviderType,
  PROVIDER_TYPE_META,
} from '../data/models';
import { ConnectionTestResult, testProviderConnection } from '../data/inferenceRouter';
import { useKelvin } from '../state/useKelvinStore';
import {
  KelvinSwitch,
  Modal,
  OutlinedButton,
  PrimaryButton,
  TagBadge,
} from '../components/ui';

export function SettingsScreen() {
  const k = useKelvin();
  const [hfTokenInput, setHfTokenInput] = useState('');

  // Edit / Create modal state
  const [modalMode, setModalMode] = useState<'edit' | 'create' | null>(null);
  const [editing, setEditing] = useState<ProviderConfigEntity | null>(null);
  const [editName, setEditName] = useState('');
  const [editFormat, setEditFormat] = useState<CustomApiFormat>('OPENAI');
  const [editUrl, setEditUrl] = useState('');
  const [editModel, setEditModel] = useState('');
  const [editKey, setEditKey] = useState('');
  const [editHeaders, setEditHeaders] = useState('');
  const [editUseProxy, setEditUseProxy] = useState(true);
  const [formError, setFormError] = useState<string | null>(null);

  // Per-provider test results
  const [testingId, setTestingId] = useState<string | null>(null);
  const [testResults, setTestResults] = useState<Record<string, ConnectionTestResult>>({});

  const hasHf = k.hasHuggingFaceToken();
  const caps = k.runtimeStatus?.capabilities;
  const loadedModel = k.runtimeStatus?.loadedModel;

  const openEditor = (p: ProviderConfigEntity) => {
    setFormError(null);
    setModalMode('edit');
    setEditing(p);
    setEditName(p.displayName);
    setEditFormat(
      p.apiFormat ||
        (p.providerType === ProviderType.GEMINI
          ? 'GEMINI'
          : p.providerType === ProviderType.ANTHROPIC
          ? 'ANTHROPIC'
          : 'OPENAI')
    );
    setEditUrl(p.baseUrl);
    setEditModel(p.defaultModelId);
    setEditKey('');
    setEditHeaders(p.customHeadersJson || '');
    setEditUseProxy(p.useProxy !== false);
  };

  const openCreateCustom = () => {
    setFormError(null);
    setModalMode('create');
    setEditing(null);
    setEditName('');
    setEditFormat('OPENAI');
    setEditUrl('https://api.example.com/v1');
    setEditModel('');
    setEditKey('');
    setEditHeaders('');
    setEditUseProxy(true);
  };

  const handleSaveModal = () => {
    const cleanUrl = editUrl.trim();
    const cleanName = editName.trim();
    const cleanModel = editModel.trim();
    if (!cleanName) {
      setFormError('Display name is required.');
      return;
    }
    if (editing?.providerType !== ProviderType.KELVIN_LOCAL && !cleanUrl) {
      setFormError('Base URL is required.');
      return;
    }
    if (editHeaders.trim()) {
      try {
        const parsed = JSON.parse(editHeaders);
        if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
          setFormError('Custom headers must be a JSON object, e.g. {"X-Header": "value"}.');
          return;
        }
      } catch {
        setFormError('Custom headers must be valid JSON.');
        return;
      }
    }

    if (modalMode === 'create') {
      k.addProvider(
        {
          providerType: ProviderType.CUSTOM,
          displayName: cleanName,
          baseUrl: cleanUrl,
          defaultModelId: cleanModel || 'default',
          useProxy: editUseProxy,
          apiFormat: editFormat,
          customHeadersJson: editHeaders.trim() || undefined,
          isCustom: true,
          historySharingEnabled: true,
          networkWarningsEnabled: true,
          enabled: true,
        },
        editKey || undefined
      );
    } else if (editing) {
      k.saveProvider(
        {
          ...editing,
          displayName: cleanName,
          baseUrl: cleanUrl,
          defaultModelId: cleanModel,
          useProxy: editing.providerType === ProviderType.KELVIN_LOCAL ? false : editUseProxy,
          apiFormat: editing.providerType === ProviderType.CUSTOM ? editFormat : editing.apiFormat,
          customHeadersJson: editHeaders.trim() || undefined,
        },
        editKey || undefined
      );
    }
    setModalMode(null);
    setEditing(null);
  };

  const runTest = async (provider: ProviderConfigEntity) => {
    setTestingId(provider.id);
    try {
      const result = await testProviderConnection(provider);
      setTestResults((prev) => ({ ...prev, [provider.id]: result }));
    } finally {
      setTestingId(null);
    }
  };

  return (
    <div className="h-full overflow-y-auto p-4 sm:p-6">
      <div className="max-w-[960px] mx-auto space-y-5">
        <div>
          <h1 className="font-display text-2xl sm:text-3xl font-medium">Settings</h1>
          <p className="text-xs mt-1 leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
            Manage Kelvin&apos;s built-in local backend, add any custom API provider with backend
            proxy ON/OFF control, and tune resource safety limits. API keys stay strictly in this
            browser&apos;s local storage and are never exported or synced.
          </p>
        </div>

        {/* HF Token + Safety Controls */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <div
            className="rounded-[22px] border p-5 space-y-3"
            style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
          >
            <div className="flex items-start gap-2.5">
              <Key className="w-5 h-5 shrink-0 mt-0.5" style={{ color: 'var(--primary)' }} />
              <div className="flex-1 min-w-0">
                <div className="text-sm font-semibold">Hugging Face Token</div>
                <div className="text-xs" style={{ color: 'var(--ink-muted)' }}>
                  Optional · Unlocks gated repos &amp; HF Router inference
                </div>
              </div>
              <TagBadge emphasized={hasHf}>{hasHf ? 'Saved' : 'Optional'}</TagBadge>
            </div>
            <input
              type="password"
              value={hfTokenInput}
              onChange={(e) => setHfTokenInput(e.target.value)}
              placeholder={hasHf ? 'Replace HF token (hf_…)' : 'Enter HF token (hf_…)'}
              className="w-full px-3.5 py-2.5 rounded-[16px] border text-sm focus:outline-none"
              style={{
                backgroundColor: 'var(--bg)',
                borderColor: 'var(--hairline)',
                color: 'var(--ink)',
              }}
            />
            <div className="flex gap-2">
              <PrimaryButton
                onClick={() => {
                  k.saveHuggingFaceToken(hfTokenInput);
                  setHfTokenInput('');
                }}
              >
                Save locally
              </PrimaryButton>
              {hasHf && (
                <OutlinedButton onClick={() => k.saveHuggingFaceToken('')}>Clear</OutlinedButton>
              )}
            </div>
          </div>

          <div
            className="rounded-[22px] border p-5 space-y-3"
            style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
          >
            <div className="flex items-center gap-2">
              <Sliders className="w-5 h-5" style={{ color: 'var(--sage)' }} />
              <span className="text-sm font-semibold">Safety &amp; Resource Limits</span>
            </div>
            <label className="block space-y-1">
              <span className="font-mono text-xs tabular-nums block">
                Storage cutoff: {k.prefs.storageThresholdPercent}%
              </span>
              <input
                type="range"
                min={25}
                max={98}
                value={k.prefs.storageThresholdPercent}
                onChange={(e) => k.setStorageThreshold(Number(e.target.value))}
                className="w-full kelvin-slider"
              />
            </label>
            <label className="block space-y-1">
              <span className="font-mono text-xs tabular-nums block">
                Max concurrent agents: {k.prefs.maxConcurrentAgents}
              </span>
              <input
                type="range"
                min={1}
                max={6}
                step={1}
                value={k.prefs.maxConcurrentAgents}
                onChange={(e) => k.setMaxConcurrentAgents(Number(e.target.value))}
                className="w-full kelvin-slider"
              />
            </label>
            <div className="flex items-center justify-between text-xs pt-1">
              <span>Adaptive Orchestrator learning</span>
              <KelvinSwitch
                checked={k.prefs.adaptiveLearningEnabled}
                onChange={k.setAdaptiveLearning}
                label="Adaptive Orchestrator learning"
              />
            </div>
            <div className="flex items-center justify-between text-xs">
              <span>Auto-update models</span>
              <KelvinSwitch
                checked={k.prefs.autoModelUpdates}
                onChange={k.setAutoModelUpdates}
                label="Auto-update models"
              />
            </div>
          </div>
        </div>

        {/* Providers */}
        <section className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="font-sans text-base font-semibold">
                Inference Providers &amp; Local Runtimes
              </h2>
              <p className="text-xs" style={{ color: 'var(--ink-muted)' }}>
                Enable Backend Proxy to route API calls through Kelvin&apos;s server and bypass
                browser CORS blocks.
              </p>
            </div>
            <PrimaryButton onClick={openCreateCustom}>
              <Plus className="w-4 h-4" />
              Add Custom Provider
            </PrimaryButton>
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
            {k.providers.map((provider) => {
              const isKelvinLocal = provider.providerType === ProviderType.KELVIN_LOCAL;
              const meta = PROVIDER_TYPE_META[provider.providerType];
              const hasKey =
                k.hasProviderSecret(provider.id) ||
                (provider.providerType === ProviderType.HUGGINGFACE &&
                  k.hasHuggingFaceToken());
              const testRes = testResults[provider.id];
              const proxyOn = !isKelvinLocal && provider.useProxy !== false;

              return (
                <div
                  key={provider.id}
                  className="rounded-[22px] border p-5 space-y-3"
                  style={{
                    backgroundColor: 'var(--elevated-card)',
                    borderColor: 'var(--hairline)',
                  }}
                >
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <div className="text-sm font-semibold flex items-center gap-1.5">
                        {isKelvinLocal && (
                          <Cpu className="w-4 h-4 shrink-0" style={{ color: 'var(--primary)' }} />
                        )}
                        <span className="truncate">{provider.displayName}</span>
                      </div>
                      <div
                        className="font-mono text-[11px] truncate mt-0.5"
                        style={{ color: 'var(--ink-muted)' }}
                      >
                        {isKelvinLocal
                          ? loadedModel
                            ? `Loaded: ${loadedModel.repoId} (${loadedModel.engine})`
                            : 'No bundle loaded · Models → Downloaded'
                          : `${provider.defaultModelId} · ${provider.baseUrl}`}
                      </div>
                    </div>
                    <div className="flex items-center gap-1.5 shrink-0">
                      {!isKelvinLocal && (
                        <TagBadge emphasized={proxyOn}>{proxyOn ? 'Proxy' : 'Direct'}</TagBadge>
                      )}
                      {isKelvinLocal ? (
                        <TagBadge emphasized={Boolean(loadedModel)}>
                          {loadedModel ? 'Loaded' : 'Built-in'}
                        </TagBadge>
                      ) : (
                        <TagBadge
                          emphasized={hasKey || !meta.requiresApiKey}
                          warning={meta.requiresApiKey && !hasKey}
                        >
                          {provider.isCustom
                            ? provider.apiFormat || 'OPENAI'
                            : !meta.requiresApiKey
                            ? 'Local'
                            : hasKey
                            ? 'Key set'
                            : 'No key'}
                        </TagBadge>
                      )}
                    </div>
                  </div>

                  {isKelvinLocal && (
                    <div
                      className="rounded-[12px] p-2.5 text-xs space-y-1"
                      style={{ backgroundColor: 'var(--surface-soft)', color: 'var(--ink-muted)' }}
                    >
                      <div>
                        ONNX / Transformers.js:{' '}
                        <strong style={{ color: 'var(--ink)' }}>
                          {caps?.transformersAvailable ? 'Ready' : 'Unavailable'}
                        </strong>
                      </div>
                      <div>
                        GGUF / llama.cpp:{' '}
                        <strong style={{ color: 'var(--ink)' }}>
                          {caps?.nodeLlamaCppAvailable || caps?.llamaServerPath
                            ? 'Engine detected'
                            : 'Not installed on host'}
                        </strong>
                      </div>
                    </div>
                  )}

                  <div className="border-t" style={{ borderColor: 'var(--hairline)' }} />

                  {!isKelvinLocal && (
                    <div className="flex items-center justify-between text-xs">
                      <span>Use Backend Proxy (bypass CORS)</span>
                      <KelvinSwitch
                        checked={proxyOn}
                        onChange={() => k.toggleProviderProxy(provider.id)}
                        label={`Use Backend Proxy for ${provider.displayName}`}
                      />
                    </div>
                  )}

                  <div className="flex items-center justify-between text-xs">
                    <span>Share full chat history</span>
                    <KelvinSwitch
                      checked={provider.historySharingEnabled}
                      onChange={() => k.toggleProviderHistory(provider.id)}
                      label="Share full chat history"
                    />
                  </div>

                  {!isKelvinLocal && (
                    <div className="flex items-center justify-between text-xs">
                      <span>Network privacy warnings</span>
                      <KelvinSwitch
                        checked={provider.networkWarningsEnabled}
                        onChange={() => k.toggleProviderNetworkWarning(provider.id)}
                        label="Network privacy warnings"
                      />
                    </div>
                  )}

                  {testRes && (
                    <div
                      className="rounded-[12px] p-2.5 text-xs flex items-start gap-2"
                      style={{
                        backgroundColor: testRes.ok
                          ? 'var(--sage-container)'
                          : 'var(--danger-container)',
                        color: testRes.ok ? 'var(--on-sage-container)' : 'var(--danger)',
                      }}
                    >
                      {testRes.ok ? (
                        <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5" />
                      ) : (
                        <XCircle className="w-4 h-4 shrink-0 mt-0.5" />
                      )}
                      <div className="min-w-0 break-words">
                        {testRes.ok
                          ? `${testRes.message || 'Connected'}${
                              testRes.latencyMs ? ` · ${testRes.latencyMs}ms` : ''
                            }`
                          : `${testRes.status ? `HTTP ${testRes.status}: ` : ''}${
                              testRes.error || 'Connection failed'
                            }`}
                      </div>
                    </div>
                  )}

                  <div className="flex flex-wrap gap-2">
                    <OutlinedButton
                      className="flex-1"
                      disabled={testingId === provider.id}
                      onClick={() => void runTest(provider)}
                    >
                      {testingId === provider.id ? (
                        <Loader2 className="w-3.5 h-3.5 animate-spin" />
                      ) : (
                        <Wifi className="w-3.5 h-3.5" />
                      )}
                      Test
                    </OutlinedButton>
                    {isKelvinLocal ? (
                      loadedModel && (
                        <OutlinedButton className="flex-1" onClick={() => void k.unloadKelvinRuntime()}>
                          <Square className="w-3.5 h-3.5" />
                          Unload
                        </OutlinedButton>
                      )
                    ) : (
                      <OutlinedButton className="flex-1" onClick={() => openEditor(provider)}>
                        Configure
                      </OutlinedButton>
                    )}
                    {provider.isCustom && (
                      <button
                        type="button"
                        onClick={() => k.deleteProvider(provider.id)}
                        aria-label={`Delete ${provider.displayName}`}
                        className="p-2.5 rounded-[14px] border hover:opacity-75 cursor-pointer"
                        style={{ borderColor: 'var(--hairline)', color: 'var(--danger)' }}
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        </section>

        <div
          className="rounded-[18px] p-4 flex items-start gap-2.5 text-xs leading-relaxed"
          style={{ backgroundColor: 'var(--surface-soft)', color: 'var(--ink-muted)' }}
        >
          <Shield className="w-4 h-4 shrink-0 mt-0.5" style={{ color: 'var(--sage)' }} />
          <span>
            With <strong>Backend Proxy</strong> enabled, requests route through Kelvin&apos;s built-in
            server so OpenAI-compatible, Gemini, Anthropic, Ollama, and custom APIs work without
            browser CORS errors. Disable it per provider to send requests directly from your browser.
          </span>
        </div>
      </div>

      {/* Add / Edit Provider Modal */}
      <Modal
        open={modalMode !== null}
        onClose={() => setModalMode(null)}
        title={modalMode === 'create' ? 'Add Custom Provider' : editing?.displayName ?? 'Configure Provider'}
      >
        <div className="space-y-3">
          {formError && (
            <div
              className="rounded-[12px] p-2.5 text-xs"
              style={{ backgroundColor: 'var(--danger-container)', color: 'var(--danger)' }}
            >
              {formError}
            </div>
          )}

          <label className="block">
            <span className="text-xs font-medium block mb-1" style={{ color: 'var(--ink-muted)' }}>
              Display Name
            </span>
            <input
              type="text"
              value={editName}
              onChange={(e) => setEditName(e.target.value)}
              placeholder="e.g. Groq, DeepSeek, LM Studio, My Server"
              className="w-full px-3.5 py-2.5 rounded-[14px] border text-sm focus:outline-none"
              style={{
                backgroundColor: 'var(--elevated-card)',
                borderColor: 'var(--hairline)',
                color: 'var(--ink)',
              }}
            />
          </label>

          {(modalMode === 'create' || editing?.providerType === ProviderType.CUSTOM) && (
            <label className="block">
              <span className="text-xs font-medium block mb-1" style={{ color: 'var(--ink-muted)' }}>
                API Wire Format
              </span>
              <select
                value={editFormat}
                onChange={(e) => setEditFormat(e.target.value as CustomApiFormat)}
                className="w-full px-3.5 py-2.5 rounded-[14px] border text-sm focus:outline-none"
                style={{
                  backgroundColor: 'var(--elevated-card)',
                  borderColor: 'var(--hairline)',
                  color: 'var(--ink)',
                }}
              >
                <option value="OPENAI">OpenAI-Compatible (/chat/completions)</option>
                <option value="GEMINI">Google Gemini (/v1beta/models/...)</option>
                <option value="ANTHROPIC">Anthropic Messages (/v1/messages)</option>
              </select>
            </label>
          )}

          <label className="block">
            <span className="text-xs font-medium block mb-1" style={{ color: 'var(--ink-muted)' }}>
              Base URL
            </span>
            <input
              type="text"
              value={editUrl}
              onChange={(e) => setEditUrl(e.target.value)}
              placeholder="https://api.groq.com/openai/v1"
              className="w-full px-3.5 py-2.5 rounded-[14px] border font-mono text-sm focus:outline-none"
              style={{
                backgroundColor: 'var(--elevated-card)',
                borderColor: 'var(--hairline)',
                color: 'var(--ink)',
              }}
            />
          </label>

          <label className="block">
            <span className="text-xs font-medium block mb-1" style={{ color: 'var(--ink-muted)' }}>
              Model ID
            </span>
            <input
              type="text"
              value={editModel}
              onChange={(e) => setEditModel(e.target.value)}
              placeholder="llama-3.3-70b-versatile"
              className="w-full px-3.5 py-2.5 rounded-[14px] border font-mono text-sm focus:outline-none"
              style={{
                backgroundColor: 'var(--elevated-card)',
                borderColor: 'var(--hairline)',
                color: 'var(--ink)',
              }}
            />
          </label>

          <label className="block">
            <span className="text-xs font-medium block mb-1" style={{ color: 'var(--ink-muted)' }}>
              API Key {modalMode === 'edit' ? '(leave blank to keep current)' : '(optional)'}
            </span>
            <input
              type="password"
              value={editKey}
              onChange={(e) => setEditKey(e.target.value)}
              placeholder="sk-…"
              className="w-full px-3.5 py-2.5 rounded-[14px] border text-sm focus:outline-none"
              style={{
                backgroundColor: 'var(--elevated-card)',
                borderColor: 'var(--hairline)',
                color: 'var(--ink)',
              }}
            />
          </label>

          <label className="block">
            <span className="text-xs font-medium block mb-1" style={{ color: 'var(--ink-muted)' }}>
              Custom Headers JSON (optional)
            </span>
            <textarea
              rows={2}
              value={editHeaders}
              onChange={(e) => setEditHeaders(e.target.value)}
              placeholder='{"X-Custom-Header": "value"}'
              className="w-full px-3.5 py-2 rounded-[14px] border font-mono text-xs focus:outline-none"
              style={{
                backgroundColor: 'var(--elevated-card)',
                borderColor: 'var(--hairline)',
                color: 'var(--ink)',
              }}
            />
          </label>

          <div
            className="rounded-[14px] p-3 flex items-center justify-between gap-2 text-xs"
            style={{ backgroundColor: 'var(--surface-soft)' }}
          >
            <div>
              <div className="font-medium">Use Backend Proxy</div>
              <div className="text-[11px]" style={{ color: 'var(--ink-muted)' }}>
                Recommended — avoids browser CORS errors. Turn off for direct browser requests.
              </div>
            </div>
            <KelvinSwitch
              checked={editUseProxy}
              onChange={setEditUseProxy}
              label="Use Backend Proxy"
            />
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <OutlinedButton onClick={() => setModalMode(null)}>Cancel</OutlinedButton>
            <PrimaryButton onClick={handleSaveModal}>
              {modalMode === 'create' ? 'Add Provider' : 'Save'}
            </PrimaryButton>
          </div>
        </div>
      </Modal>
    </div>
  );
}

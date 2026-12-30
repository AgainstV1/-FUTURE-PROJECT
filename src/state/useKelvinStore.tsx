import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import {
  AdaptationProfileEntity,
  AgentActivityLogEntity,
  AgentTaskEntity,
  AgentTaskStatus,
  AvoidListEntity,
  ChatMessageEntity,
  ConversationEntity,
  DownloadedModelEntity,
  DownloadStatus,
  ExecutionMode,
  EXECUTION_MODE_META,
  KelvinPrefsState,
  MemoryEntity,
  MessageRole,
  MessageStatus,
  ModelBundleRecord,
  PendingOutageState,
  PendingSafeApproval,
  ProgressVerbosity,
  ProviderConfigEntity,
  ProviderType,
  PROVIDER_TYPE_META,
  RuntimeStatus,
  SelectableModel,
  ThemePosture,
  uid,
  WorkspaceMode,
} from '../data/models';
import { defaultAdaptation, defaultConversation, storage } from '../data/storage';
import { DeviceTelemetry, readDeviceTelemetry } from '../data/telemetry';
import { generateReply } from '../data/inferenceRouter';
import {
  GitHubRepoItem,
  searchGitHubRepos,
} from '../data/huggingface';
import {
  ProposedSandboxEdit,
  SandboxEngine,
  SandboxFileItem,
  TerminalEntry,
  TerminalLineKind,
} from '../data/sandboxEngine';

interface CommunityState {
  loading: boolean;
  repos: GitHubRepoItem[];
  error: string | null;
}

interface KelvinContextValue {
  prefs: KelvinPrefsState;
  conversations: ConversationEntity[];
  activeConversationId: string;
  activeMessages: ChatMessageEntity[];
  providers: ProviderConfigEntity[];
  memories: MemoryEntity[];
  activityLogs: AgentActivityLogEntity[];
  tasks: AgentTaskEntity[];
  avoidList: AvoidListEntity[];
  adaptation: AdaptationProfileEntity;
  downloadedModels: DownloadedModelEntity[];
  selectableModels: SelectableModel[];
  selectedModelId: string;
  isSending: boolean;
  pendingSafeApproval: PendingSafeApproval | null;
  pendingOutage: PendingOutageState | null;
  telemetry: DeviceTelemetry | null;
  communityState: CommunityState;
  toast: string | null;
  pendingDeleteConvMemories: { conv: ConversationEntity; memCount: number } | null;

  // Actions
  emitToast: (msg: string) => void;
  clearToast: () => void;
  refreshTelemetry: () => void;
  selectModel: (modelId: string) => void;
  openNewConversation: (mode: WorkspaceMode, separateTab: boolean) => void;
  selectConversation: (id: string) => void;
  requestDeleteConversation: (conv: ConversationEntity) => void;
  confirmDeleteConversation: (deleteDerivedMemories: boolean) => void;
  dismissDeleteConversationDialog: () => void;
  sendPrompt: (rawText: string) => void;
  approveSafePrompt: () => void;
  dismissSafePrompt: () => void;
  retryOutagePrompt: () => void;
  dismissOutage: () => void;
  revertActivityLog: (logId: string) => void;
  deleteAvoidEntry: (id: string) => void;
  deleteMemory: (id: string) => void;

  setExecutionMode: (mode: ExecutionMode) => void;
  setSkipUnrestrictedConfirm: (skip: boolean) => void;
  setPersistentMode: (enabled: boolean) => void;
  setAgentEnabled: (enabled: boolean) => void;
  setProgressVerbosity: (v: ProgressVerbosity) => void;
  setContextPooled: (pooled: boolean) => void;
  setStorageThreshold: (percent: number) => void;
  setOrchestratorModelId: (id: string) => void;
  setAutoModelUpdates: (enabled: boolean) => void;
  setMaxConcurrentAgents: (count: number) => void;
  setAdaptiveLearning: (enabled: boolean) => void;

  toggleTaskProtection: (taskId: string) => void;
  cycleTaskPriority: (taskId: string) => void;
  terminateTask: (taskId: string) => void;

  saveProvider: (provider: ProviderConfigEntity, apiKeyInput?: string) => void;
  addProvider: (provider: Omit<ProviderConfigEntity, 'id' | 'updatedAt'>, apiKeyInput?: string) => ProviderConfigEntity;
  deleteProvider: (providerId: string) => void;
  toggleProviderProxy: (providerId: string) => void;
  hasProviderSecret: (providerId: string) => boolean;
  toggleProviderHistory: (providerId: string) => void;
  toggleProviderNetworkWarning: (providerId: string) => void;
  hasHuggingFaceToken: () => boolean;
  saveHuggingFaceToken: (token: string) => void;

  saveAdaptation: (profile: AdaptationProfileEntity) => void;
  refreshCommunityHub: (query: string) => void;
  buildExportJson: () => string;

  // Backend complete model bundles & built-in runtime
  serverBundles: ModelBundleRecord[];
  runtimeStatus: RuntimeStatus | null;
  runtimeBusyId: string | null;
  refreshServerModels: () => Promise<void>;
  refreshRuntimeStatus: () => Promise<void>;
  startBundleDownload: (
    repoId: string,
    opts?: {
      pipelineTag?: string;
      lastModified?: string;
      mode?: 'complete' | 'all' | 'custom';
      selectedFiles?: string[];
      preferredQuantFile?: string;
    }
  ) => Promise<boolean>;
  pauseBundleDownload: (bundleId: string) => Promise<void>;
  deleteBundle: (bundleId: string) => Promise<void>;
  toggleBundleAutoUpdate: (bundleId: string) => Promise<void>;
  loadBundleInKelvin: (bundleId: string) => Promise<boolean>;
  unloadKelvinRuntime: () => Promise<void>;
  secretVersion: number;

  // Sandbox
  sandboxEntries: TerminalEntry[];
  sandboxFiles: SandboxFileItem[];
  sandboxCwd: string;
  sandboxUndoCount: number;
  sandboxTotalSize: number;
  sandboxSelectedPath: string | null;
  sandboxEditorContent: string;
  sandboxEditorDirty: boolean;
  sandboxAgentMode: boolean;
  sandboxAgentBusy: boolean;
  sandboxPendingRm: string | null;
  sandboxProposedEdits: ProposedSandboxEdit[];
  setSandboxAgentMode: (enabled: boolean) => void;
  submitSandboxInput: (raw: string) => void;
  runSandboxCommand: (cmd: string) => void;
  confirmSandboxRm: () => void;
  dismissSandboxRm: () => void;
  openSandboxFile: (relPath: string) => void;
  onSandboxEditorChange: (text: string) => void;
  saveSandboxFile: () => void;
  createSandboxFile: (name: string) => void;
  applyProposedEdit: (edit: ProposedSandboxEdit) => void;
  dismissProposedEdit: (edit: ProposedSandboxEdit) => void;
  dismissAllProposedEdits: () => void;
}

const KelvinContext = createContext<KelvinContextValue | null>(null);

export function KelvinProvider({ children }: { children: React.ReactNode }) {
  const [prefs, setPrefs] = useState<KelvinPrefsState>(() => storage.loadPrefs());
  const [conversations, setConversations] = useState<ConversationEntity[]>(() => storage.loadConversations());
  const [activeConversationId, setActiveConversationId] = useState<string>(
    () => storage.loadConversations()[0]?.id ?? 'conv_default'
  );
  const [messages, setMessages] = useState<ChatMessageEntity[]>(() => storage.loadMessages());
  const [providers, setProviders] = useState<ProviderConfigEntity[]>(() => storage.loadProviders());
  const [memories, setMemories] = useState<MemoryEntity[]>(() => storage.loadMemories());
  const [activityLogs, setActivityLogs] = useState<AgentActivityLogEntity[]>(() => storage.loadActivityLogs());
  const [tasks, setTasks] = useState<AgentTaskEntity[]>(() => storage.loadTasks());
  const [avoidList, setAvoidList] = useState<AvoidListEntity[]>(() => storage.loadAvoidList());
  const [adaptation, setAdaptation] = useState<AdaptationProfileEntity>(() => storage.loadAdaptation());
  const [downloadedModels, setDownloadedModels] = useState<DownloadedModelEntity[]>(() =>
    storage.loadDownloadedModels()
  );
  const [serverBundles, setServerBundles] = useState<ModelBundleRecord[]>([]);
  const [runtimeStatus, setRuntimeStatus] = useState<RuntimeStatus | null>(null);
  const [runtimeBusyId, setRuntimeBusyId] = useState<string | null>(null);
  const [selectedModelId, setSelectedModelId] = useState<string>(
    () => storage.loadConversations()[0]?.activeModelId ?? 'provider:prov_kelvin_local'
  );
  const [isSending, setIsSending] = useState(false);
  const [pendingSafeApproval, setPendingSafeApproval] = useState<PendingSafeApproval | null>(null);
  const [pendingOutage, setPendingOutage] = useState<PendingOutageState | null>(null);
  const [telemetry, setTelemetry] = useState<DeviceTelemetry | null>(null);
  const [communityState, setCommunityState] = useState<CommunityState>({
    loading: false,
    repos: [],
    error: null,
  });
  const [toast, setToast] = useState<string | null>(null);
  const [secretVersion, setSecretVersion] = useState(0);
  const [pendingDeleteConvMemories, setPendingDeleteConvMemories] = useState<{
    conv: ConversationEntity;
    memCount: number;
  } | null>(null);

  const toastTimerRef = useRef<number | null>(null);
  const emitToast = useCallback((msg: string) => {
    setToast(msg);
    if (toastTimerRef.current) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setToast(null), 3500);
  }, []);
  const clearToast = useCallback(() => setToast(null), []);

  // Persist slices to localStorage
  useEffect(() => storage.savePrefs(prefs), [prefs]);
  useEffect(() => storage.saveConversations(conversations), [conversations]);
  useEffect(() => storage.saveMessages(messages), [messages]);
  useEffect(() => storage.saveProviders(providers), [providers]);
  useEffect(() => storage.saveMemories(memories), [memories]);
  useEffect(() => storage.saveActivityLogs(activityLogs), [activityLogs]);
  useEffect(() => storage.saveTasks(tasks), [tasks]);
  useEffect(() => storage.saveAvoidList(avoidList), [avoidList]);
  useEffect(() => storage.saveAdaptation(adaptation), [adaptation]);
  useEffect(() => storage.saveDownloadedModels(downloadedModels), [downloadedModels]);

  // Apply theme posture to <html>
  useEffect(() => {
    const apply = () => {
      const root = document.documentElement;
      const prefersDark = window.matchMedia?.('(prefers-color-scheme: dark)').matches;
      const isDark =
        adaptation.themePosture === ThemePosture.DARK ||
        (adaptation.themePosture === ThemePosture.SYSTEM && prefersDark);
      root.classList.toggle('dark', isDark);
    };
    apply();
    const mq = window.matchMedia?.('(prefers-color-scheme: dark)');
    mq?.addEventListener('change', apply);
    return () => mq?.removeEventListener('change', apply);
  }, [adaptation.themePosture]);

  const refreshTelemetry = useCallback(() => {
    readDeviceTelemetry().then((snap) => {
      setTelemetry(snap);
      setAdaptation((prev) =>
        !prev.phoneModelLabel || prev.phoneModelLabel === 'Web Browser'
          ? {
              ...prev,
              phoneModelLabel: `${snap.manufacturer} ${snap.model}`,
              notes: prev.notes || `Calm warm defaults tuned to ${snap.manufacturer} ${snap.model}.`,
            }
          : prev
      );
    });
  }, []);

  const refreshServerModels = useCallback(async () => {
    try {
      const r = await fetch('/api/models');
      if (!r.ok) return;
      const data = await r.json();
      if (Array.isArray(data.models)) {
        setServerBundles(data.models as ModelBundleRecord[]);
      }
    } catch {
      // Backend may be starting up
    }
  }, []);

  const refreshRuntimeStatus = useCallback(async () => {
    try {
      const r = await fetch('/api/runtime/status');
      if (!r.ok) return;
      const data = (await r.json()) as RuntimeStatus;
      setRuntimeStatus(data);
    } catch {
      // Backend may be starting up
    }
  }, []);

  useEffect(() => {
    refreshTelemetry();
    void refreshServerModels();
    void refreshRuntimeStatus();
    refreshCommunityHub('gguf llm mobile');
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Poll backend model bundles while any download is active
  useEffect(() => {
    const hasActive = serverBundles.some(
      (b) => b.status === 'downloading' || b.status === 'queued'
    );
    if (!hasActive) return;
    const id = window.setInterval(() => {
      void refreshServerModels();
    }, 1200);
    return () => window.clearInterval(id);
  }, [serverBundles, refreshServerModels]);

  const logAction = useCallback(
    (type: string, description: string, reversible: boolean, taskId = 'system') => {
      const entry: AgentActivityLogEntity = {
        id: uid('log'),
        conversationId: activeConversationId,
        taskId,
        actionType: type,
        description,
        reversible,
        snapshotJson: '',
        reverted: false,
        timestamp: Date.now(),
      };
      setActivityLogs((prev) => [entry, ...prev].slice(0, 150));
    },
    [activeConversationId]
  );

  const logAvoidEntry = useCallback((summary: string, cause: string, resolution: string) => {
    setAvoidList((prev) => [
      { id: uid('avoid'), mistakeSummary: summary, cause, resolution, createdAt: Date.now() },
      ...prev,
    ]);
  }, []);

  const hasProviderSecret = useCallback(
    (providerId: string) => {
      void secretVersion;
      return storage.hasSecret(providerId);
    },
    [secretVersion]
  );

  const hasHuggingFaceToken = useCallback(() => {
    void secretVersion;
    return storage.hasSecret(storage.HF_TOKEN_KEY);
  }, [secretVersion]);

  const selectableModels = useMemo<SelectableModel[]>(() => {
    void secretVersion;
    const list: SelectableModel[] = [];
    const loaded = runtimeStatus?.loadedModel;

    providers
      .filter((p) => p.enabled)
      .forEach((p) => {
        if (p.providerType === ProviderType.KELVIN_LOCAL) {
          const shortLoaded = loaded
            ? loaded.repoId.includes('/')
              ? loaded.repoId.slice(loaded.repoId.indexOf('/') + 1)
              : loaded.repoId
            : null;
          list.push({
            id: `provider:${p.id}`,
            label: shortLoaded ? `${shortLoaded} (Kelvin)` : p.displayName,
            subtitle: loaded
              ? `${loaded.engine} · Built-in backend`
              : 'No model loaded · Open Models → Downloaded',
            isLocal: true,
            providerConfigId: p.id,
            apiModelName: loaded?.repoId || 'loaded-bundle',
            runtimeStatus: loaded ? 'Loaded' : 'Load a model',
          });
          return;
        }
        const meta = PROVIDER_TYPE_META[p.providerType];
        const keyReady =
          !meta.requiresApiKey ||
          storage.hasSecret(p.id) ||
          (p.providerType === ProviderType.HUGGINGFACE &&
            storage.hasSecret(storage.HF_TOKEN_KEY));
        const modeTag = p.isCustom
          ? `Custom · ${p.useProxy !== false ? 'Proxy' : 'Direct'}`
          : p.providerType === ProviderType.LOCAL_OPENAI
          ? `Local Server · ${p.useProxy !== false ? 'Proxy' : 'Direct'}`
          : `BYOK · ${p.useProxy !== false ? 'Proxy' : 'Direct'}`;
        list.push({
          id: `provider:${p.id}`,
          label: p.displayName,
          subtitle: `${p.defaultModelId} · ${modeTag}`,
          isLocal: p.providerType === ProviderType.LOCAL_OPENAI,
          providerConfigId: p.id,
          apiModelName: p.defaultModelId,
          runtimeStatus: keyReady ? 'Ready' : 'Needs API Key',
        });
      });

    serverBundles
      .filter((b) => b.status === 'completed')
      .forEach((b) => {
        const isLoaded = loaded?.bundleId === b.id;
        list.push({
          id: `bundle:${b.id}`,
          label: b.repoId.includes('/') ? b.repoId.slice(b.repoId.indexOf('/') + 1) : b.repoId,
          subtitle: `${b.primaryFormat} · ${b.fileCount} files · ${isLoaded ? 'Active in Kelvin' : 'Saved on backend'}`,
          isLocal: true,
          isDownloadedFile: !isLoaded,
          providerConfigId: isLoaded ? 'prov_kelvin_local' : undefined,
          apiModelName: b.repoId,
          runtimeStatus: isLoaded ? 'Loaded' : 'Ready to load',
        });
      });

    downloadedModels
      .filter((m) => m.status === DownloadStatus.COMPLETED)
      .forEach((m) => {
        list.push({
          id: `downloaded:${m.modelKey}`,
          label: m.repoId.includes('/') ? m.repoId.slice(m.repoId.indexOf('/') + 1) : m.repoId,
          subtitle: `${m.fileName} · ${m.format}`,
          isLocal: true,
          isDownloadedFile: true,
          runtimeStatus: 'Saved link',
        });
      });

    if (list.length === 0) {
      list.push({
        id: 'local:unconfigured',
        label: 'Choose a model',
        subtitle: 'Download from Hugging Face or add a provider in Settings',
        isLocal: true,
        runtimeStatus: 'Setup needed',
      });
    }
    return list;
  }, [providers, serverBundles, downloadedModels, runtimeStatus, secretVersion]);

  const activeMessages = useMemo(
    () =>
      messages
        .filter((m) => m.conversationId === activeConversationId)
        .sort((a, b) => a.timestamp - b.timestamp),
    [messages, activeConversationId]
  );

  const selectModel = useCallback(
    (modelId: string) => {
      setSelectedModelId(modelId);
      setConversations((prev) =>
        prev.map((c) =>
          c.id === activeConversationId ? { ...c, activeModelId: modelId, updatedAt: Date.now() } : c
        )
      );
      const label = selectableModels.find((m) => m.id === modelId)?.label ?? modelId;
      logAction('MODEL_SELECT', `Switched responding model manually to ${label}`, false);
      setPendingOutage(null);
    },
    [activeConversationId, selectableModels, logAction]
  );

  const openNewConversation = useCallback(
    (mode: WorkspaceMode, separateTab: boolean) => {
      const id = uid('conv');
      const title =
        mode === WorkspaceMode.CHAT
          ? 'New Chat'
          : mode === WorkspaceMode.GENERATIVE
          ? separateTab
            ? 'Generative Session'
            : 'Generative Studio'
          : separateTab
          ? 'Kelvin Code Session'
          : 'Kelvin Code';
      const now = Date.now();
      const entity: ConversationEntity = {
        id,
        title,
        mode,
        activeModelId: selectedModelId,
        separateTab,
        contextPooled: prefs.contextPooled,
        createdAt: now,
        updatedAt: now,
      };
      setConversations((prev) => [entity, ...prev]);
      setActiveConversationId(id);
      emitToast(`Opened ${title}`);
    },
    [selectedModelId, prefs.contextPooled, emitToast]
  );

  const selectConversation = useCallback(
    (id: string) => {
      setActiveConversationId(id);
      const found = conversations.find((c) => c.id === id);
      if (found) setSelectedModelId(found.activeModelId);
    },
    [conversations]
  );

  const executeDeleteConversation = useCallback(
    (conv: ConversationEntity, deleteDerivedMemories: boolean) => {
      setMessages((prev) => prev.filter((m) => m.conversationId !== conv.id));
      if (deleteDerivedMemories) {
        setMemories((prev) => prev.filter((m) => m.sourceConversationId !== conv.id));
      }
      setConversations((prev) => {
        const next = prev.filter((c) => c.id !== conv.id);
        if (next.length === 0) {
          const fallback = defaultConversation();
          setActiveConversationId(fallback.id);
          return [fallback];
        }
        if (activeConversationId === conv.id) {
          setActiveConversationId(next[0].id);
        }
        return next;
      });
      emitToast(deleteDerivedMemories ? 'Deleted chat & derived memories' : 'Deleted chat (memories kept)');
    },
    [activeConversationId, emitToast]
  );

  const requestDeleteConversation = useCallback(
    (conv: ConversationEntity) => {
      const memCount = memories.filter((m) => m.sourceConversationId === conv.id).length;
      if (memCount > 0) {
        setPendingDeleteConvMemories({ conv, memCount });
      } else {
        executeDeleteConversation(conv, false);
      }
    },
    [memories, executeDeleteConversation]
  );

  const confirmDeleteConversation = useCallback(
    (deleteDerivedMemories: boolean) => {
      if (!pendingDeleteConvMemories) return;
      executeDeleteConversation(pendingDeleteConvMemories.conv, deleteDerivedMemories);
      setPendingDeleteConvMemories(null);
    },
    [pendingDeleteConvMemories, executeDeleteConversation]
  );

  const dispatchMessage = useCallback(
    async (text: string, isGoal: boolean) => {
      if (telemetry && telemetry.internalUsedPercent >= prefs.storageThresholdPercent) {
        logAvoidEntry(
          `Storage reached ${telemetry.internalUsedPercent}% (threshold ${prefs.storageThresholdPercent}%)`,
          'Storage usage exceeded configured safety limit',
          'Paused heavy local operations at checkpoint; free space or adjust cutoff in Settings.'
        );
      }

      const convId = activeConversationId;
      const currentModel = selectableModels.find((m) => m.id === selectedModelId) ?? null;
      const modelLabel = currentModel?.label ?? 'Unconfigured';
      const mode = prefs.defaultExecutionMode;

      const userMsg: ChatMessageEntity = {
        id: uid('msg'),
        conversationId: convId,
        role: MessageRole.USER,
        content: text,
        modelLabel: 'You',
        executionMode: mode,
        status: MessageStatus.SENT,
        timestamp: Date.now(),
      };
      const updatedHistory = [...activeMessages, userMsg];
      setMessages((prev) => [...prev, userMsg]);
      setConversations((prev) =>
        prev.map((c) => {
          if (c.id !== convId) return c;
          const nextTitle =
            c.title === 'Main Workspace' || c.title === 'New Chat'
              ? text.replace(/^\/goal\s*/i, '').trim().slice(0, 36) || c.title
              : c.title;
          return { ...c, title: nextTitle, updatedAt: Date.now() };
        })
      );

      let taskId = 'chat_turn';
      if (isGoal && prefs.agentEnabled) {
        taskId = uid('task');
        const newTask: AgentTaskEntity = {
          id: taskId,
          goal: text.replace(/^\/goal\s*/i, '').trim() || 'Autonomous task',
          status: AgentTaskStatus.ACTIVE,
          priority: 1,
          protectedFlag: currentModel ? !currentModel.isLocal : false,
          cloudTask: currentModel ? !currentModel.isLocal : false,
          assignedModelId: currentModel?.id ?? '',
          checkpointJson: '',
          updatedAt: Date.now(),
        };
        setTasks((prev) => [newTask, ...prev]);
      }

      logAction(
        'PROMPT_SENT',
        `Sent message to ${modelLabel} in ${EXECUTION_MODE_META[mode].label} mode`,
        true,
        taskId
      );

      if (!currentModel || currentModel.isDownloadedFile || !currentModel.providerConfigId) {
        const note = currentModel?.isDownloadedFile
          ? `**${currentModel.label}** (${currentModel.subtitle}) is saved on disk, not loaded into Kelvin's local runtime yet.\n\nOpen **Models → Downloaded** and click **Load in Kelvin** to run it locally, or pick another provider in Settings.`
          : 'No active inference endpoint is configured yet. Click the model selector above to choose Kelvin Local Runtime, add a Custom Provider, or configure a BYOK key in Settings.';
        setMessages((prev) => [
          ...prev,
          {
            id: uid('msg'),
            conversationId: convId,
            role: MessageRole.AGENT,
            content: note,
            modelLabel,
            executionMode: mode,
            status: MessageStatus.PAUSED,
            timestamp: Date.now(),
          },
        ]);
        return;
      }

      const provider = providers.find((p) => p.id === currentModel.providerConfigId);
      if (!provider) return;

      setIsSending(true);
      try {
        const modeMeta = EXECUTION_MODE_META[mode];
        let systemPrompt = 'You are Kelvin, a calm, clear, helpful AI assistant. ';
        if (prefs.agentEnabled) {
          systemPrompt += `Agent mode is enabled in ${modeMeta.label} autonomy (${modeMeta.plainSummary}). `;
        }
        if (isGoal) {
          systemPrompt +=
            'The user invoked /goal. Break the request into clear, actionable steps and note assumptions clearly. ';
        }
        const res = await generateReply(
          provider,
          currentModel.apiModelName || provider.defaultModelId,
          updatedHistory,
          systemPrompt
        );
        if (res.ok) {
          setMessages((prev) => [
            ...prev,
            {
              id: uid('msg'),
              conversationId: convId,
              role: prefs.agentEnabled ? MessageRole.AGENT : MessageRole.ASSISTANT,
              content: res.text,
              modelLabel: currentModel.label,
              executionMode: mode,
              status: MessageStatus.SENT,
              timestamp: Date.now(),
            },
          ]);
          if (text.length > 24 && prefs.contextPooled) {
            setMemories((prev) => [
              {
                id: uid('mem'),
                sourceConversationId: convId,
                summary: `Discussed: ${text.slice(0, 90)}`,
                compressed: false,
                createdAt: Date.now(),
                updatedAt: Date.now(),
              },
              ...prev,
            ]);
          }
          if (taskId !== 'chat_turn') {
            setTasks((prev) =>
              prev.map((t) =>
                t.id === taskId ? { ...t, status: AgentTaskStatus.COMPLETED, updatedAt: Date.now() } : t
              )
            );
          }
          logAction('REPLY_RECEIVED', `Received reply from ${currentModel.label}`, true, taskId);
        } else {
          setPendingOutage({ modelLabel: currentModel.label, message: res.message, lastPrompt: text });
          setMessages((prev) => [
            ...prev,
            {
              id: uid('msg'),
              conversationId: convId,
              role: MessageRole.SYSTEM,
              content: res.message,
              modelLabel: currentModel.label,
              executionMode: mode,
              status: MessageStatus.ERROR,
              timestamp: Date.now(),
            },
          ]);
          logAvoidEntry(
            `${currentModel.label} request paused`,
            res.message.slice(0, 240),
            'Kept original model selected (no silent substitution). User decides to retry or switch.'
          );
        }
      } finally {
        setIsSending(false);
      }
    },
    [
      telemetry,
      prefs,
      activeConversationId,
      selectableModels,
      selectedModelId,
      activeMessages,
      providers,
      logAction,
      logAvoidEntry,
    ]
  );

  const sendPrompt = useCallback(
    (rawText: string) => {
      const text = rawText.trim();
      if (!text) return;
      const isGoal = /^\/goal(\s|$)/i.test(text);
      if (prefs.agentEnabled && prefs.defaultExecutionMode === ExecutionMode.SAFE && isGoal) {
        setPendingSafeApproval({
          promptText: text,
          isGoalTask: true,
          explanation:
            'Safe mode asks before running a multi-step /goal task. Kelvin will save checkpoints and log every step.',
        });
        return;
      }
      void dispatchMessage(text, isGoal);
    },
    [prefs.agentEnabled, prefs.defaultExecutionMode, dispatchMessage]
  );

  const approveSafePrompt = useCallback(() => {
    if (!pendingSafeApproval) return;
    const p = pendingSafeApproval;
    setPendingSafeApproval(null);
    void dispatchMessage(p.promptText, p.isGoalTask);
  }, [pendingSafeApproval, dispatchMessage]);

  const dismissSafePrompt = useCallback(() => setPendingSafeApproval(null), []);

  const retryOutagePrompt = useCallback(() => {
    if (!pendingOutage) return;
    const prompt = pendingOutage.lastPrompt;
    setPendingOutage(null);
    void dispatchMessage(prompt, /^\/goal(\s|$)/i.test(prompt));
  }, [pendingOutage, dispatchMessage]);

  const dismissOutage = useCallback(() => setPendingOutage(null), []);

  const revertActivityLog = useCallback(
    (logId: string) => {
      setActivityLogs((prev) =>
        prev.map((l) => {
          if (l.id === logId) {
            emitToast(`Marked action reverted: ${l.actionType}`);
            return { ...l, reverted: true };
          }
          return l;
        })
      );
    },
    [emitToast]
  );

  const deleteAvoidEntry = useCallback(
    (id: string) => setAvoidList((prev) => prev.filter((a) => a.id !== id)),
    []
  );
  const deleteMemory = useCallback(
    (id: string) => setMemories((prev) => prev.filter((m) => m.id !== id)),
    []
  );

  const setExecutionMode = useCallback(
    (mode: ExecutionMode) => {
      setPrefs((prev) => ({
        ...prev,
        defaultExecutionMode: mode,
        onboardingModeChosen: true,
        persistentModeEnabled: mode === ExecutionMode.UNRESTRICTED ? prev.persistentModeEnabled : false,
      }));
      logAction('MODE_CHANGE', `Execution mode switched immediately to ${EXECUTION_MODE_META[mode].label}`, false);
      emitToast(`Mode set to ${EXECUTION_MODE_META[mode].label}`);
    },
    [logAction, emitToast]
  );

  const setSkipUnrestrictedConfirm = useCallback(
    (skip: boolean) => setPrefs((prev) => ({ ...prev, skipUnrestrictedConfirm: skip })),
    []
  );
  const setPersistentMode = useCallback(
    (enabled: boolean) => {
      setPrefs((prev) => ({ ...prev, persistentModeEnabled: enabled }));
      emitToast(enabled ? 'Persistent Mode enabled' : 'Persistent Mode turned off');
    },
    [emitToast]
  );
  const setAgentEnabled = useCallback(
    (enabled: boolean) => {
      setPrefs((prev) => ({ ...prev, agentEnabled: enabled }));
      emitToast(enabled ? 'Agent mode enabled' : 'Plain chat mode enabled');
    },
    [emitToast]
  );
  const setProgressVerbosity = useCallback(
    (v: ProgressVerbosity) => setPrefs((prev) => ({ ...prev, progressVerbosity: v })),
    []
  );
  const setContextPooled = useCallback(
    (pooled: boolean) => {
      setPrefs((prev) => ({ ...prev, contextPooled: pooled }));
      emitToast(pooled ? 'Workspace context pooled' : 'Workspace context isolated');
    },
    [emitToast]
  );
  const setStorageThreshold = useCallback(
    (percent: number) =>
      setPrefs((prev) => ({ ...prev, storageThresholdPercent: Math.min(98, Math.max(25, percent)) })),
    []
  );
  const setOrchestratorModelId = useCallback(
    (id: string) => {
      setPrefs((prev) => ({ ...prev, orchestratorModelId: id }));
      emitToast('Orchestrator model updated');
    },
    [emitToast]
  );
  const setAutoModelUpdates = useCallback(
    (enabled: boolean) => setPrefs((prev) => ({ ...prev, autoModelUpdates: enabled })),
    []
  );
  const setMaxConcurrentAgents = useCallback(
    (count: number) =>
      setPrefs((prev) => ({ ...prev, maxConcurrentAgents: Math.min(6, Math.max(1, count)) })),
    []
  );
  const setAdaptiveLearning = useCallback(
    (enabled: boolean) => setPrefs((prev) => ({ ...prev, adaptiveLearningEnabled: enabled })),
    []
  );

  const toggleTaskProtection = useCallback(
    (taskId: string) =>
      setTasks((prev) =>
        prev.map((t) =>
          t.id === taskId ? { ...t, protectedFlag: !t.protectedFlag, updatedAt: Date.now() } : t
        )
      ),
    []
  );
  const cycleTaskPriority = useCallback(
    (taskId: string) =>
      setTasks((prev) =>
        prev.map((t) =>
          t.id === taskId
            ? { ...t, priority: t.priority === 1 ? 2 : t.priority === 2 ? 3 : 1, updatedAt: Date.now() }
            : t
        )
      ),
    []
  );
  const terminateTask = useCallback(
    (taskId: string) =>
      setTasks((prev) =>
        prev.map((t) => {
          if (t.id === taskId) {
            emitToast(`Saved checkpoint & paused ${t.goal.slice(0, 24)}`);
            return { ...t, status: AgentTaskStatus.TERMINATED, updatedAt: Date.now() };
          }
          return t;
        })
      ),
    [emitToast]
  );

  const saveProvider = useCallback(
    (provider: ProviderConfigEntity, apiKeyInput?: string) => {
      setProviders((prev) => prev.map((p) => (p.id === provider.id ? { ...provider, updatedAt: Date.now() } : p)));
      if (apiKeyInput !== undefined && apiKeyInput.trim().length > 0) {
        storage.saveSecret(provider.id, apiKeyInput);
        setSecretVersion((v) => v + 1);
      }
      emitToast(`Saved ${provider.displayName}`);
    },
    [emitToast]
  );

  const addProvider = useCallback(
    (input: Omit<ProviderConfigEntity, 'id' | 'updatedAt'>, apiKeyInput?: string) => {
      const entity: ProviderConfigEntity = {
        ...input,
        id: uid('prov_custom'),
        isCustom: true,
        updatedAt: Date.now(),
      };
      setProviders((prev) => [...prev, entity]);
      if (apiKeyInput && apiKeyInput.trim().length > 0) {
        storage.saveSecret(entity.id, apiKeyInput);
        setSecretVersion((v) => v + 1);
      }
      emitToast(`Added ${entity.displayName}`);
      return entity;
    },
    [emitToast]
  );

  const deleteProvider = useCallback(
    (providerId: string) => {
      if (providerId === 'prov_kelvin_local') return;
      setProviders((prev) => prev.filter((p) => p.id !== providerId));
      storage.saveSecret(providerId, '');
      setSecretVersion((v) => v + 1);
      setSelectedModelId((prev) =>
        prev === `provider:${providerId}` ? 'provider:prov_kelvin_local' : prev
      );
      emitToast('Removed provider');
    },
    [emitToast]
  );

  const toggleProviderProxy = useCallback(
    (providerId: string) => {
      setProviders((prev) =>
        prev.map((p) => {
          if (p.id !== providerId || p.providerType === ProviderType.KELVIN_LOCAL) return p;
          const next = p.useProxy === false;
          emitToast(next ? `Proxy enabled for ${p.displayName}` : `Direct mode enabled for ${p.displayName}`);
          return { ...p, useProxy: next, updatedAt: Date.now() };
        })
      );
    },
    [emitToast]
  );

  const toggleProviderHistory = useCallback(
    (providerId: string) =>
      setProviders((prev) =>
        prev.map((p) => (p.id === providerId ? { ...p, historySharingEnabled: !p.historySharingEnabled } : p))
      ),
    []
  );
  const toggleProviderNetworkWarning = useCallback(
    (providerId: string) =>
      setProviders((prev) =>
        prev.map((p) =>
          p.id === providerId ? { ...p, networkWarningsEnabled: !p.networkWarningsEnabled } : p
        )
      ),
    []
  );
  const saveHuggingFaceToken = useCallback(
    (token: string) => {
      storage.saveSecret(storage.HF_TOKEN_KEY, token);
      setSecretVersion((v) => v + 1);
      emitToast(token.trim() ? 'Hugging Face token saved locally' : 'Hugging Face token cleared');
    },
    [emitToast]
  );

  const saveAdaptation = useCallback(
    (profile: AdaptationProfileEntity) => {
      setAdaptation({ ...profile, id: 'device_default', updatedAt: Date.now() });
      emitToast(`Applied device adaptation for ${profile.phoneModelLabel || 'this device'}`);
    },
    [emitToast]
  );

  const refreshCommunityHub = useCallback(async (query: string) => {
    setCommunityState((prev) => ({ ...prev, loading: true, error: null }));
    try {
      const repos = await searchGitHubRepos(query);
      setCommunityState({ loading: false, repos, error: null });
    } catch (err) {
      setCommunityState((prev) => ({
        loading: false,
        repos: prev.repos,
        error: err instanceof Error ? err.message : 'GitHub Community Hub unreachable.',
      }));
    }
  }, []);

  const buildExportJson = useCallback(() => {
    return JSON.stringify(
      {
        app: 'Kelvin',
        exportedAt: Date.now(),
        conversationCount: conversations.length,
        conversations: conversations.map((c) => ({
          id: c.id,
          title: c.title,
          mode: c.mode,
          messages: messages.filter((m) => m.conversationId === c.id),
        })),
        memories: memories.map((m) => ({ id: m.id, summary: m.summary })),
        avoidList: avoidList.map((a) => ({ summary: a.mistakeSummary, resolution: a.resolution })),
      },
      null,
      2
    );
  }, [conversations, messages, memories, avoidList]);

  // Backend complete model bundle actions
  const startBundleDownload = useCallback(
    async (
      repoId: string,
      opts?: {
        pipelineTag?: string;
        lastModified?: string;
        mode?: 'complete' | 'all' | 'custom';
        selectedFiles?: string[];
        preferredQuantFile?: string;
      }
    ): Promise<boolean> => {
      try {
        const token = storage.readSecret(storage.HF_TOKEN_KEY);
        const headers: Record<string, string> = { 'Content-Type': 'application/json' };
        if (token) headers['x-hf-token'] = token;

        const r = await fetch('/api/models/download', {
          method: 'POST',
          headers,
          body: JSON.stringify({
            repoId,
            pipelineTag: opts?.pipelineTag || '',
            lastModified: opts?.lastModified || '',
            mode: opts?.mode || 'complete',
            selectedFiles: opts?.selectedFiles,
            preferredQuantFile: opts?.preferredQuantFile,
          }),
        });
        const data = await r.json();
        if (!r.ok) {
          emitToast(data.error || `Failed to start download for ${repoId}`);
          return false;
        }
        await refreshServerModels();
        emitToast(
          data.alreadyRunning
            ? `${repoId} is already downloading`
            : `Downloading full bundle for ${repoId} (${data.bundle?.fileCount ?? 0} files)`
        );
        logAction(
          'MODEL_DOWNLOAD',
          `Started complete bundle download for ${repoId} (${data.bundle?.fileCount ?? 0} files)`,
          false
        );
        return true;
      } catch (err) {
        emitToast(err instanceof Error ? err.message : 'Backend download failed.');
        return false;
      }
    },
    [emitToast, logAction, refreshServerModels]
  );

  const pauseBundleDownload = useCallback(
    async (bundleId: string) => {
      try {
        await fetch(`/api/models/${encodeURIComponent(bundleId)}/pause`, { method: 'POST' });
        await refreshServerModels();
        emitToast('Paused bundle download');
      } catch {
        emitToast('Failed to pause download');
      }
    },
    [emitToast, refreshServerModels]
  );

  const deleteBundle = useCallback(
    async (bundleId: string) => {
      try {
        await fetch(`/api/models/${encodeURIComponent(bundleId)}`, { method: 'DELETE' });
        await Promise.all([refreshServerModels(), refreshRuntimeStatus()]);
        emitToast('Deleted model bundle from backend disk');
      } catch {
        emitToast('Failed to delete model bundle');
      }
    },
    [emitToast, refreshServerModels, refreshRuntimeStatus]
  );

  const toggleBundleAutoUpdate = useCallback(
    async (bundleId: string) => {
      const target = serverBundles.find((b) => b.id === bundleId);
      if (!target) return;
      try {
        await fetch(`/api/models/${encodeURIComponent(bundleId)}`, {
          method: 'PATCH',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ autoUpdate: !target.autoUpdate }),
        });
        await refreshServerModels();
      } catch {
        // ignore
      }
    },
    [serverBundles, refreshServerModels]
  );

  const loadBundleInKelvin = useCallback(
    async (bundleId: string): Promise<boolean> => {
      setRuntimeBusyId(bundleId);
      try {
        const r = await fetch('/api/runtime/load', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ bundleId }),
        });
        const data = await r.json();
        if (!r.ok) {
          emitToast(data.error || 'Could not load model into Kelvin runtime.');
          return false;
        }
        await refreshRuntimeStatus();
        setSelectedModelId('provider:prov_kelvin_local');
        emitToast(`Loaded ${data.loadedModel?.repoId ?? 'model'} into Kelvin`);
        logAction('RUNTIME_LOAD', `Loaded ${data.loadedModel?.repoId} into built-in backend`, false);
        return true;
      } catch (err) {
        emitToast(err instanceof Error ? err.message : 'Failed to load model.');
        return false;
      } finally {
        setRuntimeBusyId(null);
      }
    },
    [emitToast, logAction, refreshRuntimeStatus]
  );

  const unloadKelvinRuntime = useCallback(async () => {
    try {
      await fetch('/api/runtime/unload', { method: 'POST' });
      await refreshRuntimeStatus();
      emitToast('Unloaded local model from memory');
    } catch {
      emitToast('Failed to unload model');
    }
  }, [emitToast, refreshRuntimeStatus]);

  // --- Sandbox state ---
  const engineRef = useRef<SandboxEngine | null>(null);
  if (!engineRef.current) {
    engineRef.current = new SandboxEngine();
  }
  const [sandboxEntries, setSandboxEntries] = useState<TerminalEntry[]>([
    {
      id: 'init_sandbox',
      kind: TerminalLineKind.AGENT,
      text:
        'Kelvin Code Sandbox · isolated workspace ~/kelvin_sandbox\n' +
        'Type `help` for shell commands, or switch to Agent mode to ask your active model to inspect and edit files.',
      timestamp: Date.now(),
    },
  ]);
  const [sandboxFiles, setSandboxFiles] = useState<SandboxFileItem[]>(() =>
    engineRef.current!.listAllFiles()
  );
  const [sandboxCwd, setSandboxCwd] = useState<string>(() => engineRef.current!.relativeCwd());
  const [sandboxUndoCount, setSandboxUndoCount] = useState<number>(() =>
    engineRef.current!.undoCount()
  );
  const [sandboxTotalSize, setSandboxTotalSize] = useState<number>(() =>
    engineRef.current!.totalSizeBytes()
  );
  const [sandboxSelectedPath, setSandboxSelectedPath] = useState<string | null>(() => {
    const first = engineRef.current!.listAllFiles().find((f) => !f.isDirectory);
    return first?.relativePath ?? null;
  });
  const [sandboxEditorContent, setSandboxEditorContent] = useState<string>(() => {
    const first = engineRef.current!.listAllFiles().find((f) => !f.isDirectory);
    return first ? engineRef.current!.readFile(first.relativePath) : '';
  });
  const [sandboxEditorDirty, setSandboxEditorDirty] = useState(false);
  const [sandboxAgentMode, setSandboxAgentMode] = useState(false);
  const [sandboxAgentBusy, setSandboxAgentBusy] = useState(false);
  const [sandboxPendingRm, setSandboxPendingRm] = useState<string | null>(null);
  const [sandboxProposedEdits, setSandboxProposedEdits] = useState<ProposedSandboxEdit[]>([]);

  const appendSandboxEntry = useCallback((kind: TerminalLineKind, text: string) => {
    setSandboxEntries((prev) => [...prev, { id: uid('term'), kind, text, timestamp: Date.now() }]);
  }, []);

  const refreshSandboxWorkspace = useCallback(() => {
    const eng = engineRef.current!;
    setSandboxFiles(eng.listAllFiles());
    setSandboxCwd(eng.relativeCwd());
    setSandboxUndoCount(eng.undoCount());
    setSandboxTotalSize(eng.totalSizeBytes());
  }, []);

  const sendToCodingAgent = useCallback(
    async (prompt: string) => {
      appendSandboxEntry(TerminalLineKind.COMMAND, `agent > ${prompt}`);
      const activeModel = selectableModels.find((m) => m.id === selectedModelId) ?? null;
      if (!activeModel || activeModel.isDownloadedFile || !activeModel.providerConfigId) {
        appendSandboxEntry(
          TerminalLineKind.ERROR,
          'No active inference endpoint selected. Click the model selector above or configure a BYOK key / local server in Settings.'
        );
        return;
      }
      const provider = providers.find((p) => p.id === activeModel.providerConfigId);
      if (!provider) {
        appendSandboxEntry(TerminalLineKind.ERROR, 'Selected provider could not be loaded.');
        return;
      }

      setSandboxAgentBusy(true);
      try {
        const eng = engineRef.current!;
        const contextSummary = eng.buildContextSummary(sandboxSelectedPath);
        const systemPrompt =
          'You are Kelvin Code, a concise coding agent working inside an isolated sandbox (~/kelvin_sandbox). ' +
          'When proposing file creations or edits, format each file inside a fenced block starting with ```file:relative/path.ext and ending with ``` containing the full updated file text. ' +
          `Keep explanations brief and practical.\n\n${contextSummary}`;
        const history: ChatMessageEntity[] = [
          {
            id: uid('sb'),
            conversationId: 'sandbox',
            role: MessageRole.USER,
            content: prompt,
            modelLabel: 'You',
            executionMode: prefs.defaultExecutionMode,
            status: MessageStatus.SENT,
            timestamp: Date.now(),
          },
        ];
        const res = await generateReply(
          provider,
          activeModel.apiModelName || provider.defaultModelId,
          history,
          systemPrompt
        );
        if (res.ok) {
          appendSandboxEntry(TerminalLineKind.AGENT, `${activeModel.label}:\n${res.text}`);
          const edits = eng.parseProposedEdits(res.text);
          if (edits.length > 0) {
            setSandboxProposedEdits((prev) => [...prev, ...edits]);
            appendSandboxEntry(
              TerminalLineKind.OUTPUT,
              `Proposed ${edits.length} file ${edits.length === 1 ? 'edit' : 'edits'}. Review and click Apply above.`
            );
          }
          logAction('SANDBOX_AGENT', `Coding agent replied via ${activeModel.label}`, false, 'sandbox');
        } else {
          appendSandboxEntry(TerminalLineKind.ERROR, `${activeModel.label} paused: ${res.message}`);
        }
      } finally {
        setSandboxAgentBusy(false);
      }
    },
    [
      appendSandboxEntry,
      selectableModels,
      selectedModelId,
      providers,
      sandboxSelectedPath,
      prefs.defaultExecutionMode,
      logAction,
    ]
  );

  const runSandboxCommand = useCallback(
    (command: string) => {
      const eng = engineRef.current!;
      const requireConfirm = prefs.defaultExecutionMode !== ExecutionMode.UNRESTRICTED;
      const result = eng.execute(command, requireConfirm);
      if (result.clearBuffer) {
        setSandboxEntries([
          {
            id: uid('term'),
            kind: TerminalLineKind.OUTPUT,
            text: 'Terminal cleared. Workspace ~/kelvin_sandbox intact.',
            timestamp: Date.now(),
          },
        ]);
      } else if (result.entries.length > 0) {
        setSandboxEntries((prev) => [...prev, ...result.entries]);
      }
      if (result.snapshot) {
        logAction('SANDBOX_EDIT', result.snapshot.description, true, 'sandbox');
      }
      if (result.changedFile) {
        refreshSandboxWorkspace();
        if (sandboxSelectedPath === result.changedFile) {
          setSandboxEditorContent(eng.readFile(result.changedFile));
          setSandboxEditorDirty(false);
        }
      } else {
        setSandboxCwd(eng.relativeCwd());
        setSandboxUndoCount(eng.undoCount());
      }
      if (result.needsApprovalForRm) {
        setSandboxPendingRm(result.needsApprovalForRm);
      }
      if (result.askAgentPrompt) {
        void sendToCodingAgent(result.askAgentPrompt);
      }
    },
    [
      prefs.defaultExecutionMode,
      logAction,
      refreshSandboxWorkspace,
      sandboxSelectedPath,
      sendToCodingAgent,
    ]
  );

  const submitSandboxInput = useCallback(
    (raw: string) => {
      const text = raw.trim();
      if (!text) return;
      if (sandboxAgentMode && !text.startsWith('/')) {
        void sendToCodingAgent(text);
        return;
      }
      runSandboxCommand(text.startsWith('/') ? text.slice(1) : text);
    },
    [sandboxAgentMode, sendToCodingAgent, runSandboxCommand]
  );

  const confirmSandboxRm = useCallback(() => {
    if (!sandboxPendingRm) return;
    const target = sandboxPendingRm;
    setSandboxPendingRm(null);
    const eng = engineRef.current!;
    const res = eng.deleteConfirmed(target);
    setSandboxEntries((prev) => [...prev, ...res.entries]);
    if (res.snapshot) logAction('SANDBOX_DELETE', res.snapshot.description, true, 'sandbox');
    if (sandboxSelectedPath === res.changedFile) {
      setSandboxSelectedPath(null);
      setSandboxEditorContent('');
      setSandboxEditorDirty(false);
    }
    refreshSandboxWorkspace();
  }, [sandboxPendingRm, logAction, sandboxSelectedPath, refreshSandboxWorkspace]);

  const dismissSandboxRm = useCallback(() => {
    setSandboxPendingRm(null);
    appendSandboxEntry(TerminalLineKind.OUTPUT, 'Cancelled delete.');
  }, [appendSandboxEntry]);

  const openSandboxFile = useCallback((relPath: string) => {
    const content = engineRef.current!.readFile(relPath);
    setSandboxSelectedPath(relPath);
    setSandboxEditorContent(content);
    setSandboxEditorDirty(false);
  }, []);

  const onSandboxEditorChange = useCallback((text: string) => {
    setSandboxEditorContent(text);
    setSandboxEditorDirty(true);
  }, []);

  const saveSandboxFile = useCallback(() => {
    if (!sandboxSelectedPath) return;
    const snap = engineRef.current!.writeFileDirect(sandboxSelectedPath, sandboxEditorContent);
    if (snap) {
      setSandboxEditorDirty(false);
      logAction('SANDBOX_SAVE', snap.description, true, 'sandbox');
      appendSandboxEntry(
        TerminalLineKind.SUCCESS,
        `Saved ${sandboxSelectedPath} (${sandboxEditorContent.split('\n').length} lines · undoable)`
      );
      refreshSandboxWorkspace();
      emitToast(`Saved ${sandboxSelectedPath}`);
    } else {
      appendSandboxEntry(TerminalLineKind.ERROR, 'Blocked: path escapes sandbox root.');
    }
  }, [sandboxSelectedPath, sandboxEditorContent, logAction, appendSandboxEntry, refreshSandboxWorkspace, emitToast]);

  const createSandboxFile = useCallback(
    (rawName: string) => {
      const clean = rawName.trim().replace(/^~?\//, '');
      if (!clean) return;
      const snap = engineRef.current!.writeFileDirect(clean, '');
      if (snap) {
        logAction('SANDBOX_CREATE', `Created ${clean}`, true, 'sandbox');
        appendSandboxEntry(TerminalLineKind.SUCCESS, `Created ${clean}`);
        refreshSandboxWorkspace();
        openSandboxFile(snap.relativePath);
      } else {
        emitToast('Invalid file name');
      }
    },
    [logAction, appendSandboxEntry, refreshSandboxWorkspace, openSandboxFile, emitToast]
  );

  const applyProposedEdit = useCallback(
    (edit: ProposedSandboxEdit) => {
      const snap = engineRef.current!.writeFileDirect(edit.relativePath, edit.newContent);
      setSandboxProposedEdits((prev) => prev.filter((e) => e !== edit));
      if (snap) {
        logAction('SANDBOX_AGENT_EDIT', snap.description, true, 'sandbox');
        appendSandboxEntry(
          TerminalLineKind.SUCCESS,
          `Applied AI edit to ${snap.relativePath} (use \`undo\` to revert)`
        );
        refreshSandboxWorkspace();
        openSandboxFile(snap.relativePath);
        emitToast(`Applied edit to ${snap.relativePath}`);
      } else {
        appendSandboxEntry(TerminalLineKind.ERROR, `Blocked unsafe path: ${edit.relativePath}`);
      }
    },
    [logAction, appendSandboxEntry, refreshSandboxWorkspace, openSandboxFile, emitToast]
  );

  const dismissProposedEdit = useCallback(
    (edit: ProposedSandboxEdit) =>
      setSandboxProposedEdits((prev) => prev.filter((e) => e !== edit)),
    []
  );
  const dismissAllProposedEdits = useCallback(() => setSandboxProposedEdits([]), []);

  const value: KelvinContextValue = {
    prefs,
    conversations,
    activeConversationId,
    activeMessages,
    providers,
    memories,
    activityLogs,
    tasks,
    avoidList,
    adaptation,
    downloadedModels,
    selectableModels,
    selectedModelId,
    isSending,
    pendingSafeApproval,
    pendingOutage,
    telemetry,
    communityState,
    toast,
    pendingDeleteConvMemories,
    emitToast,
    clearToast,
    refreshTelemetry,
    selectModel,
    openNewConversation,
    selectConversation,
    requestDeleteConversation,
    confirmDeleteConversation,
    dismissDeleteConversationDialog: () => setPendingDeleteConvMemories(null),
    sendPrompt,
    approveSafePrompt,
    dismissSafePrompt,
    retryOutagePrompt,
    dismissOutage,
    revertActivityLog,
    deleteAvoidEntry,
    deleteMemory,
    setExecutionMode,
    setSkipUnrestrictedConfirm,
    setPersistentMode,
    setAgentEnabled,
    setProgressVerbosity,
    setContextPooled,
    setStorageThreshold,
    setOrchestratorModelId,
    setAutoModelUpdates,
    setMaxConcurrentAgents,
    setAdaptiveLearning,
    toggleTaskProtection,
    cycleTaskPriority,
    terminateTask,
    saveProvider,
    addProvider,
    deleteProvider,
    toggleProviderProxy,
    hasProviderSecret,
    toggleProviderHistory,
    toggleProviderNetworkWarning,
    hasHuggingFaceToken,
    saveHuggingFaceToken,
    saveAdaptation,
    refreshCommunityHub,
    buildExportJson,
    serverBundles,
    runtimeStatus,
    runtimeBusyId,
    refreshServerModels,
    refreshRuntimeStatus,
    startBundleDownload,
    pauseBundleDownload,
    deleteBundle,
    toggleBundleAutoUpdate,
    loadBundleInKelvin,
    unloadKelvinRuntime,
    secretVersion,
    sandboxEntries,
    sandboxFiles,
    sandboxCwd,
    sandboxUndoCount,
    sandboxTotalSize,
    sandboxSelectedPath,
    sandboxEditorContent,
    sandboxEditorDirty,
    sandboxAgentMode,
    sandboxAgentBusy,
    sandboxPendingRm,
    sandboxProposedEdits,
    setSandboxAgentMode,
    submitSandboxInput,
    runSandboxCommand,
    confirmSandboxRm,
    dismissSandboxRm,
    openSandboxFile,
    onSandboxEditorChange,
    saveSandboxFile,
    createSandboxFile,
    applyProposedEdit,
    dismissProposedEdit,
    dismissAllProposedEdits,
  };

  return <KelvinContext.Provider value={value}>{children}</KelvinContext.Provider>;
}

export function useKelvin() {
  const ctx = useContext(KelvinContext);
  if (!ctx) throw new Error('useKelvin must be used inside KelvinProvider');
  return ctx;
}

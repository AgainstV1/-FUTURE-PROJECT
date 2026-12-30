import React, { useState } from 'react';
import {
  AlertTriangle,
  CloudCog,
  Download,
  ExternalLink,
  Loader2,
  Search,
  Shield,
  Sparkles,
  Trash2,
} from 'lucide-react';
import { GitHubRepoItem } from '../data/huggingface';
import { useKelvin } from '../state/useKelvinStore';
import {
  KelvinSwitch,
  Modal,
  OutlinedButton,
  PrimaryButton,
  TagBadge,
} from '../components/ui';

export function GenerativeScreen({
  onOpenModels,
  onOpenChat,
}: {
  onOpenModels: () => void;
  onOpenChat: () => void;
}) {
  const k = useKelvin();
  const [prompt, setPrompt] = useState('');

  return (
    <div className="h-full overflow-y-auto p-4 sm:p-6">
      <div className="max-w-[760px] mx-auto space-y-4">
        <div>
          <h1 className="font-display text-2xl sm:text-3xl font-medium">Generative Studio</h1>
          <p className="text-xs mt-1 leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
            Discover image, audio, and video models on Hugging Face, or send creative prompts
            through your chosen workspace model.
          </p>
        </div>

        <div
          className="rounded-[22px] border p-5 space-y-3"
          style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
        >
          <div className="flex items-center gap-2">
            <Sparkles className="w-4 h-4" style={{ color: 'var(--primary)' }} />
            <span className="text-sm font-semibold">Quick Creative Prompt</span>
          </div>
          <textarea
            rows={4}
            value={prompt}
            onChange={(e) => setPrompt(e.target.value)}
            placeholder="Describe a concept, storyboard, or image prompt…"
            className="w-full rounded-[16px] border p-3.5 text-sm resize-none focus:outline-none"
            style={{
              backgroundColor: 'var(--bg)',
              borderColor: 'var(--hairline)',
              color: 'var(--ink)',
            }}
          />
          <div className="flex flex-col sm:flex-row gap-2">
            <PrimaryButton
              className="flex-1"
              onClick={() => {
                if (prompt.trim()) {
                  k.sendPrompt(`Creative studio request: ${prompt}`);
                  setPrompt('');
                  onOpenChat();
                }
              }}
            >
              Send to Chat
            </PrimaryButton>
            <OutlinedButton className="flex-1" onClick={onOpenModels}>
              Image Models
            </OutlinedButton>
          </div>
        </div>
      </div>
    </div>
  );
}

export function CommunityScreen() {
  const k = useKelvin();
  const [query, setQuery] = useState('gguf llm mobile');
  const [pendingRepo, setPendingRepo] = useState<GitHubRepoItem | null>(null);

  return (
    <div className="h-full overflow-y-auto p-4 sm:p-6">
      <div className="max-w-[960px] mx-auto space-y-4">
        <div>
          <h1 className="font-display text-2xl sm:text-3xl font-medium">Community Hub</h1>
          <p className="text-xs mt-1 leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
            Backed directly by GitHub—no custom central hosting or profiles. Security warnings
            cannot be disabled.
          </p>
        </div>

        {/* Non-disableable warning banner */}
        <div
          className="rounded-[18px] p-3.5 flex items-start gap-2.5 text-xs leading-relaxed"
          style={{ backgroundColor: 'var(--warning-container)' }}
        >
          <Shield className="w-4 h-4 shrink-0 mt-0.5" style={{ color: 'var(--warning)' }} />
          <span>
            Automated warning active: third-party forks, LoRAs, and runtimes are
            community-maintained and unverified unless signed by the project owner.
          </span>
        </div>

        {/* Search */}
        <form
          className="flex gap-2"
          onSubmit={(e) => {
            e.preventDefault();
            k.refreshCommunityHub(query);
          }}
        >
          <div
            className="flex-1 flex items-center gap-2 px-3.5 py-2 rounded-[20px] border min-w-0"
            style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
          >
            <Search className="w-4 h-4 shrink-0" style={{ color: 'var(--ink-muted)' }} />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search GitHub forks, skills, LoRAs…"
              className="flex-1 bg-transparent text-sm focus:outline-none min-w-0"
              style={{ color: 'var(--ink)' }}
            />
          </div>
          <PrimaryButton type="submit">Go</PrimaryButton>
        </form>

        {k.communityState.loading && (
          <div className="py-8 flex justify-center">
            <Loader2 className="w-5 h-5 animate-spin" style={{ color: 'var(--ink-muted)' }} />
          </div>
        )}

        {k.communityState.error && (
          <div className="text-xs" style={{ color: 'var(--danger)' }}>
            {k.communityState.error}
          </div>
        )}

        <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
          {k.communityState.repos.map((repo) => (
            <div
              key={repo.id}
              className="rounded-[20px] border p-4 flex flex-col justify-between gap-2.5"
              style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
            >
              <div className="flex items-start justify-between gap-2">
                <div className="min-w-0">
                  <div className="text-sm font-semibold truncate">{repo.full_name}</div>
                  <p
                    className="text-xs mt-1 line-clamp-2"
                    style={{ color: 'var(--ink-muted)' }}
                  >
                    {repo.description || 'No description provided.'}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setPendingRepo(repo)}
                  aria-label="Inspect repository with security check"
                  className="p-2 rounded-xl hover:opacity-75 cursor-pointer shrink-0"
                  style={{ color: 'var(--ink-muted)' }}
                >
                  <ExternalLink className="w-4 h-4" />
                </button>
              </div>
              <div className="flex flex-wrap gap-1.5">
                <TagBadge>★ {repo.stargazers_count}</TagBadge>
                {repo.language && <TagBadge>{repo.language}</TagBadge>}
                <TagBadge warning>Unverified community</TagBadge>
              </div>
            </div>
          ))}
        </div>
      </div>

      {/* Security Gate Modal */}
      <Modal
        open={Boolean(pendingRepo)}
        onClose={() => setPendingRepo(null)}
        title={
          <span className="inline-flex items-center gap-2">
            <AlertTriangle className="w-5 h-5" style={{ color: 'var(--warning)' }} />
            Community Security Check
          </span>
        }
      >
        {pendingRepo && (
          <div className="space-y-4">
            <p className="text-sm leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
              Proceeding opens <strong>{pendingRepo.full_name}</strong> outside Kelvin&apos;s
              sandbox. Automated checks cannot guarantee safety.
            </p>
            <div className="flex justify-end gap-2">
              <OutlinedButton onClick={() => setPendingRepo(null)}>
                Delete / Cancel
              </OutlinedButton>
              <a
                href={pendingRepo.html_url}
                target="_blank"
                rel="noopener noreferrer"
                onClick={() => setPendingRepo(null)}
                className="inline-flex items-center justify-center px-4 py-2.5 rounded-[16px] text-sm font-semibold"
                style={{ backgroundColor: 'var(--primary)', color: 'var(--on-primary)' }}
              >
                Open Anyway
              </a>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}

export function DataSyncScreen() {
  const k = useKelvin();

  const handleExport = () => {
    const json = k.buildExportJson();
    const blob = new Blob([json], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `kelvin-export-${new Date().toISOString().slice(0, 10)}.json`;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
    k.emitToast('Exported Kelvin workspace JSON');
  };

  return (
    <div className="h-full overflow-y-auto p-4 sm:p-6">
      <div className="max-w-[780px] mx-auto space-y-5">
        <div>
          <h1 className="font-display text-2xl sm:text-3xl font-medium">Data &amp; Cloud Sync</h1>
          <p className="text-xs mt-1 leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
            All data stays local in this browser by default. API keys and saved model entries
            never leave your device.
          </p>
        </div>

        {/* Local-first sync status card */}
        <div
          className="rounded-[22px] border p-5 space-y-3"
          style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
        >
          <div className="flex items-center gap-3">
            <CloudCog className="w-5 h-5 shrink-0" style={{ color: 'var(--primary)' }} />
            <div className="flex-1 min-w-0">
              <div className="text-sm font-semibold">Optional Google Cloud Sync</div>
              <div className="text-xs" style={{ color: 'var(--ink-muted)' }}>
                Off · Strictly local browser storage
              </div>
            </div>
            <TagBadge>Local</TagBadge>
          </div>
          <p className="text-xs leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
            Optional Google Sign-In cloud sync requires a Firebase web configuration. Until
            connected, Kelvin runs 100% locally using browser storage and JSON export below.
          </p>
        </div>

        {/* Context pooling & Export */}
        <div
          className="rounded-[22px] border p-5 space-y-3"
          style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
        >
          <div className="flex items-center justify-between gap-4">
            <div className="min-w-0">
              <div className="text-sm font-semibold">Share context across modes</div>
              <div className="text-xs" style={{ color: 'var(--ink-muted)' }}>
                Turn off to isolate Chat, Generative, and Kelvin Code.
              </div>
            </div>
            <KelvinSwitch
              checked={k.prefs.contextPooled}
              onChange={k.setContextPooled}
              label="Share context across modes"
            />
          </div>
          <div className="border-t" style={{ borderColor: 'var(--hairline)' }} />
          <OutlinedButton className="w-full" onClick={handleExport}>
            <Download className="w-4 h-4" />
            Export conversations &amp; memories (JSON)
          </OutlinedButton>
        </div>

        {/* Conversations list */}
        <section className="space-y-2.5">
          <h2 className="font-sans text-base font-semibold">
            Local Conversations ({k.conversations.length})
          </h2>
          {k.conversations.map((conv) => (
            <div
              key={conv.id}
              className="rounded-[18px] border p-4 flex items-center gap-3"
              style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
            >
              <div className="flex-1 min-w-0">
                <div className="text-sm font-semibold truncate">{conv.title}</div>
                <div className="font-mono text-[11px]" style={{ color: 'var(--ink-muted)' }}>
                  {conv.mode} · {conv.separateTab ? 'Separate tab' : 'Unified'}
                </div>
              </div>
              <button
                type="button"
                onClick={() => k.requestDeleteConversation(conv)}
                aria-label={`Delete conversation ${conv.title}`}
                className="p-2 rounded-xl hover:opacity-75 cursor-pointer shrink-0"
                style={{ color: 'var(--danger)' }}
              >
                <Trash2 className="w-4 h-4" />
              </button>
            </div>
          ))}
        </section>

        {/* Memories list */}
        <section className="space-y-2.5">
          <h2 className="font-sans text-base font-semibold">
            Agent Long-Term Memories ({k.memories.length})
          </h2>
          {k.memories.length === 0 ? (
            <div
              className="rounded-[16px] p-4 text-xs"
              style={{ backgroundColor: 'var(--surface-soft)', color: 'var(--ink-muted)' }}
            >
              No memories recorded yet.
            </div>
          ) : (
            k.memories.map((mem) => (
              <div
                key={mem.id}
                className="rounded-[16px] p-3.5 flex items-center gap-3"
                style={{ backgroundColor: 'var(--surface-soft)' }}
              >
                <span className="text-xs flex-1">{mem.summary}</span>
                <button
                  type="button"
                  onClick={() => k.deleteMemory(mem.id)}
                  aria-label="Delete memory"
                  className="p-1.5 rounded-xl hover:opacity-75 cursor-pointer shrink-0"
                  style={{ color: 'var(--ink-muted)' }}
                >
                  <Trash2 className="w-4 h-4" />
                </button>
              </div>
            ))
          )}
        </section>
      </div>

      {/* Selective memory deletion dialog */}
      <Modal
        open={Boolean(k.pendingDeleteConvMemories)}
        onClose={k.dismissDeleteConversationDialog}
        title="Delete derived memories too?"
      >
        {k.pendingDeleteConvMemories && (
          <div className="space-y-4">
            <p className="text-sm leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
              &ldquo;{k.pendingDeleteConvMemories.conv.title}&rdquo; contributed{' '}
              {k.pendingDeleteConvMemories.memCount} memory{' '}
              {k.pendingDeleteConvMemories.memCount === 1 ? 'note' : 'notes'}. Should Kelvin keep
              those memories or delete them with the chat?
            </p>
            <div className="flex justify-end gap-2">
              <OutlinedButton onClick={() => k.confirmDeleteConversation(false)}>
                Keep memories
              </OutlinedButton>
              <PrimaryButton onClick={() => k.confirmDeleteConversation(true)}>
                Delete both
              </PrimaryButton>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}

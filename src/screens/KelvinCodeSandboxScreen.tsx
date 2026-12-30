import React, { useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  ChevronDown,
  FileText,
  Folder,
  Loader2,
  Plus,
  Save,
  Send,
  Settings,
  Sparkles,
  Terminal,
  Undo2,
} from 'lucide-react';
import { EXECUTION_MODE_META } from '../data/models';
import { TerminalLineKind } from '../data/sandboxEngine';
import { formatBytes } from '../data/telemetry';
import { useKelvin } from '../state/useKelvinStore';
import { FilterChip, Modal, OutlinedButton, PrimaryButton, TagBadge } from '../components/ui';

const QUICK_COMMANDS = ['ls', 'tree', 'status', 'diff', 'cat hello.py', 'undo', 'help', 'clear'];

export function KelvinCodeSandboxScreen({
  onOpenSettings,
}: {
  onOpenSettings: () => void;
}) {
  const k = useKelvin();
  const [inputText, setInputText] = useState('');
  const [compactTab, setCompactTab] = useState<0 | 1>(0);
  const [showNewFileDialog, setShowNewFileDialog] = useState(false);
  const [newFileName, setNewFileName] = useState('');
  const [showModelPicker, setShowModelPicker] = useState(false);

  const activeModelLabel =
    k.selectableModels.find((m) => m.id === k.selectedModelId)?.label ?? 'Choose model';

  const handleSubmit = () => {
    if (!inputText.trim() || k.sandboxAgentBusy) return;
    k.submitSandboxInput(inputText);
    setInputText('');
  };

  return (
    <div className="flex flex-col h-full min-h-0">
      {/* Sandbox toolbar */}
      <div
        className="shrink-0 flex items-center gap-2 px-3 py-2 border-b overflow-x-auto"
        style={{ backgroundColor: 'var(--surface-soft)', borderColor: 'var(--hairline)' }}
      >
        <button
          type="button"
          onClick={() => k.setSandboxAgentMode(false)}
          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-[14px] border text-xs font-semibold cursor-pointer shrink-0"
          style={{
            backgroundColor: !k.sandboxAgentMode
              ? 'var(--primary-container)'
              : 'var(--elevated-card)',
            color: !k.sandboxAgentMode
              ? 'var(--on-primary-container)'
              : 'var(--ink)',
            borderColor: 'var(--hairline)',
          }}
        >
          <Terminal className="w-3.5 h-3.5" />
          Shell
        </button>

        <button
          type="button"
          onClick={() => k.setSandboxAgentMode(true)}
          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-[14px] border text-xs font-semibold cursor-pointer shrink-0"
          style={{
            backgroundColor: k.sandboxAgentMode
              ? 'var(--primary-container)'
              : 'var(--elevated-card)',
            color: k.sandboxAgentMode
              ? 'var(--on-primary-container)'
              : 'var(--ink)',
            borderColor: 'var(--hairline)',
          }}
        >
          <Sparkles className="w-3.5 h-3.5" />
          Agent
        </button>

        <div className="flex-1" />

        <button
          type="button"
          onClick={() => setShowModelPicker(true)}
          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-[14px] border text-xs font-medium cursor-pointer shrink-0"
          style={{
            backgroundColor: 'var(--elevated-card)',
            borderColor: 'var(--hairline)',
          }}
        >
          <span className="max-w-[160px] truncate">{activeModelLabel}</span>
          <ChevronDown className="w-3.5 h-3.5" />
        </button>

        <button
          type="button"
          onClick={onOpenSettings}
          aria-label="Open Settings for keys and endpoints"
          className="p-2 rounded-xl hover:opacity-75 cursor-pointer shrink-0"
          style={{ color: 'var(--ink-muted)' }}
        >
          <Settings className="w-4 h-4" />
        </button>
      </div>

      {/* Compact mobile tabs */}
      <div
        className="lg:hidden shrink-0 flex border-b"
        style={{ borderColor: 'var(--hairline)', backgroundColor: 'var(--bg)' }}
      >
        <button
          type="button"
          onClick={() => setCompactTab(0)}
          className="flex-1 py-2.5 text-sm font-semibold border-b-2 cursor-pointer"
          style={{
            borderColor: compactTab === 0 ? 'var(--primary)' : 'transparent',
            color: compactTab === 0 ? 'var(--primary)' : 'var(--ink-muted)',
          }}
        >
          Terminal
        </button>
        <button
          type="button"
          onClick={() => setCompactTab(1)}
          className="flex-1 py-2.5 text-sm font-semibold border-b-2 cursor-pointer"
          style={{
            borderColor: compactTab === 1 ? 'var(--primary)' : 'transparent',
            color: compactTab === 1 ? 'var(--primary)' : 'var(--ink-muted)',
          }}
        >
          Files ({k.sandboxFiles.filter((f) => !f.isDirectory).length})
        </button>
      </div>

      {/* Split pane on desktop, tabbed on mobile */}
      <div className="flex-1 min-h-0 flex">
        <div
          className={`min-h-0 min-w-0 flex-1 lg:flex-[1.25] flex-col ${
            compactTab === 0 ? 'flex' : 'hidden lg:flex'
          }`}
        >
          <TerminalPane
            inputText={inputText}
            onInputChange={setInputText}
            onSubmit={handleSubmit}
          />
        </div>

        <div
          className="hidden lg:block w-px shrink-0"
          style={{ backgroundColor: 'var(--hairline)' }}
        />

        <div
          className={`min-h-0 min-w-0 flex-1 lg:flex-[0.95] flex-col ${
            compactTab === 1 ? 'flex' : 'hidden lg:flex'
          }`}
        >
          <FileExplorerEditorPane onNewFile={() => setShowNewFileDialog(true)} />
        </div>
      </div>

      {/* Delete confirmation */}
      <Modal
        open={Boolean(k.sandboxPendingRm)}
        onClose={k.dismissSandboxRm}
        title={
          <span className="inline-flex items-center gap-2">
            <AlertTriangle className="w-5 h-5" style={{ color: 'var(--warning)' }} />
            Delete &ldquo;{k.sandboxPendingRm}&rdquo;?
          </span>
        }
      >
        <div className="space-y-4">
          <p className="text-sm" style={{ color: 'var(--ink-muted)' }}>
            Kelvin is in {EXECUTION_MODE_META[k.prefs.defaultExecutionMode].label} mode and asks
            before deleting files inside ~/kelvin_sandbox.
          </p>
          <div className="flex justify-end gap-2">
            <OutlinedButton onClick={k.dismissSandboxRm}>Cancel</OutlinedButton>
            <button
              type="button"
              onClick={k.confirmSandboxRm}
              className="px-4 py-2 rounded-[14px] text-sm font-semibold cursor-pointer"
              style={{ backgroundColor: 'var(--danger)', color: 'var(--on-danger)' }}
            >
              Delete
            </button>
          </div>
        </div>
      </Modal>

      {/* New file dialog */}
      <Modal
        open={showNewFileDialog}
        onClose={() => setShowNewFileDialog(false)}
        title="New sandbox file"
      >
        <div className="space-y-4">
          <label className="block">
            <span className="text-xs font-medium block mb-1.5" style={{ color: 'var(--ink-muted)' }}>
              Relative path (e.g. app/script.py)
            </span>
            <input
              type="text"
              value={newFileName}
              onChange={(e) => setNewFileName(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && newFileName.trim()) {
                  k.createSandboxFile(newFileName);
                  setNewFileName('');
                  setShowNewFileDialog(false);
                }
              }}
              className="w-full px-3.5 py-2.5 rounded-[14px] border font-mono text-sm focus:outline-none"
              style={{
                backgroundColor: 'var(--elevated-card)',
                borderColor: 'var(--hairline)',
                color: 'var(--ink)',
              }}
            />
          </label>
          <div className="flex justify-end gap-2">
            <OutlinedButton onClick={() => setShowNewFileDialog(false)}>Cancel</OutlinedButton>
            <PrimaryButton
              onClick={() => {
                k.createSandboxFile(newFileName);
                setNewFileName('');
                setShowNewFileDialog(false);
              }}
            >
              Create
            </PrimaryButton>
          </div>
        </div>
      </Modal>

      {/* Model picker */}
      <Modal
        open={showModelPicker}
        onClose={() => setShowModelPicker(false)}
        title="Select Sandbox Agent Model"
        subtitle="Kelvin never silently switches models. Choose which model answers Agent prompts in this sandbox."
      >
        <div className="space-y-2 max-h-[300px] overflow-y-auto pr-1">
          {k.selectableModels.map((m) => {
            const selected = m.id === k.selectedModelId;
            return (
              <button
                key={m.id}
                type="button"
                onClick={() => {
                  k.selectModel(m.id);
                  setShowModelPicker(false);
                }}
                className="w-full flex items-center gap-3 p-3.5 rounded-[16px] border text-left cursor-pointer"
                style={{
                  backgroundColor: selected
                    ? 'var(--primary-container)'
                    : 'var(--elevated-card)',
                  borderColor: 'var(--hairline)',
                }}
              >
                <div className="flex-1 min-w-0">
                  <div className="text-sm font-semibold truncate">{m.label}</div>
                  <div className="text-xs truncate" style={{ color: 'var(--ink-muted)' }}>
                    {m.subtitle}
                  </div>
                </div>
                <TagBadge
                  emphasized={selected}
                  warning={!selected && m.runtimeStatus.includes('Needs')}
                >
                  {selected ? 'Active' : m.runtimeStatus}
                </TagBadge>
              </button>
            );
          })}
        </div>
        <OutlinedButton
          className="w-full mt-4"
          onClick={() => {
            setShowModelPicker(false);
            onOpenSettings();
          }}
        >
          Configure API keys &amp; local servers in Settings
        </OutlinedButton>
      </Modal>
    </div>
  );
}

function TerminalPane({
  inputText,
  onInputChange,
  onSubmit,
}: {
  inputText: string;
  onInputChange: (val: string) => void;
  onSubmit: () => void;
}) {
  const k = useKelvin();
  const endRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [k.sandboxEntries.length, k.sandboxProposedEdits.length]);

  const colorMap: Record<TerminalLineKind, string> = {
    [TerminalLineKind.COMMAND]: '#E09676',
    [TerminalLineKind.OUTPUT]: '#F2ECE3',
    [TerminalLineKind.ERROR]: '#EA8880',
    [TerminalLineKind.SUCCESS]: '#8FB09B',
    [TerminalLineKind.AGENT]: '#E6B05C',
    [TerminalLineKind.DIFF]: '#8FB09B',
  };

  const prefixMap: Partial<Record<TerminalLineKind, string>> = {
    [TerminalLineKind.AGENT]: '✦ ',
    [TerminalLineKind.SUCCESS]: '✓ ',
    [TerminalLineKind.ERROR]: '✗ ',
  };

  return (
    <div className="flex flex-col h-full min-h-0" style={{ backgroundColor: '#181512' }}>
      {/* Warm espresso status bar */}
      <div
        className="shrink-0 flex items-center justify-between gap-2 px-3.5 py-2 border-b"
        style={{ backgroundColor: '#221E1A', borderColor: '#3A322C' }}
      >
        <div className="flex items-center gap-2 font-mono text-[11px] min-w-0" style={{ color: '#B2A79C' }}>
          <span className="w-2 h-2 rounded-full shrink-0" style={{ backgroundColor: '#8FB09B' }} />
          <span className="truncate">
            {k.sandboxCwd} · {formatBytes(k.sandboxTotalSize)} ·{' '}
            {EXECUTION_MODE_META[k.prefs.defaultExecutionMode].label}
          </span>
        </div>
        <button
          type="button"
          disabled={k.sandboxUndoCount === 0}
          onClick={() => k.runSandboxCommand('undo')}
          className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-[10px] font-mono text-[11px] cursor-pointer disabled:opacity-40 shrink-0"
          style={{
            backgroundColor: k.sandboxUndoCount > 0 ? '#2D2722' : '#221E1A',
            color: '#F2ECE3',
          }}
        >
          <Undo2 className="w-3.5 h-3.5" />
          Undo ({k.sandboxUndoCount})
        </button>
      </div>

      {/* Proposed AI edits */}
      {k.sandboxProposedEdits.length > 0 && (
        <div
          className="shrink-0 p-3 space-y-2 border-b max-h-56 overflow-y-auto"
          style={{ backgroundColor: 'rgba(75, 43, 30, 0.7)', borderColor: '#3A322C' }}
        >
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold" style={{ color: '#FADDD0' }}>
              Proposed edits ({k.sandboxProposedEdits.length})
            </span>
            <button
              type="button"
              onClick={k.dismissAllProposedEdits}
              className="text-xs underline cursor-pointer"
              style={{ color: '#FADDD0' }}
            >
              Dismiss all
            </button>
          </div>
          {k.sandboxProposedEdits.slice(0, 3).map((edit, idx) => (
            <div
              key={`${edit.relativePath}_${idx}`}
              className="rounded-[12px] border p-2.5 space-y-1.5"
              style={{ backgroundColor: '#221E1A', borderColor: '#3A322C' }}
            >
              <div className="font-mono text-[11px]" style={{ color: '#E09676' }}>
                {edit.summary}
              </div>
              <pre
                className="font-mono text-[11px] whitespace-pre-wrap max-h-24 overflow-hidden"
                style={{ color: '#F2ECE3' }}
              >
                {edit.newContent.split('\n').slice(0, 5).join('\n')}
              </pre>
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={() => k.applyProposedEdit(edit)}
                  className="px-3 py-1 rounded-[10px] text-xs font-semibold cursor-pointer"
                  style={{ backgroundColor: '#E09676', color: '#181512' }}
                >
                  Apply edit
                </button>
                <button
                  type="button"
                  onClick={() => k.dismissProposedEdit(edit)}
                  className="px-3 py-1 rounded-[10px] border text-xs cursor-pointer"
                  style={{ borderColor: '#3A322C', color: '#F2ECE3' }}
                >
                  Dismiss
                </button>
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Output stream */}
      <div className="flex-1 overflow-y-auto px-3.5 py-3 space-y-2">
        {k.sandboxEntries.map((entry) => (
          <pre
            key={entry.id}
            className="font-mono text-[12.5px] leading-[1.45] whitespace-pre-wrap break-words"
            style={{
              color: colorMap[entry.kind],
              fontWeight: entry.kind === TerminalLineKind.COMMAND ? 500 : 400,
            }}
          >
            {prefixMap[entry.kind] ?? ''}
            {entry.text}
          </pre>
        ))}
        {k.sandboxAgentBusy && (
          <div
            className="flex items-center gap-2 font-mono text-[11px]"
            style={{ color: '#E6B05C' }}
          >
            <Loader2 className="w-3.5 h-3.5 animate-spin" />
            Agent inspecting ~/kelvin_sandbox…
          </div>
        )}
        <div ref={endRef} />
      </div>

      {/* Quick command bar */}
      <div
        className="shrink-0 flex items-center gap-1.5 overflow-x-auto px-2.5 py-1.5 border-t"
        style={{ backgroundColor: '#221E1A', borderColor: '#3A322C' }}
      >
        {QUICK_COMMANDS.map((cmd) => (
          <button
            key={cmd}
            type="button"
            onClick={() => k.runSandboxCommand(cmd)}
            className="px-2.5 py-1 rounded-[10px] border font-mono text-[11px] whitespace-nowrap shrink-0 cursor-pointer hover:opacity-85"
            style={{
              backgroundColor: '#2D2722',
              borderColor: '#3A322C',
              color: '#F2ECE3',
            }}
          >
            {cmd}
          </button>
        ))}
      </div>

      {/* Command input */}
      <div
        className="shrink-0 flex items-center gap-2 px-3 py-2.5 border-t"
        style={{ backgroundColor: '#221E1A', borderColor: '#3A322C' }}
      >
        <span
          className="font-mono text-sm font-semibold shrink-0"
          style={{ color: k.sandboxAgentMode ? '#E6B05C' : '#E09676' }}
        >
          {k.sandboxAgentMode ? '✦' : '$'}
        </span>
        <input
          type="text"
          value={inputText}
          onChange={(e) => onInputChange(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              e.preventDefault();
              onSubmit();
            }
          }}
          placeholder={
            k.sandboxAgentMode
              ? 'Ask coding agent to inspect or edit…'
              : 'Enter command (e.g. ls, grep, cat, write)…'
          }
          className="flex-1 rounded-[12px] border px-3 py-2 font-mono text-[13px] focus:outline-none min-w-0"
          style={{
            backgroundColor: '#181512',
            borderColor: '#3A322C',
            color: '#F2ECE3',
          }}
        />
        <button
          type="button"
          onClick={onSubmit}
          disabled={!inputText.trim() || k.sandboxAgentBusy}
          aria-label="Run command or ask agent"
          className="w-10 h-10 rounded-full flex items-center justify-center shrink-0 cursor-pointer disabled:opacity-45"
          style={{
            backgroundColor:
              inputText.trim() && !k.sandboxAgentBusy ? '#E09676' : '#2D2722',
            color: inputText.trim() && !k.sandboxAgentBusy ? '#181512' : '#B2A79C',
          }}
        >
          <Send className="w-4 h-4" />
        </button>
      </div>
    </div>
  );
}

function FileExplorerEditorPane({ onNewFile }: { onNewFile: () => void }) {
  const k = useKelvin();

  return (
    <div className="flex flex-col h-full min-h-0" style={{ backgroundColor: 'var(--bg)' }}>
      <div
        className="shrink-0 flex items-center justify-between px-3.5 py-2 border-b"
        style={{ backgroundColor: 'var(--surface-soft)', borderColor: 'var(--hairline)' }}
      >
        <span className="text-xs font-semibold">Workspace Files · ~/kelvin_sandbox</span>
        <button
          type="button"
          onClick={onNewFile}
          aria-label="Create new sandbox file"
          className="p-1.5 rounded-xl hover:opacity-75 cursor-pointer"
        >
          <Plus className="w-4 h-4" />
        </button>
      </div>

      <div
        className="shrink-0 flex items-center gap-2 overflow-x-auto px-3 py-2 border-b"
        style={{ borderColor: 'var(--hairline)' }}
      >
        {k.sandboxFiles.map((item) =>
          item.isDirectory ? (
            <span
              key={item.relativePath}
              className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-[10px] text-[11px] shrink-0"
              style={{ backgroundColor: 'var(--surface-soft)', color: 'var(--ink-muted)' }}
            >
              <Folder className="w-3.5 h-3.5" />
              {item.relativePath}/
            </span>
          ) : (
            <FilterChip
              key={item.relativePath}
              selected={item.relativePath === k.sandboxSelectedPath}
              onClick={() => k.openSandboxFile(item.relativePath)}
              icon={<FileText className="w-3.5 h-3.5" />}
            >
              <span className="font-mono text-[11px]">{item.relativePath}</span>
            </FilterChip>
          )
        )}
      </div>

      {!k.sandboxSelectedPath ? (
        <div
          className="flex-1 flex items-center justify-center p-6 text-center text-xs"
          style={{ color: 'var(--ink-muted)' }}
        >
          Select a file or tap + to create one inside Kelvin&apos;s private sandbox.
        </div>
      ) : (
        <div className="flex-1 min-h-0 flex flex-col p-3 gap-2">
          <div className="flex items-center justify-between gap-2">
            <span className="font-mono text-xs font-semibold truncate" style={{ color: 'var(--primary)' }}>
              {k.sandboxEditorDirty ? `${k.sandboxSelectedPath} •` : k.sandboxSelectedPath}
            </span>
            <PrimaryButton
              className="py-1.5 px-3 text-xs"
              disabled={!k.sandboxEditorDirty}
              onClick={k.saveSandboxFile}
            >
              <Save className="w-3.5 h-3.5" />
              Save
            </PrimaryButton>
          </div>
          <textarea
            value={k.sandboxEditorContent}
            onChange={(e) => k.onSandboxEditorChange(e.target.value)}
            spellCheck={false}
            className="flex-1 w-full rounded-[16px] border p-3 font-mono text-[13px] leading-relaxed resize-none focus:outline-none"
            style={{
              backgroundColor: 'var(--elevated-card)',
              borderColor: 'var(--hairline)',
              color: 'var(--ink)',
            }}
          />
        </div>
      )}

      <div
        className="shrink-0 px-3.5 py-2 text-[11px] border-t"
        style={{
          backgroundColor: 'var(--surface-soft)',
          borderColor: 'var(--hairline)',
          color: 'var(--ink-muted)',
        }}
      >
        App-private sandbox · Commands stay strictly inside ~/kelvin_sandbox (persisted locally
        in your browser).
      </div>
    </div>
  );
}

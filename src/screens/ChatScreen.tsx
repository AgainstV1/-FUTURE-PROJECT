import React, { useEffect, useRef, useState } from 'react';
import {
  CheckCircle2,
  History,
  Lock,
  Network,
  Plus,
  RotateCcw,
  Send,
  Settings,
  Shield,
  Zap,
  Loader2,
} from 'lucide-react';
import {
  ChatMessageEntity,
  ExecutionMode,
  EXECUTION_MODE_META,
  MessageRole,
  MessageStatus,
  ProgressVerbosity,
  WorkspaceMode,
} from '../data/models';
import { useKelvin } from '../state/useKelvinStore';
import { FilterChip, Modal, OutlinedButton, PrimaryButton, TagBadge } from '../components/ui';

export function ChatScreen({
  showModelPicker,
  onDismissModelPicker,
  onShowModelPicker,
  onOpenModels,
  onOpenSettings,
}: {
  showModelPicker: boolean;
  onDismissModelPicker: () => void;
  onShowModelPicker: () => void;
  onOpenModels: () => void;
  onOpenSettings: () => void;
}) {
  const k = useKelvin();
  const [composerText, setComposerText] = useState('');
  const [showActivitySheet, setShowActivitySheet] = useState(false);
  const [showUnrestrictedDialog, setShowUnrestrictedDialog] = useState(false);
  const [dontAskUnrestricted, setDontAskUnrestricted] = useState(false);
  const endRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [k.activeMessages.length, k.isSending]);

  const handleModeClick = (mode: ExecutionMode) => {
    if (mode === ExecutionMode.UNRESTRICTED && !k.prefs.skipUnrestrictedConfirm) {
      setShowUnrestrictedDialog(true);
    } else {
      k.setExecutionMode(mode);
    }
  };

  const handleSend = () => {
    if (!composerText.trim() || k.isSending) return;
    const toSend = composerText;
    setComposerText('');
    k.sendPrompt(toSend);
  };

  return (
    <div className="flex flex-col h-full min-h-0">
      {/* Conversation tabs when multiple exist */}
      {k.conversations.length > 1 && (
        <div className="shrink-0 flex items-center gap-1.5 overflow-x-auto px-3 py-1.5">
          {k.conversations.map((conv) => (
            <FilterChip
              key={conv.id}
              selected={conv.id === k.activeConversationId}
              onClick={() => k.selectConversation(conv.id)}
            >
              <span className="max-w-[140px] truncate">{conv.title}</span>
            </FilterChip>
          ))}
          <button
            type="button"
            onClick={() => k.openNewConversation(WorkspaceMode.CHAT, true)}
            aria-label="New conversation"
            className="p-1.5 rounded-xl hover:opacity-80 cursor-pointer shrink-0"
            style={{ color: 'var(--ink-muted)' }}
          >
            <Plus className="w-4 h-4" />
          </button>
        </div>
      )}

      {/* Message stream or Welcome */}
      <div className="flex-1 min-h-0 overflow-y-auto">
        {k.activeMessages.length === 0 ? (
          <WelcomeHomeCard
            selectedMode={k.prefs.defaultExecutionMode}
            onboardingChosen={k.prefs.onboardingModeChosen}
            onPickMode={handleModeClick}
            onOpenModels={onOpenModels}
            onOpenSettings={onOpenSettings}
          />
        ) : (
          <div className="max-w-[780px] mx-auto px-4 py-4 space-y-3">
            {k.activeMessages.map((msg) => (
              <MessageBubble key={msg.id} msg={msg} />
            ))}
            {k.isSending && (
              <div
                className="flex items-center gap-2 py-1.5 text-xs"
                style={{ color: 'var(--ink-muted)' }}
              >
                <Loader2 className="w-4 h-4 animate-spin" />
                Waiting for selected model…
              </div>
            )}
            <div ref={endRef} />
          </div>
        )}
      </div>

      {/* Outage Pause Card */}
      {k.pendingOutage && (
        <div className="shrink-0 max-w-[780px] w-full mx-auto px-3.5 py-1.5">
          <div
            className="rounded-[18px] p-3"
            style={{ backgroundColor: 'var(--warning-container)' }}
          >
            <div className="text-xs font-semibold">
              {k.pendingOutage.modelLabel} paused (no silent switch)
            </div>
            <p className="text-xs mt-0.5 leading-relaxed">{k.pendingOutage.message}</p>
            <div className="flex flex-wrap items-center gap-2 mt-2">
              <PrimaryButton className="py-1.5 px-3 text-xs" onClick={k.retryOutagePrompt}>
                Retry
              </PrimaryButton>
              <OutlinedButton className="py-1.5 px-3 text-xs" onClick={onShowModelPicker}>
                Switch model
              </OutlinedButton>
              <button
                type="button"
                onClick={k.dismissOutage}
                className="px-2 py-1 text-xs font-medium cursor-pointer hover:opacity-75"
              >
                Dismiss
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Composer + Execution mode bar */}
      <div
        className="shrink-0 border-t"
        style={{ backgroundColor: 'var(--surface-soft)', borderColor: 'var(--hairline)' }}
      >
        <div className="max-w-[780px] mx-auto px-3.5 py-2.5">
          <div className="flex items-center gap-1.5 overflow-x-auto pb-1.5">
            {Object.values(ExecutionMode).map((mode) => (
              <FilterChip
                key={mode}
                selected={k.prefs.defaultExecutionMode === mode}
                onClick={() => handleModeClick(mode)}
              >
                {EXECUTION_MODE_META[mode].label}
              </FilterChip>
            ))}
            <FilterChip
              selected={k.prefs.agentEnabled}
              onClick={() => k.setAgentEnabled(!k.prefs.agentEnabled)}
            >
              {k.prefs.agentEnabled ? 'Agent On' : 'Chat Only'}
            </FilterChip>
            {k.prefs.defaultExecutionMode === ExecutionMode.UNRESTRICTED && (
              <FilterChip
                selected={k.prefs.persistentModeEnabled}
                onClick={() => k.setPersistentMode(!k.prefs.persistentModeEnabled)}
                icon={<Lock className="w-3.5 h-3.5" />}
              >
                Persistent
              </FilterChip>
            )}
            <button
              type="button"
              onClick={() => setShowActivitySheet(true)}
              aria-label="Open Agent activity history & rollback"
              title="Activity & Rollback"
              className="p-1.5 rounded-xl hover:opacity-80 cursor-pointer shrink-0 ml-auto"
              style={{ color: 'var(--ink-muted)' }}
            >
              <History className="w-4 h-4" />
            </button>
          </div>

          <div className="flex items-end gap-2 mt-1">
            <div
              className="flex-1 flex items-center rounded-[24px] border px-2 py-1 min-w-0"
              style={{
                backgroundColor: 'var(--elevated-card)',
                borderColor: 'var(--hairline)',
              }}
            >
              {k.prefs.agentEnabled && (
                <button
                  type="button"
                  onClick={() => {
                    if (!composerText.startsWith('/goal ')) {
                      setComposerText(`/goal ${composerText}`);
                    }
                  }}
                  className="px-2.5 py-1 text-xs font-semibold rounded-xl cursor-pointer hover:opacity-80 shrink-0"
                  style={{ color: 'var(--primary)' }}
                >
                  /goal
                </button>
              )}
              <textarea
                rows={1}
                value={composerText}
                onChange={(e) => setComposerText(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    handleSend();
                  }
                }}
                placeholder={
                  k.prefs.agentEnabled ? 'Message Kelvin or type /goal…' : 'Message Kelvin…'
                }
                className="flex-1 bg-transparent px-2 py-2 text-sm resize-none focus:outline-none max-h-32"
                style={{ color: 'var(--ink)' }}
              />
            </div>

            <button
              type="button"
              onClick={handleSend}
              disabled={!composerText.trim() || k.isSending}
              aria-label="Send message"
              className="w-11 h-11 rounded-full flex items-center justify-center shrink-0 cursor-pointer transition-opacity disabled:opacity-45 disabled:cursor-not-allowed"
              style={{
                backgroundColor:
                  composerText.trim() && !k.isSending
                    ? 'var(--primary)'
                    : 'var(--sand-container)',
                color:
                  composerText.trim() && !k.isSending
                    ? 'var(--on-primary)'
                    : 'var(--ink-muted)',
              }}
            >
              <Send className="w-[18px] h-[18px]" />
            </button>
          </div>
        </div>
      </div>

      {/* Safe mode approval dialog */}
      <Modal
        open={Boolean(k.pendingSafeApproval)}
        onClose={k.dismissSafePrompt}
        title={
          <span className="inline-flex items-center gap-2">
            <Shield className="w-5 h-5" style={{ color: 'var(--sage)' }} />
            Approve /goal task?
          </span>
        }
      >
        {k.pendingSafeApproval && (
          <div className="space-y-4">
            <p className="text-sm leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
              {k.pendingSafeApproval.explanation}
            </p>
            <div
              className="rounded-[14px] border p-3 text-sm"
              style={{ backgroundColor: 'var(--surface-soft)', borderColor: 'var(--hairline)' }}
            >
              &ldquo;{k.pendingSafeApproval.promptText.replace(/^\/goal\s*/i, '')}&rdquo;
            </div>
            <div className="flex justify-end gap-2">
              <OutlinedButton onClick={k.dismissSafePrompt}>Cancel</OutlinedButton>
              <PrimaryButton onClick={k.approveSafePrompt}>Allow &amp; Run</PrimaryButton>
            </div>
          </div>
        )}
      </Modal>

      {/* Unrestricted confirmation dialog */}
      <Modal
        open={showUnrestrictedDialog}
        onClose={() => setShowUnrestrictedDialog(false)}
        title={
          <span className="inline-flex items-center gap-2">
            <Zap className="w-5 h-5" style={{ color: 'var(--primary)' }} />
            Switch to Unrestricted?
          </span>
        }
      >
        <div className="space-y-4">
          <p className="text-sm leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
            Unrestricted mode grants maximum autonomy inside actual browser and OS security
            boundaries.
          </p>
          <label className="flex items-center gap-2 text-xs cursor-pointer">
            <input
              type="checkbox"
              checked={dontAskUnrestricted}
              onChange={(e) => setDontAskUnrestricted(e.target.checked)}
              className="w-4 h-4 accent-[#b86b4b]"
            />
            Don&apos;t show me again
          </label>
          <div className="flex justify-end gap-2">
            <OutlinedButton onClick={() => setShowUnrestrictedDialog(false)}>
              Stay Safe
            </OutlinedButton>
            <PrimaryButton
              onClick={() => {
                if (dontAskUnrestricted) k.setSkipUnrestrictedConfirm(true);
                k.setExecutionMode(ExecutionMode.UNRESTRICTED);
                setShowUnrestrictedDialog(false);
              }}
            >
              Enable Unrestricted
            </PrimaryButton>
          </div>
        </div>
      </Modal>

      {/* Manual Model Picker Modal */}
      <Modal
        open={showModelPicker}
        onClose={onDismissModelPicker}
        title="Select Responding Model"
        subtitle="Kelvin never silently switches models. You choose who replies on each turn."
      >
        <div className="space-y-2 max-h-[340px] overflow-y-auto pr-1">
          {k.selectableModels.map((m) => {
            const selected = m.id === k.selectedModelId;
            return (
              <button
                key={m.id}
                type="button"
                onClick={() => {
                  k.selectModel(m.id);
                  onDismissModelPicker();
                }}
                className="w-full flex items-center gap-3 p-3.5 rounded-[18px] border text-left cursor-pointer transition-opacity hover:opacity-90"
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
                {selected ? (
                  <CheckCircle2
                    className="w-5 h-5 shrink-0"
                    style={{ color: 'var(--primary)' }}
                  />
                ) : (
                  <TagBadge warning={m.runtimeStatus.includes('Needs')}>
                    {m.runtimeStatus}
                  </TagBadge>
                )}
              </button>
            );
          })}
        </div>
        <div className="flex gap-2 mt-4">
          <OutlinedButton
            className="flex-1"
            onClick={() => {
              onDismissModelPicker();
              onOpenModels();
            }}
          >
            Browse HF
          </OutlinedButton>
          <OutlinedButton
            className="flex-1"
            onClick={() => {
              onDismissModelPicker();
              onOpenSettings();
            }}
          >
            Settings / Key
          </OutlinedButton>
        </div>
      </Modal>

      {/* Activity & Rollback Modal */}
      <Modal
        open={showActivitySheet}
        onClose={() => setShowActivitySheet(false)}
        title="Activity & Rollback"
        subtitle="Full history of model switches, mode changes, and checkpoints."
      >
        <div className="flex justify-end mb-3">
          <FilterChip
            selected={k.prefs.progressVerbosity === ProgressVerbosity.DETAILED}
            onClick={() =>
              k.setProgressVerbosity(
                k.prefs.progressVerbosity === ProgressVerbosity.DETAILED
                  ? ProgressVerbosity.MINIMAL
                  : ProgressVerbosity.DETAILED
              )
            }
          >
            {k.prefs.progressVerbosity === ProgressVerbosity.DETAILED ? 'Detailed' : 'Minimal'}
          </FilterChip>
        </div>
        <div className="space-y-2 max-h-[360px] overflow-y-auto pr-1">
          {k.activityLogs.length === 0 ? (
            <div className="text-xs py-6 text-center" style={{ color: 'var(--ink-muted)' }}>
              No activity recorded yet.
            </div>
          ) : (
            k.activityLogs.map((log) => (
              <div
                key={log.id}
                className="flex items-center gap-3 p-3 rounded-[16px] border"
                style={{
                  backgroundColor: 'var(--elevated-card)',
                  borderColor: 'var(--hairline)',
                }}
              >
                <div className="flex-1 min-w-0">
                  <div
                    className="font-mono text-[11px] font-medium"
                    style={{
                      color: log.reverted ? 'var(--ink-muted)' : 'var(--primary)',
                    }}
                  >
                    {log.actionType}
                  </div>
                  <div
                    className="text-xs mt-0.5"
                    style={{
                      color: log.reverted ? 'var(--ink-muted)' : 'var(--ink)',
                    }}
                  >
                    {log.description}
                  </div>
                </div>
                {log.reversible && !log.reverted ? (
                  <button
                    type="button"
                    onClick={() => k.revertActivityLog(log.id)}
                    aria-label="Undo this step"
                    className="p-2 rounded-xl hover:opacity-75 cursor-pointer shrink-0"
                    style={{ color: 'var(--ink-muted)' }}
                  >
                    <RotateCcw className="w-4 h-4" />
                  </button>
                ) : (
                  log.reverted && <TagBadge>Reverted</TagBadge>
                )}
              </div>
            ))
          )}
        </div>
      </Modal>
    </div>
  );
}

function WelcomeHomeCard({
  selectedMode,
  onboardingChosen,
  onPickMode,
  onOpenModels,
  onOpenSettings,
}: {
  selectedMode: ExecutionMode;
  onboardingChosen: boolean;
  onPickMode: (mode: ExecutionMode) => void;
  onOpenModels: () => void;
  onOpenSettings: () => void;
}) {
  return (
    <div className="max-w-[680px] mx-auto px-5 py-7 flex flex-col items-center gap-5">
      <div className="text-center flex flex-col items-center">
        <div
          className="w-full max-w-[300px] aspect-[4/3] rounded-[24px] overflow-hidden border"
          style={{ borderColor: 'var(--hairline)', backgroundColor: 'var(--surface-soft)' }}
        >
          <img
            src="/images/img_kelvin_welcome.jpg"
            alt="Kelvin warm studio welcome artwork"
            referrerPolicy="no-referrer"
            className="w-full h-full object-cover"
          />
        </div>
        <h1 className="font-display text-2xl sm:text-3xl font-medium mt-4">
          Calm intelligence, on your terms
        </h1>
        <p
          className="text-sm mt-2 max-w-[520px] leading-relaxed"
          style={{ color: 'var(--ink-muted)' }}
        >
          Download any model from Hugging Face in one tap, or connect your own API key and
          local server. Nothing switches behind your back.
        </p>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 w-full">
        <button
          type="button"
          onClick={onOpenModels}
          className="rounded-[20px] p-4 text-left cursor-pointer transition-opacity hover:opacity-90"
          style={{
            backgroundColor: 'var(--primary-container)',
            color: 'var(--on-primary-container)',
          }}
        >
          <Network className="w-5 h-5" />
          <div className="text-sm font-semibold mt-2.5">Hugging Face</div>
          <div className="text-xs opacity-80 mt-0.5">One-tap latest models</div>
        </button>

        <button
          type="button"
          onClick={onOpenSettings}
          className="rounded-[20px] p-4 text-left border cursor-pointer transition-opacity hover:opacity-90"
          style={{
            backgroundColor: 'var(--elevated-card)',
            borderColor: 'var(--hairline)',
          }}
        >
          <Settings className="w-5 h-5" style={{ color: 'var(--sage)' }} />
          <div className="text-sm font-semibold mt-2.5">Settings &amp; Keys</div>
          <div className="text-xs mt-0.5" style={{ color: 'var(--ink-muted)' }}>
            BYOK or Ollama / local
          </div>
        </button>
      </div>

      {!onboardingChosen && (
        <div
          className="w-full rounded-[22px] border p-4 space-y-2"
          style={{
            backgroundColor: 'var(--elevated-card)',
            borderColor: 'var(--hairline)',
          }}
        >
          <div className="text-sm font-semibold">Pick how cautious Kelvin should be</div>
          {Object.values(ExecutionMode).map((mode) => {
            const isSelected = selectedMode === mode;
            const meta = EXECUTION_MODE_META[mode];
            return (
              <button
                key={mode}
                type="button"
                onClick={() => onPickMode(mode)}
                className="w-full flex items-center gap-3 p-3 rounded-[14px] text-left cursor-pointer transition-colors"
                style={{
                  backgroundColor: isSelected ? 'var(--sage-container)' : 'var(--surface-soft)',
                }}
              >
                <div className="flex-1 min-w-0">
                  <div className="text-xs font-semibold">{meta.label}</div>
                  <div className="text-xs mt-0.5" style={{ color: 'var(--ink-muted)' }}>
                    {meta.plainSummary}
                  </div>
                </div>
                {isSelected && (
                  <CheckCircle2 className="w-5 h-5 shrink-0" style={{ color: 'var(--sage)' }} />
                )}
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
}

function MessageBubble({ msg }: { msg: ChatMessageEntity }) {
  const isUser = msg.role === MessageRole.USER;
  const isError = msg.status === MessageStatus.ERROR;
  const isPaused = msg.status === MessageStatus.PAUSED;

  const modeLabel =
    msg.executionMode.charAt(0) + msg.executionMode.slice(1).toLowerCase();

  return (
    <div className={`flex flex-col ${isUser ? 'items-end' : 'items-start'}`}>
      <div
        className="text-[11px] font-medium px-2 mb-1"
        style={{ color: 'var(--ink-muted)' }}
      >
        {isUser ? 'You' : `${msg.modelLabel} · ${modeLabel}`}
      </div>
      <div
        className={`max-w-[85%] sm:max-w-[540px] px-4 py-3 text-[15px] leading-relaxed whitespace-pre-wrap break-words ${
          isUser
            ? 'rounded-[20px] rounded-br-[6px]'
            : 'rounded-[20px] rounded-bl-[6px] border'
        }`}
        style={{
          backgroundColor: isUser
            ? 'var(--primary)'
            : isError
            ? 'var(--danger-container)'
            : isPaused
            ? 'var(--warning-container)'
            : 'var(--elevated-card)',
          color: isUser
            ? 'var(--on-primary)'
            : isError
            ? 'var(--danger)'
            : 'var(--ink)',
          borderColor:
            !isUser && !isError && !isPaused ? 'var(--hairline)' : 'transparent',
        }}
      >
        {msg.content}
      </div>
    </div>
  );
}

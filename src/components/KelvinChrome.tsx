import React from 'react';
import {
  ChevronDown,
  CloudCog,
  Compass,
  Cpu,
  Menu,
  MessageCircle,
  Network,
  PanelLeftClose,
  PanelLeftOpen,
  Settings,
  ShieldCheck,
  SlidersHorizontal,
  Sparkles,
  Terminal,
} from 'lucide-react';
import {
  DESTINATION_LABELS,
  ExecutionMode,
  KelvinDestination,
} from '../data/models';

export const PRIMARY_NAV_ITEMS: Array<{
  dest: KelvinDestination;
  icon: React.ComponentType<{ className?: string }>;
  helper?: string;
}> = [
  { dest: KelvinDestination.CHAT, icon: MessageCircle },
  { dest: KelvinDestination.MODELS, icon: Network },
  { dest: KelvinDestination.GENERATIVE, icon: Sparkles, helper: 'Creative studio' },
  {
    dest: KelvinDestination.KELVIN_CODE,
    icon: Terminal,
    helper: 'Terminal sandbox',
  },
];

export const SYSTEM_NAV_ITEMS: Array<{
  dest: KelvinDestination;
  icon: React.ComponentType<{ className?: string }>;
  helper?: string;
}> = [
  { dest: KelvinDestination.ORCHESTRATOR, icon: Cpu },
  { dest: KelvinDestination.DIAGNOSTICS, icon: ShieldCheck },
  { dest: KelvinDestination.COMMUNITY, icon: Compass },
  { dest: KelvinDestination.DATA_SYNC, icon: CloudCog },
  {
    dest: KelvinDestination.SETTINGS,
    icon: Settings,
    helper: 'Keys, endpoints & limits',
  },
];

export function KelvinTopBar({
  title,
  activeModelLabel,
  executionMode,
  showModelPill,
  sidebarOpen,
  onMenuClick,
  onModelPillClick,
  onAdaptationClick,
}: {
  title: string;
  activeModelLabel: string;
  executionMode: ExecutionMode;
  showModelPill: boolean;
  sidebarOpen: boolean;
  onMenuClick: () => void;
  onModelPillClick: () => void;
  onAdaptationClick: () => void;
}) {
  const modeDotColor =
    executionMode === ExecutionMode.SAFE
      ? 'var(--sage)'
      : executionMode === ExecutionMode.COMMON
      ? 'var(--warning)'
      : 'var(--primary)';

  return (
    <header
      className="shrink-0 border-b px-3 py-2 flex items-center gap-2"
      style={{ backgroundColor: 'var(--bg)', borderColor: 'var(--hairline)' }}
    >
      <button
        type="button"
        onClick={onMenuClick}
        aria-label={sidebarOpen ? 'Hide sidebar' : 'Show sidebar'}
        title={sidebarOpen ? 'Hide sidebar' : 'Show sidebar'}
        className="p-2 rounded-xl hover:opacity-80 cursor-pointer shrink-0 transition-opacity"
        style={{ color: 'var(--ink)' }}
      >
        <Menu className="w-5 h-5 lg:hidden" />
        {sidebarOpen ? (
          <PanelLeftClose className="w-5 h-5 hidden lg:block" />
        ) : (
          <PanelLeftOpen className="w-5 h-5 hidden lg:block" />
        )}
      </button>

      {showModelPill ? (
        <div className="flex-1 flex justify-center min-w-0">
          <button
            type="button"
            onClick={onModelPillClick}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-[24px] border text-sm font-medium max-w-full hover:opacity-90 cursor-pointer transition-opacity"
            style={{
              backgroundColor: 'var(--elevated-card)',
              borderColor: 'var(--hairline)',
              color: 'var(--ink)',
            }}
          >
            <span
              className="w-2 h-2 rounded-full shrink-0"
              style={{ backgroundColor: modeDotColor }}
            />
            <span className="truncate max-w-[260px]">{activeModelLabel}</span>
            <ChevronDown className="w-4 h-4 shrink-0" style={{ color: 'var(--ink-muted)' }} />
          </button>
        </div>
      ) : (
        <h1 className="flex-1 font-display text-xl font-medium truncate px-2 min-w-0">
          {title}
        </h1>
      )}

      <button
        type="button"
        onClick={onAdaptationClick}
        aria-label="Open Device Adaptation panel"
        title="Device Adaptation"
        className="p-2 rounded-xl hover:opacity-80 cursor-pointer shrink-0"
        style={{ color: 'var(--primary)' }}
      >
        <SlidersHorizontal className="w-5 h-5" />
      </button>
    </header>
  );
}

export function KelvinSidebar({
  current,
  contextPooled,
  downloadedCount,
  onNavigate,
}: {
  current: KelvinDestination;
  contextPooled: boolean;
  downloadedCount: number;
  onNavigate: (dest: KelvinDestination) => void;
}) {
  return (
    <aside
      className="flex flex-col h-full w-[272px] shrink-0 overflow-y-auto px-4 py-5"
      style={{ backgroundColor: 'var(--surface-soft)' }}
    >
      <div className="px-2 mb-5">
        <div className="font-display text-3xl font-medium tracking-tight leading-none">
          Kelvin
        </div>
        <div className="text-xs mt-1.5" style={{ color: 'var(--ink-muted)' }}>
          Calm local-first workstation
        </div>
      </div>

      <nav className="space-y-1">
        {PRIMARY_NAV_ITEMS.map(({ dest, icon: Icon, helper }) => {
          const selected = current === dest;
          const badge =
            dest === KelvinDestination.MODELS
              ? downloadedCount > 0
                ? String(downloadedCount)
                : 'Live HF'
              : undefined;
          return (
            <SidebarButton
              key={dest}
              label={DESTINATION_LABELS[dest]}
              icon={<Icon className="w-[18px] h-[18px] shrink-0" />}
              helper={helper}
              badge={badge}
              selected={selected}
              onClick={() => onNavigate(dest)}
            />
          );
        })}
      </nav>

      <div className="my-3.5 border-t" style={{ borderColor: 'var(--hairline)' }} />

      <div
        className="px-3 mb-1.5 text-[11px] font-medium tracking-wider uppercase"
        style={{ color: 'var(--ink-muted)' }}
      >
        System &amp; Community
      </div>

      <nav className="space-y-1">
        {SYSTEM_NAV_ITEMS.map(({ dest, icon: Icon, helper }) => {
          const selected = current === dest;
          const badge = dest === KelvinDestination.DATA_SYNC ? 'Local' : undefined;
          return (
            <SidebarButton
              key={dest}
              label={DESTINATION_LABELS[dest]}
              icon={<Icon className="w-[18px] h-[18px] shrink-0" />}
              helper={helper}
              badge={badge}
              selected={selected}
              onClick={() => onNavigate(dest)}
            />
          );
        })}
      </nav>

      <div className="mt-auto pt-5">
        <div
          className="rounded-[16px] border p-3.5"
          style={{
            backgroundColor: 'var(--elevated-card)',
            borderColor: 'var(--hairline)',
          }}
        >
          <div
            className="text-xs font-semibold"
            style={{ color: contextPooled ? 'var(--sage)' : 'var(--ink)' }}
          >
            {contextPooled ? 'Context pooled' : 'Context isolated'}
          </div>
          <div className="text-[11px] mt-0.5 truncate" style={{ color: 'var(--ink-muted)' }}>
            On-device only · no account required
          </div>
        </div>
      </div>
    </aside>
  );
}

function SidebarButton({
  label,
  icon,
  helper,
  badge,
  selected,
  onClick,
}: {
  label: string;
  icon: React.ReactNode;
  helper?: string;
  badge?: string;
  selected: boolean;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="w-full flex items-center gap-3 px-3 py-2.5 rounded-[16px] text-left transition-colors cursor-pointer"
      style={{
        backgroundColor: selected ? 'var(--primary-container)' : 'transparent',
        color: selected ? 'var(--on-primary-container)' : 'var(--ink)',
      }}
    >
      {icon}
      <div className="flex-1 min-w-0">
        <div
          className={`text-sm truncate ${selected ? 'font-semibold' : 'font-medium'}`}
        >
          {label}
        </div>
        {helper && (
          <div
            className="text-[11px] truncate"
            style={{
              color: selected ? 'var(--on-primary-container)' : 'var(--ink-muted)',
              opacity: selected ? 0.8 : 1,
            }}
          >
            {helper}
          </div>
        )}
      </div>
      {badge && (
        <span
          className="px-2 py-0.5 rounded-[10px] text-[11px] font-medium shrink-0"
          style={{
            backgroundColor: 'var(--sand-container)',
            color: 'var(--ink-muted)',
          }}
        >
          {badge}
        </span>
      )}
    </button>
  );
}

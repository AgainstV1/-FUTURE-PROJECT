import React from 'react';
import { X } from 'lucide-react';

export function TagBadge({
  children,
  emphasized = false,
  warning = false,
  className = '',
}: {
  children: React.ReactNode;
  emphasized?: boolean;
  warning?: boolean;
  className?: string;
}) {
  const style: React.CSSProperties = warning
    ? { backgroundColor: 'var(--warning-container)', color: 'var(--warning)' }
    : emphasized
    ? {
        backgroundColor: 'var(--primary-container)',
        color: 'var(--on-primary-container)',
      }
    : { backgroundColor: 'var(--surface-soft)', color: 'var(--ink-muted)' };

  return (
    <span
      style={style}
      className={`inline-flex items-center px-2 py-0.5 rounded-[10px] text-[11px] font-medium whitespace-nowrap shrink-0 ${className}`}
    >
      {children}
    </span>
  );
}

export function KelvinSwitch({
  checked,
  onChange,
  label,
}: {
  checked: boolean;
  onChange: (next: boolean) => void;
  label?: string;
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      onClick={() => onChange(!checked)}
      className="relative inline-flex h-6 w-11 shrink-0 cursor-pointer items-center rounded-full transition-colors focus-visible:outline-2 focus-visible:outline-offset-2"
      style={{
        backgroundColor: checked ? 'var(--primary)' : 'var(--sand-container)',
        border: '1px solid var(--hairline)',
      }}
    >
      <span
        className={`inline-block h-4 w-4 transform rounded-full bg-white shadow transition-transform ${
          checked ? 'translate-x-[22px]' : 'translate-x-[3px]'
        }`}
      />
    </button>
  );
}

export function Modal({
  open,
  onClose,
  title,
  subtitle,
  children,
  maxWidth = 'max-w-lg',
}: {
  open: boolean;
  onClose: () => void;
  title: React.ReactNode;
  subtitle?: React.ReactNode;
  children: React.ReactNode;
  maxWidth?: string;
}) {
  if (!open) return null;
  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/45 backdrop-blur-[2px]"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
    >
      <div
        className={`w-full ${maxWidth} rounded-[24px] border p-5 shadow-xl max-h-[88vh] flex flex-col`}
        style={{
          backgroundColor: 'var(--bg)',
          borderColor: 'var(--hairline)',
          color: 'var(--ink)',
        }}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-3 mb-3">
          <div className="min-w-0">
            <h2 className="font-display text-xl font-medium leading-tight">{title}</h2>
            {subtitle && (
              <p className="text-xs mt-1" style={{ color: 'var(--ink-muted)' }}>
                {subtitle}
              </p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close dialog"
            className="p-1.5 rounded-xl transition-colors hover:opacity-80 shrink-0"
            style={{ color: 'var(--ink-muted)' }}
          >
            <X className="w-5 h-5" />
          </button>
        </div>
        <div className="overflow-y-auto flex-1">{children}</div>
      </div>
    </div>
  );
}

export function FilterChip({
  selected,
  onClick,
  children,
  icon,
}: {
  selected: boolean;
  onClick: () => void;
  children: React.ReactNode;
  icon?: React.ReactNode;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-[12px] text-xs font-medium whitespace-nowrap shrink-0 transition-colors cursor-pointer border"
      style={
        selected
          ? {
              backgroundColor: 'var(--primary-container)',
              color: 'var(--on-primary-container)',
              borderColor: 'transparent',
            }
          : {
              backgroundColor: 'var(--elevated-card)',
              color: 'var(--ink)',
              borderColor: 'var(--hairline)',
            }
      }
    >
      {icon}
      {children}
    </button>
  );
}

export function PrimaryButton({
  children,
  onClick,
  disabled,
  className = '',
  type = 'button',
}: {
  children: React.ReactNode;
  onClick?: () => void;
  disabled?: boolean;
  className?: string;
  type?: 'button' | 'submit';
}) {
  return (
    <button
      type={type}
      disabled={disabled}
      onClick={onClick}
      className={`inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-[16px] text-sm font-semibold whitespace-nowrap transition-opacity cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed hover:opacity-90 ${className}`}
      style={{
        backgroundColor: 'var(--primary)',
        color: 'var(--on-primary)',
      }}
    >
      {children}
    </button>
  );
}

export function OutlinedButton({
  children,
  onClick,
  disabled,
  className = '',
  type = 'button',
}: {
  children: React.ReactNode;
  onClick?: () => void;
  disabled?: boolean;
  className?: string;
  type?: 'button' | 'submit';
}) {
  return (
    <button
      type={type}
      disabled={disabled}
      onClick={onClick}
      className={`inline-flex items-center justify-center gap-2 px-4 py-2 rounded-[14px] text-sm font-medium whitespace-nowrap border transition-colors cursor-pointer disabled:opacity-50 hover:opacity-85 ${className}`}
      style={{
        backgroundColor: 'transparent',
        color: 'var(--ink)',
        borderColor: 'var(--hairline)',
      }}
    >
      {children}
    </button>
  );
}

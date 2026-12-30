import React, { useEffect, useState } from 'react';
import { X } from 'lucide-react';
import {
  AdaptationProfileEntity,
  LayoutDensity,
  LAYOUT_DENSITY_LABELS,
  OptimizationGoal,
  OPTIMIZATION_GOAL_LABELS,
  ThemePosture,
  THEME_POSTURE_LABELS,
} from '../data/models';
import { DeviceTelemetry, formatBytes } from '../data/telemetry';
import { FilterChip, PrimaryButton } from './ui';

export function DeviceAdaptationPanel({
  profile,
  telemetry,
  onSave,
  onClose,
}: {
  profile: AdaptationProfileEntity;
  telemetry: DeviceTelemetry | null;
  onSave: (updated: AdaptationProfileEntity) => void;
  onClose: () => void;
}) {
  const [phoneModel, setPhoneModel] = useState(profile.phoneModelLabel);
  const [goal, setGoal] = useState<OptimizationGoal>(profile.optimizationGoal);
  const [density, setDensity] = useState<LayoutDensity>(profile.layoutDensity);
  const [themePosture, setThemePosture] = useState<ThemePosture>(profile.themePosture);
  const [notes, setNotes] = useState(profile.notes);

  useEffect(() => {
    setPhoneModel(profile.phoneModelLabel);
    setGoal(profile.optimizationGoal);
    setDensity(profile.layoutDensity);
    setThemePosture(profile.themePosture);
    setNotes(profile.notes);
  }, [profile]);

  return (
    <div className="flex flex-col h-full overflow-y-auto px-5 py-4">
      <div className="flex items-start justify-between gap-2">
        <h2 className="font-display text-2xl font-medium">Device Adaptation</h2>
        <button
          type="button"
          onClick={onClose}
          aria-label="Close Device Adaptation panel"
          className="p-1.5 rounded-xl hover:opacity-80 cursor-pointer"
          style={{ color: 'var(--ink-muted)' }}
        >
          <X className="w-5 h-5" />
        </button>
      </div>
      <p className="text-xs mt-1 leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
        Tune Kelvin around your device&apos;s real hardware. Safe layout improvements apply right
        away; major redesigns ask first.
      </p>

      <div
        className="mt-4 rounded-[20px] border p-3.5 space-y-1"
        style={{ backgroundColor: 'var(--surface-soft)', borderColor: 'var(--hairline)' }}
      >
        <div className="text-xs font-semibold">Detected Hardware</div>
        {telemetry ? (
          <>
            <div className="font-mono text-xs">{telemetry.platformLabel}</div>
            <div className="font-mono text-xs tabular-nums" style={{ color: 'var(--ink-muted)' }}>
              RAM: {formatBytes(telemetry.availableRamBytes)} free /{' '}
              {formatBytes(telemetry.totalRamBytes)}
            </div>
            <div className="font-mono text-xs tabular-nums" style={{ color: 'var(--ink-muted)' }}>
              Storage quota: {formatBytes(telemetry.internalFreeBytes)} free (
              {telemetry.internalUsedPercent}% used)
            </div>
            <div className="font-mono text-xs tabular-nums" style={{ color: 'var(--ink-muted)' }}>
              CPU cores: {telemetry.cpuCores}
            </div>
          </>
        ) : (
          <div className="text-xs" style={{ color: 'var(--ink-muted)' }}>
            Reading hardware capabilities…
          </div>
        )}
      </div>

      <label className="mt-4 block">
        <span className="text-xs font-semibold block mb-1.5">Device label</span>
        <input
          type="text"
          value={phoneModel}
          onChange={(e) => setPhoneModel(e.target.value)}
          className="w-full px-3.5 py-2.5 rounded-[16px] border text-sm focus:outline-none focus:ring-2"
          style={{
            backgroundColor: 'var(--elevated-card)',
            borderColor: 'var(--hairline)',
            color: 'var(--ink)',
          }}
        />
      </label>

      <div className="mt-4">
        <div className="text-sm font-semibold mb-2">Optimization focus</div>
        <div className="flex flex-wrap gap-2">
          {Object.values(OptimizationGoal).map((option) => (
            <FilterChip
              key={option}
              selected={goal === option}
              onClick={() => setGoal(option)}
            >
              {OPTIMIZATION_GOAL_LABELS[option]}
            </FilterChip>
          ))}
        </div>
      </div>

      <div className="mt-4">
        <div className="text-sm font-semibold mb-2">Appearance</div>
        <div className="flex flex-wrap gap-2">
          {Object.values(ThemePosture).map((option) => (
            <FilterChip
              key={option}
              selected={themePosture === option}
              onClick={() => setThemePosture(option)}
            >
              {THEME_POSTURE_LABELS[option]}
            </FilterChip>
          ))}
        </div>
      </div>

      <div className="mt-4">
        <div className="text-sm font-semibold mb-2">Layout rhythm</div>
        <div className="flex flex-wrap gap-2">
          {Object.values(LayoutDensity).map((option) => (
            <FilterChip
              key={option}
              selected={density === option}
              onClick={() => setDensity(option)}
            >
              {LAYOUT_DENSITY_LABELS[option]}
            </FilterChip>
          ))}
        </div>
      </div>

      <label className="mt-4 block">
        <span className="text-xs font-semibold block mb-1.5">UI &amp; performance preferences</span>
        <textarea
          rows={3}
          value={notes}
          onChange={(e) => setNotes(e.target.value)}
          className="w-full px-3.5 py-2.5 rounded-[16px] border text-sm resize-none focus:outline-none"
          style={{
            backgroundColor: 'var(--elevated-card)',
            borderColor: 'var(--hairline)',
            color: 'var(--ink)',
          }}
        />
      </label>

      <div className="my-4 border-t" style={{ borderColor: 'var(--hairline)' }} />

      <PrimaryButton
        className="w-full py-3"
        onClick={() => {
          onSave({
            ...profile,
            phoneModelLabel: phoneModel.trim(),
            optimizationGoal: goal,
            layoutDensity: density,
            themePosture,
            notes: notes.trim(),
          });
          onClose();
        }}
      >
        Apply adaptation
      </PrimaryButton>
    </div>
  );
}

import React from 'react';
import {
  BatteryCharging,
  Cpu,
  HardDrive,
  RefreshCw,
  Shield,
  ShieldCheck,
  Thermometer,
  Trash2,
} from 'lucide-react';
import { formatBytes } from '../data/telemetry';
import { useKelvin } from '../state/useKelvinStore';
import { FilterChip, OutlinedButton, PrimaryButton, TagBadge } from '../components/ui';

export function OrchestratorScreen() {
  const k = useKelvin();
  const t = k.telemetry;

  return (
    <div className="h-full overflow-y-auto p-4 sm:p-6">
      <div className="max-w-[980px] mx-auto space-y-5">
        <div className="flex items-start justify-between gap-3">
          <div>
            <h1 className="font-display text-2xl sm:text-3xl font-medium">Orchestrator</h1>
            <p className="text-xs mt-1 leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
              You lead → Orchestrator coordinates → Agents execute. If unavailable, work pauses
              and asks.
            </p>
          </div>
          <button
            type="button"
            onClick={k.refreshTelemetry}
            aria-label="Refresh telemetry"
            className="p-2 rounded-xl hover:opacity-75 cursor-pointer shrink-0"
            style={{ color: 'var(--ink-muted)' }}
          >
            <RefreshCw className="w-5 h-5" />
          </button>
        </div>

        {/* Telemetry + Head Orchestrator model */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <div
            className="rounded-[22px] border p-4 space-y-4"
            style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
          >
            {t ? (
              <>
                <TelemetryGauge
                  icon={<Cpu className="w-4 h-4" style={{ color: 'var(--primary)' }} />}
                  label="Memory (RAM)"
                  detail={`${formatBytes(t.availableRamBytes)} free / ${formatBytes(t.totalRamBytes)}`}
                  fraction={t.ramUsedFraction}
                  warning={t.lowMemory || t.ramUsedFraction > 0.85}
                />
                <TelemetryGauge
                  icon={<HardDrive className="w-4 h-4" style={{ color: 'var(--sage)' }} />}
                  label={`Storage (${k.prefs.storageThresholdPercent}% cutoff)`}
                  detail={`${t.internalUsedPercent}% used · ${formatBytes(t.internalFreeBytes)} free`}
                  fraction={t.internalUsedFraction}
                  warning={t.internalUsedPercent >= k.prefs.storageThresholdPercent}
                />
                <div className="grid grid-cols-2 gap-2.5">
                  <div
                    className="rounded-[14px] p-3 flex items-center gap-2.5"
                    style={{ backgroundColor: 'var(--surface-soft)' }}
                  >
                    <BatteryCharging className="w-4 h-4 shrink-0" style={{ color: 'var(--sage)' }} />
                    <div className="min-w-0">
                      <div className="text-sm font-semibold tabular-nums">{t.batteryPercent}%</div>
                      <div className="text-[11px] truncate" style={{ color: 'var(--ink-muted)' }}>
                        {t.batteryCharging ? `Charging · ${t.batteryHealthLabel}` : t.batteryHealthLabel}
                      </div>
                    </div>
                  </div>
                  <div
                    className="rounded-[14px] p-3 flex items-center gap-2.5"
                    style={{ backgroundColor: 'var(--surface-soft)' }}
                  >
                    <Thermometer
                      className="w-4 h-4 shrink-0"
                      style={{
                        color: t.batteryTempCelsius >= 40 ? 'var(--warning)' : 'var(--sage)',
                      }}
                    />
                    <div className="min-w-0">
                      <div className="text-sm font-semibold tabular-nums">
                        {t.batteryTempCelsius} °C
                      </div>
                      <div className="text-[11px]" style={{ color: 'var(--ink-muted)' }}>
                        {t.batteryTempCelsius >= 40 ? 'Warm' : 'Nominal'}
                      </div>
                    </div>
                  </div>
                </div>
              </>
            ) : (
              <div className="text-xs" style={{ color: 'var(--ink-muted)' }}>
                Loading hardware headroom…
              </div>
            )}
          </div>

          <div
            className="rounded-[22px] border p-4 space-y-3"
            style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
          >
            <div className="text-sm font-semibold">Head Orchestrator model</div>
            <p className="text-xs leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
              One Head Orchestrator keeps headroom healthy. Choosing a cloud Orchestrator does
              not authorize other agents to use the cloud.
            </p>
            <div className="flex flex-wrap gap-2">
              {k.selectableModels.slice(0, 6).map((model) => (
                <FilterChip
                  key={model.id}
                  selected={k.prefs.orchestratorModelId === model.id}
                  onClick={() => k.setOrchestratorModelId(model.id)}
                >
                  {model.label}
                </FilterChip>
              ))}
            </div>
          </div>
        </div>

        {/* Tasks */}
        <section className="space-y-3">
          <h2 className="font-sans text-base font-semibold">
            Tasks &amp; checkpoints ({k.tasks.length})
          </h2>
          {k.tasks.length === 0 ? (
            <div
              className="rounded-[18px] p-4 text-xs"
              style={{ backgroundColor: 'var(--surface-soft)', color: 'var(--ink-muted)' }}
            >
              No active /goal tasks yet. Start one from Chat using /goal to watch checkpoints
              and priority overrides here.
            </div>
          ) : (
            <div className="space-y-2.5">
              {k.tasks.map((task) => {
                const pLabel =
                  task.priority === 1 ? 'P1 High' : task.priority === 2 ? 'P2 Normal' : 'P3 Low';
                return (
                  <div
                    key={task.id}
                    className="rounded-[20px] border p-4 space-y-2.5"
                    style={{
                      backgroundColor: 'var(--elevated-card)',
                      borderColor: 'var(--hairline)',
                    }}
                  >
                    <div className="text-sm font-semibold">{task.goal}</div>
                    <div className="flex flex-wrap gap-1.5">
                      <TagBadge emphasized={task.status === 'ACTIVE'}>{task.status}</TagBadge>
                      <TagBadge>{pLabel}</TagBadge>
                      {(task.cloudTask || task.protectedFlag) && <TagBadge>Protected</TagBadge>}
                    </div>
                    <div className="flex flex-wrap gap-2">
                      <OutlinedButton
                        className="py-1.5 px-3 text-xs"
                        onClick={() => k.cycleTaskPriority(task.id)}
                      >
                        Priority
                      </OutlinedButton>
                      <OutlinedButton
                        className="py-1.5 px-3 text-xs"
                        onClick={() => k.toggleTaskProtection(task.id)}
                      >
                        {task.protectedFlag ? 'Unprotect' : 'Protect'}
                      </OutlinedButton>
                      {task.status === 'ACTIVE' && (
                        <OutlinedButton
                          className="py-1.5 px-3 text-xs"
                          onClick={() => k.terminateTask(task.id)}
                        >
                          Pause
                        </OutlinedButton>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </section>

        {/* Avoid list */}
        <section className="space-y-3">
          <h2 className="font-sans text-base font-semibold">Avoid List · Accountability</h2>
          {k.avoidList.length === 0 ? (
            <div
              className="rounded-[18px] p-4 flex items-center gap-3 text-xs"
              style={{
                backgroundColor: 'var(--sage-container)',
                color: 'var(--on-sage-container)',
              }}
            >
              <Shield className="w-4 h-4 shrink-0" style={{ color: 'var(--sage)' }} />
              No recorded mistakes yet. When an Agent or provider fails, the Orchestrator logs
              the cause and mitigation here.
            </div>
          ) : (
            <div className="space-y-2.5">
              {k.avoidList.map((entry) => (
                <div
                  key={entry.id}
                  className="rounded-[18px] border p-4 flex items-start gap-3"
                  style={{
                    backgroundColor: 'var(--elevated-card)',
                    borderColor: 'var(--hairline)',
                  }}
                >
                  <div className="flex-1 min-w-0 space-y-1">
                    <div className="text-sm font-semibold">{entry.mistakeSummary}</div>
                    <div className="text-xs" style={{ color: 'var(--ink-muted)' }}>
                      Cause: {entry.cause}
                    </div>
                    <div className="text-xs" style={{ color: 'var(--sage)' }}>
                      Plan: {entry.resolution}
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => k.deleteAvoidEntry(entry.id)}
                    aria-label="Remove Avoid List entry"
                    className="p-2 rounded-xl hover:opacity-75 cursor-pointer shrink-0"
                    style={{ color: 'var(--ink-muted)' }}
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              ))}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}

export function DiagnosticsScreen() {
  const k = useKelvin();
  const t = k.telemetry;

  return (
    <div className="h-full overflow-y-auto p-4 sm:p-6">
      <div className="max-w-[760px] mx-auto space-y-4">
        <div>
          <h1 className="font-display text-2xl sm:text-3xl font-medium">Diagnostics</h1>
          <p className="text-xs mt-1 leading-relaxed" style={{ color: 'var(--ink-muted)' }}>
            On-demand memory, battery, and storage health check within real browser security
            boundaries.
          </p>
        </div>

        <div
          className="rounded-[22px] border p-5 space-y-3"
          style={{ backgroundColor: 'var(--elevated-card)', borderColor: 'var(--hairline)' }}
        >
          <div className="flex items-center gap-2">
            <ShieldCheck className="w-5 h-5" style={{ color: 'var(--sage)' }} />
            <span className="text-base font-semibold">Live Health Snapshot</span>
          </div>
          <div className="border-t" style={{ borderColor: 'var(--hairline)' }} />
          {t ? (
            <div className="space-y-2.5">
              <DiagRow label="Platform" value={t.platformLabel} />
              <DiagRow label="CPU cores" value={String(t.cpuCores)} />
              <DiagRow
                label="Thermal reading"
                value={`${t.batteryTempCelsius} °C (${t.batteryTempCelsius >= 40 ? 'Elevated' : 'Nominal'})`}
              />
              <DiagRow
                label="Battery health"
                value={`${t.batteryPercent}% · ${t.batteryHealthLabel}`}
              />
              <DiagRow
                label="RAM headroom"
                value={`${formatBytes(t.availableRamBytes)} free / ${formatBytes(t.totalRamBytes)}`}
              />
              <DiagRow
                label="Storage quota used"
                value={`${t.internalUsedPercent}% (cutoff ${k.prefs.storageThresholdPercent}%)`}
              />
              <DiagRow
                label="Free browser quota"
                value={formatBytes(t.internalFreeBytes)}
              />
            </div>
          ) : (
            <div className="text-xs" style={{ color: 'var(--ink-muted)' }}>
              Reading diagnostics…
            </div>
          )}
          <PrimaryButton
            className="w-full mt-2"
            onClick={() => {
              k.refreshTelemetry();
              k.emitToast('Diagnostics refreshed');
            }}
          >
            Run fresh check
          </PrimaryButton>
        </div>

        <div
          className="rounded-[18px] p-4 text-xs leading-relaxed"
          style={{ backgroundColor: 'var(--warning-container)' }}
        >
          Honest limit: Standard web apps cannot inspect other apps&apos; private memory or
          guarantee detection of every virus or malware. Storage and memory figures come from
          standard browser APIs where supported.
        </div>
      </div>
    </div>
  );
}

function TelemetryGauge({
  icon,
  label,
  detail,
  fraction,
  warning,
}: {
  icon: React.ReactNode;
  label: string;
  detail: string;
  fraction: number;
  warning: boolean;
}) {
  const pct = Math.round(Math.min(1, Math.max(0, fraction)) * 100);
  return (
    <div className="space-y-1.5">
      <div className="flex items-center gap-2 text-xs">
        {icon}
        <span className="font-semibold flex-1 truncate">{label}</span>
        <span
          className="font-mono text-[11px] tabular-nums shrink-0"
          style={{ color: warning ? 'var(--warning)' : 'var(--ink-muted)' }}
        >
          {detail}
        </span>
      </div>
      <div
        className="w-full h-2 rounded-full overflow-hidden"
        style={{ backgroundColor: 'var(--surface-soft)' }}
      >
        <div
          className="h-full rounded-full transition-all"
          style={{
            width: `${pct}%`,
            backgroundColor: warning ? 'var(--warning)' : 'var(--primary)',
          }}
        />
      </div>
    </div>
  );
}

function DiagRow({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex items-center justify-between gap-4 text-xs">
      <span style={{ color: 'var(--ink-muted)' }}>{label}</span>
      <span className="font-mono text-right tabular-nums">{value}</span>
    </div>
  );
}

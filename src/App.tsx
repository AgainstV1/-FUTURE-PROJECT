import React, { useEffect, useState } from 'react';
import {
  DESTINATION_LABELS,
  KelvinDestination,
} from './data/models';
import { storage } from './data/storage';
import { KelvinProvider, useKelvin } from './state/useKelvinStore';
import { KelvinSidebar, KelvinTopBar } from './components/KelvinChrome';
import { DeviceAdaptationPanel } from './components/DeviceAdaptationPanel';
import { ChatScreen } from './screens/ChatScreen';
import { ModelsScreen } from './screens/ModelsScreen';
import { KelvinCodeSandboxScreen } from './screens/KelvinCodeSandboxScreen';
import { DiagnosticsScreen, OrchestratorScreen } from './screens/OrchestratorScreen';
import {
  CommunityScreen,
  DataSyncScreen,
  GenerativeScreen,
} from './screens/CommunityAndDataScreens';
import { SettingsScreen } from './screens/SettingsScreen';

function KelvinAppShell() {
  const k = useKelvin();
  const [current, setCurrent] = useState<KelvinDestination>(KelvinDestination.CHAT);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [sidebarOpen, setSidebarOpen] = useState<boolean>(() => storage.loadSidebarOpen());
  const [showModelPicker, setShowModelPicker] = useState(false);
  const [showAdaptation, setShowAdaptation] = useState(false);

  useEffect(() => {
    storage.saveSidebarOpen(sidebarOpen);
  }, [sidebarOpen]);

  const activeModelLabel =
    k.selectableModels.find((m) => m.id === k.selectedModelId)?.label ?? 'Choose a model';
  const completedCount = k.serverBundles.filter((b) => b.status === 'completed').length;

  const navigate = (dest: KelvinDestination) => {
    setCurrent(dest);
    setDrawerOpen(false);
  };

  const handleToggleSidebar = () => {
    if (window.innerWidth >= 1024) {
      setSidebarOpen((v) => !v);
    } else {
      setDrawerOpen((v) => !v);
    }
  };

  return (
    <div
      className="h-screen w-screen flex overflow-hidden"
      style={{ backgroundColor: 'var(--bg)', color: 'var(--ink)' }}
    >
      {/* Desktop toggle-able sidebar */}
      <div
        className={`hidden lg:flex shrink-0 overflow-hidden transition-[width] duration-200 ease-out ${
          sidebarOpen ? 'w-[272px] border-r' : 'w-0 border-r-0'
        }`}
        style={{ borderColor: 'var(--hairline)' }}
        aria-hidden={!sidebarOpen}
      >
        <div className="w-[272px] h-full shrink-0">
          <KelvinSidebar
            current={current}
            contextPooled={k.prefs.contextPooled}
            downloadedCount={completedCount}
            onNavigate={navigate}
          />
        </div>
      </div>

      {/* Mobile slide-over drawer */}
      {drawerOpen && (
        <div
          className="fixed inset-0 z-40 lg:hidden flex bg-black/40"
          onClick={() => setDrawerOpen(false)}
        >
          <div className="h-full shadow-xl" onClick={(e) => e.stopPropagation()}>
            <KelvinSidebar
              current={current}
              contextPooled={k.prefs.contextPooled}
              downloadedCount={completedCount}
              onNavigate={navigate}
            />
          </div>
        </div>
      )}

      {/* Main content area */}
      <div className="flex-1 flex flex-col min-w-0 min-h-0">
        <KelvinTopBar
          title={DESTINATION_LABELS[current]}
          activeModelLabel={activeModelLabel}
          executionMode={k.prefs.defaultExecutionMode}
          showModelPill={current === KelvinDestination.CHAT}
          sidebarOpen={sidebarOpen}
          onMenuClick={handleToggleSidebar}
          onModelPillClick={() => setShowModelPicker(true)}
          onAdaptationClick={() => {
            k.refreshTelemetry();
            setShowAdaptation((v) => !v);
          }}
        />

        <main className="flex-1 min-h-0 min-w-0 overflow-hidden">
          {current === KelvinDestination.CHAT && (
            <ChatScreen
              showModelPicker={showModelPicker}
              onDismissModelPicker={() => setShowModelPicker(false)}
              onShowModelPicker={() => setShowModelPicker(true)}
              onOpenModels={() => navigate(KelvinDestination.MODELS)}
              onOpenSettings={() => navigate(KelvinDestination.SETTINGS)}
            />
          )}
          {current === KelvinDestination.MODELS && (
            <ModelsScreen onOpenSettings={() => navigate(KelvinDestination.SETTINGS)} />
          )}
          {current === KelvinDestination.GENERATIVE && (
            <GenerativeScreen
              onOpenModels={() => navigate(KelvinDestination.MODELS)}
              onOpenChat={() => navigate(KelvinDestination.CHAT)}
            />
          )}
          {current === KelvinDestination.KELVIN_CODE && (
            <KelvinCodeSandboxScreen
              onOpenSettings={() => navigate(KelvinDestination.SETTINGS)}
            />
          )}
          {current === KelvinDestination.ORCHESTRATOR && <OrchestratorScreen />}
          {current === KelvinDestination.DIAGNOSTICS && <DiagnosticsScreen />}
          {current === KelvinDestination.COMMUNITY && <CommunityScreen />}
          {current === KelvinDestination.DATA_SYNC && <DataSyncScreen />}
          {current === KelvinDestination.SETTINGS && <SettingsScreen />}
        </main>
      </div>

      {/* Desktop right-side Device Adaptation panel */}
      {showAdaptation && (
        <aside
          className="hidden xl:flex flex-col w-[340px] shrink-0 border-l"
          style={{ backgroundColor: 'var(--bg)', borderColor: 'var(--hairline)' }}
        >
          <DeviceAdaptationPanel
            profile={k.adaptation}
            telemetry={k.telemetry}
            onSave={k.saveAdaptation}
            onClose={() => setShowAdaptation(false)}
          />
        </aside>
      )}

      {/* Mobile / tablet Device Adaptation modal */}
      {showAdaptation && (
        <div
          className="fixed inset-0 z-50 xl:hidden flex justify-end bg-black/40"
          onClick={() => setShowAdaptation(false)}
        >
          <div
            className="w-full max-w-[360px] h-full border-l shadow-xl"
            style={{ backgroundColor: 'var(--bg)', borderColor: 'var(--hairline)' }}
            onClick={(e) => e.stopPropagation()}
          >
            <DeviceAdaptationPanel
              profile={k.adaptation}
              telemetry={k.telemetry}
              onSave={k.saveAdaptation}
              onClose={() => setShowAdaptation(false)}
            />
          </div>
        </div>
      )}

      {/* Snackbar / Toast */}
      {k.toast && (
        <div
          className="fixed bottom-5 left-1/2 -translate-x-1/2 z-[60] px-4 py-2.5 rounded-[14px] text-xs font-medium shadow-lg"
          style={{ backgroundColor: 'var(--ink)', color: 'var(--bg)' }}
          role="status"
        >
          {k.toast}
        </div>
      )}
    </div>
  );
}

export default function App() {
  return (
    <KelvinProvider>
      <KelvinAppShell />
    </KelvinProvider>
  );
}

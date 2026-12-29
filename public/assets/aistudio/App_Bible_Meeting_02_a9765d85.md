# App Bible — Meeting 02
## Core App Functionality & Agent Behaviour

**Status:** Completed  
**Question range:** Q29–Q56  
**Total:** 28 questions  
**Decision labels:** All answers below are LOCKED unless explicitly noted.

---

## 1. Navigation and Agent identity

### Q29. What should users see when they first open the app?
**LOCKED — A. Straight into Chat.**
- Chat is the default landing screen.
- Other modes are accessible through the left sidebar.
- Users decide when to ask the AI to diagnose the app.
- Diagnostics can be opened from the left sidebar.

### Q30. How should users navigate between modes?
**LOCKED — Generally A, with optional C through long-press.**
- Selecting Coding or Generative normally replaces the central workspace.
- Long-pressing either mode offers the option to open it as a separate conversation in the same central workspace.
- Agent functionality is built into Chat, not a separate workspace.

### Q31. Should the Agent be a separate model or the model users are chatting with?
**LOCKED — The chat model IS the Agent by default.**
- Whichever model the user chats with acts as their Agent.
- There is no separate Agent model or workspace.
- Power users can customize this behaviour.
- Users can disable Agent functionality, returning the model to ordinary conversational behaviour.

### Q32. How should users initiate complex Agent tasks?
**LOCKED — C. Natural language + `/goal`.**
- Users can describe complex tasks naturally.
- The Agent determines when multi-step execution is needed.
- `/goal` is available for explicitly initiating autonomous task execution.
- Users can disable Agent functionality.

---

## 2. Execution modes and autonomy

### Q33. How much autonomy should the Agent have?
**LOCKED — Three execution modes: Safe, Common and Unrestricted.**
- **Safe:** Ask permission for every command and explain each command in simple language.
- **Common:** Ask permission before actions that can make real changes and before browsing relatively unknown websites. Routine actions proceed without constant interruptions.
- **Unrestricted:** Maximum autonomy, using all available capabilities to complete the task.
- Users select the mode before sending a prompt.
- Persistent Mode is available only in Unrestricted.
- Persistent Mode requires explicit permission and double confirmation through Android's secure lock-screen credential interface.
- The app must never collect or store the user's lock-screen password.
- Persistent Mode must respect Android OS restrictions. It must not promise uninterrupted execution or bypass operating-system limits.
- Background tasks use checkpoints, interruption detection and resumption when execution becomes available. A lightweight decision model may periodically check task status and notify the user as appropriate.

### Q34. Should the app remember the user's execution mode?
**LOCKED — C. Remember the preference, with a "Don't show me again" option.**
- The app remembers the preferred execution mode.
- Before each new Unrestricted task, it asks for confirmation.
- The confirmation includes a "Don't show me again" option.
- If selected, future Unrestricted task confirmations are suppressed until the preference is changed.
- This does not remove Android permissions or Persistent Mode's separate security requirements.

### Q35. What should the default execution mode be?
**LOCKED — C. The user chooses during initial setup.**
- Explain Safe, Common and Unrestricted in simple language.
- Do not assume users understand autonomy, execution or permissions.
- Remember the user's selection, subject to Q34's confirmation rules.

### Q36. Can users change execution mode while a task is running?
**LOCKED — A. Yes, immediately.**
- The Agent acknowledges the new permissions and follows them.
- Switching to Unrestricted follows Q34's confirmation rules.
- Switching to Safe or Common takes effect immediately.
- The Agent stops initiating actions that are no longer permitted once the restrictive change takes effect.
- Already completed actions cannot automatically be undone.

### Q37. How frequently should the Agent provide progress updates?
**LOCKED — C. The user chooses the detail level.**
- **Detailed:** Frequent updates explaining what the Agent is doing.
- **Minimal:** Important milestones, problems and completion notifications.
- Users can adjust this preference without interrupting an active task.

### Q38. What should the Agent do when it gets stuck?
**LOCKED — C. Try alternatives independently, with a very high threshold for asking the user.**
- The Agent tries reasonable alternatives independently.
- It asks only when genuinely blocked, after a high threshold.
- In Persistent Mode, the Agent may switch itself to another available local model it believes can solve the issue.
- Cloud-model access is never automatic. The user must explicitly authorize it.

---

## 3. Transparency and recovery

### Q39. Should users be able to inspect the Agent's actions?
**LOCKED — A. Complete activity history.**
Users can inspect:
- Files created, modified or deleted.
- Commands executed.
- Websites visited.
- Models selected or switched.
- Tool calls and results.
- Checkpoints and session resumptions.

The custom sandbox is intended to make Agent activity inspectable rather than hiding it behind vague progress messages.

### Q40. Should users be able to undo Agent actions?
**LOCKED — C. Both individual changes and complete task rollback.**
- Undo individual Agent changes.
- Restore files to earlier versions.
- Roll back an entire task to an earlier checkpoint.
- Review what will be reverted before confirming.
- The sandbox must preserve enough history to make rollback reliable.

---

## 4. Parallel execution and Orchestrator

### Q41. Should the Agent work on multiple tasks simultaneously?
**LOCKED — A. Yes.**
- Independent tasks can run in parallel.
- Local models must come with fair warnings about RAM pressure and possible out-of-memory (OOM) failures.
- Users should understand that parallel workloads may exceed available device resources.

### Q42. How should the system manage resource competition?
**LOCKED — Dedicated Orchestrator Agent.**
- A dedicated Orchestrator Agent handles memory management across agents.
- Before any major orchestration begins, it estimates how much work the user's device can reasonably handle.
- If memory usage approaches a critical limit, it gives the user an emergency warning.
- It shuts down other agents when necessary, retaining only what it can safely preserve.
- Task state should be checkpointed and recoverable where possible.
- Cloud-model inference does not require the same on-device capacity estimate.

### Q43. Who chooses the Orchestrator Agent's model?
**LOCKED — D. The user selects it.**
The user can choose:
- A small decision model.
- A local model.
- A cloud model.

The Orchestrator's model is configurable rather than fixed by the app. Choosing a cloud Orchestrator does not automatically authorize other agents to use cloud inference.

### Q44. Can users change the Orchestrator while tasks are running?
**LOCKED — A + C.**
- Users can request an immediate Orchestrator switch, even during active tasks.
- The current Orchestrator saves its state and safely transfers responsibility before handing over.
- The replacement Orchestrator takes over existing tasks and context.
- The transition should avoid duplicated actions or lost progress.

### Q45. What happens if the Orchestrator crashes or becomes unavailable?
**LOCKED — C. Pause and ask the user.**
- Preserve all recoverable task states and checkpoints.
- Pause orchestration.
- Notify the user that the Orchestrator is unavailable.
- Ask the user how to proceed.
- Never silently replace the selected Orchestrator, even with a backup.

### Q46. Can the Orchestrator terminate individual agents?
**LOCKED — A. Yes, whenever it considers them unnecessary.**
- The Orchestrator can proactively terminate agents to maintain resource headroom.
- If it terminates an agent that was useful, the Orchestrator is responsible for recovering or redoing that agent's work.
- It should not shift the consequences of its resource-management decisions onto the user.

### Q47. Should terminated agents' work be preserved?
**LOCKED — A. Always preserve progress and context, directly to disk.**
- Save progress and context to persistent storage, not RAM.
- Terminated agents should be recoverable and able to resume from saved state.
- The Orchestrator remains responsible for restoring or redoing useful work if it terminates an agent.

### Q48. How should the Orchestrator prioritize tasks when resources become limited?
**LOCKED — D. Automatic prioritization with user overrides.**
- The Orchestrator evaluates task importance in relation to the overall goal.
- It considers progress and resource requirements.
- Users can manually override task priorities.
- User-defined priorities take precedence over automatic prioritization.

### Q49. Should users see the Orchestrator's resource-management decisions?
**LOCKED — C. Live dashboard and important notifications.**
The dashboard can show:
- Current RAM usage.
- Active and terminated agents.
- Disk usage.
- Task allocation and priorities.
- Resource-management decisions.

Important events also trigger notifications, without requiring users to keep the dashboard open.

### Q50. Should users manually control resource limits?
**LOCKED — C. Simple presets plus advanced controls.**
- Beginners get easy-to-understand presets.
- Advanced users can configure RAM limits, storage limits and concurrent-agent limits.
- The Orchestrator respects user-configured limits.
- Resource warnings remain active.

### Q51. Can the Orchestrator manage downloaded models?
**LOCKED — C. Automatic management, with approval for downloads and deletions.**
- It can unload, reload and switch between already-downloaded local models.
- It can manage model availability to reduce resource pressure.
- Downloading a new model requires user approval.
- Deleting an existing model requires user approval.

### Q52. Should the Orchestrator manage background tasks across app restarts?
**LOCKED — A. Automatically resume eligible tasks.**
- Resume tasks from saved checkpoints after an app restart.
- Avoid unnecessary recovery notifications.
- Preserve task state on disk.
- Continue respecting Android's background-execution restrictions.

### Q53. What happens when the device runs critically low on battery?
**LOCKED — C. Reduce workload first, then pause tasks if necessary.**
- The Orchestrator reduces resource-intensive workloads.
- If battery conditions remain critical, it pauses tasks as needed.
- Task progress is preserved on disk.
- The goal is to protect battery life without unnecessarily losing work.

### Q54. Can users protect agents from automatic termination?
**LOCKED — C, with a cloud-model exception.**
- Users can mark agents as protected.
- Protected local agents can still be terminated during an extreme memory emergency. The threshold must be very high.
- Cloud-model agents are always protected from automatic termination under this rule.

### Q55. Should the Orchestrator learn from previous resource-management decisions?
**LOCKED — C. Adaptive learning with user controls.**
- Learn from previous resource-management decisions.
- Adapt to the device's actual performance and resource behaviour.
- Users can disable this adaptation.
- Users can reset the learned behaviour whenever they want.

### Q56. What should happen when the Orchestrator cannot safely manage a workload?
**LOCKED — C. Preserve progress, pause the affected workload and ask the user.**
- Preserve all possible progress.
- Pause the affected workload.
- Ask the user for instructions.

---

## Meeting 02 — Consolidated principles

1. Chat is the default entry point; other workspaces remain accessible through the sidebar.
2. The chat model acts as the Agent by default, but Agent functionality can be disabled.
3. Users control execution autonomy through Safe, Common and Unrestricted modes.
4. Cloud inference is never silently authorized.
5. Agent actions must be inspectable and recoverable.
6. Independent tasks may run in parallel, with honest local-memory warnings.
7. A user-selectable Orchestrator coordinates agent resources and task priorities.
8. The Orchestrator is accountable for agents it terminates.
9. Agent progress and context are preserved to disk, not merely held in RAM.
10. Users can inspect and configure resource management at beginner or advanced levels.
11. The Orchestrator must not silently switch to a different selected model.
12. Resource emergencies should preserve progress, pause unsafe work and involve the user when necessary.
13. Android operating-system restrictions must be respected.

**Meeting 02 complete: Q29–Q56.**


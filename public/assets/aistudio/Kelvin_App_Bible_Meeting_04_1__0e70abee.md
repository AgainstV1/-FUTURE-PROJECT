# Kelvin App Bible — Meeting 04
## Performance, compatibility, adaptation, and agent governance
**Questions:** Q85–Q112  
**Status:** Completed  
**Project:** Kelvin

This meeting records the decisions made for Kelvin's performance behaviour, device adaptation, model management, Agent coordination, and overall chain of command.

Decision labels:
- **LOCKED**: Explicitly decided by the user.
- **UNRESOLVED**: No decision was made.

---

## Q85 — Performance philosophy
**Status: LOCKED**

Kelvin warns the user about performance or resource limitations, but does not automatically block a requested workload. If the user permits it, Kelvin proceeds. Kelvin also suggests cloud AI models as an alternative when local hardware is struggling.

## Q86 — Thermal management
**Status: LOCKED**

With the user's permission, Kelvin diagnoses why a device is overheating. It checks available temperature readings and system telemetry, and looks for suspicious processes or possible malware within Android's actual access and security limitations. If it identifies a cause, it explains it and recommends a fix. If no cause is found, it warns the user, reduces workload, and pauses demanding tasks at safe checkpoints while preserving progress.

Kelvin must not claim it can detect every virus.

## Q87 — Storage pressure
**Status: LOCKED**

The default threshold is 75% storage usage. At or above the configured threshold, Kelvin warns the Agent and stops work safely at a checkpoint. Users can set the threshold to any percentage through Kelvin Code.

## Q88 — Network loss during distributed work
**Status: LOCKED**

Agents should continue as much work as they can without cloud models. If an important cloud-dependent component such as the Orchestrator becomes unavailable, local Agents follow the instructions they have already received, then save a checkpoint and stop.

## Q89 — Internet restoration
**Status: LOCKED**

When connectivity returns, Kelvin automatically resumes interrupted work from saved checkpoints, including restoring cloud-dependent coordination.

## Q90 — Battery health
**Status: LOCKED**

Kelvin diagnoses unusual battery degradation, informs the device owner, and suggests workload adjustments. If the device reaches a critical condition, Kelvin temporarily stops battery-intensive tasks while preserving progress.

## Q91 — Device-specific adaptation
**Status: LOCKED**

Every Kelvin installation should receive an initial device-specific adaptation. The Agent recommends designing and configuring Kelvin around the device's capabilities.

A button in the **right panel** opens the device adaptation workspace. Users can provide:
- The exact phone model.
- What they want Kelvin optimized for.
- UI and layout preferences.
- Other device-specific requirements.

The Agent designs the configuration around those requirements.

## Q92 — Adaptation boundaries
**Status: LOCKED**

The Agent can redesign Kelvin's UI and internal configuration, and make deeper code-level modifications through Kelvin Code, with appropriate safeguards and respect for Kelvin's official architecture.

## Q93 — Adaptation updates
**Status: LOCKED**

Kelvin automatically applies safe improvements to a device-specific adaptation. It asks the user before substantial redesigns.

## Q94 — Configuration portability
**Status: LOCKED**

When moving to a new device, Kelvin transfers user preferences and settings, adapts them to the new hardware, and has the Agent compare both devices and recommend what should carry over.

## Q95 — Model compatibility
**Status: LOCKED**

Kelvin does not restrict model downloads based on whether the device can run them. It gives a simple initial warning about potential dangers and performance limitations. If the user accepts the warning, Kelvin proceeds. Users retain the freedom to experiment with models even on unsuitable hardware.

## Q96 — Model downloads
**Status: LOCKED**

Kelvin recommends the model needed for a task and asks permission to download it. Users can enable a preference allowing automatic downloads under their chosen conditions.

## Q97 — Model storage location
**Status: LOCKED**

Users manually move model files between internal storage and supported external storage. Kelvin does not relocate them automatically.

## Q98 — Model updates
**Status: LOCKED**

Users can enable automatic model updates through their preferences. Otherwise, updates remain under manual control.

## Q99 — Model version rollback
**Status: LOCKED**

If an updated model performs worse or causes compatibility problems, Kelvin warns the user and offers rollback to the previous version.

## Q100 — Model sharing between Agents
**Status: LOCKED**

The Orchestrator decides how Agents share model resources, based on workload and available resources.

## Q101 — Model network privacy
**Status: LOCKED**

Kelvin:
- Warns users when external model communication is detected.
- Inspects model network behaviour and explains potential privacy risks.
- Allows users to configure network restrictions through Kelvin Code.

## Q102 — Agent memory management
**Status: LOCKED**

Kelvin combines:
- Automatic compression of older memories.
- Disk-based memory storage and retrieval.
- Orchestrator-managed memory allocation according to workload and available resources.
- Detailed memory-management controls in Kelvin Code.

## Q103 — Agent identity preservation
**Status: LOCKED**

When an Agent is paused, terminated, migrated, or restored after a crash, Kelvin preserves its complete identity and state, including personality, memories, relationships, and unfinished work.

## Q104 — Agent identity conflicts
**Status: LOCKED**

If two restored copies of an Agent have accumulated different experiences while disconnected, the Orchestrator compares both copies and recommends a resolution.

## Q105 — Agent communication protocols
**Status: LOCKED**

Agents use natural conversations for collaboration, negotiation, and idea-sharing, while using structured protocols for technical operations such as assignments, permissions, resource allocation, and checkpoints.

## Q106 — Agent communication failures
**Status: LOCKED**

If Agents misunderstand instructions and begin conflicting work, the Orchestrator intervenes immediately to resolve the coordination problem.

## Q107 — Permissions across devices
**Status: LOCKED**

The Orchestrator can request access to resources on neighbouring devices whenever needed. The respective device owner must approve access.

## Q108 — Agent accountability
**Status: LOCKED**

The Orchestrator takes total responsibility for mistakes made by its Agents. It informs the user, explains what happened, and requests the user's preferred solution. It adds the mistake and its cause to its **Avoid List** to reduce the chance of repeating it.

## Q109 — Learning between devices
**Status: LOCKED**

Paired devices automatically share useful lessons, including Avoid List entries and successful experiences.

## Q110 — Agent independence
**Status: LOCKED**

A worker Agent that believes an assignment is inefficient explains its concerns and suggests a better approach to the Orchestrator. The Orchestrator makes the coordination decision.

## Q111 — User versus Orchestrator priorities
**Status: LOCKED**

The user's new instruction always takes priority over the Orchestrator's existing task priorities.

## Q112 — Kelvin's overarching principle
**Status: LOCKED**

Kelvin follows a clear hierarchy of authority and responsibility:

1. **User:** The user is the head of everyone and has ultimate authority.
2. **Orchestrator:** Orchestrators are the highest AI command. They control and coordinate Agents and are accountable for their Agents' actions and mistakes.
3. **Agents:** Agents follow Orchestrator decisions and behave according to how the user programs them.

Additional principles:
- It is recommended to have only one Head Orchestrator.
- Agents should collaborate to complete work faster and more effectively, not merely to consume more RAM.
- Maintaining resource headroom is a primary priority.
- Unrestricted + Persistent Mode should do everything within its power to complete a job, including creating low-level implementations such as assembly when appropriate, while respecting actual operating-system and security boundaries.

---

## Meeting 04 completion

All 28 questions, Q85–Q112, have been addressed. Q95 is intentionally permissive: Kelvin warns users about unsuitable model downloads but does not impose a hardware compatibility restriction after the user accepts the warning.

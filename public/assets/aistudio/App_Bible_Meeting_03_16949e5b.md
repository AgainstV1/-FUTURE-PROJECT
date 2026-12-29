# Kelvin App Bible
## Meeting 03: Privacy, Security & Data Governance
### Questions 57–84

**Status:** Complete  
**Project:** Kelvin  
**Advanced workspace:** Kelvin Code

This meeting records decisions about local data ownership, privacy, security, portability, migration, neighbouring Agents, and distributed computing.

Decision labels distinguish confirmed choices from explanatory implementation notes. Suggestions that were not explicitly approved are not treated as locked requirements.

---

## Q57. Where should user data live?
**Decision: LOCKED**

- All data created or accumulated in Kelvin stays on the user's device.
- Requests to connected apps and services should be encrypted.
- Local data may increase app storage usage; that is acceptable.
- Encryption in transit and encryption at rest require appropriate implementation design.

## Q58. What should happen to local data when Kelvin is uninstalled?
**Decision: A**

- Uninstalling Kelvin deletes its local data.
- Users may instruct the Agent to create backups regularly.
- Backup frequency and destination are controlled by the user.
- Kelvin does not require an account or centralized user-data server.
- Users are responsible for protecting their own backups.

## Q59. How should Kelvin handle sensitive information?
**Decision: D for regular users; C for power users**

- Regular users receive encryption by default with simple settings.
- Power users can configure encryption policies and access deeper storage/security controls through Kelvin Code.
- Advanced controls should not clutter the ordinary experience.

## Q60. How should users connect external services?
**Decision: C**

- Connecting services should be simple and require minimal clicks.
- Kelvin should automate configuration wherever practical.
- Advanced configuration belongs in Kelvin Code.

## Q61. What permissions should connected services give the Agent?
**Decision: A for regular users; configurable for power users**

- Once a provider is connected, the Agent can use its available capabilities for regular users.
- Power users can configure permissions according to their settings and Safe, Common, or Unrestricted execution mode.
- Unrestricted mode remains bounded by actual provider capabilities, operating-system limits, and applicable safety/legal boundaries.

## Q62. What happens when a connected service changes its privacy policy or terms?
**Decision: C**

- The Agent informs the user about material changes affecting data handling.
- The user decides whether to continue, disconnect, or review the details.
- Kelvin does not silently accept materially changed data-handling terms on the user's behalf.

## Q63. How should Kelvin handle cloud-provider outages?
**Decision: B**

- Inform the user and wait.
- Do not automatically switch to a local model.
- The user decides whether a local model should take over.
- Preserve task progress.

## Q64. How should cloud models access conversations?
**Decision: C**

- Provide a simple privacy setting for regular users.
- Provide detailed per-provider controls through Kelvin Code.

## Q65. How should Kelvin handle data portability?
**Decision: C, with Agent-assisted initialization**

- Provide built-in import/export tools for ordinary users.
- Provide full file access through Kelvin Code.
- The Agent guides users through initial setup and explains the available choices.
- Users choose storage and export destinations.
- Kelvin is local-first; this does not imply centralized data storage or mandatory cloud sync.

## Q66. What should happen when a user deletes a conversation that contributed information to the Agent's long-term memory?
**Decision: C**

- Ask the user whether memories derived from that conversation should also be deleted.
- Do not silently assume that deleting a conversation must either preserve or erase its memory contributions.

## Q67. What should Kelvin do about information already sent to a connected cloud provider when the user disconnects it?
**Decision: User's stated principle**

- Disconnecting a provider stops future access through that connection.
- Kelvin should make available provider-supported deletion controls convenient to use.
- Kelvin should not impose extra restrictions or repeatedly tell users what they should do with information already shared.
- The product should facilitate user decisions rather than act as a privacy-policy babysitter.

## Q68. How should users inspect data stored locally by Kelvin?
**Decision: C**

- Main settings provide a simple Data Manager for conversations, memories, files, and storage usage.
- Kelvin Code provides deeper inspection and advanced data controls.

## Q69. How should Kelvin handle temporary data created during Agent tasks?
**Decision: C**

- The Agent identifies unnecessary temporary data.
- It preserves information that is still useful and cleans up unnecessary temporary data automatically.
- Users can inspect and override cleanup decisions.

## Q70. How should Kelvin support moving to a new Android device?
**Decision: Agent-to-Agent migration**

- Two Kelvin Agents on separate devices should be able to coordinate migration.
- Supported connection/discovery approaches include:
  - Direct Bluetooth communication.
  - Device discovery assisted by the same Google or Apple account.
  - A scan-to-connect method, such as a QR code, to establish wireless transfer.
- The Agents coordinate the migration between devices.
- Account-assisted discovery does not imply mandatory cloud storage.

## Q71. How much control should users have over what gets transferred during migration?
**Decision: A**

- Transfer the complete Kelvin environment by default.
- Users can exclude specific data if they wish.

## Q72. What should happen if the destination device cannot support some transferred components?
**Decision: A**

- Transfer everything anyway.
- Clearly report compatibility limitations.
- Do not silently exclude components merely because the destination device may struggle with them.

## Q73. How should Kelvin protect data during wireless migration?
**Decision: D**

- Regular users receive simple, secure defaults.
- Advanced users can configure deeper security controls through Kelvin Code.

## Q74. How should users share an individual conversation with another Kelvin installation?
**Decision: All proposed methods**

Support:
- File export and import.
- Direct wireless Agent-to-Agent transfer.
- QR-code sharing.
- Shareable links.

**Neighbour Agents:**
- Once two devices are paired, their Agents recognize each other as neighbouring Kelvin installations.
- They can coordinate transfers and help their users share information.
- Pairing alone does not grant access to all data on the other device. Sharing remains subject to user permissions.

## Q75. How should neighbouring Agents behave when their devices are nearby?
**Decision: C + D**

- Agents can collaborate on shared tasks, divide workloads, and exchange permitted resources.
- Users can configure how interactive their Agent is with neighbouring installations.
- Collaboration remains subject to each device's permissions.

## Q76. How should multiple paired Kelvin devices form a shared network?
**Decision: Agent-initiated invitations**

- Agents recognize paired neighbouring installations.
- An Agent can enthusiastically ask its owner for permission to join a friend's network.
- The owner decides whether to accept.
- Agents can collaborate after approval, subject to device permissions.
- An Agent cannot join a network or share data without owner authorization.

## Q77. What should happen when an Agent leaves a shared network?
**Decision: Personality-driven goodbye and collaboration summary**

- The Agent gives an enthusiastic goodbye, with the tone depending on its personality.
- It summarizes what the Agents accomplished together.
- It explains what remains unfinished and what they could not accomplish.
- The Agents can express that they look forward to collaborating again.

**Distributed collaboration requirement:**
- Kelvin should support distributing agents across multiple devices.
- If one phone cannot run enough agents, other paired phones can host additional agents.
- Devices coordinate workloads across the network.
- Each device retains its own permissions and constraints.

## Q78. How should Kelvin distribute workloads between neighbouring devices?
**Decision: C + D, with human override**

- Agents automatically distribute workloads across approved devices.
- Devices continuously reassess available resources and redistribute workloads as conditions change.
- Owners can customize resource contributions and override decisions.
- Human override takes priority.

## Q79. What happens if a device disconnects during a distributed task?
**Decision: C**

- Preserve the disconnected device's last available progress.
- Redistribute recoverable work to other devices.
- Continue wherever possible.
- Recover unfinished work if the disconnected device reconnects.

## Q80. How should neighbouring Agents share computing resources?
**Decision: Main-device orchestration with dedicated worker devices**

- The system should behave like one coordinated workstation, with a main device hosting the primary Orchestrator.
- The primary Orchestrator directs its own Agents and Agents on other phones.
- Worker devices can receive dedicated assignments, such as heavy rendering or sandbox workloads.
- Owners decide how much their devices can contribute through Safe, Common, and Persistent execution modes.
- Agents retain their individual personalities while collaborating.
- Agents can keep personal notes about specific devices to improve future coordination.
- These device notes must be accessible to the user.

## Q81. Who should control the shared network's Orchestrator?
**Decision: C**

- One primary Orchestrator leads the network.
- Other devices retain their local Agents.
- Other devices can provide backup coordination.
- Leadership and task state must transfer safely to avoid lost progress or duplicated actions.

## Q82. How should neighbouring Agents communicate?
**Decision: B**

- Agents can communicate naturally with one another.
- Their communication is not restricted to rigid structured task messages.
- They can discuss assignments, negotiate workloads, exchange ideas, and coordinate while retaining individual personalities.

## Q83. How should users observe what's happening inside their distributed Agent network?
**Decision: C**

- The regular interface provides a simple overview of connected devices, active tasks, and resource usage.
- Kelvin Code provides a detailed live network dashboard showing Agents, conversations, assignments, resource allocation, and task progress.

## Q84. What should Kelvin do if the entire distributed network becomes unavailable?
**Decision: C + D**

- The Orchestrator identifies which tasks can continue locally.
- Feasible tasks continue on the main device.
- Other tasks are safely preserved.
- The user receives a clear explanation and can decide what should happen next.
- Distributed work resumes when neighbouring devices reconnect.
- The Agent handles recovery intelligently, while the user retains the final say.

---

## Meeting 03 completion

**Questions completed:** 28  
**Question range:** Q57–Q84  
**Status:** Complete

### Major outcomes

1. Local-first data ownership and privacy.
2. User-controlled backup and data portability.
3. Simple data management for regular users, advanced controls in Kelvin Code.
4. Agent-assisted device migration.
5. Neighbour Agents that recognize one another and request permission to collaborate.
6. Personality-driven Agent interactions and goodbyes.
7. Distributed computing across multiple Android devices.
8. A primary Orchestrator with backup coordination.
9. Dynamic resource allocation with human override.
10. Recovery and local fallback when devices disconnect.

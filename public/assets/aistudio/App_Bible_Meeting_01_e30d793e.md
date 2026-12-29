# App Bible
## Meeting 01: Product Identity, User Experience, and Community Ecosystem

**Status:** Decisions recorded through Q28  
**Purpose:** This document is the source of truth for Meeting 01. It is intended to provide other AI agents and contributors with the decisions already made. Do not silently change locked decisions. Any new idea or unresolved implementation detail must be labelled as a proposal or unresolved item.

### Decision labels
- **LOCKED**: Explicitly decided.
- **UNRESOLVED**: Requires further research or a decision.
- **PROPOSED**: Suggested, but not approved.

---

# Part I: Product identity and user experience

### Q1. Who is the app for?
**Answer: A. Everyone. — LOCKED**

- The app is for everyone, especially nontechnical users who do not want to learn AI, model, runtime, or coding concepts.
- Advanced users and enthusiasts must also be supported.
- Product philosophy: consumer-first, enthusiast-capable.
- Advanced capabilities should be available without being required for ordinary use.

### Q2. How should the interface work?
**Answer: A. One unified application. — LOCKED**

- The product is one unified app, not several independent apps.
- It has a large central chat window.
- A toggleable sidebar contains modes and workspaces such as Chat, Generative, Coding, and Agents.

### Q3. How should model selection work?
**Answer: C. Hybrid. — LOCKED**

- Beginners get automatic model recommendations and selection by default.
- Enthusiasts can manually select and configure models.
- Recommendations and selection should consider task type, device hardware, and available resources.

### Q4. Can multiple models participate in one conversation?
**Answer: Modified A. — LOCKED**

- Users can switch between any available model, whether local or cloud-based.
- Multiple models can be used in one conversation, including multiple local models, multiple cloud models, or a mixture.
- The user chooses which model responds.
- The app must not silently or automatically switch the responding model without the user's choice.

### Q5. How should model delegation work?
**Answer: A. Manual delegation. — LOCKED**

- The user decides which model handles a response.
- This avoids unexpected changes in writing style or personality caused by automatic model switching.

### Q6. Should context be shared between modes?
**Answer: Toggleable context sharing. — LOCKED**

- Context is pooled across modes by default.
- Users can switch to an isolated mode where workspaces do not know each other's context.
- Keep this simple: one toggle, not a complicated permission matrix.

### Q7. How should models be installed and configured?
**Answer: Modified C. — LOCKED**

- Model download and setup should be one-tap and automatic by default.
- Advanced configuration belongs in Coding mode, not in an ordinary settings toggle.
- Avoid exposing unnecessary technical switches to ordinary users.
- Prevent accidental configuration changes from breaking a model that is already working.

### Q8. How should the model catalogue work?
**Answer: C. Recommended models plus an advanced catalogue. — LOCKED**

- Show recommended compatible models first.
- Provide an advanced catalogue where users can browse everything.
- Do not hide incompatible models.
- Show honest compatibility and performance warnings.

### Q9. How should models share conversation history?
**Answer: C. Full history shared by default, with per-model controls. — LOCKED**

- Full conversation history is shared with selected models by default.
- Users can disable history sharing for individual models.
- This setting is distinct from the global pooled/isolated workspace-context toggle.

### Q10. What happens when a selected model becomes unavailable?
**Answer: Notify and recommend, but let the user decide. — LOCKED**

- Notify the user when a selected model becomes unavailable.
- Explain why it is unavailable if the reason is known.
- Recommend an alternative.
- The user decides whether to switch.
- No silent substitution: the original model remains selected until the user changes it.

### Q11. What happens to downloaded models?
**Answer: Modified A. Keep them until manually deleted. — LOCKED**

- Downloaded models remain installed until the user manually deletes them.
- No automatic deletion.
- No routine cleanup nags.
- The autonomous agent may remind users about very high storage usage twice a week.

### Q12. Can users download incompatible or oversized models?
**Answer: C. Offer the choice. — LOCKED**

- Users can choose to download anyway or select a smaller recommended alternative.
- The app should not impose arbitrary restrictions where a warning and informed choice are appropriate.
- Users may supply their own VAEs, tokenizers, model components, custom runtimes, and other dependencies.
- The app should validate compatibility rather than blindly combining incompatible components.

---

# Part II: Community ecosystem

### Q13. How should community contributions work?
**Answer: Integrated Community Hub backed by GitHub. — LOCKED**

- The app includes a Community Hub.
- GitHub is the underlying hosting platform; the project does not operate its own central hosting infrastructure for community artifacts.
- Users can publish and browse app forks, model listings and configurations, LoRAs, skills, runtimes, extensions, and compatible components.
- Users can upload a fork through the app without needing to navigate GitHub's website, but they need a GitHub account.
- Publishing requires an email address or phone number.
- The app can ban malicious contributors or forks from its own discovery/library layer.
- Do not assume the app can delete or moderate upstream GitHub repositories.
- Any implementation must respect GitHub's terms, APIs, OAuth requirements, and rate limits.

### Q14. How should community content be checked for security?
**Answer: Automated scanning with user choice. — LOCKED**

- Perform automated scanning on the device.
- AI-assisted review can use an available local or cloud model.
- If suspicious or malicious content is detected, present the user with two choices: **Delete** or **Download Anyway**.
- Choosing Download Anyway requires lock-screen confirmation.
- AI scanning is a warning mechanism, not a security guarantee.
- Deterministic checks, integrity verification, and signatures should be considered as additional safeguards.
- Executable code requires proper isolation.
- Lock-screen confirmation proves user authorization; it does not prove that content is safe.

### Q15. How should users discover and learn to use community contributions?
**Answer: Both search/category browsing and a discovery feed. — LOCKED**

- Provide search and category browsing.
- Provide a discovery feed for trending, popular, and recently published contributions.
- The AI agent/model should guide users through using downloaded contributions, including compatibility, installation, and activation.
- The app's codebase must enforce modular permissions and isolation so that a fork only receives access to the components, APIs, and capabilities it is supposed to have.
- Hiding UI elements is not a security boundary.
- The project recognizes that enforcing strong isolation in open-source software is difficult, but intends to do as much as reasonably possible.

### Q16. How should community forks receive official updates?
**Answer: C, with a notification and version-status system. — LOCKED**

- Fork maintainers choose whether to merge official updates.
- When an official update is released, fork maintainers receive a notification prompting them to update their fork.
- Users see a clear indication of how far behind a fork is compared with the official version.
- Users decide whether to install a fork's newer release.
- Forks retain their own identity and customizations unless their maintainers choose to merge changes.

### Q17. What happens when a fork becomes abandoned?
**Answer: A, with a discovery-feed refinement. — LOCKED**

- Abandoned forks are not automatically deleted.
- Their pages and downloads remain available.
- They stop appearing prominently in discovery and recommendations.
- If users are still actively using a fork, it can remain visible to them.
- Users can still find abandoned forks through search.
- Abandoned means reduced front-page visibility, not erasure.

### Q18. Who can contribute or create forks?
**Answer: Open contribution. — LOCKED**

- The project is MIT licensed.
- Anyone can contribute through pull requests and issues.
- Anyone can create their own fork without an invitation.
- Existing fork maintainers control whether they accept contributions into their own forks.
- The ecosystem should not require invitation-based access for independent contributions.

### Q19. Who can publish official app updates?
**Answer: A. Only the original project owner. — LOCKED**

- Only the original project owner has authority to publish official app updates.
- Community contributions remain open through pull requests, issues, and independent forks.
- No other person can publish an update that is presented as an official release.
- Official release signing keys must remain protected. AI agents and community contributors must not receive unrestricted access to them.

### Q20. What happens if the project owner becomes inactive?
**Answer: The owner's AI agent maintains continuity, with owner confirmation. — LOCKED**

- If the project owner becomes inactive, their AI agent can continue maintaining the project.
- The agent can investigate issues, prepare fixes, develop updates, and prepare releases.
- The owner's confirmation is required before an official update is published.
- The agent does not independently inherit unrestricted release authority.
- Preparing a release and signing/publishing it are separate permissions.

### Q21. What if the project owner cannot provide confirmation?
**Answer: A. Wait for confirmation. — LOCKED**

- No official release can be published without the owner's confirmation.
- There is no emergency bypass.
- Release authority is not automatically transferred to community members.
- If the owner is unavailable, official releases wait.
- Independent forks can continue operating.

### Q22. How can the AI agent modify the official codebase?
**Answer: Only through pull requests. — LOCKED**

- The AI agent works on its own branch.
- It submits changes through pull requests.
- The owner reviews and approves changes before merging.
- The agent never directly modifies the protected official branch.
- Official release publication still requires the owner's confirmation.

### Q23. Should official releases be cryptographically verified?
**Answer: A. Verify official releases. — LOCKED**

- Official releases must have valid cryptographic signatures.
- The app verifies signatures before accepting official updates.
- Community contributions are not required to have cryptographic signatures.
- Do not impose the same official-release trust requirements on community publishing.
- Community content can still receive malware warnings and compatibility checks.

### Q24. Should users be able to disable community-content security warnings?
**Answer: A. No. — LOCKED**

- Warnings cannot be disabled globally or individually.
- Suspicious content always triggers a warning.
- Users may proceed where the app permits it, but they cannot silence the warning system.
- Warnings are intentionally persistent to discourage risky downloads.

### Q25. Should users be able to report community contributions?
**Answer: A. Yes, through multiple channels. — LOCKED**

- Anyone can report suspicious or problematic content.
- Reporting channels include GitHub and the project owner's designated email address.
- Do not require a GitHub account for in-app reporting if the reporting channel supports account-free submissions.
- Reports may concern security, bugs, abuse, or other problems.
- A report is not automatically proof of wrongdoing; reports require review.

### Q26. Should the project host contributor recognition or community profiles?
**Answer: No custom recognition infrastructure. — LOCKED**

- Do not build internally hosted contributor profiles or leaderboards.
- Use GitHub's existing contribution history and attribution wherever possible.
- Community members may independently create YouTube videos, tutorials, reviews, and discussion spaces.
- The project does not need to operate or moderate all those communities.
- The official project identity should not be treated as an endorsement of arbitrary community creations.

### Q27. Should forks support community-made tutorials?
**Answer: Creators can attach their own videos to their forks. — LOCKED**

- Fork creators can attach tutorial video links to their forks.
- Links must be verified before being displayed.
- Tutorials remain associated with the relevant fork.
- Creators host their own videos; the project does not need its own video-hosting infrastructure.
- **UNRESOLVED:** Exact link-verification checks, such as destination validity, supported platforms, and suspicious redirects, require research.

### Q28. How many tutorial videos can a fork include?
**Answer: Creator discretion. — LOCKED**

- Creators decide how many YouTube links to include.
- They should provide as many as are useful without overwhelming users.
- Tutorial links remain subject to the verification requirement from Q27.

---

# Project principles captured in Meeting 01

1. **Consumer-first, enthusiast-capable:** ordinary users should not need technical expertise to use the app.
2. **User control:** the user decides which model responds, whether to switch models, and whether to install community updates.
3. **No silent substitutions:** do not quietly replace a selected model or change user-controlled behavior.
4. **Open community:** anyone can contribute, report issues, or create a fork.
5. **Independent community identity:** community forks and creations are not automatically official or endorsed by the project.
6. **Owner-controlled official releases:** only the original project owner can authorize official releases; the AI agent can prepare work but requires confirmation.
7. **Protected official updates:** official releases require cryptographic verification.
8. **Persistent warnings:** suspicious community content must trigger warnings that users cannot disable.
9. **No unnecessary infrastructure:** use GitHub and creator-hosted videos rather than building a custom social network, leaderboard, or video-hosting service.
10. **Security through enforcement:** permissions and isolation must be enforced in the architecture, not merely hidden in the interface.

---

# Items requiring future research

These are not additional approved features or finalized implementations. They are implementation questions raised by the decisions above.

- GitHub API, OAuth, rate-limit, and terms-compliance details for the Community Hub.
- A practical security model for scanning community packages, verifying integrity, and isolating executable code.
- How the app identifies and displays fork version distance from the official release.
- How to notify fork maintainers about official releases.
- How to protect official signing keys and implement owner-confirmed release signing.
- How to verify tutorial links and handle redirects or unsupported destinations.
- The exact technical permission model that prevents forks from accessing unauthorized app capabilities.

**Meeting 01 ends at Q28.** Questions belonging to later meetings must be documented separately and must not be silently added to this meeting.

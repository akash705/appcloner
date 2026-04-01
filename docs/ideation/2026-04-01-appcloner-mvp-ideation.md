---
date: 2026-04-01
topic: appcloner-mvp
focus: feature parity with appcloner.app
---

# Ideation: AppCloner MVP

## Project Context

Building an Android app cloner with feature parity to appcloner.app. Core mechanism:
1. User selects an app to clone
2. Extract original APK
3. Modify package name in AndroidManifest.xml
4. Re-sign modified APK with app's signing key
5. Install as separate, isolated app with independent data directory

**Update Strategy:** Option 3 (Notify + One-Tap) — monitor original app version in background, notify user when update available, user taps to re-clone from latest version.

---

## Ranked Ideas

### Tier 1: Core MVP (Build First)

#### 1. Clone Search & Quick Filter
**Description:** Clone list with real-time search by app name, filtering by clone count (show only duos, triplets, etc.), and recently-used sorting.

**Why it matters:** Users managing 20+ clones waste time scrolling to find specific ones. Quick lookup is essential for daily usability.

**Complexity:** Low

**Status:** Unexplored

---

#### 2. Clone Tagging & Labels
**Description:** Add custom color tags and free-form notes to each clone (e.g., "work", "gaming", "testing"). Filter clone list by tag for quick organization.

**Why it matters:** Users juggle work/personal/testing clones but have no visual way to organize them. Tags provide instant recognition without reading names.

**Complexity:** Low

**Status:** Unexplored

---

#### 3. Clone Storage Dashboard
**Description:** Show per-clone storage breakdown (APK size, app data, cache). Enable cache clearing per clone without reinstalling. Display total clone footprint on main screen.

**Why it matters:** Clones consume 3GB+ hidden storage. Users don't know which clones eat space or that cache clearing is an option instead of deletion.

**Complexity:** Medium

**Status:** Unexplored

---

#### 4. Cloning Status & Reliability Indicators
**Description:** Real-time progress bar during clone creation. Display clone health status (stable/degraded/broken) based on crash detection and performance metrics.

**Why it matters:** Clone creation can fail silently. Users don't know if a clone will work until they launch it, leading to abandoned attempts.

**Complexity:** Medium

**Status:** Unexplored

---

### Tier 2: High-Value Additions (Ship Soon After)

#### 5. Auto-Update Detection & One-Tap Apply
**Description:** Monitor original app version in background. When update detected, show notification with one-tap button to re-clone from latest version.

**Why it matters:** Clones fall out of sync with originals, causing stale behavior and missed features. One-tap updates keep clones fresh without manual re-cloning.

**Complexity:** Medium

**Status:** Unexplored

**Note:** Implements Option 3 update strategy.

---

#### 6. Batch Clone Operations
**Description:** Select multiple clones to delete, backup, or clear cache in a single flow. Add "select all" toggle for power users.

**Why it matters:** Cleaning up clones is tedious one-at-a-time. Batch operations cut clicks from 10+ to 2.

**Complexity:** Low

**Status:** Unexplored

---

#### 7. Clone Context Menu Shortcuts
**Description:** Persistent quick-launch widget or notification shade shortcut showing active clones. Directly launch any clone without opening the app.

**Why it matters:** Launching specific clones requires opening the app first. Quick-access shortcuts save daily friction for frequent switchers.

**Complexity:** Medium

**Status:** Unexplored

---

#### 8. Clone Backup & Restore
**Description:** One-tap backup of clone data to device storage or cloud. Restore clones with full state (accounts, settings, progress) on reinstall or device switch.

**Why it matters:** Clones are lost on factory reset or device switch. Users have no way to preserve clone state despite personal data inside.

**Complexity:** High

**Status:** Unexplored

---

## Rejection Summary

No ideas rejected in this ideation. All 8 address real user friction in app cloning workflows.

---

## Session Log

- **2026-04-01:** Initial ideation — 8 ideas generated, all survivors. Scope: feature parity with appcloner.app. Update strategy decided: Option 3 (Notify + One-Tap).

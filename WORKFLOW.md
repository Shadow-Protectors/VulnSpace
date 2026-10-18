# VulnSpace — System Workflows & Lifecycle Architecture

This document details the complete end-to-end operational workflows, request lifecycles, and security protocols across the **VulnSpace** platform.

---

## 1. High-Level System Architecture

```mermaid
flowchart TD
    subgraph MobileClient [Android Native App]
        MemberUI[Member Feed & Submit]
        HeadUI[Head Management Console]
        AdminUI[Admin Dashboard & Review]
        Keystore[Android Keystore / EncryptedPrefs]
        FCMService[FirebaseMessagingService]
    end

    subgraph SupabasePlatform [Supabase Cloud]
        AuthService[Supabase Auth Service]
        PostgREST[PostgREST Engine]
        RealtimeWS[Realtime WebSocket Engine]
        Database[(PostgreSQL Database + RLS)]
        pgCron[pg_cron Background Scheduler]
    end

    subgraph ServerlessWorkers [Deno Edge Functions]
        JoinFn[join-community]
        SubmitFn[submit-content-url]
        ManageFn[manage-member]
        NotifyFn[deliver-notifications]
    end

    subgraph ExternalServices [External Targets]
        FCMBackend[Firebase Cloud Messaging API v1]
        ExternalSite[Submitted Target URL]
    end

    %% Client Interactions
    MemberUI -->|Anonymous/Password Auth| AuthService
    MemberUI -->|Submit URL| SubmitFn
    MemberUI -->|Read Feed & Bookmarks| PostgREST
    MemberUI -->|Listen for Live Updates| RealtimeWS

    HeadUI -->|Generate/Revoke Invites| PostgREST
    HeadUI -->|Remove Member| ManageFn
    HeadUI -->|Moderate Content| PostgREST

    AdminUI -->|Review/Approve Applications| ServerlessWorkers
    AdminUI -->|Suspend/Reactivate Community| PostgREST
    AdminUI -->|Audit Logs| PostgREST

    %% Backend Worker Interactions
    SubmitFn -->|SSRF Check & Scrape| ExternalSite
    SubmitFn -->|Persist Content| Database
    JoinFn -->|Atomic Membership Verification| Database
    ManageFn -->|Soft Delete Member & Audit Log| Database

    %% Scheduled Notifications
    pgCron -->|Minute Trigger| NotifyFn
    NotifyFn -->|Claim Outbox Leases| Database
    NotifyFn -->|Push Payload| FCMBackend
    FCMBackend --> FCMService
```

---

## 2. Community Member Workflow

```mermaid
sequenceDiagram
    autonumber
    actor Member as Community Member
    participant App as Android Client
    participant Auth as Supabase Auth
    participant Edge as Edge Functions
    participant DB as PostgreSQL (RLS)
    participant RT as Supabase Realtime

    Note over Member,DB: Phase 1: Onboarding & Account Creation
    Member->>App: Enters Invite Code, Username, and Password
    App->>Auth: Authenticates or registers internal credential
    App->>Edge: Invokes join-community(invite_code)
    Edge->>DB: Executes join_community_atomic()
    DB-->>Edge: Verifies token hash, decrements uses, checks ban status
    Edge-->>App: Returns active membership session
    App->>RT: Subscribes to community changes

    Note over Member,DB: Phase 2: Submitting a Cybersecurity URL
    Member->>App: Pastes link (e.g. CTF registration)
    App->>App: Validates URL format locally
    App->>Edge: Dispatches submit-content-url(url, community_id)
    Edge->>Edge: Runs Anti-SSRF check (blocks private/loopback IPs)
    Edge->>Edge: Fetches page, extracts OpenGraph tags, title, dates
    Edge->>DB: Inserts into public.content (status = PUBLISHED)
    DB-->>RT: Emits INSERT event to channel
    RT-->>App: Feeds new event immediately to all active members

    Note over Member,DB: Phase 3: Reminders & Alerts
    Member->>App: Clicks "Notify Me" on upcoming event
    App->>DB: Inserts deadline subscription record
    Note over DB: pg_cron triggers reminder 24h & 1h before deadline
    DB-->>App: Push notification received via FCM
```

### Key Member Operational Invariants
1. **Low Friction:** Members paste a URL rather than manually filling out exhaustive metadata.
2. **Account Portability:** Signing out preserves membership and submitted history. If a member voluntarily leaves, they can rejoin with a valid invite and regain their username.
3. **Bypass Resistance:** Members removed by a Community Head cannot bypass removal by rejoining with another invite code.

---

## 3. Community Head Workflow

```mermaid
sequenceDiagram
    autonumber
    actor Head as Community Head
    participant App as Android Client
    participant Edge as Edge Functions
    participant DB as PostgreSQL (RLS)
    actor Member as Target Member

    Note over Head,DB: Step 1: Head Console & Invite Generation
    Head->>App: Opens Head Console
    Head->>App: Configures new invite (Max uses, Expiration time)
    App->>DB: Inserts token into public.invite_links
    DB-->>App: Returns generated invite code
    Head->>Member: Shares invite code

    Note over Head,DB: Step 2: Member Moderation
    Head->>App: Views member roster
    Head->>App: Selects disruptive member -> Clicks "Remove"
    App->>Edge: Invokes manage-member(member_id, action = 'REMOVE')
    Edge->>DB: Verifies caller is ACTIVE Head of this community
    Edge->>DB: Updates community_members SET status = 'REMOVED'
    Edge->>DB: Inserts audit_logs record (action = 'MEMBER_REMOVED')
    Edge-->>App: Confirms member removed
    Note over Member: Member instantly loses read/write access via RLS
```

### Key Head Operational Invariants
1. **Autonomous Operation:** The Head manages member admissions and moderation. The platform does not require manual approval for regular member posts.
2. **Soft Deletions:** Member removals change status to `REMOVED`. Content attribution and audit history remain intact.
3. **Non-Removable Heads:** Heads cannot remove themselves or fellow heads through the app interface.

---

## 4. Platform Admin Workflow

```mermaid
sequenceDiagram
    autonumber
    actor Admin as Platform Admin
    participant App as Android Client
    participant Edge as Edge Functions
    participant DB as PostgreSQL (RLS)
    actor Applicant as Head Applicant

    Note over Admin,DB: Step 1: Head Application Adjudication
    Applicant->>Edge: Submits Head Application (name, org, proposed community)
    Edge->>DB: Inserts into head_applications (status = 'PENDING')
    Admin->>App: Views Admin Dashboard -> Head Applications
    Admin->>App: Clicks "Approve & Email"
    App->>Edge: Invokes manage-head-application(action = 'APPROVE')
    Edge->>DB: Creates community & pending head grant
    Edge->>Edge: Emails sign-in instructions to applicant
    Edge->>DB: Inserts audit_logs (action = 'COMMUNITY_HEAD_APPLICATION_APPROVED')
    Edge-->>App: Confirms approval

    Note over Admin,DB: Step 2: Community Oversight & Audit
    Admin->>App: Views Communities list
    Admin->>App: Toggles "Suspend Community" on violating group
    App->>DB: Updates communities SET status = 'SUSPENDED'
    Note over DB: All members of that community lose access instantly via RLS
    Admin->>App: Opens Audit Logs
    App->>DB: Fetches audit_logs enriched with actor usernames & community names
    App-->>Admin: Displays clean, structured, formatted audit cards
```

---

## 5. URL Processing & Anti-SSRF Safety Pipeline

The URL ingestion pipeline runs inside an isolated Deno Edge Function to protect against Server-Side Request Forgery (SSRF) and malicious redirects:

```
[ Member Pastes URL ]
         │
         ▼
[ Client Validation ] ───────── Reject invalid protocols (ftp://, file://)
         │
         ▼
[ Edge Function Received ]
         │
         ▼
[ Anti-SSRF IP Resolution Check ]
   ├── Resolves DNS hostname to target IP
   ├── Check against Loopback (127.0.0.1, ::1)
   ├── Check against Private Subnets (10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16)
   ├── Check against Cloud Metadata (169.254.169.254)
   └── If blocked ──► Return 400 "Target address is not permitted"
         │
         ▼
[ Safe Fetch Request ]
   ├── Limits redirects (max 3)
   ├── Follows redirects to canonical endpoint (detects bit.ly, tinyurl)
   ├── Enforces response timeout (5 seconds)
   └── Restricts body size (max 512 KB)
         │
         ▼
[ Extraction & Classification ]
   ├── Parses OpenGraph (og:title, og:description, og:image)
   ├── Heuristic Classifier: Temporary Event vs. Permanent Resource
   ├── Extracts deadline dates, mode (Online/Offline), tags
   └── Assigns Risk Score: LOW_RISK, NEEDS_REVIEW, or BLOCKED
         │
         ▼
[ PostgreSQL Storage & Realtime Broadcast ]
```

---

## 6. Push Notification & Outbox Dispatch Engine

VulnSpace uses a persistent outbox queue to guarantee that notifications survive transient network drops or background process terminations.

```mermaid
flowchart LR
    A[Event Ingested or Deadline Window Reached] --> B[Insert into notifications]
    B --> C[Insert into notification_outbox]
    C --> D[pg_cron: Every Minute Trigger]
    D --> E[Edge Worker: deliver-notifications]
    E -->|Claim Lease & Locks| F[(PostgreSQL Outbox)]
    E -->|FCM HTTP v1 Send| G[Google Firebase Servers]
    G -->|Push Payload| H[Android Device System Tray]
    E -->|Mark DELIVERED or Retry with Backoff| F
```

### Outbox Reliability Guarantees
- **Lease Locks:** The worker acquires leases on rows in `notification_outbox` so concurrent executions never double-dispatch alerts.
- **Exponential Backoff:** Transient network failures trigger retries with exponential delay (up to 8 attempts).
- **Deduplication:** A deterministic `dedupe_key` prevents identical reminders (e.g. 24h deadline reminder) from being sent twice to the same user.
- **Sign-Out Hygiene:** When a member signs out on Android, their FCM device token is unregistered from the backend so private alerts are never delivered to a shared device.

---

## 7. Row Level Security (RLS) Policy Matrix

| Table | SELECT | INSERT | UPDATE | DELETE |
| :--- | :--- | :--- | :--- | :--- |
| `profiles` | Authenticated users | System trigger only | Owner only | Disallowed |
| `communities` | Active members of that community & Admins | Stored procedures only | Admin only | Disallowed |
| `community_members` | Active members of that community & Admins | Stored procedures (`join_community_atomic`) | Edge functions only (`manage-member`) | Disallowed (Soft delete) |
| `invite_links` | Active Community Head & Admins | Active Community Head | Active Community Head (Revoke) | Disallowed |
| `content` | Active community members | Edge function / Author | Author & Community Head | Author & Community Head |
| `head_applications`| Platform Admin & Original Applicant | Public anonymous applicants | Platform Admin | Disallowed |
| `audit_logs` | Platform Admin & Community Heads | Edge functions & DB triggers | Disallowed | Disallowed |
| `notifications` | Recipient user only | DB triggers & Cron workers | Recipient user (`read_at`) | Recipient user |
| `device_tokens` | Token owner only | Token owner only | Token owner only | Token owner only |

---

## 8. Summary of Engineering Invariants

1. **Zero Client Secrets:** The Android app never stores or references the Supabase `service_role` key or Firebase Admin private credentials.
2. **Deterministic Role Promotion:** Elevation to `COMMUNITY_HEAD` is strictly gated behind verified grants created by the Platform Admin.
3. **Database Guardrails:** The PostgreSQL database rejects queries across community boundaries, preventing multi-tenant data leakage even if a client request is tampered with.

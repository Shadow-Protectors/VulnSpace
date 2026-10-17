# Gmail email codes and repaired head workflow

Updated 17 October 2026. This guide supersedes the old Resend/manual-password instructions in WORKFLOW_FIXES.md.

The sender from your screenshot is `shad0wpr0t3ct0rs@gmail.com` (zeroes in `shad0w`, `pr0`, and `ct0rs`). Check the spelling against the signed-in Gmail account before saving settings.

## What changed

Admin approval now creates the community, access grant, decision, and audit entry in one database transaction. Gmail delivery is requested only after that transaction commits. Email failure does not remove the approval or falsely report delivery. The applicant can request another code in Community Head Login. Existing Google and password sign-in remain available; ordinary members still use invite codes.

The claim transaction checks the confirmed email in Auth, creates or promotes membership, moves an existing approval alert from the original anonymous applicant to the verified account, and returns the actual password-setup flag. It fixes the missing `profiles.updated_at` reference and conflicting notification indexes. The unsafe manual fallback is removed. Existing members are checked for a head grant, and head membership takes precedence when routing.

Admin and notification Realtime clients now subscribe before collecting changes, and notifications join the Realtime publication. Personal decision alerts are restricted to their recipient and platform admins.

Gmail replaces the email delivery provider, not Supabase Auth or the database. SMTP cannot verify OTPs, manage sessions, or enforce community permissions. Gmail credentials never belong in the Android app.

## 1. Enable the Gmail sender

1. Sign in to the **Shadow Protectors** Google account, `shad0wpr0t3ct0rs@gmail.com`.
2. Open https://myaccount.google.com/security and enable **2-Step Verification**.
3. Open https://myaccount.google.com/apppasswords.
4. Create an App Password named **VulnSpace SMTP**.
5. Copy the generated 16-character password. Enter it directly in Supabase's SMTP password field below; do not put it in chat, Git, or Kotlin code. Use the App Password, not the normal Gmail password.

No Google Cloud project or Gmail API enablement is needed for this SMTP setup. If App Passwords is unavailable, check Google's guide: the option can be unavailable for managed accounts, security-key-only 2-Step Verification, or Advanced Protection. Changing the Google account password revokes App Passwords.

Google instructions: https://support.google.com/mail/answer/185833

## 2. Configure Supabase Auth to deliver through Gmail

In the project's Supabase Dashboard, open **Authentication ? Emails ? SMTP Settings** (some dashboard layouts label this **Custom SMTP**) and enable custom SMTP.

| Field | Value |
|---|---|
| Sender email | `shad0wpr0t3ct0rs@gmail.com` |
| Sender name | `Shadow Protectors — VulnSpace` |
| SMTP host | `smtp.gmail.com` |
| SMTP port | `465` (SSL/TLS) |
| SMTP username | `shad0wpr0t3ct0rs@gmail.com` |
| SMTP password | The Google App Password |
| Minimum interval per recipient | At least 60 seconds |

Port 587 with STARTTLS is the alternative if the SMTP configuration supports that mode. Keep sender and username identical.

Enable the Email provider and **Confirm email**. Keep email sign-ups enabled: an approved applicant may not have a permanent Auth account yet. Keep anonymous sign-ins enabled for ordinary member invite joins. Configure an email OTP expiry of **600 seconds**. Leave server-side rate limits enabled; set the project email rate limit for your small testing group, within Google's quota. The app accepts 6–10 digit codes and adds a 60-second resend cooldown; Auth enforces actual expiry and throttling.

In **Email Templates**, update BOTH **Confirm signup** and **Magic Link**:

- Subject: `Your VulnSpace sign-in code`
- Body: paste `supabase/templates/email-code.html`.
- Keep `{{ .Token }}` exactly as written. Do not replace it with `{{ .ConfirmationURL }}`.

New accounts use signup email; existing accounts use the magic-link template. Missing either template causes some people to receive links instead of codes. This is project-wide: any other clients using this Supabase project must support code sign-in too.

References:
- https://supabase.com/docs/guides/auth/auth-smtp
- https://supabase.com/docs/guides/auth/auth-email-templates
- https://supabase.com/docs/guides/auth/auth-email-passwordless
- https://support.google.com/a/answer/176600

## 3. Deploy the backend and install the rebuilt app

Apply all missing migrations in filename order. On an existing project that already has the September migrations, run only:

`supabase/migrations/202610170100_reliable_head_email_workflow.sql`

Use Supabase SQL Editor, or review `npx supabase db push --dry-run` before `npx supabase db push` if your migration history is correctly linked. Never run `reset_and_seed.sql` on the live project.

Then deploy:

```powershell
npx supabase functions deploy manage-head-application
npx supabase functions deploy claim-head-grant
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

Install `app/build/outputs/apk/debug/app-debug.apk`. No `RESEND_API_KEY` or SMTP Edge Function secret is needed: the Gmail credentials live in Auth SMTP settings.

The migration repairs existing approved applications with an active linked community but no access grant, without reopening claimed grants. If several broken approvals share one email, it preserves existing grants and chooses the most recent eligible approval. Ambiguous historical applications or those missing a community link require admin review.

## 4. Verify the complete flow

1. Submit a head application using a recipient inbox you control. Sign in as platform admin and approve it.
2. Confirm the completion card says the code was submitted to the email provider. This means the SMTP request succeeded, not proof of inbox delivery. Check spam too.
3. On the applicant's device, open **Community Head Login**, enter the exact application email and email code, then tap **Verify code & continue**. You can also reach this screen from the approved application status page.
4. Create a password on first login. Confirm the head console appears and **Alerts** contains one approval message.
5. Sign out and sign in with the password. It must not repeatedly ask to create another password.
6. Test a wrong code, an expired code, and reuse of a consumed code: none may create a session. Request a new code after the cooldown and use only the newest one.
7. Sign in with another verified email: it must not receive this head role. Test an existing member's promotion too.
8. In a staging project, temporarily use invalid SMTP credentials and approve a test application. Approval must stay saved and the admin must see email failure. Restore SMTP and request a new code as the applicant.
9. Check member invite create/join/revoke still works, and that members cannot read another person's decision alert or invoke the privileged review RPC.

Gmail has sending limits and can throttle automated email. It is suitable for initial low-volume testing; monitor delivery errors as usage grows. https://support.google.com/mail/answer/22839

## Local regression checks

```powershell
npm install --prefix .gradle/workflow-tests --no-audit --no-fund @electric-sql/pglite
node supabase/tests/head-workflow.mjs
npx --yes deno test supabase/functions/_shared/approval-email_test.ts
npx --yes deno check --node-modules-dir=auto supabase/functions/manage-head-application/index.ts supabase/functions/claim-head-grant/index.ts
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

The database test uses isolated in-memory PostgreSQL (PGlite), synthetic auth users, and all project migrations. It does not connect to the live database or send email. It covers review authorization, conflicting reviews, atomic rollback, repeat approval, verified-email ownership, repeat claims, notification deduplication/recipient correction, password-setup state, member promotion, same-name community isolation, suspended communities, RPC permissions, and notification RLS. Email helper tests cover provider success, rejection, and network failure.

Real Gmail delivery and real OTP expiry/reuse require the staging checks above after configuration; local tests do not prove those external services are configured correctly.

## Validation on 17 October 2026

Debug APK assembled successfully using JDK 21; all 7 Android unit tests passed. The isolated database regression suite and all 3 email delivery helper tests passed; both updated Edge Functions passed Deno type checking. The initial Java 25 build failed in the Kotlin compiler cache, so the Gradle daemon now uses JDK 21. Live SMTP delivery, live migrations, and deployed Edge Functions have not been verified or changed by this local implementation.

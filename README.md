# LETOVGRAM — Android messenger starter

Red Black Y2K Android messenger foundation: Kotlin, Jetpack Compose, Supabase Auth/Postgres/Realtime-ready backend schema, and GitHub Actions.

## Current implementation status

| Feature | Status |
|---|---|
| Email + password signup/login | Implemented in Android client |
| Email confirmation | Uses Supabase Auth email confirmation; requires Dashboard setup |
| User profile table | SQL trigger creates a default profile |
| Direct chat creation by username | SQL RPC implemented |
| Text message persistence | Android sends/loads PostgreSQL messages |
| RLS membership checks | Included in migration |
| Live updates | Not yet wired in Android UI; chat currently refreshes periodically |
| Attachments, voice, reactions, read receipts | Not implemented yet |
| Groups/channels/stories/calls/FCM | Not implemented yet |
| Email-confirmed account deletion | Design documented; Edge Function must be implemented before enabling |
| Release signing | Not configured; debug APK workflow is included |

This is an honest first milestone, not a claim that every Telegram feature is complete.

## 1. Create a free Supabase project

1. Create a Supabase account and a new project. Choose the free plan.
2. A payment card is not normally required to start a Free project, but provider eligibility/anti-abuse checks can change.
3. In Project Settings → API, copy the Project URL and anon/publishable key.
4. Put them in `app/src/main/java/com/letovgram/app/Config.kt`.
5. In SQL Editor, run `backend/supabase/migrations/0001_core.sql`.
6. In Authentication → Providers → Email, keep Email enabled and enable Confirm email.
7. In Authentication → URL Configuration, configure your app redirect URL if you later add deep-link handling.
8. In Database → Publications / Realtime, enable the `messages` table when realtime subscriptions are wired.

Never use the `service_role` key in the app. The anon/publishable key is designed for client use with RLS.

## 2. Email delivery and zero-cost setup

Supabase's built-in email sender is intended for testing and has strict sending limits. For real users, configure a custom SMTP provider in Supabase Auth. A free SMTP allowance may be available from some providers, but limits and card requirements vary. Do not assume unlimited free email delivery. No SMS or phone number is used by this app.

For reliable production delivery, verify the sender domain and configure SPF/DKIM/DMARC where your provider requires them.

## 3. Build APK in GitHub Actions

Push the repository to GitHub. Open Actions → Android APK. Download the `LETOVGRAM-debug-apk` artifact after a successful run.

For a release APK, configure signing secrets and a release build type before distributing it. The current workflow intentionally uploads a debug APK; it is not a signed production release.

## 4. Create GitHub repo from Termux

1. Extract this ZIP into a folder on your Android device.
2. Open Termux and `cd` into the extracted `LETOVGRAM` folder.
3. Run:

```bash
chmod +x termux-create-repo.sh
./termux-create-repo.sh
```

The script installs Git/GitHub CLI, asks you to authorize GitHub, creates a repository, and pushes the project. It does not create a Supabase account or configure server secrets for you.

## 5. Local build

Install Android Studio + JDK 17, open this folder, sync Gradle, then run the app. Before testing, fill `Config.kt` and apply the SQL migration.

## 6. Important security notes

- Keep RLS enabled.
- Never expose service-role credentials.
- Account deletion must be performed by a protected Edge Function after a verified email confirmation, not by a client-side database delete.
- This starter does not claim end-to-end encryption. Ordinary chat messages are stored server-side.
- Do not publish the app as production-ready until the remaining tests and features are implemented.

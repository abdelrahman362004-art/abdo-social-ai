# TikTok Direct Post setup (ABDO SOCIAL AI)

This is a backend starter, not an already-connected TikTok account. Public posting stays unavailable until TikTok approves the app and the owner completes OAuth.

## What this adds
- `supabase/functions/tiktok-connect/index.ts`: owner-only OAuth start and callback; exchanges the authorization code and stores tokens server-side.
- `supabase/functions/tiktok-publish/index.ts`: owner-only Direct Post request using TikTok's `PULL_FROM_URL` source.
- `supabase/tiktok_schema.sql`: private token table with RLS enabled and no browser policies.

## Required external setup (cannot be completed from GitHub)
1. Create/register an app in TikTok for Developers and add Content Posting API.
2. Configure the exact redirect URL as the deployed `tiktok-connect` Edge Function URL with `?action=callback`.
3. Request `user.info.basic` and `video.publish`; complete TikTok's app review/audit. Until approval, TikTok may restrict posts to private visibility.
4. Run `supabase/tiktok_schema.sql` in the Supabase SQL Editor.
5. Deploy both Edge Functions to the existing Supabase project. The OAuth callback must accept TikTok's unauthenticated redirect, so deploy `tiktok-connect` with JWT verification disabled at the gateway; its `start` action validates the user's Supabase JWT itself. Keep JWT verification enabled for `tiktok-publish`.
6. Set these secrets on the Supabase Edge Functions server only: `TIKTOK_CLIENT_KEY`, `TIKTOK_CLIENT_SECRET`, `TIKTOK_REDIRECT_URI`, `TIKTOK_STATE_SECRET`, `APP_ORIGIN`, plus Supabase's `SUPABASE_URL`, `SUPABASE_ANON_KEY`, and `SUPABASE_SERVICE_ROLE_KEY`.
7. Configure the TikTok redirect URI to exactly `https://iaewbcuxuocozhlpuafv.supabase.co/functions/v1/tiktok-connect?action=callback` (and register that exact value in TikTok Developer settings). The owner starts linking by POSTing to `https://iaewbcuxuocozhlpuafv.supabase.co/functions/v1/tiktok-connect?action=start` with a valid Supabase access token in the Authorization header.
8. The signed-in owner calls `tiktok-connect?action=start`, then opens the returned `authorize_url` and approves access on TikTok.
9. To request a post, call `tiktok-publish` with an owner JWT and JSON: `{"video_url":"https://your-verified-domain.example/video.mp4","title":"Caption","privacy_level":"SELF_ONLY"}`.

## Important limits and safety
- TikTok requires the video URL domain to be verified for `PULL_FROM_URL`. This starter does not upload a local file.
- A publish request is not proof that a post is live; store and poll the returned `publish_id` using TikTok's status endpoint.
- Access tokens and client secrets must never be placed in `index.html`, GitHub Pages, browser storage, source control, or chat.
- The functions deliberately restrict linking and publishing to a Supabase profile whose role is `owner`.
- Do not enable public posting until TikTok has audited the app and the owner has reviewed the creator privacy settings.
- This repository change alone does not deploy Supabase functions or authorize TikTok.

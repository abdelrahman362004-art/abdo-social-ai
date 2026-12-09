-- TikTok integration credentials are server-only. Never expose this table to the browser.
create table if not exists public.tiktok_connections (
  user_id uuid primary key references auth.users(id) on delete cascade,
  open_id text not null,
  display_name text,
  access_token text not null,
  refresh_token text not null,
  access_expires_at timestamptz not null,
  refresh_expires_at timestamptz not null,
  updated_at timestamptz not null default now()
);
alter table public.tiktok_connections enable row level security;
-- Intentionally no client policies: only trusted Edge Functions using the service role may read/write tokens.

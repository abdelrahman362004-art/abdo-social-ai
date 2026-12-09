-- ABDO SOCIAL AI: owner controls for virtual ABDO COIN only.
-- Run this migration in Supabase SQL Editor after the base schema.

create table if not exists public.gift_claims (
  id uuid primary key default gen_random_uuid(),
  gift_id uuid not null references public.gifts(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  claimed_at timestamptz not null default now(),
  unique (gift_id, user_id)
);

alter table public.gift_claims enable row level security;

create or replace function public.is_owner()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.profiles
    where id = (select auth.uid()) and role = 'owner'
  );
$$;

revoke all on function public.is_owner() from public;
grant execute on function public.is_owner() to authenticated;

create or replace function public.owner_transfer_coins(
  p_to_user uuid,
  p_amount bigint,
  p_note text default 'Owner coin transfer'
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_owner uuid := auth.uid();
  v_unlimited boolean;
begin
  if v_owner is null or not public.is_owner() then
    raise exception 'Only the owner can transfer coins';
  end if;
  if p_amount is null or p_amount <= 0 then
    raise exception 'Amount must be greater than zero';
  end if;
  if p_to_user = v_owner then
    raise exception 'Choose another account';
  end if;

  select unlimited into v_unlimited
  from public.wallets where user_id = v_owner;
  if not found or not v_unlimited then
    raise exception 'Owner wallet is not configured as unlimited';
  end if;

  update public.wallets
  set balance = balance + p_amount
  where user_id = p_to_user;
  if not found then
    raise exception 'Recipient wallet not found';
  end if;

  insert into public.coin_transactions(from_user, to_user, amount, description)
  values (v_owner, p_to_user, p_amount, coalesce(p_note, 'Owner coin transfer'));
end;
$$;

create or replace function public.owner_adjust_coins(
  p_user uuid,
  p_amount bigint,
  p_note text default 'Owner balance adjustment'
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_owner uuid := auth.uid();
  v_balance bigint;
begin
  if v_owner is null or not public.is_owner() then
    raise exception 'Only the owner can adjust balances';
  end if;
  if p_amount is null or p_amount = 0 then
    raise exception 'Adjustment cannot be zero';
  end if;

  select balance into v_balance
  from public.wallets where user_id = p_user
  for update;
  if not found then
    raise exception 'Wallet not found';
  end if;
  if v_balance + p_amount < 0 then
    raise exception 'Insufficient balance';
  end if;

  update public.wallets set balance = balance + p_amount
  where user_id = p_user;

  insert into public.coin_transactions(from_user, to_user, amount, description)
  values (
    case when p_amount < 0 then p_user else v_owner end,
    case when p_amount > 0 then p_user else v_owner end,
    abs(p_amount),
    coalesce(p_note, 'Owner balance adjustment')
  );
end;
$$;

create or replace function public.owner_create_gift(
  p_amount bigint,
  p_max_claims integer default 1,
  p_expires_at timestamptz default null
)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_id uuid;
begin
  if auth.uid() is null or not public.is_owner() then
    raise exception 'Only the owner can create gifts';
  end if;
  if p_amount is null or p_amount <= 0 or p_max_claims is null or p_max_claims <= 0 then
    raise exception 'Invalid gift amount or claim limit';
  end if;

  insert into public.gifts(amount, max_claims, expires_at)
  values (p_amount, p_max_claims, p_expires_at)
  returning id into v_id;
  return v_id;
end;
$$;

create or replace function public.claim_coin_gift(p_token uuid)
returns bigint
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_user uuid := auth.uid();
  v_gift public.gifts%rowtype;
begin
  if v_user is null then
    raise exception 'Sign in first';
  end if;

  select * into v_gift
  from public.gifts
  where token = p_token
  for update;

  if not found or not v_gift.active then
    raise exception 'Gift is unavailable';
  end if;
  if v_gift.expires_at is not null and v_gift.expires_at <= now() then
    raise exception 'Gift has expired';
  end if;
  if v_gift.claims_count >= v_gift.max_claims then
    raise exception 'Gift claim limit reached';
  end if;
  if exists (
    select 1 from public.gift_claims
    where gift_id = v_gift.id and user_id = v_user
  ) then
    raise exception 'You already claimed this gift';
  end if;

  insert into public.gift_claims(gift_id, user_id)
  values (v_gift.id, v_user);

  update public.gifts
  set claims_count = claims_count + 1
  where id = v_gift.id;

  update public.wallets
  set balance = balance + v_gift.amount
  where user_id = v_user;
  if not found then
    raise exception 'Wallet not found';
  end if;

  insert into public.coin_transactions(from_user, to_user, amount, description)
  values (null, v_user, v_gift.amount, 'Gift redemption');

  return v_gift.amount;
end;
$$;

revoke all on function public.owner_transfer_coins(uuid,bigint,text) from public;
revoke all on function public.owner_adjust_coins(uuid,bigint,text) from public;
revoke all on function public.owner_create_gift(bigint,integer,timestamptz) from public;
revoke all on function public.claim_coin_gift(uuid) from public;

grant execute on function public.owner_transfer_coins(uuid,bigint,text) to authenticated;
grant execute on function public.owner_adjust_coins(uuid,bigint,text) to authenticated;
grant execute on function public.owner_create_gift(bigint,integer,timestamptz) to authenticated;
grant execute on function public.claim_coin_gift(uuid) to authenticated;

create policy "Owner reads gift claims"
on public.gift_claims for select
to authenticated
using (public.is_owner());

create policy "Users read own gift claims"
on public.gift_claims for select
to authenticated
using (user_id = (select auth.uid()));

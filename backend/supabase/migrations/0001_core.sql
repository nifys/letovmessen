create extension if not exists pgcrypto;

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  username text not null unique check (username ~ '^[A-Za-z0-9_]{4,24}$'),
  display_name text,
  bio text not null default '',
  avatar_path text,
  created_at timestamptz not null default now()
);

create table if not exists public.chats (
  id uuid primary key default gen_random_uuid(),
  kind text not null default 'direct' check (kind in ('direct')),
  created_at timestamptz not null default now()
);

create table if not exists public.chat_members (
  chat_id uuid not null references public.chats(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  joined_at timestamptz not null default now(),
  primary key (chat_id, user_id)
);

create table if not exists public.messages (
  id uuid primary key default gen_random_uuid(),
  chat_id uuid not null references public.chats(id) on delete cascade,
  sender_id uuid not null references auth.users(id) on delete cascade,
  body text not null check (char_length(body) between 1 and 10000),
  created_at timestamptz not null default now()
);
create index if not exists messages_chat_created_idx on public.messages(chat_id, created_at);
create index if not exists chat_members_user_idx on public.chat_members(user_id);

alter table public.profiles enable row level security;
alter table public.chats enable row level security;
alter table public.chat_members enable row level security;
alter table public.messages enable row level security;

create policy "profiles readable by authenticated users"
on public.profiles for select to authenticated using (true);
create policy "user creates own profile"
on public.profiles for insert to authenticated with check (id = auth.uid());
create policy "user updates own profile"
on public.profiles for update to authenticated using (id = auth.uid()) with check (id = auth.uid());

create policy "members can read chats"
on public.chats for select to authenticated
using (exists (select 1 from public.chat_members m where m.chat_id = id and m.user_id = auth.uid()));

create policy "members can read membership"
on public.chat_members for select to authenticated using (
  exists (select 1 from public.chat_members mine where mine.chat_id = chat_id and mine.user_id = auth.uid())
);

create policy "members can read messages"
on public.messages for select to authenticated using (
  exists (select 1 from public.chat_members m where m.chat_id = messages.chat_id and m.user_id = auth.uid())
);
create policy "members can send messages as themselves"
on public.messages for insert to authenticated with check (
  sender_id = auth.uid() and exists (
    select 1 from public.chat_members m where m.chat_id = messages.chat_id and m.user_id = auth.uid()
  )
);

create or replace function public.create_direct_chat(target_username text)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  target_id uuid;
  existing_chat uuid;
  new_chat uuid;
begin
  if auth.uid() is null then raise exception 'Authentication required'; end if;
  select id into target_id from public.profiles
    where lower(username) = lower(regexp_replace(target_username, '^@', ''));
  if target_id is null then raise exception 'User not found'; end if;
  if target_id = auth.uid() then raise exception 'Cannot create a chat with yourself'; end if;

  select c.id into existing_chat
  from public.chats c
  join public.chat_members a on a.chat_id = c.id and a.user_id = auth.uid()
  join public.chat_members b on b.chat_id = c.id and b.user_id = target_id
  where c.kind = 'direct'
    and (select count(*) from public.chat_members x where x.chat_id = c.id) = 2
  limit 1;

  if existing_chat is not null then return existing_chat; end if;

  insert into public.chats(kind) values ('direct') returning id into new_chat;
  insert into public.chat_members(chat_id, user_id)
    values (new_chat, auth.uid()), (new_chat, target_id);
  return new_chat;
end;
$$;
revoke all on function public.create_direct_chat(text) from public;
grant execute on function public.create_direct_chat(text) to authenticated;

-- Create profile row automatically after email confirmation/signup.
create or replace function public.handle_new_user()
returns trigger language plpgsql security definer set search_path = public as $$
declare
  candidate text;
begin
  candidate := coalesce(new.raw_user_meta_data->>'username', 'user_' || substr(new.id::text, 1, 8));
  insert into public.profiles(id, username, display_name)
  values (new.id, candidate, coalesce(new.raw_user_meta_data->>'display_name', ''))
  on conflict (id) do nothing;
  return new;
end;
$$;
drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created after insert on auth.users
for each row execute procedure public.handle_new_user();

-- Supabase Dashboard > Database > Publications: enable messages for Realtime when Realtime UI is used.

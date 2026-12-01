-- Supabase Dashboard > SQL Editor mein ek baar run karo.
-- Har user ki chats aur "mere baare mein yaad rakho" yahan save hoti hain.
-- RLS ki wajah se har user sirf apni hi row dekh/badal sakta hai.
create table if not exists public.user_data (
  user_id uuid primary key default auth.uid() references auth.users(id) on delete cascade,
  chats jsonb not null default '[]',
  memo text not null default '',
  updated_at timestamptz not null default now()
);
alter table public.user_data enable row level security;
drop policy if exists "own row select" on public.user_data;
create policy "own row select" on public.user_data for select using (user_id = auth.uid());
drop policy if exists "own row insert" on public.user_data;
create policy "own row insert" on public.user_data for insert with check (user_id = auth.uid());
drop policy if exists "own row update" on public.user_data;
create policy "own row update" on public.user_data for update using (user_id = auth.uid()) with check (user_id = auth.uid());
drop policy if exists "own row delete" on public.user_data;
create policy "own row delete" on public.user_data for delete using (user_id = auth.uid());

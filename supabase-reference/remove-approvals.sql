-- Sirf tab run karo agar pehle approvals.sql chala chuke ho. Ye mera banaya approval system hata deta hai.
drop trigger if exists on_auth_user_pending on auth.users;
drop function if exists public.new_user_pending();
drop table if exists public.approvals;

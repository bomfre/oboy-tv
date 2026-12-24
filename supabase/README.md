# Oboy TV account server

Optional accounts (email and password) and sync, on a [Supabase](https://supabase.com) project.

1. Create a project and run every file in `migrations/` in order (SQL Editor, or `supabase db push`).
2. Put the project's URL and **publishable** (anon) key in `account-server.properties`. Never the secret or
   `service_role` key: this repository is public.
3. Authentication > Emails > SMTP Settings: add your own mail service, such as a dedicated Gmail address with an app
   password. Supabase's built-in one only writes to the project's own team, a couple of times an hour, so nobody else
   could confirm an account or reset a password.
4. Authentication > Emails (free projects can only edit these after step 3): paste `templates/confirmation.html` into
   "Confirm sign up" and `templates/recovery.html` into "Reset password". The app asks for the code these emails contain.

Row level security limits every signed-in user to their own rows. The project's owner can still read them, and they
include people's playlist logins, so keep the project's access to yourself. Leaving both values in
`account-server.properties` empty builds an app without accounts.

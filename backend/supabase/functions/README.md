# Edge Functions

Account deletion is intentionally NOT exposed as a client-side DELETE. Before production, deploy a server-side Edge Function that:
1. Requires a valid authenticated JWT.
2. Requires recent re-authentication / verified email challenge.
3. Verifies the submitted email equals the authenticated user's email.
4. Creates a short-lived, single-use deletion confirmation token and emails it using configured SMTP/provider.
5. On confirmation, uses the service-role key only inside Edge Function secrets to delete the authenticated user.
6. Applies the documented retention policy to shared messages and channel/group content.

Do not deploy an unauthenticated endpoint that accepts an arbitrary email. Do not place SUPABASE_SERVICE_ROLE_KEY in Android, GitHub source, or this repository.

// Copy this file to config.js OR let GitHub Actions generate config.js from repository secrets.
// NEVER commit real keys. The Supabase publishable/anon key is sent ONLY in the `apikey` header
// for anonymous requests; `Authorization: Bearer` is used exclusively with user access tokens.
window.VIBEMUSIC_CONFIG = {
  supabaseUrl: "https://YOUR_PROJECT.supabase.co",
  supabaseAnonKey: "YOUR_SUPABASE_PUBLISHABLE_OR_ANON_KEY"
};

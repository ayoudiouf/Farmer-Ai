export const environment = {
  production: false,
  apiUrl: 'http://localhost:8080/api',
  turnstileSiteKey: '1x00000000000000000000AA', // Clé de test Always-pass Cloudflare Turnstile
  googleClientId: '', // Identifiant client Google OAuth public (ex: xxx.apps.googleusercontent.com)
  whatsAppOtpTemplateApproved: false // Masqué par défaut : nécessite un modèle AUTHENTICATION approuvé par Meta
};

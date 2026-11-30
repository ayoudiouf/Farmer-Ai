export const environment = {
  production: true,
  apiUrl: 'https://api.farmerai.tech/api',
  turnstileSiteKey: '', // Clé de site publique Turnstile à renseigner dans la console Cloudflare
  googleClientId: '', // Identifiant client Google OAuth public
  whatsAppOtpTemplateApproved: false // Masqué en production tant qu'un modèle Meta AUTHENTICATION n'est pas approuvé
};

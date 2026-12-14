const {defineSecret} = require("firebase-functions/params");

/**
 * Token da Brapi das funções, guardado no Secret Manager. É criado fora do
 * código, com `firebase functions:secrets:set BRAPI_TOKEN`, e precisa existir
 * antes do deploy. Cada função que o lê o declara em `secrets` nas opções.
 */
const BRAPI_TOKEN = defineSecret("BRAPI_TOKEN");

module.exports = {BRAPI_TOKEN};

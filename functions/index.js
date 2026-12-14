const admin = require("firebase-admin");

// Antes das funções: as duas usam o Firestore, pelo menos para as cotas
// (`quotaStore.js`).
admin.initializeApp();

const {updateCandlesticks} = require("./updateCandlesticks");
const {listAssets} = require("./listAssets");

exports.updateCandlesticks = updateCandlesticks;
exports.listAssets = listAssets;

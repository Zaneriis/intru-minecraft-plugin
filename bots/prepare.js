'use strict';
// Prépare le dossier du serveur avant son démarrage : Admin opérateur, configuration raccourcie.
// Usage : node prepare.js <dossier du serveur>
const fs = require('fs');
const path = require('path');
const { offlineUuid } = require('./lib/offline-uuid');

const dir = process.argv[2];
if (!dir) {
  console.error('Usage : node prepare.js <dossier du serveur>');
  process.exit(2);
}
fs.mkdirSync(dir, { recursive: true });
fs.writeFileSync(
  path.join(dir, 'ops.json'),
  JSON.stringify([{ uuid: offlineUuid('Admin'), name: 'Admin', level: 4, bypassesPlayerLimit: false }], null, 2),
);
const pluginDir = path.join(dir, 'plugins', 'Intrus');
fs.mkdirSync(pluginDir, { recursive: true });
fs.copyFileSync(path.join(__dirname, 'fixtures', 'config.yml'), path.join(pluginDir, 'config.yml'));
console.log(`Serveur préparé dans ${dir} (Admin op, config de test).`);

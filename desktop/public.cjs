// The public Windows edition: the same app without my journal.
// npm run public  -> dist-public/Sobran-Setup.exe (website, buyers)
// npm run store   -> dist-public/Sobran-Store.appx (Microsoft Store; the three STORE_ values come from Partner Center)
const fs = require('fs'), path = require('path');
const from = path.join(__dirname, 'page'), to = path.join(__dirname, 'page-public');
if (require.main === module) {
  fs.rmSync(to, { recursive: true, force: true }); fs.cpSync(from, to, { recursive: true });
  fs.writeFileSync(path.join(to, 'journal.js'), 'const JOURNAL = null;\n');
  for (const f of fs.readdirSync(to)) if (/2026-1[12]-\d\d"|Operation (Dawn|Mist|Recoil|Reinstate|Rise|Dust)/.test(fs.readFileSync(path.join(to, f), 'utf8'))) throw new Error('personal data in ' + f);
  console.log('page-public is ready');
}
const base = require('./package.json').build;
module.exports = {
  ...base,
  files: ['main.js', 'preload.js', 'scan.js', 'vault.js', 'datastore.js', { from: 'page-public', to: 'page' }, 'build/icon.png'],
  directories: { output: 'dist-public', buildResources: 'build' },
  nsis: { ...base.nsis, artifactName: 'Sobran-Setup.exe' },
  appx: {
    artifactName: 'Sobran-Store.appx', applicationId: 'Sobran', displayName: process.env.STORE_APP_NAME || 'Sobran', languages: ['ru-RU', 'en-US'], backgroundColor: '#14161b',
    identityName: process.env.STORE_IDENTITY_NAME || 'Sobran.Test', publisher: process.env.STORE_PUBLISHER || 'CN=Test', publisherDisplayName: process.env.STORE_PUBLISHER_NAME || 'Test',
  },
};
